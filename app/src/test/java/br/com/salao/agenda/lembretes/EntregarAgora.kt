package br.com.salao.agenda.lembretes

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking

/** O mesmo caminho do receptor, esperando a consulta à agenda terminar. */
internal fun entregarAgora(context: Context, intent: Intent) = runBlocking { LembreteReceiver.entregar(context, intent) }
