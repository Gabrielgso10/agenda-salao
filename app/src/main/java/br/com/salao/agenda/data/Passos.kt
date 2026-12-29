package br.com.salao.agenda.data

import kotlin.coroutines.cancellation.CancellationException

/** Passos independentes: a falha de um não impede os seguintes, e a primeira é lançada no fim. */
internal class Passos {
    var falha: Exception? = null
        private set

    inline fun tentar(passo: () -> Unit) {
        try {
            passo()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            registrar(e)
        }
    }

    fun registrar(e: Exception) {
        if (falha == null) falha = e
    }

    fun concluir() {
        falha?.let { throw it }
    }
}
