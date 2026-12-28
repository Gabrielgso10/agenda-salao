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
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.LocalDate
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PedidoDialogTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    @Test fun avisaQueDesfazerAEntradaRemoveOParcelamento() {
        val pedido = runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            val id = repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
            repo.registrarPagamento(id, 2000, "Pix")
            repo.parcelar(id, 2, LocalDate.now().plusMonths(1).toString())
            repo.registrarPagamento(id, 3000, "Dinheiro")
            repo.pedidos.first().single()
        }
        compose.setContent { TemaSalao { ComPalco { PedidoDialog(vm, pedido, aoEditar = null, aoFechar = {}) } } }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().size == 2 }

        // O mais recente vem primeiro: foi pago depois de parcelar, então o plano continua.
        compose.onAllNodesWithText("Desfazer")[0].performScrollTo().performClick()
        compose.onNodeWithText("parcelamento deste pedido também será removido", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Voltar").performClick()

        compose.onAllNodesWithText("Desfazer")[1].performScrollTo().performClick()
        compose.onNodeWithText("parcelamento deste pedido também será removido", substring = true).assertIsDisplayed()
    }

    @Test fun desfazPagamentoSoDepoisDeConfirmar() {
        val pedido = runBlocking {
            val cli = repo.cadastrarCliente("Ana", "")
            val id = repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
            repo.registrarPagamento(id, 3000, "Pix")
            repo.pedidos.first().single()
        }
        compose.setContent { TemaSalao { ComPalco { PedidoDialog(vm, pedido, aoEditar = null, aoFechar = {}) } } }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("Desfazer").performScrollTo().performClick()
        compose.onNodeWithText("Desfazer pagamento?").assertIsDisplayed()
        assertEquals(1, runBlocking { repo.pagamentos.first() }.size)

        compose.onNodeWithText("Desfazer pagamento").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pagamentos.first() }.isEmpty() }
    }
}
