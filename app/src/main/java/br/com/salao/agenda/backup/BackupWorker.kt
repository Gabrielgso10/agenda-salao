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
class BackupWorker internal constructor(
    context: Context,
    params: WorkerParameters,
    private val obterToken: suspend () -> String?,
    private val criarApi: (String) -> PlanilhasApi,
    private val descartarToken: suspend (String) -> Unit,
) : CoroutineWorker(context, params) {
    constructor(context: Context, params: WorkerParameters) : this(
        context, params,
        { ContaGoogle.tokenSilencioso(context) },
        { token -> PlanilhasHttp { token } },
        { token -> ContaGoogle.descartarToken(context, token) },
    )

    override suspend fun doWork(): Result {
        val app = applicationContext as SalaoApplication
        val prefs = app.preferenciasBackup
        if (!prefs.estado.value.automatico) return Result.success()
        val token = try {
            obterToken()
        } catch (e: Exception) {
            return registrar(prefs, traduzirFalha(e))
        } ?: return registrar(prefs, reconectar)

        return try {
            val id = app.backupService.enviar(
                criarApi(token), prefs.estado.value.planilhaId, LocalDateTime.now().withNano(0).toString(),
                aoCriar = prefs::registrarPlanilhaCriada,
            )
            prefs.registrarSucesso(id, LocalDateTime.now().withNano(0).toString())
            AvisoBackup.retirar(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (e is BackupOcupado) return Result.retry()
            // Token vencido no cache: sem ele, a próxima tentativa recebe um novo, em geral sem a pessoa fazer nada.
            val tokenRecusado = e is PlanilhasHttp.ErroHttp && e.codigo == 401
            if (tokenRecusado) descartarToken(token)
            val falha = traduzirFalha(e)
            registrar(prefs, falha, repetir = tokenRecusado || falha.transitoria)
        }
    }

    // Em trabalho periódico, success encerra esta rodada. O erro fica visível até o próximo sucesso.
    private fun registrar(prefs: PreferenciasBackup, falha: FalhaBackup, repetir: Boolean = falha.transitoria): Result {
        prefs.registrarErro(falha.mensagem)
        return if (repetir && runAttemptCount < 3) Result.retry() else Result.success()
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
