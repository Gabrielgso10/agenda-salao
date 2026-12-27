package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.clientes.ClientesScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ClientesScreenTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    @After fun fechar() = db.close()

    /** Um pedido cancelado não aparece na agenda nem no financeiro: a ficha da cliente é o caminho até ele. */
    @Test fun abrePedidoCanceladoPelaCliente() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            val id = repo.agendar(cli, "Escova", "2026-12-18", "10:00", 60, 8000)
            repo.registrarPagamento(id, 3000, "Pix")
            repo.cancelarAgendamento(id)
        }
        compose.setContent { ClientesScreen(SalaoViewModel(repo)) }
        esperar("PED-001 · 18/12/2026 · Escova · CANCELADO")
        compose.onNodeWithText("PED-001 · 18/12/2026 · Escova · CANCELADO").performClick()
        esperar("DESFAZER")
        compose.onNodeWithText("PED-001 · CANCELADO").assertIsDisplayed()
        compose.onNodeWithText("DESFAZER").performClick()
        esperar("DESFAZER PAGAMENTO")
        compose.onNodeWithText("DESFAZER PAGAMENTO").performClick()
        compose.waitUntil(5000) { runBlocking { repo.pagamentos.first() }.isEmpty() }
        org.junit.Assert.assertTrue(runBlocking { repo.pedidos.first().single().cancelado })
    }

    @Test fun mostraOsTresPedidosMaisRecentesAtePedirTodos() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            (10..14).forEach { repo.agendar(cli, "Escova", "2026-12-$it", "10:00", 60, 8000) }
        }
        compose.setContent { ClientesScreen(SalaoViewModel(repo)) }
        esperar("VER TODOS OS 5 PEDIDOS")
        compose.onNodeWithText("14/12/2026", substring = true).assertIsDisplayed()
        compose.onNodeWithText("11/12/2026", substring = true).assertDoesNotExist()
        compose.onNodeWithText("VER TODOS OS 5 PEDIDOS").performClick()
        compose.onNodeWithText("10/12/2026", substring = true).assertExists()
    }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
}
