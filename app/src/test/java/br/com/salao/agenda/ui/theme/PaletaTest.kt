package br.com.salao.agenda.ui.theme

import android.content.Context
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaletaTest {
    private fun contraste(a: Color, b: Color): Float {
        val (claro, escuro) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (claro + 0.05f) / (escuro + 0.05f)
    }

    private fun paletas() = TemaCor.entries.flatMap { listOf("${it.rotulo} escuro" to it.escura, "${it.rotulo} claro" to it.clara) }

    @Test fun todoTextoTemContrasteSobreTodasAsSuperficies() {
        val ruins = paletas().flatMap { (nome, p) ->
            val textos = mapOf(
                "tinta" to p.tinta, "tintaSuave" to p.tintaSuave, "destaque" to p.destaque,
                "verde" to p.verde, "ambar" to p.ambar, "vermelho" to p.vermelho,
            )
            val superficies = listOf(p.fundo, p.painel, p.painelAlto, p.painelTopo)
            textos.filter { (_, cor) -> superficies.any { contraste(cor, it) < 4.5f } }.map { "$nome: ${it.key}" } +
                listOf(
                    "botão" to contraste(p.sobreDestaque, p.destaque),
                    "container" to contraste(p.sobreDestaqueSuave, p.destaqueSuave),
                    "perigo" to contraste(p.sobreVermelho, p.vermelho),
                    "visto" to contraste(p.sobreVerde, p.verde),
                ).filter { it.second < 4.5f }.map { "$nome: ${it.first}" }
        }
        assertEquals(emptyList<String>(), ruins)
    }

    /** Os cartões de observação e de backup parado misturam um pouco de âmbar ao painel. */
    @Test fun todoTextoTemContrasteSobreOsCartoesAmbar() {
        val ruins = paletas().flatMap { (nome, p) ->
            val textos = mapOf("tinta" to p.tinta, "tintaSuave" to p.tintaSuave, "destaque" to p.destaque, "ambar" to p.ambar)
            val cartao = lerp(p.painelAlto, p.ambar, 0.10f)
            textos.filter { contraste(it.value, cartao) < 4.5f }.map { "$nome: ${it.key}" }
        }
        assertEquals(emptyList<String>(), ruins)
    }

    @Test fun oContornoDosControlesApareceSobreTodasAsSuperficies() {
        val ruins = paletas().filter { (_, p) ->
            listOf(p.fundo, p.painel, p.painelAlto, p.painelTopo).any { contraste(p.contorno, it) < 3f }
        }.map { it.first }
        assertEquals(emptyList<String>(), ruins)
    }

    @Test fun claraEhClaraEEscuraEhEscura() {
        TemaCor.entries.forEach {
            assertTrue(it.rotulo, it.clara.clara && it.clara.fundo.luminance() > 0.8f)
            assertTrue(it.rotulo, !it.escura.clara && it.escura.fundo.luminance() < 0.02f)
        }
    }

    @Test fun aTelaDeAberturaTemOFundoDoTema() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        TemaCor.entries.forEach { tema ->
            for (clara in listOf(false, true)) {
                val estilo = ContextThemeWrapper(app, tema.abertura(clara)).theme
                val fundo = tema.paleta(clara).fundo.toArgb()
                for (atributo in listOf(android.R.attr.windowBackground, android.R.attr.windowSplashScreenBackground)) {
                    val valor = TypedValue()
                    assertTrue(estilo.resolveAttribute(atributo, valor, true))
                    assertEquals("${tema.rotulo} clara=$clara", Integer.toHexString(fundo), Integer.toHexString(valor.data))
                }
            }
        }
    }
}
