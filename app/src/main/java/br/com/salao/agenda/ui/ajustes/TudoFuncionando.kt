package br.com.salao.agenda.ui.ajustes

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.backup.EstadoBackup
import br.com.salao.agenda.lembretes.LembretesAndroid
import br.com.salao.agenda.preferencias.Ajustes
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Verde
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal enum class Bateria { LIVRE, OTIMIZADA, RESTRITA }

/** O que o Android permite ao app agora. */
internal data class Permissoes(val notificacoes: Boolean, val canalLembretes: Boolean, val bateria: Bateria)

internal enum class Conserto(val rotulo: String) {
    NOTIFICACOES("Abrir notificações"), BATERIA("Abrir configurações do app"), BACKUP("Abrir backup")
}

/** [SUGESTAO] funciona como está, mas pode ficar mais seguro; não conta como problema, para a folha não alarmar à toa. */
internal enum class Nivel { CERTO, SUGESTAO, ATENCAO }

/** [conserto] null: está certo ou se resolve nesta mesma tela de Configurações. */
internal data class Conferencia(val titulo: String, val texto: String, val nivel: Nivel, val conserto: Conserto? = null)

internal fun lerPermissoes(context: Context): Permissoes {
    val canal = context.getSystemService(NotificationManager::class.java).getNotificationChannel(LembretesAndroid.CANAL)
    val restrita = Build.VERSION.SDK_INT >= 28 && context.getSystemService(ActivityManager::class.java).isBackgroundRestricted
    val livre = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    return Permissoes(
        notificacoes = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        canalLembretes = canal == null || canal.importance != NotificationManager.IMPORTANCE_NONE,
        bateria = if (restrita) Bateria.RESTRITA else if (livre) Bateria.LIVRE else Bateria.OTIMIZADA,
    )
}

private val DATA_E_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm")

internal fun conferir(permissoes: Permissoes, ajustes: Ajustes, backup: EstadoBackup, agora: LocalDateTime): List<Conferencia> = listOf(
    when {
        !permissoes.notificacoes ->
            Conferencia("Notificações", "Estão desligadas no celular, e nenhum aviso aparece.", Nivel.ATENCAO, Conserto.NOTIFICACOES)
        !permissoes.canalLembretes ->
            Conferencia("Notificações", "O aviso “Lembretes de atendimento” está desligado no celular.", Nivel.ATENCAO, Conserto.NOTIFICACOES)
        !ajustes.lembretes -> Conferencia("Notificações", "O lembrete de atendimento está desligado em Avisos, nas Configurações do app.", Nivel.ATENCAO)
        else -> Conferencia("Notificações", "Ligadas. O lembrete chega ${LembretesAndroid.porExtenso(ajustes.antecedenciaMin)} antes.", Nivel.CERTO)
    },
    when (permissoes.bateria) {
        Bateria.LIVRE -> Conferencia("Bateria", "O celular deixa o app avisar mesmo com a tela apagada.", Nivel.CERTO)
        Bateria.OTIMIZADA -> Conferencia(
            "Bateria", "Depois de dias sem uso, o celular pode pôr o app para dormir e atrasar os lembretes. " +
                "Toque no botão, entre em Bateria e escolha a opção sem restrição.", Nivel.SUGESTAO, Conserto.BATERIA,
        )
        Bateria.RESTRITA -> Conferencia(
            "Bateria", "O celular está impedindo o app de trabalhar em segundo plano, e os lembretes podem não chegar. " +
                "Toque no botão, entre em Bateria e escolha a opção sem restrição.", Nivel.ATENCAO, Conserto.BATERIA,
        )
    },
    backup.ultimoBackup?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }.let { ultimo ->
        val quando = ultimo?.format(DATA_E_HORA)
        when {
            ultimo == null && backup.ultimoEnvio != null -> Conferencia(
                "Backup", "Há um envio anterior neste celular. Confira a conta e faça uma nova cópia.", Nivel.ATENCAO, Conserto.BACKUP,
            )
            ultimo == null -> Conferencia("Backup", "Não há registro de envio neste celular.", Nivel.ATENCAO, Conserto.BACKUP)
            agora.isAfter(ultimo.plusDays(3)) -> Conferencia("Backup", "Parado. A última cópia foi em $quando.", Nivel.ATENCAO, Conserto.BACKUP)
            backup.ultimoErro != null ->
                Conferencia("Backup", "A última cópia foi em $quando, mas a tentativa mais recente falhou.", Nivel.ATENCAO, Conserto.BACKUP)
            backup.erroCopia != null -> Conferencia(
                "Backup", "A última cópia foi em $quando, mas a cópia separada daquele dia não foi guardada.", Nivel.SUGESTAO, Conserto.BACKUP,
            )
            !backup.automatico ->
                Conferencia("Backup", "Em dia, com a última cópia em $quando. Ligue o envio diário para não depender de lembrar.", Nivel.SUGESTAO, Conserto.BACKUP)
            else -> Conferencia("Backup", "Em dia. A última cópia foi em $quando.", Nivel.CERTO)
        }
    },
)

