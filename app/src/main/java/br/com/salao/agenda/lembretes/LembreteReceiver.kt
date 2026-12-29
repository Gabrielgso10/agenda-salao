package br.com.salao.agenda.lembretes

import android.Manifest
import android.annotation.SuppressLint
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
        // Null só quando a chamada não vem do Android.
        val pendente: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                entregar(context.applicationContext, intent)
            } catch (e: Exception) {
                Log.e("LembreteReceiver", "Lembrete não entregue: ${e.javaClass.simpleName}")
            } finally {
                pendente?.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_ANTECEDENCIA = "antecedencia"
        const val EXTRA_INICIO = "inicio"

        /**
         * A agenda atual decide se o aviso ainda vale e o que ele diz. O alarme pode ser de uma base que já foi
         * trocada por uma restauração, mesmo que o app tenha sido encerrado antes de limpar os alarmes.
         */
        internal suspend fun entregar(context: Context, intent: Intent) {
            val app = context.applicationContext as SalaoApplication
            val id = intent.getLongExtra(EXTRA_ID, 0L)
            if (id <= 0) return
            app.repository.conferirLembrete(id) { atendimento, cliente ->
                val ajustes = app.preferencias.ajustes.value
                // Se a preferência acabou de mudar, o reagendamento ainda precisa da geração anterior.
                if (ajustes.lembretes && intent.getIntExtra(EXTRA_ANTECEDENCIA, ajustes.antecedenciaMin) != ajustes.antecedenciaMin) return@conferirLembrete
                // Outro horário: o alarme é de outra base ou de outro fuso. A geração fica para o reagendamento decidir.
                val inicio = LembretesAndroid.inicio(atendimento)
                if (ajustes.lembretes && intent.getLongExtra(EXTRA_INICIO, 0L) != inicio) return@conferirLembrete
                if (!Entregas.consumir(app, id, intent) || !ajustes.lembretes) return@conferirLembrete
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) return@conferirLembrete
                // Alarmes inexatos podem chegar depois do atendimento em modo de economia de bateria.
                val restante = inicio - System.currentTimeMillis()
                if (restante <= 0) return@conferirLembrete
                val texto = if (restante < (ajustes.antecedenciaMin - 1) * 60_000L) atendimento.servico
                else "${atendimento.servico} em ${LembretesAndroid.porExtenso(ajustes.antecedenciaMin)}"
                publicar(app, id, "${atendimento.hora} · $cliente", texto)
            }
        }

        @SuppressLint("MissingPermission") // conferida em entregar
        private fun publicar(context: Context, id: Long, titulo: String, texto: String) {
            val abrir = PendingIntent.getActivity(
                context, 0, MainActivity.abrirAtendimento(context, id), PendingIntent.FLAG_IMMUTABLE,
            )
            val versaoPublica = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Atendimento em breve")
                .build()
            val notificacao = NotificationCompat.Builder(context, LembretesAndroid.CANAL)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle(titulo)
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
