package br.com.salao.agenda.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortariaTest {
    @get:Rule val compose = createComposeRule()

    /** A animação de entrada não pode ter volta: ao bloquear, os dados saem no mesmo quadro. */
    @Test fun aoBloquearOConteudoSomeSemTransicao() {
        var liberado by mutableStateOf(false)
        compose.setContent {
            // Mostra em qual quadro a mudança de estado chegou à tela.
            Text(if (liberado) "estado: liberado" else "estado: bloqueado")
            Portaria(liberado, bloqueio = { Text("bloqueado") }) { Text("dados das clientes") }
        }
        compose.onNodeWithText("dados das clientes").assertDoesNotExist()

        liberado = true
        compose.waitForIdle()
        compose.onNodeWithText("dados das clientes").assertIsDisplayed()
        compose.onNodeWithText("bloqueado").assertDoesNotExist()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { liberado = false }
        compose.mainClock.advanceTimeUntil(1_000) { compose.onAllNodesWithText("estado: bloqueado").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("dados das clientes").assertDoesNotExist()
        compose.onNodeWithText("bloqueado").assertIsDisplayed()
    }

    private fun pararNoMeioDaAbertura(tocados: MutableList<String>) {
        var liberado by mutableStateOf(false)
        compose.setContent {
            Portaria(
                liberado,
                bloqueio = { Box(Modifier.fillMaxSize().clickable { tocados += "bloqueio" }) { Text("bloqueado") } },
            ) {
                Box(Modifier.fillMaxSize().testTag("app").clickable { tocados += "app" }) { Text("dados das clientes") }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { liberado = true }
        compose.mainClock.advanceTimeUntil(1_000) { compose.onAllNodesWithTag("app").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(64)
    }

    /** As duas telas coexistem enquanto o círculo cresce, mas só o app responde. */
    @Test fun duranteAAberturaOBloqueioSaiDoLeitorDeTela() {
        pararNoMeioDaAbertura(mutableListOf())
        compose.onNodeWithText("dados das clientes").assertExists()
        compose.onNodeWithText("bloqueado").assertDoesNotExist()
    }

    /** Um segundo toque no botão de desbloquear não pode acionar algo do app que ainda nem apareceu. */
    @Test fun duranteAAberturaSoOCirculoRecebeToque() {
        val tocados = mutableListOf<String>()
        pararNoMeioDaAbertura(tocados)
        compose.onNodeWithTag("app").performTouchInput { click(Offset(width / 2f, height - 2f)) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(emptyList<String>(), tocados)
        compose.onNodeWithTag("app").performTouchInput { click(Offset(width / 2f, height * 0.4f)) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("app"), tocados)

        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("app").performTouchInput { click(Offset(width / 2f, height - 2f)) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("app", "app"), tocados)
    }
}
