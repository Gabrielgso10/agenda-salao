package br.com.salao.agenda.ui

import br.com.salao.agenda.ui.agenda.inicioDaVaga
import org.junit.Assert.assertEquals
import org.junit.Test

class VagaTest {
    @Test fun sugereOComecoDoEspacoOuOsProximosCincoMinutos() {
        assertEquals("outro dia", 600, inicioDaVaga(600, 720, null))
        assertEquals("ainda não começou", 600, inicioDaVaga(600, 720, 500))
        assertEquals("já começou", 675, inicioDaVaga(600, 720, 672))
        assertEquals("minuto redondo", 670, inicioDaVaga(600, 720, 670))
        assertEquals("já passou", 600, inicioDaVaga(600, 720, 718))
        assertEquals("fim do dia", 1200, inicioDaVaga(600, null, 1200))
        assertEquals("quase meia-noite", 600, inicioDaVaga(600, null, 1438))
    }
}
