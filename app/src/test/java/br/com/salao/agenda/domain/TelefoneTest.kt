package br.com.salao.agenda.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelefoneTest {
    private fun texto(numero: String) = Telefone.ler(numero)?.texto("21")

    @Test fun entendeAsFormasComunsDeSalvar() {
        listOf(
            "11987654321", "(11) 98765-4321", "+55 11 98765-4321", "+5511987654321", "5511987654321", "005511987654321",
            "011 98765-4321", "0 15 11 98765-4321", "+55 011 98765-4321", "55 011 98765-4321",
        ).forEach { assertEquals(it, "(11) 98765-4321", texto(it)) }
        assertEquals("(11) 3265-4321", texto("0 15 11 3265-4321"))
        assertEquals("(11) 3265-4321", texto("+55 11 3265-4321"))
    }

    /** Sem o corte, os dígitos do ramal formariam outro telefone válido, de outra pessoa. */
    @Test fun ramalNaoEntraNoNumero() {
        assertEquals("(21) 3265-4321", texto("3265-4321 ramal 12"))
        assertEquals("(11) 3265-4321", texto("(11) 3265-4321 r. 5"))
        assertEquals("(11) 3265-4321", texto("11 3265-4321/22"))
        assertEquals("(11) 3265-4321", texto("1132654321,,12"))
        assertEquals("(11) 3265-4321", texto("Tel 11 3265-4321;12"))
    }

    /** 00 15 1 202... tem a operadora no meio; sem o + não dá para saber qual é o país. */
    @Test fun discagemInternacionalAmbiguaEDescartada() {
        assertNull(Telefone.ler("00 15 1 202 555-0123"))
        assertNull(Telefone.ler("00 1 202 555-0123"))
        assertEquals("(11) 98765-4321", texto("00 55 11 98765-4321"))
    }

    /** 55 também é DDD, no Rio Grande do Sul. */
    @Test fun naoConfundeODdd55ComOCodigoDoBrasil() {
        assertEquals("(55) 98765-4321", texto("55 98765-4321"))
        assertEquals("(55) 3222-1234", texto("55 3222-1234"))
        assertEquals("(55) 98765-4321", texto("+55 55 98765-4321"))
    }

    @Test fun numeroSemDddRecebeOPadrao() {
        assertEquals("(21) 98765-4321", texto("98765-4321"))
        assertEquals("(21) 3265-4321", texto("3265-4321"))
    }

    @Test fun numeroDeOutroPaisFicaComoEsta() {
        assertEquals("+351912345678", texto("+351 912 345 678"))
        assertEquals("+12025550123", texto("+1 (202) 555-0123"))
    }

    @Test fun descartaServicosENumerosIncompletos() {
        listOf("190", "*144#", "0800 123 4567", "0300 789 1234", "", "abc", "12345", "1198765432199").forEach {
            assertNull(it, Telefone.ler(it))
        }
    }

    @Test fun mesmaChaveComESemONonoDigito() {
        fun chave(n: String) = Telefone.ler(n)!!.chave("11")
        assertEquals(chave("(11) 98765-4321"), chave("11 8765-4321"))
        assertEquals(chave("(11) 98765-4321"), chave("98765-4321"))
    }

    @Test fun comparaNomesSemAcento() = assertEquals("jose conceicao", " José Conceição ".semAcentos())
}
