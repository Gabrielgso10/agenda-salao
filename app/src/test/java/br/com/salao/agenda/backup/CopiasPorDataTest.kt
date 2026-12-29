package br.com.salao.agenda.backup

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiasPorDataTest {
    private fun copia(quando: String, nome: String? = null) = LocalDateTime.parse(quando).let { CopiaPorData("$quando$nome", "p", it, nome ?: nomeDaCopia(it)) }

    @Test fun comDoisAnosDeCopiasFicamSeteDiasEDozeMeses() {
        val hoje = LocalDateTime.parse("2026-12-28T22:00")
        val todas = (0L until 730).map { copia(hoje.minusDays(it).toString()) }.shuffled()
        val ficam = (todas - copiasParaDescartar(todas).toSet()).map { it.quando.toLocalDate().toString() }.sortedDescending()
        assertEquals(
            listOf("2026-12-28", "2026-12-27", "2026-12-26", "2026-12-25", "2026-12-24", "2026-12-23", "2026-12-22") +
                listOf("2026-11-30", "2026-10-31", "2026-09-30", "2026-08-31", "2026-07-31", "2026-06-30", "2026-05-31", "2026-04-30", "2026-03-31", "2026-02-28", "2026-01-31"),
            ficam,
        )
    }

    /** Simula o uso real: um envio por dia, com a limpeza a cada envio. */
    @Test fun limpezaDiariaChegaAoMesmoResultado() {
        val inicio = LocalDateTime.parse("2025-01-01T22:00")
        var guardadas = emptyList<CopiaPorData>()
        repeat(727) { dia ->
            val com = guardadas + copia(inicio.plusDays(dia.toLong()).toString())
            guardadas = com - copiasParaDescartar(com).toSet()
        }
        assertEquals(18, guardadas.size)
        assertEquals(12, guardadas.map { it.quando.month to it.quando.year }.distinct().size)
    }

    @Test fun noMesmoDiaFicaAUltima() {
        val manha = copia("2026-12-28T09:00")
        val noite = copia("2026-12-28T21:00")
        assertEquals(listOf(manha), copiasParaDescartar(listOf(noite, manha)))
    }

    @Test fun relogioQueVoltouNaoDescartaACopiaCriadaPorUltimo() {
        val antiga = copia("2026-12-28T22:00").copy(id = "antiga", criadaEm = "2026-12-29T01:00:00.000Z")
        val nova = copia("2026-12-28T21:00").copy(id = "nova", criadaEm = "2026-12-29T01:30:00.000Z")
        assertEquals(listOf(antiga), copiasParaDescartar(listOf(antiga, nova)))
    }

    @Test fun empateTemSempreOMesmoResultado() {
        val a = copia("2026-12-28T22:00").copy(id = "a")
        val b = a.copy(id = "b")
        assertEquals(copiasParaDescartar(listOf(a, b)), copiasParaDescartar(listOf(b, a)))
        assertEquals(1, copiasParaDescartar(listOf(a, b)).size)
    }

    @Test fun usoRaroGuardaOsUltimosDiasComEnvio() {
        val poucas = listOf("2024-01-10T10:00", "2025-03-01T10:00", "2026-12-28T10:00").map { copia(it) }
        assertTrue(copiasParaDescartar(poucas).isEmpty())
    }

    @Test fun arquivoRenomeadoNuncaEApagadoNemOcupaLugar() {
        val renomeada = copia("2026-12-28T09:00", "Antes de mexer nos preços")
        val dias = (1L..8).map { copia(LocalDateTime.parse("2026-12-20T10:00").plusDays(it).toString()) }
        assertEquals(listOf(dias.first()), copiasParaDescartar(dias + renomeada))
    }
}
