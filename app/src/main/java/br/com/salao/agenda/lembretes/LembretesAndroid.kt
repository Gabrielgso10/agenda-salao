package br.com.salao.agenda.lembretes

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.Lembretes
import br.com.salao.agenda.data.Passos
import br.com.salao.agenda.preferencias.Ajustes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Lembretes com AlarmManager. Usa alarme "inexato com Doze", que não precisa da permissão de alarme exato
 * (negada por padrão no Android 14+). O Android pode atrasar a entrega.
 */
class LembretesAndroid(private val context: Context, private val ajustes: () -> Ajustes = { Ajustes() }) : Lembretes {
    private val alarmes = context.getSystemService(AlarmManager::class.java)

    @Synchronized override fun agendar(agendamento: Agendamento, nomeCliente: String) {
        val ajustes = ajustes()
        if (!ajustes.lembretes) return cancelar(agendamento.id)
        val pendenteAntes = cancelarAlarme(agendamento.id)
        val inicio = LocalDate.parse(agendamento.data).atTime(LocalTime.parse(agendamento.hora))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val disparo = inicio - ajustes.antecedenciaMin * 60_000L
        val agora = System.currentTimeMillis()
        // O Android limita os alarmes por app; os mais distantes entram pela renovação diária ([ManutencaoWorker]).
        if (disparo - agora > JANELA_MS) return
        // Após um ajuste do relógio, preserve só o aviso inexato que ainda não foi entregue.
        if (inicio <= agora || (disparo <= agora && !pendenteAntes)) return
        val intent = Intent(context, LembreteReceiver::class.java)
            .putExtra(LembreteReceiver.EXTRA_ANTECEDENCIA, ajustes.antecedenciaMin)
            .putExtra(LembreteReceiver.EXTRA_SERVICO, agendamento.servico)
            .putExtra(LembreteReceiver.EXTRA_ID, agendamento.id)
            .putExtra(LembreteReceiver.EXTRA_INICIO, inicio)
            .putExtra(LembreteReceiver.EXTRA_TITULO, "${agendamento.hora} · $nomeCliente")
            .putExtra(LembreteReceiver.EXTRA_TEXTO, "${agendamento.servico} em ${porExtenso(ajustes.antecedenciaMin)}")
        val envio = Entregas.marcar(context, agendamento.id, intent)
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(disparo, agora), pendente(agendamento.id, envio))
    }

    @Synchronized override fun cancelar(agendamentoId: Long) {
        try {
            context.getSystemService(NotificationManager::class.java).cancel(agendamentoId.toInt())
        } finally {
            // Mesmo sem conseguir tirar o aviso da tela, a entrega futura precisa ser invalidada.
            cancelarAlarme(agendamentoId)
        }
    }

    @Synchronized override fun cancelarTodos() = cancelarExceto(emptySet())

    @Synchronized override fun cancelarExceto(ativos: Set<Long>) {
        val passos = Passos()
        for (id in Entregas.atendimentosPendentes(context)) if (id !in ativos) passos.tentar { cancelar(id) }
        passos.concluir()
    }

    private fun cancelarAlarme(id: Long): Boolean {
        val pendenteAntes = Entregas.cancelar(context, id)
        val existente = PendingIntent.getBroadcast(
            context, id.toInt(), Intent(context, LembreteReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existente != null) alarmes.cancel(existente)
        return pendenteAntes
    }

    private fun pendente(id: Long, intent: Intent): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CANAL = "lembretes_atendimento"
        internal const val JANELA_MS = 14 * 24 * 60 * 60_000L

        fun porExtenso(minutos: Int) = when {
            minutos == 60 -> "1 hora"
            minutos % 60 == 0 -> "${minutos / 60} horas"
            else -> "$minutos minutos"
        }

        fun criarCanal(context: Context) {
            val canal = NotificationChannel(CANAL, "Lembretes de atendimento", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Aviso antes de cada atendimento e das parcelas atrasadas" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }
}
