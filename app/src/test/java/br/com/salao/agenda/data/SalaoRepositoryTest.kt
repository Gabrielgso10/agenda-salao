package br.com.salao.agenda.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.domain.RegraNegocioException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SalaoRepositoryTest {
    private lateinit var db: SalaoDatabase
    private lateinit var repo: SalaoRepository
    private val lembretes = LembretesFalsos()
    private val dia = "2026-12-18"

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, SalaoDatabase::class.java).allowMainThreadQueries().build()
        val relogio = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("America/Sao_Paulo"))
        repo = SalaoRepository(db, relogio, lembretes)
    }

    @After fun tearDown() = db.close()

    private suspend fun falha(bloco: suspend () -> Unit): RegraNegocioException {
        try {
            bloco()
        } catch (e: RegraNegocioException) {
            return e
        }
        throw AssertionError("Era esperado um erro de regra de negócio")
    }

    @Test fun cadastraClienteComNomeLimpo() = runTest {
        repo.cadastrarCliente("  Maria   da  Silva ", "(11) 98765-4321")
        val c = repo.clientes.first().single()
        assertEquals("Maria da Silva", c.nome)
        assertEquals(dia, c.cadastradoEm)
    }

    @Test fun recusaClienteSemNomeOuTelefoneInvalido() = runTest {
        falha { repo.cadastrarCliente(" ", "") }
        falha { repo.cadastrarCliente("Ana", "123") }
    }

    @Test fun importaContatosPulandoTelefoneJaCadastrado() = runTest {
        repo.cadastrarCliente("Ana", "+55 11 98765-0001")
        val r = repo.importarClientes(
            listOf(
                NovaCliente("Ana Souza", "(11) 98765-0001"),
                NovaCliente("Mãe", "(11) 98765-0002"),
                NovaCliente("Filha", "(11) 98765-0002"),
            )
        )
        assertEquals(ResultadoImportacao(cadastradas = 2, repetidas = 1), r)
        assertEquals(listOf("Ana", "Filha", "Mãe"), repo.clientes.first().map { it.nome })
        assertEquals(dia, repo.clientes.first().last().cadastradoEm)
    }

    @Test fun importacaoComErroNaoGravaNinguem() = runTest {
        falha { repo.importarClientes(listOf(NovaCliente("Bia", "(11) 98765-0002"), NovaCliente("Cris", "123"))) }
        assertTrue(repo.clientes.first().isEmpty())
    }

    @Test fun bloqueiaHorarioSobreposto() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val erro = falha { repo.agendar(cli, "Corte", dia, "10:30", 30, 5000) }
        assertTrue(erro.message!!.contains("10:00"))
        // Logo depois do término pode.
        repo.agendar(cli, "Corte", dia, "11:00", 30, 5000)
        assertEquals(2, repo.pedidos.first().size)
    }

    @Test fun desfazPagamentoErrado() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val errado = repo.registrarPagamento(pedido, 3000, "Pix")
        repo.registrarPagamento(pedido, 1000, "Dinheiro")
        repo.desfazerPagamento(errado)
        assertEquals(1000L, repo.pedidos.first().single().recebido)
        falha { repo.desfazerPagamento(errado) }
    }

    @Test fun desfazerPagamentoAnteriorAsParcelasRemoveOParcelamento() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val entrada = repo.registrarPagamento(pedido, 2000, "Pix")
        repo.parcelar(pedido, 2, "2027-01-18")
        val parcela = repo.registrarPagamento(pedido, 3000, "Pix")
        repo.desfazerPagamento(parcela)
        assertEquals(2, repo.parcelas.first().size) // as parcelas continuam valendo
        repo.desfazerPagamento(entrada)
        assertTrue(repo.parcelas.first().isEmpty()) // não somariam mais o saldo
    }

    @Test fun desfazerEntradaRemoveOParcelamentoMesmoComParcelaJaPaga() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val entrada = repo.registrarPagamento(pedido, 2000, "Pix")
        repo.parcelar(pedido, 2, "2027-01-18")
        repo.registrarPagamento(pedido, 3000, "Pix")
        repo.desfazerPagamento(entrada)
        assertTrue(repo.parcelas.first().isEmpty())
        assertEquals(5000L, repo.pedidos.first().single().saldo)
    }

    @Test fun desfazerCorrigePlanoQueFicouSemEntradaNaVersao052() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val entrada = repo.registrarPagamento(pedido, 2000, "Pix")
        repo.parcelar(pedido, 2, "2027-01-18")
        val parcela = repo.registrarPagamento(pedido, 3000, "Pix")
        db.dao().apagarPagamento(entrada) // estado deixado pela 0.5.2
        repo.desfazerPagamento(parcela)
        assertTrue(repo.parcelas.first().isEmpty())
    }

    @Test fun pedidoCanceladoNaoRecebeNemApareceComoPago() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.cancelarAgendamento(pedido)
        falha { repo.registrarPagamento(pedido, 1000, "Pix") }
        assertEquals("CANCELADO", repo.pedidos.first().single().situacao)
    }

    @Test fun pagamentoParcialEQuitacao() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.registrarPagamento(pedido, 3000, "Pix")
        assertEquals(5000L, repo.pedidos.first().single().saldo)
        falha { repo.registrarPagamento(pedido, 5001, "Pix") }
        repo.registrarPagamento(pedido, 5000, "Dinheiro")
        assertTrue(repo.pedidos.first().single().quitado)
    }

    @Test fun naoExcluiPedidoPagoNemClienteComPedido() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        falha { repo.excluirCliente(cli) }
        repo.registrarPagamento(pedido, 1000, "Pix")
        falha { repo.excluirPedido(pedido) }
        assertEquals(1, repo.pedidos.first().size)
    }

    @Test fun excluiPedidoSemPagamentoEDepoisACliente() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.excluirPedido(pedido)
        repo.excluirCliente(cli)
        assertTrue(repo.clientes.first().isEmpty())
    }

    @Test fun validaDadosDoAgendamento() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        falha { repo.agendar(cli, "", dia, "10:00", 60, 8000) }
        falha { repo.agendar(cli, "Escova", dia, "10:00", 60, 0) }
        falha { repo.agendar(cli, "Escova", "18/12/2026", "10:00", 60, 8000) }
        falha { repo.agendar(cli, "Escova", dia, "23:30", 60, 8000) }
        falha { repo.agendar(999, "Escova", dia, "10:00", 60, 8000) }
    }

    // ---------- Passo 2 ----------

    @Test fun catalogoDeServicos() = runTest {
        val id = repo.salvarServico(null, " Escova ", 60, 8000)
        falha { repo.salvarServico(null, "escova", 30, 5000) } // nome repetido
        repo.salvarServico(id, "Escova longa", 90, 10000)
        assertEquals("Escova longa", repo.servicos.first().single().nome)
        repo.removerServico(id)
        assertTrue(repo.servicos.first().isEmpty())
        // Depois de removido, o nome pode ser usado de novo.
        repo.salvarServico(null, "Escova longa", 90, 10000)
    }

    @Test fun editarAgendamentoIgnoraOProprioHorarioMasRespeitaOsOutros() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.agendar(cli, "Corte", dia, "11:00", 30, 5000)
        // Estender de 60 para 50 minutos no mesmo horário não conflita consigo mesmo.
        repo.editarAgendamento(a, "Escova", dia, "10:00", 50, 8000, null)
        // Passar para 90 minutos bate no corte das 11:00.
        falha { repo.editarAgendamento(a, "Escova", dia, "10:00", 90, 8000, null) }
        // Mudar de dia funciona.
        repo.editarAgendamento(a, "Escova", "2026-12-19", "10:00", 90, 8000, null)
        assertEquals("2026-12-19", repo.pedidos.first().first { it.id == a }.data)
    }

    @Test fun valorEditadoNaoPodeFicarAbaixoDoRecebido() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.registrarPagamento(a, 6000, "Pix")
        falha { repo.editarAgendamento(a, "Escova", dia, "10:00", 60, 5000, null) }
        repo.editarAgendamento(a, "Escova", dia, "10:00", 60, 6000, null)
        assertTrue(repo.pedidos.first().single().quitado)
    }

    @Test fun cancelarLiberaOHorarioEMantemOPagamento() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.registrarPagamento(a, 2000, "Pix")
        repo.cancelarAgendamento(a)
        val p = repo.pedidos.first().single()
        assertTrue(p.cancelado)
        assertEquals(2000L, p.recebido)
        assertEquals(0L, p.saldo)
        repo.agendar(cli, "Corte", dia, "10:00", 60, 5000)
        falha { repo.editarAgendamento(a, "Escova", dia, "12:00", 60, 8000, null) }
    }

    @Test fun lembretesAcompanhamOAgendamento() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        assertEquals("Ana", lembretes.agendados[a])
        repo.editarAgendamento(a, "Escova", dia, "11:00", 60, 8000, null)
        assertEquals("11:00", lembretes.horas[a])
        repo.cancelarAgendamento(a)
        assertTrue(a !in lembretes.agendados)
        val b = repo.agendar(cli, "Corte", dia, "14:00", 30, 5000)
        repo.excluirPedido(b)
        assertTrue(lembretes.agendados.isEmpty())
    }

    @Test fun editarCliente() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        repo.editarCliente(cli, "Ana Souza", "11987654321")
        val c = repo.clientes.first().single()
        assertEquals("Ana Souza", c.nome)
        assertEquals("11987654321", c.telefone)
        falha { repo.editarCliente(cli, "Ana", "12") }
    }

    // ---------- Passo 3 ----------

    @Test fun parcelarSaldoComVencimentosMensais() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Mechas", dia, "10:00", 180, 30000)
        repo.registrarPagamento(a, 10000, "Pix")
        repo.parcelar(a, 3, "2027-01-31")
        val ps = repo.parcelas.first()
        assertEquals(listOf(6667L, 6667L, 6666L).sum(), ps.sumOf { it.valorCentavos })
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), ps.map { it.vencimento })
        assertTrue(ps.all { it.recebidoAntes == 10000L })
        // Refazer substitui.
        repo.parcelar(a, 2, "2027-01-15")
        assertEquals(2, repo.parcelas.first().size)
    }

    @Test fun regrasDoParcelamento() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        falha { repo.parcelar(a, 0, "2027-01-10") }
        falha { repo.parcelar(a, 25, "2027-01-10") }
        falha { repo.parcelar(a, 2, "2026-12-01") } // vencimento no passado
        repo.registrarPagamento(a, 8000, "Pix")
        falha { repo.parcelar(a, 2, "2027-01-10") } // já pago
    }

    @Test fun editarValorOuCancelarApagaParcelas() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.parcelar(a, 2, "2027-01-10")
        repo.editarAgendamento(a, "Escova", dia, "11:00", 60, 8000, null) // mesmo valor: mantém
        assertEquals(2, repo.parcelas.first().size)
        repo.editarAgendamento(a, "Escova", dia, "11:00", 60, 9000, null) // valor novo: refazer
        assertTrue(repo.parcelas.first().isEmpty())
        repo.parcelar(a, 3, "2027-01-10")
        repo.cancelarAgendamento(a)
        assertTrue(repo.parcelas.first().isEmpty())
    }

    @Test fun parcelasAtrasadasParaOAviso() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val a = repo.agendar(cli, "Escova", "2026-11-01", "10:00", 60, 8000)
        repo.parcelar(a, 2, dia) // vence hoje e em 18/01
        assertTrue(repo.parcelasAtrasadas().isEmpty()) // vencer hoje ainda não é atraso
        db.dao().apagarParcelas(a)
        db.dao().inserirParcelas(listOf(Parcela(agendamentoId = a, numero = 1, valorCentavos = 8000, vencimento = "2026-12-10", recebidoAntes = 0)))
        val atrasadas = repo.parcelasAtrasadas()
        assertEquals(1, atrasadas.size)
        assertEquals(8L, atrasadas.single().second.diasAtraso)
        repo.registrarPagamento(a, 8000, "Pix")
        assertTrue(repo.parcelasAtrasadas().isEmpty())
    }

    @Test fun pagamentoAceitaDataPassadaEVaiParaOMesCerto() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        repo.registrarPagamento(pedido, 3000, "Pix", "2026-11-30")
        repo.registrarPagamento(pedido, 1000, "Pix")
        assertEquals(listOf(dia, "2026-11-30"), repo.pagamentos.first().map { it.data })
    }

    @Test fun recusaPagamentoNoFuturoOuComDataInvalida() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val pedido = repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        falha { repo.registrarPagamento(pedido, 3000, "Pix", "2026-12-19") }
        falha { repo.registrarPagamento(pedido, 3000, "Pix", "ontem") }
        assertTrue(repo.pagamentos.first().isEmpty())
    }

    @Test fun observacoesAparecemNoPedidoESoMudamQuandoInformadas() = runTest {
        val cli = repo.cadastrarCliente("Ana", "", observacoes = " Alergia a amônia ")
        val id = repo.agendar(cli, "Tinta", dia, "10:00", 60, 8000, observacoes = "Fórmula 7.1")
        repo.editarCliente(cli, "Ana Souza", "")
        repo.editarAgendamento(id, "Tinta", dia, "11:00", 60, 8000, null)
        var p = repo.pedidos.first().single()
        assertEquals("Alergia a amônia" to "Fórmula 7.1", p.observacoesCliente to p.observacoes)
        repo.editarCliente(cli, "Ana Souza", "", observacoes = "")
        repo.editarAgendamento(id, "Tinta", dia, "11:00", 60, 8000, null, "Fórmula 8.0")
        p = repo.pedidos.first().single()
        assertEquals("" to "Fórmula 8.0", p.observacoesCliente to p.observacoes)
        falha { repo.editarCliente(cli, "Ana", "", observacoes = "a".repeat(1001)) }
    }

    @Test fun falhaNumaLimpezaNaoImpedeAsOutrasNemOsLembretesNovos() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        val ids = List(3) { repo.agendar(cli, "Corte", "2026-12-21", "1$it:00", 30, 1000) }
        val dados = repo.exportar()
        val novo = dados.agendamentos.first().copy(id = 500)
        lembretes.falharAoCancelar = ids.first()
        assertEquals(false, repo.importar(dados.copy(agendamentos = listOf(novo))))
        assertEquals("só sobra o que falhou, e o novo foi marcado", setOf(ids.first(), 500L), lembretes.agendados.keys)
        // Ainda falhando, a manutenção não finge que deu certo.
        assertTrue(runCatching { repo.reagendarLembretesFuturos() }.isFailure)
        lembretes.falharAoCancelar = null
        repo.reagendarLembretesFuturos()
        assertEquals(setOf(500L), lembretes.agendados.keys)
    }

    private class LembretesFalsos : Lembretes {
        val agendados = mutableMapOf<Long, String>()
        var falharAoCancelar: Long? = null
        val horas = mutableMapOf<Long, String>()
        override fun agendar(agendamento: Agendamento, nomeCliente: String) {
            agendados[agendamento.id] = nomeCliente
            horas[agendamento.id] = agendamento.hora
        }
        override fun cancelar(agendamentoId: Long) {
            check(agendamentoId != falharAoCancelar) { "falha simulada" }
            agendados.remove(agendamentoId)
        }
        override fun cancelarTodos() = cancelarExceto(emptySet())
        override fun cancelarExceto(ativos: Set<Long>) {
            val passos = Passos()
            (agendados.keys - ativos).forEach { passos.tentar { cancelar(it) } }
            passos.concluir()
        }
    }
}
