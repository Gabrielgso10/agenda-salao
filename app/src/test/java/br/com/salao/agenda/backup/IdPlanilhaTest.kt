package br.com.salao.agenda.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdPlanilhaTest {
    @Test fun aceitaIdOuLinkDoSheets() {
        assertEquals("abc-_1", idPlanilha(" abc-_1 "))
        assertEquals("abc", idPlanilha("https://docs.google.com/spreadsheets/d/abc/edit?usp=sharing#gid=0"))
        assertEquals("abc", idPlanilha("https://docs.google.com/spreadsheets/u/0/d/abc"))
    }

    @Test fun rejeitaOutrosEnderecos() {
        assertNull(idPlanilha(""))
        assertNull(idPlanilha("https://outro.example/spreadsheets/d/abc"))
        assertNull(idPlanilha("../abc"))
    }
}
