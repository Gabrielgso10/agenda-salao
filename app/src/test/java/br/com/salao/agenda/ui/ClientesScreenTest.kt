package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.clientes.ClientesScreen
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import kotlinx.coroutines.cancel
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

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    /** Um pedido cancelado não aparece na agenda nem no financeiro: a ficha da cliente é o caminho até ele. */
    @Test fun abrePedidoCanceladoPelaCliente() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            val id = repo.agendar(cli, "Escova", "2026-12-18", "10:00", 60, 8000)
            repo.registrarPagamento(id, 3000, "Pix")
            repo.cancelarAgendamento(id)
        }
        compose.setContent { TemaSalao { ComPalco { ClientesScreen(vm) } } }
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        esperar("18/12/2026 · PED-001")
        compose.onNodeWithText("18/12/2026 · PED-001").performClick()
        esperar("Desfazer")
        compose.onNodeWithText("Cancelado").assertIsDisplayed()
        compose.onNodeWithText("Desfazer").performScrollTo().performClick()
        esperar("Desfazer pagamento")
        compose.onNodeWithText("Desfazer pagamento").performClick()
        compose.waitUntil(5000) { runBlocking { repo.pagamentos.first() }.isEmpty() }
        org.junit.Assert.assertTrue(runBlocking { repo.pedidos.first().single().cancelado })
    }

    @Test fun mostraOsTresPedidosMaisRecentesAtePedirTodos() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            (10..14).forEach { repo.agendar(cli, "Escova", "2026-12-$it", "10:00", 60, 8000) }
        }
        compose.setContent { TemaSalao { ComPalco { ClientesScreen(vm) } } }
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        esperar("Ver todos os 5 pedidos")
        compose.onNodeWithText("14/12/2026", substring = true).assertIsDisplayed()
        compose.onNodeWithText("11/12/2026", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Ver todos os 5 pedidos").performClick()
        compose.onNodeWithText("10/12/2026", substring = true).assertExists()
    }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
}
