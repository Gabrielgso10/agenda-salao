package br.com.salao.agenda.ui

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.theme.TemaSalao
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoltarDuasVezesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun gesto(confirmar: Boolean) {
        val d = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread { d.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT)) }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnUiThread { d.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.5f, BackEventCompat.EDGE_LEFT)) }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnUiThread { if (confirmar) d.onBackPressed() else d.dispatchOnBackCancelled() }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun fechadas(vararg gestos: Boolean): Int {
        var fechou = 0
        compose.setContent { TemaSalao { ComPalco { Folha("Teste", aoFechar = { fechou++ }) { Text("x") } } } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        gestos.forEach { gesto(it); compose.mainClock.advanceTimeBy(48) }
        compose.mainClock.advanceTimeBy(5000)
        return fechou
    }

    @Test fun umGestoFecha() = assertEquals(1, fechadas(true))
    @Test fun doisGestosSeguidosFecham() = assertEquals(1, fechadas(true, true))
    @Test fun segundoGestoDesistidoNaoPrendeAFolha() = assertEquals(1, fechadas(true, false))

    @Test fun desistirDoGestoDevolveAFolhaAoLugar() {
        compose.setContent { TemaSalao { ComPalco { Folha("Teste", aoFechar = {}) { Text("x") } } } }
        compose.waitForIdle()
        fun lugar() = compose.onNodeWithText("Teste").fetchSemanticsNode().boundsInRoot
        val antes = lugar()
        compose.mainClock.autoAdvance = false
        gesto(confirmar = false)
        compose.mainClock.advanceTimeBy(5000)
        assertEquals(antes, lugar())
    }
}
