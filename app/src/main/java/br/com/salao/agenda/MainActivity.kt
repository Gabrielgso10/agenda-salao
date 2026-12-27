package br.com.salao.agenda

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
    private val bloqueio: AppLockViewModel by viewModels()
    private val salao: SalaoViewModel by viewModels {
        viewModelFactory { initializer { SalaoViewModel((application as SalaoApplication).repository) } }
    }
    private var avisoSemBloqueioVisto = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // O app é sempre escuro: ícones claros nas barras do sistema, mesmo com o celular no modo claro.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // A miniatura dos apps recentes não mostra clientes nem valores; prints normais continuam liberados.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        setContent {
            TemaSalao {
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
                    SalaoApp(salao)
                }
            }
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
}
