package br.com.salao.agenda.backup

import java.net.UnknownHostException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FalhaBackupTest {
    @Test fun redeECotaSaoTransitoriasSemExporDetalhes() {
        for (erro in listOf(
            UnknownHostException("ficticio"),
            PlanilhasHttp.ErroHttp(408, "ficticio"),
            PlanilhasHttp.ErroHttp(429, "ficticio"),
            PlanilhasHttp.ErroHttp(502, "ficticio"),
        )) {
            val falha = traduzirFalha(erro)
            assertTrue(falha.transitoria)
            assertFalse(falha.mensagem.contains("ficticio"))
        }
    }

    @Test fun recusaNaoViraErroDeRedeMesmoSendoIOException() {
        val falha = traduzirFalha(PlanilhasHttp.ErroHttp(400, "ficticio"))
        assertFalse(falha.transitoria)
        assertTrue(falha.mensagem.contains("400"))
        assertFalse(falha.mensagem.contains("ficticio"))
    }
}
