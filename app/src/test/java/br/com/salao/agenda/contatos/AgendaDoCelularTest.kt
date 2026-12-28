package br.com.salao.agenda.contatos

import br.com.salao.agenda.domain.Telefone
import org.junit.Assert.assertEquals
import org.junit.Test

class AgendaDoCelularTest {
    private fun textos(c: Contato) = c.telefones.map { it.texto("11") }

    @Test fun juntaOsTelefonesDoContatoEOrdenaPorNome() {
        val lista = AgendaDoCelular.agrupar(
            listOf(
                LinhaContato(1, "Zélia", "11 98765-0001"),
                LinhaContato(2, "Érica  Lima", "11 3265-0002"),
                LinhaContato(2, "Érica  Lima", "11 98765-0002"),
                LinhaContato(3, "ana", "11 98765-0003"),
            )
        )
        assertEquals(listOf("ana", "Érica Lima", "Zélia"), lista.map { it.nome })
        // O celular vem antes do fixo, porque é ele que recebe WhatsApp.
        assertEquals(listOf("(11) 98765-0002", "(11) 3265-0002"), textos(lista[1]))
    }

    @Test fun telefonePrincipalDoContatoVemPrimeiro() {
        val c = AgendaDoCelular.agrupar(
            listOf(LinhaContato(1, "Ana", "11 98765-0001"), LinhaContato(1, "Ana", "11 3265-0002", principal = true))
        ).single()
        assertEquals("(11) 3265-0002", textos(c).first())
    }

    @Test fun tiraRepeticoesDoMesmoNumero() {
        val lista = AgendaDoCelular.agrupar(
            listOf(
                LinhaContato(1, "Ana", "+55 11 98765-0001"),
                LinhaContato(1, "Ana", "11987650001"),
                LinhaContato(1, "Ana", "98765-0001"),
                LinhaContato(2, "ANA", "(11) 98765-0001"),
                LinhaContato(3, "Mãe da Ana", "(11) 98765-0001"),
            )
        )
        assertEquals(listOf("Ana", "Mãe da Ana"), lista.map { it.nome })
        assertEquals(listOf("(11) 98765-0001"), textos(lista[0]))
    }

    @Test fun deixaDeForaQuemNaoTemNomeOuTelefoneUtil() {
        assertEquals(
            emptyList<Contato>(),
            AgendaDoCelular.agrupar(
                listOf(LinhaContato(1, "11 98765-0001", "11 98765-0001"), LinhaContato(2, "Bombeiros", "193"), LinhaContato(3, "", "11 98765-0002"))
            )
        )
    }

    @Test fun sugereODddMaisComum() {
        val lidos = listOf("21 98765-0001", "11 98765-0002", "11 98765-0003", "98765-0004").mapNotNull(Telefone::ler)
        assertEquals("11", AgendaDoCelular.dddMaisComum(lidos))
        assertEquals("", AgendaDoCelular.dddMaisComum(emptyList()))
    }
}
