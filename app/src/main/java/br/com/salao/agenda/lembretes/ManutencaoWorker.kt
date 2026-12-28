package br.com.salao.agenda.lembretes

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.backup.AvisoBackup
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Uma vez por dia, marca os lembretes que entraram na janela de 14 dias e confere se o backup parou.
 * A folga de 14 dias cobre os dias em que o celular adiar esta tarefa.
 */
class ManutencaoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        (applicationContext as SalaoApplication).repository.reagendarLembretesFuturos()
        AvisoBackup.conferir(applicationContext)
        Result.success()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.e("ManutencaoWorker", "Falha na conferência diária: ${e.javaClass.simpleName}")
        Result.retry()
    }

    companion object {
        internal const val NOME = "manutencao-diaria"

        fun configurar(context: Context) {
            val pedido = PeriodicWorkRequestBuilder<ManutencaoWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
