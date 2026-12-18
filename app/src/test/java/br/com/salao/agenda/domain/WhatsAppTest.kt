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
        assertNull(WhatsApp.numeroInternacional(""))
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
}
