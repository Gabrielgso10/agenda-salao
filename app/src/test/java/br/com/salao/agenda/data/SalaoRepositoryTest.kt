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

    @Test fun bloqueiaHorarioSobreposto() = runTest {
        val cli = repo.cadastrarCliente("Ana", "")
        repo.agendar(cli, "Escova", dia, "10:00", 60, 8000)
        val erro = falha { repo.agendar(cli, "Corte", dia, "10:30", 30, 5000) }
        assertTrue(erro.message!!.contains("10:00"))
        // Logo depois do término pode.
        repo.agendar(cli, "Corte", dia, "11:00", 30, 5000)
        assertEquals(2, repo.pedidos.first().size)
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

    private class LembretesFalsos : Lembretes {
        val agendados = mutableMapOf<Long, String>()
        val horas = mutableMapOf<Long, String>()
        override fun agendar(agendamento: Agendamento, nomeCliente: String) {
            agendados[agendamento.id] = nomeCliente
            horas[agendamento.id] = agendamento.hora
        }
        override fun cancelar(agendamentoId: Long) {
            agendados.remove(agendamentoId)
        }
    }
}
