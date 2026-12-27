package br.com.salao.agenda.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppTest {
    @Test fun numeroInternacional() {
        assertEquals("5511987654321", WhatsApp.numeroInternacional("(11) 98765-4321"))
        assertEquals("551132654321", WhatsApp.numeroInternacional("11 3265-4321"))
        assertEquals("5511987654321", WhatsApp.numeroInternacional("+55 11 98765-4321"))
        assertEquals("5511987654321", WhatsApp.numeroInternacional("011 98765-4321"))
        assertNull(WhatsApp.numeroInternacional("98765-4321"))
        assertEquals("12025550123", WhatsApp.numeroInternacional("+1 202 555-0123"))
        assertNull(WhatsApp.numeroInternacional(""))
    }

    @Test fun concordaComODiaDaSemana() {
        fun msg(data: String) = WhatsApp.mensagemConfirmacao("Ana", "Escova", data, "10:00")
        assertTrue(msg("2026-12-18").contains("na sexta-feira, 18/12"))
        assertTrue(msg("2026-12-19").contains("no sábado, 19/12"))
        assertTrue(msg("2026-12-20").contains("no domingo, 20/12"))
    }

    @Test fun mensagemELink() {
        val msg = WhatsApp.mensagemConfirmacao("Ana Souza", "Escova", "2026-12-18", "10:00")
        assertTrue(msg.startsWith("Olá, Ana!"))
        assertTrue(msg.contains("sexta-feira, 18/12"))
        assertTrue(msg.contains("10:00"))
        val link = WhatsApp.link("(11) 98765-4321", "Oi Ana & cia")!!
        assertEquals("https://wa.me/5511987654321?text=Oi%20Ana%20%26%20cia", link)
        assertNull(WhatsApp.link("123", "x"))
    }

    @Test fun modeloProprioPreencheOsCamposUmaVezSo() {
        // Um nome com chaves não vira campo, e "serviço" vale com ou sem cedilha.
        val msg = WhatsApp.mensagemConfirmacao("{hora} Silva", "Escova", "2026-12-18", "10:00", "{Nome}: {serviço}/{servico} {dia} {hora}")
        assertEquals("{hora}: Escova/Escova na sexta-feira, 18/12 10:00", msg)
        val valor = Dinheiro.formatar(8000)
        assertEquals("Ana deve $valor de 18/12", WhatsApp.mensagemCobranca("Ana Souza", 8000, "2026-12-18", "{nome} deve {valor} de {vencimento}"))
    }

    @Test fun apontaOCampoQueNaoExiste() {
        assertNull(WhatsApp.campoDesconhecido(WhatsApp.MODELO_CONFIRMACAO, WhatsApp.CAMPOS_CONFIRMACAO))
        assertNull(WhatsApp.campoDesconhecido(WhatsApp.MODELO_COBRANCA, WhatsApp.CAMPOS_COBRANCA))
        assertEquals("{valor}", WhatsApp.campoDesconhecido("Oi {nome}, {valor}", WhatsApp.CAMPOS_CONFIRMACAO))
    }
}
