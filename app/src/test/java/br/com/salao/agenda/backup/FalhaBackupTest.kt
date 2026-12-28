package br.com.salao.agenda.backup

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.net.UnknownHostException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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

    /** Caso real: sem nenhum cliente OAuth cadastrado, o Google respondeu só com o erro 8. */
    @Test fun erroInternoDoGoogleApontaOCadastroEMostraSoOCodigoDoDetalhe() {
        val falha = traduzirFalha(ApiException(Status(CommonStatusCodes.INTERNAL_ERROR, "[28405] ficticio@exemplo.com")))
        assertTrue(falha.mensagem, falha.mensagem.contains("erro 8, detalhe 28405"))
        assertTrue(falha.mensagem.contains("cliente OAuth") && falha.mensagem.contains("Externo"))
        assertFalse(falha.mensagem.contains("ficticio"))
        assertTrue(falha.transitoria)
        val semDetalhe = traduzirFalha(ApiException(Status(CommonStatusCodes.INTERNAL_ERROR))).mensagem
        assertTrue(semDetalhe, semDetalhe.contains("(erro 8)"))
    }
}
