package br.com.salao.agenda.domain

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object Horarios {
    private val formato = DateTimeFormatter.ofPattern("HH:mm")

    private val entrada = Regex("[0-9]{1,4}|[0-9]{1,2}[hH:][0-9]{0,2}")

    /** Aceita "9", "9:00", "09:00", "9h", "9h30", "930", "1430". Devolve "HH:mm" ou null. */
    fun normalizar(texto: String): String? {
        val valor = texto.trim()
        if (!entrada.matches(valor)) return null
        val t = valor.lowercase().replace('h', ':').removeSuffix(":")
            .let { if (it.matches(Regex("\\d{3,4}"))) it.dropLast(2) + ":" + it.takeLast(2) else it }
        val partes = t.split(':')
        if (partes.isEmpty() || partes.size > 2) return null
        val h = partes[0].toIntOrNull() ?: return null
        val m = if (partes.size == 2 && partes[1].isNotEmpty()) partes[1].toIntOrNull() ?: return null else 0
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m).format(formato)
    }

    /** A versão 0.1 gravava horários ISO com segundos. Não altera o banco ao abrir. */
    fun horaParaEdicao(hora: String): String = try {
        LocalTime.parse(hora).format(formato)
    } catch (_: DateTimeParseException) {
        hora // permite corrigir o texto no formulário
    }

    fun minutosDoDia(hora: String): Int = try {
        LocalTime.parse(hora).let { it.hour * 60 + it.minute }
    } catch (e: DateTimeParseException) {
        throw RegraNegocioException("Horário inválido: $hora")
    }

    /** Dois intervalos [inicio, inicio+duracao) se sobrepõem? */
    fun sobrepoe(inicioA: Int, duracaoA: Int, inicioB: Int, duracaoB: Int): Boolean =
        inicioA < inicioB + duracaoB && inicioB < inicioA + duracaoA
}