/** Reúne num lugar só o que costuma parar sem ninguém notar, com o caminho para consertar. */
@Composable
internal fun TudoFuncionando(vm: SalaoViewModel, ajustes: Ajustes, aoAbrirBackup: () -> Unit, origem: () -> Rect?, aoFechar: () -> Unit) {
    val context = LocalContext.current
    val backup by (context.applicationContext as SalaoApplication).preferenciasBackup.estado.collectAsStateWithLifecycle()
    var permissoes by remember { mutableStateOf(lerPermissoes(context)) }
    // A pessoa volta das configurações do Android para cá.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissoes = lerPermissoes(context) }
    val itens = conferir(permissoes, ajustes, backup, LocalDateTime.now())
    val pendentes = itens.count { it.nivel == Nivel.ATENCAO }
    val sugestoes = itens.count { it.nivel == Nivel.SUGESTAO }
    Folha(
        titulo = "Está tudo funcionando?",
        subtitulo = when {
            pendentes == 0 && sugestoes == 0 -> "Sim, está tudo certo."
            pendentes == 0 -> if (sugestoes == 1) "Sim. Há 1 sugestão." else "Sim. Há $sugestoes sugestões."
            pendentes == 1 -> "1 ponto precisa de atenção."
            else -> "$pendentes pontos precisam de atenção."
        },
        origem = origem,
        aoFechar = aoFechar,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itens.forEach { item ->
                Cartao(cor = PainelAlto, margem = 16.dp) {
                    Row(Modifier.semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            when (item.nivel) {
                                Nivel.CERTO -> Icons.Rounded.CheckCircle
                                Nivel.SUGESTAO -> Icons.Rounded.Lightbulb
                                Nivel.ATENCAO -> Icons.Rounded.ErrorOutline
                            },
                            contentDescription = when (item.nivel) {
                                Nivel.CERTO -> "Certo"
                                Nivel.SUGESTAO -> "Sugestão"
                                Nivel.ATENCAO -> "Atenção"
                            },
                            tint = when (item.nivel) {
                                Nivel.CERTO -> Verde
                                Nivel.SUGESTAO -> TintaSuave
                                Nivel.ATENCAO -> Ambar
                            },
                            modifier = Modifier.size(24.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.titulo, style = MaterialTheme.typography.titleMedium)
                            Text(item.texto, style = MaterialTheme.typography.bodyMedium, color = TintaSuave)
                        }
                    }
                    item.conserto?.let { conserto ->
                        Botao(
                            conserto.rotulo,
                            onClick = {
                                when (conserto) {
                                    Conserto.NOTIFICACOES -> abrirNotificacoes(context, vm)
                                    Conserto.BATERIA -> abrirDetalhesDoApp(context, vm)
                                    Conserto.BACKUP -> aoAbrirBackup()
                                }
                            },
                            estilo = EstiloBotao.SUAVE, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun abrirDetalhesDoApp(context: Context, vm: SalaoViewModel) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    } catch (e: ActivityNotFoundException) {
        vm.avisar("Abra as Configurações do celular e procure a Agenda do Salão em Aplicativos.")
    }
}
