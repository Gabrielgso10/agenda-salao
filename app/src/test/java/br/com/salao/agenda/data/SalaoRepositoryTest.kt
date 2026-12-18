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
    private val dia = "2026-12-18"

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, SalaoDatabase::class.java).allowMainThreadQueries().build()
        val relogio = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("America/Sao_Paulo"))
        repo = SalaoRepository(db, relogio)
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
}
