package br.com.salao.agenda.lembretes

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.Lembretes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Lembretes com AlarmManager. Usa alarme "inexato com Doze", que não precisa da permissão de alarme exato
 * (negada por padrão no Android 14+). O Android pode atrasar a entrega.
 */
class LembretesAndroid(private val context: Context) : Lembretes {
    private val alarmes = context.getSystemService(AlarmManager::class.java)

    override fun agendar(agendamento: Agendamento, nomeCliente: String) {
        cancelarAlarme(agendamento.id)
        val inicio = LocalDate.parse(agendamento.data).atTime(LocalTime.parse(agendamento.hora))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val disparo = inicio - ANTECEDENCIA_MIN * 60_000L
        if (disparo <= System.currentTimeMillis()) return
        val intent = Intent(context, LembreteReceiver::class.java)
            .putExtra(LembreteReceiver.EXTRA_ID, agendamento.id)
            .putExtra(LembreteReceiver.EXTRA_INICIO, inicio)
            .putExtra(LembreteReceiver.EXTRA_TITULO, "${agendamento.hora} · $nomeCliente")
            .putExtra(LembreteReceiver.EXTRA_TEXTO, agendamento.servico)
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, disparo, pendente(agendamento.id, intent))
    }

    override fun cancelar(agendamentoId: Long) {
        context.getSystemService(NotificationManager::class.java).cancel(agendamentoId.toInt())
        cancelarAlarme(agendamentoId)
    }

    private fun cancelarAlarme(id: Long) {
        val existente = PendingIntent.getBroadcast(
            context, id.toInt(), Intent(context, LembreteReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmes.cancel(existente)
    }

    private fun pendente(id: Long, intent: Intent): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ANTECEDENCIA_MIN = 30
        const val CANAL = "lembretes_atendimento"

        fun criarCanal(context: Context) {
            val canal = NotificationChannel(CANAL, "Lembretes de atendimento", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Aviso $ANTECEDENCIA_MIN minutos antes de cada atendimento" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }
}
