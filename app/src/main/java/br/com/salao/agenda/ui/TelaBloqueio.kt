package br.com.salao.agenda.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.rememberVolta
import br.com.salao.agenda.ui.components.tesoura
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Esmaltes
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
fun TelaBloqueio(mensagem: String?, aoDesbloquear: () -> Unit) = Entrada(
    titulo = "Agenda do Salão",
    texto = mensagem ?: "Protegido pela digital ou senha do celular.",
    acao = "Desbloquear",
    comDigital = true,
    aoTocar = aoDesbloquear,
)

@Composable
fun AvisoSemBloqueio(aoContinuar: () -> Unit) = Entrada(
    titulo = "Proteja a agenda",
    texto = "Este celular não tem senha, PIN ou digital configurados. Para proteger os dados das clientes e do " +
        "caixa, configure um bloqueio de tela nas Configurações do celular. O app passará a pedir a " +
        "digital ou a senha automaticamente.",
    acao = "Entendi, continuar",
    comDigital = false,
    aoTocar = aoContinuar,
)

/** Luzes que passeiam devagar atrás da tesoura. Degradês simples: não usa desfoque, que pesa no celular. */
private fun Modifier.luzes(volta: () -> Float) = drawBehind {
    val t = volta() * 2 * PI
    fun luz(cor: Color, x: Double, y: Double, raio: Float) {
        val c = Offset((x * size.width).toFloat(), (y * size.height).toFloat())
        drawCircle(Brush.radialGradient(listOf(cor.copy(alpha = 0.30f), Color.Transparent), c, raio * size.width), raio * size.width, c)
    }
    luz(Blush, 0.22 + 0.12 * cos(t), 0.20 + 0.05 * sin(t), 0.85f)
    luz(Esmaltes[4], 0.86 + 0.10 * sin(t), 0.46 + 0.07 * cos(t), 0.80f)
    luz(Esmaltes[1], 0.34 + 0.14 * sin(t + 1.4), 0.92 + 0.04 * cos(t), 0.75f)
}

@Composable
private fun Entrada(titulo: String, texto: String, acao: String, comDigital: Boolean, aoTocar: () -> Unit) {
    val volta = rememberVolta(14_000)
    val traco = remember { Animatable(0f) }
    val lamina = remember { Animatable(1f) }
    val subida = remember { Animatable(0f) }
    var cortes by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        launch { subida.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 140f)) }
        traco.animateTo(1f, tween(620, easing = Movimento.saida))
        cortes++
    }
    // Dois cortes rápidos no ar: ao terminar de se desenhar e a cada toque no botão.
    LaunchedEffect(cortes) {
        if (cortes == 0) return@LaunchedEffect
        repeat(2) {
            lamina.animateTo(0f, tween(110))
            lamina.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
        }
    }
    Box(Modifier.fillMaxSize().background(Fundo).luzes { volta.value }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).widthIn(max = 460.dp).padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Canvas(Modifier.size(156.dp)) {
                val balanco = sin(volta.value * 6 * PI).toFloat()
                drawCircle(PainelAlto, size.minDimension / 2 * (0.94f + 0.03f * balanco))
                inset(30.dp.toPx()) { tesoura(Blush, lamina.value, traco.value) }
            }
            Column(
                Modifier.graphicsLayer {
                    alpha = subida.value.coerceIn(0f, 1f)
                    translationY = (1f - subida.value) * 60.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(titulo, style = MaterialTheme.typography.displaySmall, color = Tinta, textAlign = TextAlign.Center)
                AnimatedContent(texto, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "mensagem") {
                    Text(it, style = MaterialTheme.typography.bodyLarge, color = TintaSuave, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Botao(
                    acao,
                    onClick = { cortes++; aoTocar() },
                    icone = if (comDigital) Icons.Rounded.Fingerprint else null,
                    modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
                )
            }
        }
    }
}
