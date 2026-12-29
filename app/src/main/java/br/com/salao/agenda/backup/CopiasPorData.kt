package br.com.salao.agenda.backup

import java.time.LocalDateTime
import java.time.YearMonth

private const val DIARIAS = 7
private const val MENSAIS = 12

/** Cópia dos dados enviados num dia, num arquivo à parte. [origem] é a planilha que recebe os envios. */
data class CopiaPorData(
    val id: String, val origem: String, val quando: LocalDateTime, val nome: String,
    /** Hora da criação dada pelo Drive, que não depende do relógio do celular. */
    val criadaEm: String = "",
)

/** O que se sabe do arquivo de onde vem uma restauração. */
sealed interface OrigemDaPlanilha {
    data object Principal : OrigemDaPlanilha
    data class Copia(val de: String) : OrigemDaPlanilha

    /** O Drive não respondeu, ou a cópia não diz de onde saiu. Não pode virar o destino dos envios. */
    data object Desconhecida : OrigemDaPlanilha

    /** Uma cópia por data que o app começou e não terminou de gravar. Não pode ser restaurada nem receber envios. */
    data object Incompleta : OrigemDaPlanilha
}

fun nomeDaCopia(quando: LocalDateTime) = "Agenda do Salão - Cópia de ${quando.toLocalDate()}"

/**
 * Fica a última cópia de cada um dos 7 dias mais recentes e a última de cada um dos 12 meses mais recentes.
 * No mesmo dia vale a criada por último, mesmo que o relógio do celular tenha voltado.
 * Um arquivo que a pessoa renomeou no Drive foi separado de propósito e nunca entra na limpeza.
 */
internal fun copiasParaDescartar(copias: List<CopiaPorData>): List<CopiaPorData> {
    val doApp = copias.filter { it.nome == nomeDaCopia(it.quando) }.sortedWith(
        compareByDescending<CopiaPorData> { it.quando.toLocalDate() }
            .thenByDescending { it.criadaEm }.thenByDescending { it.quando }.thenBy { it.id },
    )
    val porDia = doApp.distinctBy { it.quando.toLocalDate() }
    val manter = porDia.take(DIARIAS) + porDia.distinctBy { YearMonth.from(it.quando) }.take(MENSAIS)
    return doApp - manter.toSet()
}
