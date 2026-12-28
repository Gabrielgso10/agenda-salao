package br.com.salao.agenda.preferencias

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.theme.TemaCor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreferenciasTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val salvas = app.getSharedPreferences("preferencias", Context.MODE_PRIVATE)

    @Test fun semNadaSalvoOAppContinuaComoAntes() {
        val a = Preferencias(app).ajustes.value
        assertEquals(Ajustes(), a)
        assertEquals(listOf(TemaCor.EUCALIPTO, false, 30, 9, 1), listOf(a.tema, a.claro(celularEscuro = false), a.antecedenciaMin, a.horaAvisoAtrasos, a.bloquearAposMin))
    }

    @Test fun escolhasSobrevivemAoFecharOApp() {
        val escolhidos = Ajustes(TemaCor.LAVANDA, ModoTema.CLARO, false, 120, false, 18, "Oi {nome}", "Pague {valor}", 15)
        Preferencias(app).mudar { escolhidos }
        assertEquals(escolhidos, Preferencias(app).ajustes.value)
    }

    @Test fun valorDesconhecidoVoltaAoPadraoSemPerderOResto() {
        salvas.edit().putString("tema", "NEON").putString("modo", "?").putInt("antecedenciaMin", -5).putInt("horaAvisoAtrasos", 99)
            .putInt("bloquearAposMin", 9999).putBoolean("lembretes", false).commit()
        assertEquals(Ajustes(lembretes = false), Preferencias(app).ajustes.value)
    }

    @Test fun textoOriginalOuVazioNaoFicaGravado() {
        val p = Preferencias(app)
        p.mudar { it.copy(modeloConfirmacao = "Oi {nome}") }
        assertTrue(salvas.contains("modeloConfirmacao"))
        p.mudar { it.copy(modeloConfirmacao = "  ") }
        assertEquals(WhatsApp.MODELO_CONFIRMACAO, p.ajustes.value.modeloConfirmacao)
        assertFalse(salvas.contains("modeloConfirmacao"))
    }

    @Test fun modoIgualAoCelularSegueOCelular() {
        val a = Ajustes(modo = ModoTema.CELULAR)
        assertEquals(listOf(false, true), listOf(a.claro(celularEscuro = true), a.claro(celularEscuro = false)))
    }
}
