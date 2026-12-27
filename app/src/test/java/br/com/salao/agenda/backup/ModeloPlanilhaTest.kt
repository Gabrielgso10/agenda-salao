package br.com.salao.agenda.backup

import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.DadosBackup
import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.Parcela
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.RegraNegocioException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeloPlanilhaTest {
    private val dados = DadosBackup(
        clientes = listOf(Cliente(1, "Ana", "11987654321", "=SOMA(A1)", "#DCD1F0", "2026-12-18")),
        servicos = listOf(Servico(1, "Escova", 60, 8000, true), Servico(2, "Antigo", 30, 1000, false)),
        agendamentos = listOf(
            Agendamento(1, 1, "Escova", "2026-12-18", "10:00", 60, 8000, "", "ATIVO", 1),
            Agendamento(2, 1, "Corte", "2026-12-19", "09:00", 30, 5000, "", "CANCELADO", null),
        ),
        pagamentos = listOf(Pagamento(1, 1, 3000, "Pix", "2026-12-18", "abc")),
        parcelas = listOf(Parcela(1, 1, 1, 5000, "2027-01-18", 3000)),
    )

    /** Simula o que a API devolve com UNFORMATTED_VALUE: números viram Double, vazios somem do fim da linha. */
    private fun comoSheets(abas: Map<String, List<Linha>>) = abas.mapValues { (_, linhas) ->
        linhas.map { l -> l.map { v -> if (v is Number) v.toDouble() else v }.dropLastWhile { it == "" } }
    }

    @Test fun recusaFormatoInvalidoSemTruncarNumero() {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x").toMutableMap()
        for (versao in listOf(0, -1, 1.5, "NaN")) {
            abas[ModeloPlanilha.ABA_INFO] = listOf(listOf("chave", "valor"), listOf("formato", versao))
            val erro = runCatching { ModeloPlanilha.dasAbas(abas) }.exceptionOrNull()
            assertTrue("formato $versao", erro is RegraNegocioException)
        }
    }

    @Test fun idaEVoltaPreservaTudo() {
        val abas = ModeloPlanilha.paraAbas(dados, "2026-12-18T10:00", "0.5.0")
        assertEquals(dados, ModeloPlanilha.dasAbas(comoSheets(abas)))
    }

    @Test fun textoQueParecFormulaFicaComoTexto() {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x")
        assertEquals("=SOMA(A1)", abas.getValue(ModeloPlanilha.ABA_CLIENTES)[1][3])
    }

    @Test fun recusaColunasAlteradas() {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x").toMutableMap()
        abas[ModeloPlanilha.ABA_PAGAMENTOS] = listOf(listOf("id", "valor")) + abas.getValue(ModeloPlanilha.ABA_PAGAMENTOS).drop(1)
        val e = runCatching { ModeloPlanilha.dasAbas(abas) }.exceptionOrNull()
        assertTrue(e is RegraNegocioException && e.message!!.contains("Pagamentos"))
    }

    @Test fun recusaPlanilhaQueNaoEBackup() {
        val e = runCatching { ModeloPlanilha.dasAbas(mapOf("Info" to listOf(listOf("a", "b")))) }.exceptionOrNull()
        assertTrue(e is RegraNegocioException)
    }

    @Test fun recusaFormatoMaisNovo() {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x").toMutableMap()
        abas[ModeloPlanilha.ABA_INFO] = listOf(listOf("chave", "valor"), listOf("formato", 99.0))
        val e = runCatching { ModeloPlanilha.dasAbas(abas) }.exceptionOrNull()
        assertTrue(e is RegraNegocioException && e.message!!.contains("mais nova"))
    }

    @Test fun apontaLinhaComValorInvalido() {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x").toMutableMap()
        val pags = abas.getValue(ModeloPlanilha.ABA_PAGAMENTOS)
        abas[ModeloPlanilha.ABA_PAGAMENTOS] = listOf(pags[0], listOf(1, 1, "trinta", "Pix", "2026-12-18", "abc"))
        val e = runCatching { ModeloPlanilha.dasAbas(abas) }.exceptionOrNull()
        assertTrue(e is RegraNegocioException && e.message!!.contains("linha 2"))
    }

    private fun recusaAoTrocar(aba: String, coluna: Int, valor: Any?) {
        val abas = ModeloPlanilha.paraAbas(dados, "x", "x").toMutableMap()
        val linhas = abas.getValue(aba)
        abas[aba] = listOf(linhas[0], linhas[1].toMutableList().also { it[coluna] = valor }) + linhas.drop(2)
        val e = runCatching { ModeloPlanilha.dasAbas(abas) }.exceptionOrNull()
        assertTrue("$aba[$coluna]=$valor: $e", e is RegraNegocioException && e.message!!.contains("Aba $aba, linha 2"))
    }

    /** Ao redigitar uma data, o Google Planilhas troca o texto por um número de série (ex.: 46374). */
    @Test fun recusaDatasQueFechariamOApp() {
        for (valor in listOf(46374.0, "18/12/2026", "")) {
            recusaAoTrocar(ModeloPlanilha.ABA_AGENDAMENTOS, 3, valor)
            recusaAoTrocar(ModeloPlanilha.ABA_PAGAMENTOS, 4, valor)
            recusaAoTrocar(ModeloPlanilha.ABA_PARCELAS, 4, valor)
        }
    }

    @Test fun recusaHoraEStatusInvalidos() {
        recusaAoTrocar(ModeloPlanilha.ABA_AGENDAMENTOS, 4, 0.4166)
        recusaAoTrocar(ModeloPlanilha.ABA_AGENDAMENTOS, 4, "25:00")
        recusaAoTrocar(ModeloPlanilha.ABA_AGENDAMENTOS, 8, "ativo")
    }
}
