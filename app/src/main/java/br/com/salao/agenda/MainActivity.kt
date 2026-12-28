package br.com.salao.agenda

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.salao.agenda.lembretes.ManutencaoWorker
import br.com.salao.agenda.preferencias.Ajustes
import br.com.salao.agenda.security.AppLockViewModel
import br.com.salao.agenda.security.Autenticador
import br.com.salao.agenda.security.EstadoBloqueio
import br.com.salao.agenda.ui.AvisoSemBloqueio
import br.com.salao.agenda.ui.PedirPermissaoNotificacao
import br.com.salao.agenda.ui.Portaria
import br.com.salao.agenda.ui.SalaoApp
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.TelaBloqueio
import br.com.salao.agenda.ui.theme.TemaSalao

/** FragmentActivity é necessária para a tela de digital/PIN do Android (BiometricPrompt). */
class MainActivity : FragmentActivity() {
    private val preferencias by lazy { (application as SalaoApplication).preferencias }
    private val bloqueio: AppLockViewModel by viewModels {
        viewModelFactory { initializer { AppLockViewModel({ preferencias.ajustes.value.bloquearAposMin * 60_000L }) } }
    }
    internal val salao: SalaoViewModel by viewModels {
        viewModelFactory { initializer { SalaoViewModel((application as SalaoApplication).repository) } }
    }
    private var avisoSemBloqueioVisto = false

    override fun onCreate(savedInstanceState: Bundle?) {
        vestirJanela(preferencias.ajustes.value)
        super.onCreate(savedInstanceState)
        ManutencaoWorker.configurar(this)
        // Ao girar o celular ou reabrir pelos apps recentes, o toque na notificação já foi atendido.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) atender(intent)
        // A miniatura dos apps recentes não mostra clientes nem valores; prints normais continuam liberados.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        setContent {
            val ajustes by preferencias.ajustes.collectAsStateWithLifecycle()
            val claro = ajustes.claro(isSystemInDarkTheme())
            LaunchedEffect(ajustes.tema, claro) { vestirJanela(ajustes) }
            TemaSalao(ajustes.tema.paleta(claro)) {
                val estado by bloqueio.estado.collectAsStateWithLifecycle()
                var mensagem by rememberSaveable { mutableStateOf<String?>(null) }
                val desbloquear = {
                    if (Autenticador.celularTemBloqueio(this)) {
                        Autenticador.pedir(this, aoLiberar = { mensagem = null; bloqueio.liberar() }, aoFalhar = { mensagem = it })
                    } else if (avisoSemBloqueioVisto) {
                        bloqueio.liberar()
                    } else {
                        bloqueio.celularSemBloqueio()
                    }
                }
                Portaria(
                    liberado = estado == EstadoBloqueio.LIBERADO,
                    bloqueio = {
                        if (estado == EstadoBloqueio.BLOQUEADO) LaunchedEffect(Unit) { desbloquear() }
                        if (estado == EstadoBloqueio.CELULAR_SEM_BLOQUEIO) {
                            AvisoSemBloqueio {
                                avisoSemBloqueioVisto = true
                                bloqueio.liberar()
                            }
                        } else {
                            TelaBloqueio(mensagem, desbloquear)
                        }
                    },
                ) {
                    PedirPermissaoNotificacao()
                    SalaoApp(salao, preferencias)
                }
            }
        }
    }

    /** O que o Compose não pinta: ícones das barras do sistema, fundo da janela e a próxima tela de abertura. */
    private fun vestirJanela(ajustes: Ajustes) {
        val celularEscuro = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val claro = ajustes.claro(celularEscuro)
        // Os ícones seguem o tema do app, que pode ser diferente do tema do celular.
        val barras = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { !claro }
        enableEdgeToEdge(barras, barras)
        window.setBackgroundDrawable(ColorDrawable(ajustes.tema.paleta(claro).fundo.toArgb()))
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(ajustes.tema.abertura(claro))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        atender(intent)
    }

    /** Só anota o destino: nada aparece antes do desbloqueio. */
    private fun atender(intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ATENDIMENTO, 0L)
        when {
            id > 0 -> salao.irParaAtendimento(id)
            intent.getBooleanExtra(EXTRA_BACKUP, false) -> salao.irParaBackup()
        }
    }

    override fun onStart() {
        super.onStart()
        bloqueio.aoVoltar()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) bloqueio.aoIrParaSegundoPlano()
    }

    companion object {
        private const val EXTRA_ATENDIMENTO = "atendimento"
        private const val EXTRA_BACKUP = "backup"

        // O endereço diferencia os PendingIntents: o Android ignora os extras ao compará-los.
        private fun abrir(context: Context, destino: String) = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("agendasalao:$destino"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun abrirAtendimento(context: Context, id: Long) = abrir(context, "atendimento/$id").putExtra(EXTRA_ATENDIMENTO, id)

        fun abrirBackup(context: Context) = abrir(context, "backup").putExtra(EXTRA_BACKUP, true)
    }
}
