package br.com.salao.agenda.backup

import java.time.LocalDateTime
import java.time.YearMonth

private const val DIARIAS = 7
private const val MENSAIS = 12

/** Cópia inteira da planilha de um dia, num arquivo à parte. [origem] é a planilha que recebe os envios. */
data class CopiaPorData(val id: String, val origem: String, val quando: LocalDateTime, val nome: String)

fun nomeDaCopia(quando: LocalDateTime) = "Agenda do Salão - Cópia de ${quando.toLocalDate()}"

/**
 * Fica a última cópia de cada um dos 7 dias mais recentes e a última de cada um dos 12 meses mais recentes.
 * Um arquivo que a pessoa renomeou no Drive foi separado de propósito e nunca entra na limpeza.
 */
internal fun copiasParaDescartar(copias: List<CopiaPorData>): List<CopiaPorData> {
    val doApp = copias.filter { it.nome == nomeDaCopia(it.quando) }.sortedByDescending { it.quando }
    val porDia = doApp.distinctBy { it.quando.toLocalDate() }
    val manter = porDia.take(DIARIAS) + porDia.distinctBy { YearMonth.from(it.quando) }.take(MENSAIS)
    return doApp - manter.toSet()
}
