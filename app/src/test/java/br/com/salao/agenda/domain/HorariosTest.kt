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

    @Test fun detectaSobreposicao() {
        // 10:00-11:00 x 10:30-11:00
        assertTrue(Horarios.sobrepoe(600, 60, 630, 30))
        // 10:00-11:00 x 11:00-12:00 (encostados, sem conflito)
        assertFalse(Horarios.sobrepoe(600, 60, 660, 60))
        // 10:00-12:00 contém 10:30-11:00
        assertTrue(Horarios.sobrepoe(600, 120, 630, 30))
    }
}
