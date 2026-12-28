package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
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
        val ajustes = (context.applicationContext as SalaoApplication).preferencias.ajustes.value
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        if (id <= 0) return
        // Se a preferência acabou de mudar, o reagendamento ainda precisa da geração anterior.
        if (ajustes.lembretes && intent.getIntExtra(EXTRA_ANTECEDENCIA, ajustes.antecedenciaMin) != ajustes.antecedenciaMin) return
        if (!Entregas.consumir(context, id, intent) || !ajustes.lembretes) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        // Alarmes inexatos podem chegar depois do atendimento em modo de economia de bateria.
        val restante = intent.getLongExtra(EXTRA_INICIO, Long.MAX_VALUE) - System.currentTimeMillis()
        if (restante <= 0) return
        val texto = if (restante < (ajustes.antecedenciaMin - 1) * 60_000L) {
            intent.getStringExtra(EXTRA_SERVICO)
        } else intent.getStringExtra(EXTRA_TEXTO)
        val abrir = PendingIntent.getActivity(
            context, 0, MainActivity.abrirAtendimento(context, id), PendingIntent.FLAG_IMMUTABLE,
        )
        val versaoPublica = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Atendimento em breve")
            .build()
        val notificacao = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(intent.getStringExtra(EXTRA_TITULO))
            .setContentText(texto)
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
        const val EXTRA_SERVICO = "servico"
        const val EXTRA_ANTECEDENCIA = "antecedencia"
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
                // Atualizado e ainda não aberto, o app também precisa trazer os horários que entram na janela.
                try {
                    ManutencaoWorker.configurar(app)
                } catch (e: IllegalStateException) {
                    Log.e("ReagendarLembretes", "Conferência diária não ligada: ${e.javaClass.simpleName}")
                }
            } finally {
                pendente.finish()
            }
        }
    }
}
