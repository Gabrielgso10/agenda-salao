package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import br.com.salao.agenda.MainActivity
import br.com.salao.agenda.R
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.domain.Dinheiro
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Aviso diário, na hora escolhida em Configurações (9h por padrão), quando há parcelas vencidas. */
object AvisoAtrasos {
    private const val ID_NOTIFICACAO = -1
    internal const val EXTRA_HORA = "hora"

    /**
     * Mantém o alarme que já existe: remarcar a cada abertura trocaria um aviso de hoje ainda pendente pelo de amanhã.
     * [recriar] é para quando o Android apaga os alarmes (celular reiniciado ou app atualizado) ou a hora muda.
     */
    @Synchronized fun agendar(context: Context, recriar: Boolean = false, agora: LocalDateTime = LocalDateTime.now()) {
        val ajustes = (context.applicationContext as SalaoApplication).preferencias.ajustes.value
        val alarmes = context.getSystemService(AlarmManager::class.java)
        if (!ajustes.avisoAtrasos) {
            // Cancela também o PendingIntent, que é o sinal de que há alarme marcado.
            Entregas.cancelar(context, ID_NOTIFICACAO.toLong())
            NotificationManagerCompat.from(context).cancel(ID_NOTIFICACAO)
            pendente(context).let { alarmes.cancel(it); it.cancel() }
            return
        }
        if (!recriar && jaAgendado(context)) return
        var proximo = agora.toLocalDate().atTime(LocalTime.of(ajustes.horaAvisoAtrasos, 0))
        if (!proximo.isAfter(agora)) proximo = proximo.plusDays(1)
        val inicio = proximo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // O dia civil pode ter 23 ou 25 horas. O receptor marca a próxima ocorrência.
        val intent = Intent(context, AtrasosReceiver::class.java).putExtra(EXTRA_HORA, ajustes.horaAvisoAtrasos)
        val envio = Entregas.marcar(context, ID_NOTIFICACAO.toLong(), intent)
        alarmes.set(AlarmManager.RTC_WAKEUP, inicio, pendente(context, envio))
    }

    @Synchronized internal fun receber(context: Context, intent: Intent, agora: LocalDateTime = LocalDateTime.now()): Boolean {
        val ajustes = (context.applicationContext as SalaoApplication).preferencias.ajustes.value
        if (!ajustes.avisoAtrasos || !Entregas.consumir(context, ID_NOTIFICACAO.toLong(), intent)) return false
        agendar(context, recriar = true, agora = agora)
        if (intent.getIntExtra(EXTRA_HORA, -1) != ajustes.horaAvisoAtrasos || agora.hour < ajustes.horaAvisoAtrasos) return false
        val prefs = context.getSharedPreferences("alarmes", Context.MODE_PRIVATE)
        val dia = agora.toLocalDate().toString()
        if (prefs.getString("ultimaCobranca", null) == dia) return false
        prefs.edit().putString("ultimaCobranca", dia).apply()
        return true
    }

    private fun pendente(context: Context, intent: Intent = Intent(context, AtrasosReceiver::class.java)) = PendingIntent.getBroadcast(
        context,
        ID_NOTIFICACAO,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun jaAgendado(context: Context) = PendingIntent.getBroadcast(
        context,
        ID_NOTIFICACAO,
        Intent(context, AtrasosReceiver::class.java),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    ) != null

    @Synchronized internal fun notificar(context: Context, quantidade: Int, totalCentavos: Long, hora: Int? = null) {
        val ajustes = (context.applicationContext as SalaoApplication).preferencias.ajustes.value
        if (!ajustes.avisoAtrasos || (hora != null && hora != ajustes.horaAvisoAtrasos)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val abrir = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val publica = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Cobranças pendentes")
            .build()
        val n = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(if (quantidade == 1) "1 parcela atrasada" else "$quantidade parcelas atrasadas")
            .setContentText("Total em atraso: ${Dinheiro.formatar(totalCentavos)}. Veja na aba Financeiro.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publica)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_NOTIFICACAO, n)
    }
}

class AtrasosReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AvisoAtrasos.receber(context, intent)) return
        val pendente = goAsync()
        val app = context.applicationContext as SalaoApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val atrasadas = app.repository.parcelasAtrasadas()
                if (atrasadas.isNotEmpty()) {
                    AvisoAtrasos.notificar(
                        context, atrasadas.size, atrasadas.sumOf { it.second.faltando },
                        intent.getIntExtra(AvisoAtrasos.EXTRA_HORA, -1),
                    )
                }
            } finally {
                pendente.finish()
            }
        }
    }
}
