package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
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

    private fun celula(descricao: String) = hasAnyAncestor(isDialog()) and
        hasClickAction() and hasContentDescription(descricao, substring = true)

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
        compose.onNode(celula("1 de janeiro de 2000, 1 atendimento")).assertDoesNotExist()
        compose.onNode(celula("31 de dezembro de 1999, 1 atendimento")).performClick()
        compose.onNodeWithText("OK").performClick()
        conferir("Dezembro")
        compose.onNodeWithContentDescription("Próximo dia").performClick()
        compose.onNodeWithContentDescription("Dia anterior").performClick()
        conferir("Dezembro")
        compose.onNodeWithContentDescription("Voltar para hoje").performClick()
        conferir("Atual")
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun atalhosRefletemCancelamentoComFonteGrande() {
        val hoje = LocalDate.now()
        val dia = hoje.withDayOfMonth(if (hoje.dayOfMonth == 1) 2 else 1)
        val ids = runBlocking {
            val cliente = repo.cadastrarCliente("Histórico", "")
            listOf("10:00", "12:00").map { repo.agendar(cliente, "Corte", dia.toString(), it, 60, 8000) }
        }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.8f)) {
                TemaSalao { ComPalco { AgendaScreen(vm) } }
            }
        }
        fun atalho(qtd: Int) = "${dia.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", java.util.Locale.forLanguageTag("pt-BR")))}, $qtd atendimento" + if (qtd == 1) "" else "s"
        fun esperar(qtd: Int) = compose.waitUntil(8000) {
            compose.waitForIdle()
            compose.onAllNodes(celula(atalho(qtd))).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        esperar(2)
        runBlocking { repo.cancelarAgendamento(ids.first()) }
        esperar(1)
        compose.onNode(celula(atalho(1))).assertHeightIsAtLeast(48.dp).performClick()
        val resultados = mutableListOf<TextLayoutResult>()
        compose.onNodeWithContentDescription("Seleção atual:", substring = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(resultados) }
        val layout = resultados.single()
        assertFalse(layout.hasVisualOverflow)
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        esperar(1)
        compose.onNode(celula(atalho(1))).performClick()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Histórico").assertExists()
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-mdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun seisSemanasNormal() = seisSemanas(1f)

    @Config(sdk = [34], qualifiers = "w360dp-h740dp-mdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun seisSemanasAmpliado() = seisSemanas(1.8f)

    private fun seisSemanas(escala: Float) {
        runBlocking {
            repo.agendar(repo.cadastrarCliente("Maio", ""), "Corte", "2021-05-31", "10:00", 60, 8000)
        }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, escala)) {
                TemaSalao { ComPalco { AgendaScreen(vm) } }
            }
        }
        fun abrir() = compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        abrir()
        compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("31052021")
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Maio").assertExists()
        abrir()
        val ultimo = compose.onNode(celula("31 de maio de 2021"))
        val ok = compose.onNodeWithText("OK")
        ok.assertIsDisplayed()
        ultimo.assertHeightIsAtLeast(48.dp)
        val topo = ultimo.getUnclippedBoundsInRoot().top
        compose.onNodeWithContentDescription("Mudar para o próximo mês").performClick()
        compose.onNode(celula("30 de junho de 2021, 0 atendimentos")).performClick()
        compose.onNodeWithContentDescription("Mudar para o mês anterior").performClick()
        org.junit.Assert.assertEquals(topo, ultimo.getUnclippedBoundsInRoot().top)
        compose.onNodeWithContentDescription("Usar a seleção de ano", substring = true).performClick()
        compose.onNodeWithText("2020").performClick()
        compose.onNodeWithContentDescription("Escolher mês", substring = true).performClick()
        compose.onNodeWithText("abril").performClick()
        compose.onNode(celula("30 de abril de 2020, 0 atendimentos")).performClick()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Maio").assertExists()
    }

    @Config(sdk = [34], qualifiers = "w360dp-h740dp-mdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun digitarVoltarRecriarEConfirmarNaAgenda() {
        runBlocking {
            repo.agendar(repo.cadastrarCliente("Bissexto", ""), "Corte", "2000-02-29", "10:00", 60, 8000)
        }
        val estado = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        estado.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.8f)) {
                TemaSalao { ComPalco { AgendaScreen(vm) } }
            }
        }
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        fun digitar(valor: String) {
            compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement(valor)
        }
        digitar("29/02/2000")
        estado.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).performImeAction()
        val bissexto = celula("29 de fevereiro de 2000, 1 atendimento")
        compose.onNode(bissexto).performScrollTo().assertIsSelected()
        compose.onNodeWithContentDescription("Seleção atual:", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Mudar para o próximo mês").performClick()
        compose.onNodeWithContentDescription("Escolher mês, março").assertExists()
        compose.onNodeWithText("29/02/2000").assertExists()
        digitar("29021900")
        compose.onNodeWithText("OK").assertIsNotEnabled()
        compose.onNodeWithText("Voltar").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("29/02/2000").assertExists()
        compose.onNodeWithContentDescription("Escolher mês, março").assertExists()
        estado.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Escolher mês, março").assertExists()
        compose.onNodeWithText("OK").performClick()
        compose.waitUntil(8000) {
            compose.waitForIdle()
            compose.onAllNodesWithText("Bissexto").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun hojeContinuaMarcadoELimitesSaoEstritos() {
        compose.setContent { TemaSalao { ComPalco { AgendaScreen(vm) } } }
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        val outro = if (LocalDate.now().dayOfMonth == 1) 2 else 1
        compose.onNode(celula(", $outro de ")).performClick()
        compose.onNode(celula("Hoje, ")).assertIsNotSelected()
        fun editar() = compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
        editar()
        for (valor in listOf("31121899", "01012101", "29022100", "31042024", "1/2012020", "01/01/+02000", "0101202")) {
            compose.onNode(hasSetTextAction()).performTextReplacement(valor)
            compose.onNodeWithText("OK").assertIsNotEnabled()
        }
        compose.onNode(hasSetTextAction()).performTextReplacement("01011900")
        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithContentDescription("Mudar para o mês anterior").assertIsNotEnabled()
        compose.onNode(celula(", 1 de janeiro de 1900")).assertIsSelected()
        editar()
        compose.onNode(hasSetTextAction()).performTextReplacement("31122100")
        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithContentDescription("Mudar para o próximo mês").assertIsNotEnabled()
        compose.onNode(celula("31 de dezembro de 2100")).assertIsSelected()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        compose.onNode(celula("Hoje, ")).assertIsSelected()
    }

    @Test fun colagemLongaNaoValidaPrefixoMesmoAposRecriar() {
        val estado = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        estado.setContent { TemaSalao { ComPalco { AgendaScreen(vm) } } }
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        fun editar() = compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
        val campo = compose.onNode(hasSetTextAction())
        val ok = compose.onNodeWithText("OK")
        editar()
        campo.performTextReplacement("01011999")
        ok.assertIsEnabled()
        campo.performTextReplacement("29/02/2000" + "9".repeat(4096))
        estado.emulateSavedInstanceStateRestore()
        campo.assertTextContains("29/02/20009")
        val regra = "Use DD/MM/AAAA ou DDMMAAAA, de 1900 a 2100."
        fun erro(motivo: String) {
            ok.assertIsNotEnabled()
            campo.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Error, "$motivo $regra"))
        }
        erro("Entrada longa demais.")
        compose.onNodeWithText("Voltar").performClick()
        compose.onNode(celula("Hoje, ")).assertIsSelected()
        editar()
        campo.performTextReplacement("29022000" + "9".repeat(4096))
        erro("Entrada longa demais.")
        campo.performTextReplacement("29021900")
        erro("Data inválida.")
        campo.performTextReplacement("29/02/2000")
        ok.assertIsEnabled()
        compose.onNodeWithText("Voltar").performClick()
        compose.onNode(celula("29 de fevereiro de 2000")).assertIsSelected()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        compose.onNode(celula("Hoje, ")).assertIsSelected()
    }

    @Suppress("DEPRECATION")
    @Test fun voltarDoDialogoNaSelecaoDeAnoRetornaAGrade() {
        compose.setContent { TemaSalao { ComPalco { AgendaScreen(vm) } } }
        compose.onNodeWithContentDescription("Calendário,", substring = true).performClick()
        compose.onNodeWithContentDescription("Usar a seleção de ano", substring = true).performClick()
        compose.onNodeWithText("Voltar").assertExists()
        compose.runOnIdle { org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed() }
        compose.onNode(celula("Hoje, ")).assertIsSelected()
        compose.onNodeWithText("OK").assertIsDisplayed()
    }
}
