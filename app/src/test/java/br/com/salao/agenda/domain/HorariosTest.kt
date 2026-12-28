package br.com.salao.agenda.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HorariosTest {
    @Test fun normalizaFormatosComuns() {
        assertEquals("09:00", Horarios.normalizar("9"))
        assertEquals("09:30", Horarios.normalizar("9:30"))
        assertEquals("14:00", Horarios.normalizar("14h"))
        assertEquals("14:30", Horarios.normalizar("14h30"))
        assertNull(Horarios.normalizar("25:00"))
        assertNull(Horarios.normalizar("10:75"))
        assertNull(Horarios.normalizar("abc"))
    }

    /** O teclado numérico do celular não tem dois-pontos. */
    @Test fun aceitaHorarioSoComDigitos() {
        assertEquals("14:30", Horarios.normalizar("1430"))
        assertEquals("09:30", Horarios.normalizar("930"))
        assertEquals("09:05", Horarios.normalizar("0905"))
        assertNull(Horarios.normalizar("2560"))
        assertNull(Horarios.normalizar("975"))
        assertNull(Horarios.normalizar("-930"))
    }

    @Test fun recusaSinaisESeparadoresRepetidos() {
        for (texto in listOf("+9", "-0", "9::", "9h:", "930h", "09:30:", "09:+5", "9:000")) {
            assertNull(texto, Horarios.normalizar(texto))
        }
        assertEquals("00:00", Horarios.normalizar("0000"))
        assertEquals("23:59", Horarios.normalizar("2359"))
        assertEquals("09:00", Horarios.normalizar(" 9H "))
    }

    @Test fun detectaSobreposicao() {
        // 10:00-11:00 x 10:30-11:00
        assertTrue(Horarios.sobrepoe(600, 60, 630, 30))
        // 10:00-11:00 x 11:00-12:00 (encostados, sem conflito)
        assertFalse(Horarios.sobrepoe(600, 60, 660, 60))
        // 10:00-12:00 contém 10:30-11:00
        assertTrue(Horarios.sobrepoe(600, 120, 630, 30))
    }
}
