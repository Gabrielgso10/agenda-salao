package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.agenda.AgendaScreen
import androidx.compose.ui.test.*
import kotlinx.coroutines.cancel
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalendarioAgendaTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    @Test fun consultaHistoricoCancelaCruzaAnoEVoltaParaHoje() {
        runBlocking {
            for ((nome, data) in listOf("Dezembro" to "1999-12-31", "Janeiro" to "2000-01-01",
                "Atual" to LocalDate.now().toString())) {
                repo.agendar(repo.cadastrarCliente(nome, ""), "Corte", data, "10:00", 60, 8000)
            }
        }
        compose.setContent { TemaSalao { ComPalco { AgendaScreen(vm) } } }
        fun conferir(nome: String) {
            compose.waitUntil(8000) {
                compose.waitForIdle()
                compose.onAllNodesWithText(nome).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(nome).assertIsDisplayed()
        }
        fun escolher(botao: String) {
            compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
            compose.onNodeWithContentDescription("Usar a seleção de ano", substring = true).assertExists()
            compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("31121999")
            compose.onNodeWithText(botao).performClick()
        }
        conferir("Atual")
        escolher("Cancelar")
        conferir("Atual")
        escolher("OK")
        conferir("Dezembro")
        compose.onNodeWithContentDescription("Próximo dia").performClick()
        conferir("Janeiro")
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        compose.onNodeWithContentDescription("Mudar para o mês anterior").performClick()
        compose.onNodeWithContentDescription("31 de dezembro de 1999", substring = true).performClick()
        compose.onNodeWithText("OK").performClick()
        conferir("Dezembro")
        compose.onNodeWithContentDescription("Próximo dia").performClick()
        compose.onNodeWithContentDescription("Dia anterior").performClick()
        conferir("Dezembro")
        compose.onNodeWithContentDescription("Voltar para hoje").performClick()
        conferir("Atual")
    }
}
