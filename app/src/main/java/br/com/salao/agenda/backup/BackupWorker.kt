package br.com.salao.agenda.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.com.salao.agenda.SalaoApplication
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Backup automático diário, só com internet e bateria boa. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SalaoApplication
        val prefs = app.preferenciasBackup
        if (!prefs.estado.value.automatico) return Result.success()
        val token = try {
            ContaGoogle.tokenSilencioso(applicationContext)
        } catch (e: Exception) {
            null
        }
        if (token == null) {
            prefs.registrarErro("Backup automático parado: abra o app e toque em Fazer backup agora para reconectar a conta Google.")
            return Result.success()
        }
        return try {
            val id = app.backupService.enviar(
                PlanilhasHttp { token }, prefs.estado.value.planilhaId, LocalDateTime.now().withNano(0).toString(),
                aoCriar = prefs::registrarPlanilhaCriada,
            )
            prefs.registrarSucesso(id, LocalDateTime.now().withNano(0).toString())
            Result.success()
        } catch (e: Exception) {
            if (e is PlanilhasHttp.ErroHttp && e.codigo == 401) ContaGoogle.descartarToken(applicationContext, token)
            prefs.registrarErro("Falha no backup automático: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val NOME = "backup-diario"

        fun configurar(context: Context, ligado: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!ligado) {
                wm.cancelUniqueWork(NOME)
                return
            }
            val pedido = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
