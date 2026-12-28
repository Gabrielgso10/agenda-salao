package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Percorre os caminhos do dia a dia pela interface inteira, com a barra, as folhas e os avisos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class SalaoAppTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm = SalaoViewModel(repo)

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    private fun abrirApp() = compose.setContent { TemaSalao { SalaoApp(vm) } }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }

    @Test fun agendaPelaBuscaDeClienteEPeloCatalogo() {
        runBlocking {
            repo.cadastrarCliente("Ana Souza", "")
            repo.cadastrarCliente("Beatriz Lima", "")
            repo.salvarServico(null, "Escova", 45, 8000)
        }
        abrirApp()
        compose.onNodeWithText("Agendar").performClick()
        compose.onNodeWithText("Buscar cliente").performTextInput("bea")
        compose.onNodeWithText("Ana Souza").assertDoesNotExist()
        compose.onNodeWithText("Beatriz Lima").performClick()
        compose.onNodeWithText("Escova").performClick()
        compose.onNodeWithText("Horário (ex.: 1430 ou 14:30)").performTextInput("1430")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first() }.isNotEmpty() }
        val p = runBlocking { repo.pedidos.first().single() }
        assertEquals(listOf("Beatriz Lima", "Escova", "14:30", 45, 8000L), listOf(p.nome, p.servico, p.hora, p.duracaoMin, p.valorCentavos))
        // A folha fecha e o atendimento aparece na linha do tempo.
        esperar("14:30")
        compose.onNodeWithText("Novo agendamento").assertDoesNotExist()
    }

    @Test fun recebePagamentoPeloCartaoDaAgendaEVoltaParaALista() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana Souza", "")
            repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
        }
        abrirApp()
        esperar("Ana Souza")
        compose.onNodeWithText("Ana Souza").performClick()
        compose.onNodeWithText("Receber pagamento").performClick()
        compose.onNodeWithText("Registrar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first().single().quitado } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Fechar").performClick()
        esperar("Pago")
        assertTrue(compose.onAllNodesWithText("Receber pagamento").fetchSemanticsNodes().isEmpty())
    }

    @Test fun excluirPedidoFechaAFolha() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana Souza", "")
            repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
        }
        abrirApp()
        esperar("Ana Souza")
        compose.onNodeWithText("Ana Souza").performClick()
        compose.onNodeWithText("Excluir").performClick()
        // Com a confirmação aberta, só ela existe para o leitor de tela.
        compose.onNodeWithText("Excluir").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first() }.isEmpty() }
        esperar("Dia livre")
        compose.onNodeWithText("Receber pagamento").assertDoesNotExist()
    }

    @Test fun trocaDeDiaPelosBotoesEVoltaParaHoje() {
        abrirApp()
        compose.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
        repeat(8) { compose.onNodeWithContentDescription("Próximo dia").performClick() }
        val data = LocalDate.now().plusDays(8).format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("pt-BR")))
        compose.onNodeWithText(data).assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar para hoje").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
        compose.onNodeWithText("Hoje").assertIsDisplayed()
    }

    @Test fun navegaPelasAbasEPeloBackup() {
        abrirApp()
        compose.onNodeWithText("Financeiro").performClick()
        compose.onNodeWithText("Recebido no mês").assertIsDisplayed()
        compose.onNodeWithText("Serviços").performClick()
        esperar("Monte o seu cardápio")
        compose.onNodeWithContentDescription("Backup na planilha Google").performClick()
        compose.onNodeWithText("Restaurar backup existente").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        esperar("Monte o seu cardápio")
    }
}
