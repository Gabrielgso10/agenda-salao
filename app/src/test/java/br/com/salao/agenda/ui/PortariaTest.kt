package br.com.salao.agenda.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
}
