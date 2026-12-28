package br.com.salao.agenda.domain

import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.Parcela
import br.com.salao.agenda.data.PedidoResumo
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceiroTest {
    private val hoje = LocalDate.parse("2026-12-18")

    private fun parcela(n: Int, valor: Long, venc: String, antes: Long = 0) =
        Parcela(id = n.toLong(), agendamentoId = 1, numero = n, valorCentavos = valor, vencimento = venc, recebidoAntes = antes)

    private fun pedido(id: Long, data: String, valor: Long, recebido: Long, status: String = "ATIVO") =
        PedidoResumo(id, 1, "Ana", "11987654321", null, "Escova", data, "10:00", 60, valor, recebido, status)

    private fun pag(data: String, valor: Long, modalidade: String = "Pix") =
        Pagamento(agendamentoId = 1, valorCentavos = valor, modalidade = modalidade, data = data, chave = data + valor)

    @Test fun divideComCentavosNaPrimeira() {
        assertEquals(listOf(3334L, 3333L, 3333L), Financeiro.dividir(10000, 3))
        assertEquals(listOf(5000L, 5000L), Financeiro.dividir(10000, 2))
        assertEquals(10000L, Financeiro.dividir(10001, 7).sum() - 1)
    }

    @Test fun pagamentosQuitamParcelasEmOrdem() {
        // Pedido de 200 com 50 pagos antes; saldo 150 em 3x de 50.
        val parcelas = listOf(
            parcela(1, 5000, "2026-11-10", antes = 5000),
            parcela(2, 5000, "2026-12-10", antes = 5000),
            parcela(3, 5000, "2027-01-10", antes = 5000),
        )
        // Recebido total 120: 70 depois do parcelamento -> 1ª paga, 2ª com 20.
        val s = Financeiro.situacoes(parcelas, 12000, hoje)
        assertTrue(s[0].quitada)
        assertEquals(2000L, s[1].pagoCentavos)
        assertEquals(3000L, s[1].faltando)
        assertTrue(s[1].atrasada)
        assertEquals(8L, s[1].diasAtraso)
        assertFalse(s[2].atrasada)
    }

    @Test fun atrasadasIgnoraCanceladosEQuitados() {
        val parcelas = listOf(parcela(1, 5000, "2026-12-01"))
        val ativo = pedido(1, "2026-11-20", 5000, 0)
        assertEquals(1, Financeiro.atrasadas(listOf(ativo), parcelas, hoje).size)
        assertTrue(Financeiro.atrasadas(listOf(ativo.copy(status = "CANCELADO")), parcelas, hoje).isEmpty())
        assertTrue(Financeiro.atrasadas(listOf(ativo.copy(recebido = 5000)), parcelas, hoje).isEmpty())
    }

    @Test fun resumoDoMes() {
        val mes = YearMonth.of(2026, 12)
        val pedidos = listOf(
            pedido(1, "2026-12-05", 10000, 10000),
            pedido(2, "2026-12-10", 6000, 2000),
            pedido(3, "2026-12-11", 9000, 0, status = "CANCELADO"),
            pedido(4, "2026-11-30", 5000, 5000),
        )
        val pagamentos = listOf(
            pag("2026-12-05", 10000, "Pix"),
            pag("2026-12-10", 2000, "Dinheiro"),
            pag("2026-12-01", 5000, "Pix"), // pagamento de pedido de novembro, recebido em dezembro
            pag("2026-11-30", 1000, "Pix"),
        )
        val r = Financeiro.resumoDoMes(mes, pedidos, pagamentos)
        assertEquals(17000L, r.recebido)
        assertEquals(listOf("Pix" to 15000L, "Dinheiro" to 2000L), r.porModalidade)
        assertEquals(2, r.atendimentos)
        assertEquals(16000L, r.faturado)
        assertEquals(8000L, r.ticketMedio)
        assertEquals(4000L, r.emAbertoDoMes)
        assertEquals(31, r.porDia.size)
        assertEquals(10000L, r.porDia[4])
    }

    @Test fun ultimosSeisMeses() {
        val serie = Financeiro.recebidoPorMes(listOf(pag("2026-12-01", 100), pag("2026-07-15", 50), pag("2026-06-30", 999)), YearMonth.of(2026, 12))
        assertEquals(6, serie.size)
        assertEquals(YearMonth.of(2026, 7), serie.first().first)
        assertEquals(50L, serie.first().second)
        assertEquals(100L, serie.last().second)
    }

    @Test fun porcentagensSempreSomamCem() {
        assertEquals(listOf(41, 34, 25), Financeiro.porcentagens(listOf(8000, 6668, 5000)))
        assertEquals(listOf(34, 33, 33), Financeiro.porcentagens(listOf(100, 100, 100)))
        assertEquals(listOf(100), Financeiro.porcentagens(listOf(5000)))
        assertEquals(listOf(0, 0), Financeiro.porcentagens(listOf(0, 0)))
        assertEquals(emptyList<Int>(), Financeiro.porcentagens(emptyList()))
    }

    @Test fun porcentagensNaoEstouramNaSomaOuNaMultiplicacao() {
        assertEquals(listOf(100), Financeiro.porcentagens(listOf(Long.MAX_VALUE)))
        assertEquals(listOf(50, 50), Financeiro.porcentagens(listOf(Long.MAX_VALUE, Long.MAX_VALUE)))
        assertEquals(listOf(0, 100), Financeiro.porcentagens(listOf(1L, Long.MAX_VALUE - 1)))
    }
}
