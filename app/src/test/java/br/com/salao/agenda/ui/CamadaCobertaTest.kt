package br.com.salao.agenda.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.theme.TemaSalao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Com uma folha aberta, Tab e Enter não podem chegar ao que está embaixo dela. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CamadaCobertaTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val focados = mutableListOf<String>()
    private val acionados = mutableListOf<String>()
    private val campo = FocusRequester()
    private val botao = FocusRequester()
    private val botaoConfirmacao = FocusRequester()
    private var folha by mutableStateOf(false)
    private var confirmacao by mutableStateOf(false)
    private var campoFocado = false
    private lateinit var modo: InputModeManager

    private fun Modifier.anota(nome: String) = onFocusChanged { if (it.isFocused) focados += nome }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun abrirTela() {
        compose.setContent {
            modo = LocalInputModeManager.current
            TemaSalao {
                ComPalco {
                    Column(Modifier.fillMaxSize()) {
                        OutlinedTextField("", {}, Modifier.focusRequester(campo).onFocusChanged { campoFocado = it.isFocused }.anota("tela"), singleLine = true)
                        LazyColumn { item { Button({ acionados += "tela" }, Modifier.anota("tela")) { Text("Tela") } } }
                    }
                    if (folha) Folha("Folha", aoFechar = {}) {
                        Button({ acionados += "folha" }, Modifier.focusRequester(botao).anota("folha")) { Text("Botão da folha") }
                    }
                    if (confirmacao) Confirmacao("Apagar?", "Sem volta.", "Apagar", aoConfirmar = {}, aoFechar = {}) {
                        Button({ acionados += "confirmacao" }, Modifier.focusRequester(botaoConfirmacao).anota("confirmacao")) { Text("Extra") }
                    }
                }
            }
        }
        compose.runOnUiThread { modo.requestInputMode(InputMode.Keyboard) }
        compose.waitForIdle()
    }

    private fun tecla(codigo: Int) {
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, codigo))
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, codigo))
        }
        compose.waitForIdle()
    }

    /** Dá a volta em todos os itens da camada, nos dois sentidos, acionando cada um deles. */
    private fun percorrer(inicio: FocusRequester) {
        compose.runOnUiThread { inicio.requestFocus() }
        compose.waitForIdle()
        repeat(8) { tecla(KeyEvent.KEYCODE_TAB); tecla(KeyEvent.KEYCODE_ENTER) }
        repeat(8) { tecla(KeyEvent.KEYCODE_DPAD_UP) }
    }

    private fun abrir(abre: () -> Unit) {
        abre()
        compose.waitForIdle()
    }

    @Test fun semFolhaOTecladoPercorreATela() {
        abrirTela()
        percorrer(campo)
        assertEquals(setOf("tela"), focados.toSet())
        assertTrue("tela" in acionados)
    }

    @Test fun comFolhaOTecladoFicaNela() {
        abrirTela()
        abrir { folha = true }
        percorrer(botao)
        assertEquals(setOf("folha"), (focados + acionados).toSet())
    }

    @Test fun comConfirmacaoOTecladoNaoVoltaParaAFolha() {
        abrirTela()
        abrir { folha = true }
        abrir { confirmacao = true }
        percorrer(botaoConfirmacao)
        assertEquals(setOf("confirmacao"), (focados + acionados).toSet())
    }

    @Test fun aoAbrirAFolhaOCampoDeBaixoPerdeOFoco() {
        abrirTela()
        compose.runOnUiThread { campo.requestFocus() }
        compose.waitForIdle()
        assertTrue(campoFocado)
        abrir { folha = true }
        assertFalse(campoFocado)
    }

    @Test fun depoisDeFecharATelaVoltaAReceberOTeclado() {
        abrirTela()
        abrir { folha = true }
        abrir { folha = false }
        percorrer(campo)
        assertTrue("tela" in acionados)
    }

    /** O botão de desbloquear que estava em foco não pode responder ao Enter depois de o app abrir. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun aoLiberarOBloqueioPerdeOFoco() {
        var liberado by mutableStateOf(false)
        compose.setContent {
            modo = LocalInputModeManager.current
            TemaSalao {
                Portaria(
                    liberado,
                    bloqueio = { Button({ acionados += "bloqueio" }, Modifier.focusRequester(campo)) { Text("Entrar") } },
                ) { Button({ acionados += "app" }, Modifier.focusRequester(botao)) { Text("Agenda") } }
            }
        }
        compose.runOnUiThread { modo.requestInputMode(InputMode.Keyboard); campo.requestFocus() }
        compose.waitForIdle()
        tecla(KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf("bloqueio"), acionados)
        acionados.clear()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { liberado = true }
        compose.mainClock.advanceTimeUntil(1_000) { compose.onAllNodesWithText("Agenda").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(48)
        tecla(KeyEvent.KEYCODE_ENTER)
        assertEquals(emptyList<String>(), acionados)

        // O app já responde ao teclado antes de a abertura terminar, e o foco dele não é retirado.
        compose.runOnUiThread { botao.requestFocus() }
        compose.mainClock.advanceTimeBy(48)
        repeat(4) {
            tecla(KeyEvent.KEYCODE_ENTER)
            tecla(KeyEvent.KEYCODE_TAB)
            compose.mainClock.advanceTimeByFrame()
        }
        assertEquals(setOf("app"), acionados.toSet())
    }
}
