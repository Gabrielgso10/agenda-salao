package br.com.salao.agenda.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DinheiroTest {
    @Test fun leValoresNoFormatoBrasileiro() {
        assertEquals(5000L, Dinheiro.paraCentavos("50"))
        assertEquals(5050L, Dinheiro.paraCentavos("50,5"))
        assertEquals(5055L, Dinheiro.paraCentavos("50,55"))
        assertEquals(123456L, Dinheiro.paraCentavos("1.234,56"))
        assertEquals(8000L, Dinheiro.paraCentavos("R$ 80,00"))
        assertEquals(123400L, Dinheiro.paraCentavos("1.234"))
    }

    @Test fun aceitaPontoComoDecimal() {
        assertEquals(8000L, Dinheiro.paraCentavos("80.00"))
        assertEquals(8050L, Dinheiro.paraCentavos("80.5"))
    }

    @Test fun recusaValoresInvalidos() {
        listOf("", "abc", "-10", "10,555", "1,2,3", "1.23.4", "10,").forEach {
            assertNull("deveria recusar '$it'", Dinheiro.paraCentavos(it))
        }
    }

    @Test fun formataEmReais() {
        val texto = Dinheiro.formatar(123456).replace('\u00A0', ' ')
        assertEquals("R$ 1.234,56", texto)
    }
}
