package br.com.salao.agenda.backup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import br.com.salao.agenda.MainActivity
import br.com.salao.agenda.R
import br.com.salao.agenda.SalaoApplication
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private const val DIAS_SEM_COPIA = 3L

/**
 * Texto do aviso quando a agenda passa de 3 dias sem cópia, ou null se está em dia.
 * Sem nenhuma cópia, o prazo conta do cadastro da primeira cliente ([primeiroCadastro]): agenda vazia não tem o que perder.
 */
fun avisoDeBackup(ultimoBackup: String?, primeiroCadastro: String?, agora: LocalDateTime): String? {
    if (primeiroCadastro == null) return null
    val ultimo = ultimoBackup?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    if (ultimo != null) {
        if (!agora.isAfter(ultimo.plusDays(DIAS_SEM_COPIA))) return null
        return "A última cópia da agenda foi há ${ChronoUnit.DAYS.between(ultimo, agora)} dias."
    }
    val inicio = runCatching { LocalDate.parse(primeiroCadastro).atStartOfDay() }.getOrNull()
    if (inicio != null && !agora.isAfter(inicio.plusDays(DIAS_SEM_COPIA))) return null
    return "Este celular ainda não enviou nenhuma cópia da agenda."
}

/** Notificação de backup parado. Silenciosa, porque a conferência diária pode rodar de madrugada. */
object AvisoBackup {
    const val CANAL = "backup"
    internal const val ID_NOTIFICACAO = -2
    private const val ULTIMO_AVISO = "ultimoAvisoBackup"

    fun criarCanal(context: Context) {
        val canal = NotificationChannel(CANAL, "Backup parado", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Aviso quando a agenda fica mais de 3 dias sem cópia" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    /** Avisa de novo no máximo a cada 3 dias, para não virar uma notificação que se aprende a ignorar. */
    internal suspend fun conferir(context: Context, agora: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as SalaoApplication
        val texto = avisoDeBackup(app.preferenciasBackup.estado.value.ultimoBackup, app.repository.cadastroMaisAntigo(), agora)
            ?: return retirar(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val registro = context.getSharedPreferences("alarmes", Context.MODE_PRIVATE)
        val hoje = agora.toLocalDate()
        val ultimo = registro.getString(ULTIMO_AVISO, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Uma data no futuro vem de um relógio que foi corrigido e não pode calar o aviso.
        if (ultimo != null && !ultimo.isAfter(hoje) && hoje.isBefore(ultimo.plusDays(DIAS_SEM_COPIA))) return
        registro.edit { putString(ULTIMO_AVISO, hoje.toString()) }
        val abrir = PendingIntent.getActivity(context, 0, MainActivity.abrirBackup(context), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Backup parado")
            .setContentText("$texto Toque para fazer agora.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$texto Toque para fazer agora."))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_NOTIFICACAO, n)
    }

    fun retirar(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_NOTIFICACAO)
        context.getSharedPreferences("alarmes", Context.MODE_PRIVATE).edit { remove(ULTIMO_AVISO) }
    }
}
