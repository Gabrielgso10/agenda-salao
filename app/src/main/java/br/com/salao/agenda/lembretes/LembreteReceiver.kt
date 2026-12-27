package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.Notification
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Mostra a notificação do lembrete. Na tela bloqueada aparece só "Atendimento em breve", sem o nome da cliente. */
class LembreteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        // Alarmes inexatos podem chegar depois do atendimento em modo de economia de bateria.
        if (intent.getLongExtra(EXTRA_INICIO, Long.MAX_VALUE) <= System.currentTimeMillis()) return
        val abrir = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val versaoPublica = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Atendimento em breve")
            .build()
        val notificacao = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(intent.getStringExtra(EXTRA_TITULO))
            .setContentText(intent.getStringExtra(EXTRA_TEXTO))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(versaoPublica)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .setDefaults(Notification.DEFAULT_ALL)
            .build()
        NotificationManagerCompat.from(context).notify(id.toInt(), notificacao)
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_INICIO = "inicio"
        const val EXTRA_TITULO = "titulo"
        const val EXTRA_TEXTO = "texto"
    }
}

/** Os horários da agenda são locais e precisam acompanhar o relógio do aparelho. */
class ReagendarLembretesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        val pendente = goAsync()
        val app = context.applicationContext as SalaoApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.reagendarLembretesFuturos()
                AvisoAtrasos.agendar(context, recriar = true)
            } finally {
                pendente.finish()
            }
        }
    }
}
