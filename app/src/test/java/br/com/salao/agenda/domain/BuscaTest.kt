package br.com.salao.agenda.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscaTest {
    private fun jose(busca: String) = combinaComBusca("José da Conceição", "(11) 98765-4321", busca)

    @Test fun nomeIgnoraAcentosMaiusculasEEspacos() {
        for (busca in listOf("", "  ", "jose", "JOSÉ", "conceicao", " jose  da ")) assertTrue(busca, jose(busca))
        for (busca in listOf("josa", "maria", "-")) assertFalse(busca, jose(busca))
    }

    @Test fun acentoDigitadoAchaNomeGravadoSemAcento() = assertTrue(combinaComBusca("Jose", "", "josé"))

    @Test fun telefoneIgnoraPontuacaoECodigoDoPais() {
        for (busca in listOf("11987654321", "(11) 98765-4321", "98765 4321", "4321", "+55 11 98765-4321", "5511987654321", "1187654321")) {
            assertTrue(busca, jose(busca))
        }
        assertFalse(jose("11987654322"))
        assertFalse(combinaComBusca("Ana", "", "11987654321"))
    }

    @Test fun reconheceCadastroRepetido() {
        assertTrue(mesmoNome("José  da Conceição", " jose da conceicao"))
        assertFalse(mesmoNome("José da Conceição", "José"))
        assertFalse(mesmoNome("", ""))
        assertTrue(mesmoTelefone("(11) 98765-4321", "+55 11 8765-4321"))
        assertFalse(mesmoTelefone("(11) 98765-4321", "(21) 98765-4321"))
        assertFalse(mesmoTelefone("", ""))
        assertFalse(mesmoTelefone("1198", "1198"))
    }

    @Test fun numeroNoMeioDeUmNomeNaoBuscaTelefone() = assertFalse(jose("ana 4321"))
}
