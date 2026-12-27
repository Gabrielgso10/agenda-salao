package br.com.salao.agenda.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Esmaltes
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.PainelTopo
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class Desenho { ESPELHO, CLIENTES, ESMALTES }

/** Volta de 0 a 1 sem fim. Só é lida ao desenhar, então não recompõe nada. */
@Composable
fun rememberVolta(duracaoMs: Int): State<Float> =
    rememberInfiniteTransition(label = "volta").animateFloat(
        0f, 1f, infiniteRepeatable(tween(duracaoMs, easing = LinearEasing), RepeatMode.Restart), label = "volta",
    )

private fun onda(t: Float, fase: Float = 0f) = sin((t + fase) * 2 * PI).toFloat()

/** Desenhos das telas vazias, em unidades de um quadro 100 x 100. */
@Composable
fun Ilustracao(desenho: Desenho, modifier: Modifier = Modifier) {
    val volta by rememberVolta(5200)
    Canvas(modifier) {
        val u = size.minDimension / 100f
        when (desenho) {
            Desenho.ESPELHO -> espelho(u, volta)
            Desenho.CLIENTES -> clientes(u, volta)
            Desenho.ESMALTES -> esmaltes(u, volta)
        }
    }
}

private fun DrawScope.espelho(u: Float, t: Float) {
    rotate(onda(t) * 4f, Offset(50 * u, 92 * u)) {
        drawRoundRect(lerp(Blush, Color.Black, 0.22f), Offset(45.5f * u, 64 * u), Size(9 * u, 30 * u), CornerRadius(4.5f * u))
        drawCircle(Blush, 31 * u, Offset(50 * u, 38 * u))
        drawCircle(PainelTopo, 25 * u, Offset(50 * u, 38 * u))
        val vidro = Path().apply { addOval(Rect(Offset(50 * u, 38 * u), 25 * u)) }
        clipPath(vidro) {
            // Reflexo que atravessa o vidro uma vez por volta.
            val x = (-30 + 190 * t) * u
            drawLine(Tinta.copy(alpha = 0.16f), Offset(x, 6 * u), Offset(x - 34 * u, 72 * u), 11 * u)
            drawLine(Tinta.copy(alpha = 0.10f), Offset(x + 14 * u, 6 * u), Offset(x - 20 * u, 72 * u), 4 * u)
        }
    }
    brilho(Offset(87 * u, 20 * u), 7 * u, t, 0f)
    brilho(Offset(12 * u, 34 * u), 5 * u, t, 0.4f)
    brilho(Offset(80 * u, 68 * u), 4 * u, t, 0.7f)
}

private fun DrawScope.brilho(centro: Offset, raio: Float, t: Float, fase: Float) {
    val r = raio * abs(onda(t, fase))
    val p = Path().apply {
        moveTo(centro.x, centro.y - r)
        quadraticTo(centro.x, centro.y, centro.x + r, centro.y)
        quadraticTo(centro.x, centro.y, centro.x, centro.y + r)
        quadraticTo(centro.x, centro.y, centro.x - r, centro.y)
        quadraticTo(centro.x, centro.y, centro.x, centro.y - r)
    }
    drawPath(p, Esmaltes[2])
}

private fun DrawScope.clientes(u: Float, t: Float) {
    fun pessoa(cx: Float, base: Float, escala: Float, cor: Color, fase: Float) {
        val y = base * u + onda(t, fase) * 2.2f * u
        drawCircle(cor, 11 * escala * u, Offset(cx * u, y - 34 * escala * u))
        val corpo = Path().apply {
            val l = 19 * escala * u
            moveTo(cx * u - l, y)
            cubicTo(cx * u - l, y - 28 * escala * u, cx * u + l, y - 28 * escala * u, cx * u + l, y)
            close()
        }
        drawPath(corpo, cor)
    }
    pessoa(24f, 76f, 0.86f, lerp(Esmaltes[4], PainelAlto, 0.35f), 0.33f)
    pessoa(76f, 76f, 0.86f, lerp(Esmaltes[2], PainelAlto, 0.35f), 0.66f)
    pessoa(50f, 84f, 1.18f, Blush, 0f)
}

private fun DrawScope.esmaltes(u: Float, t: Float) {
    fun vidro(x: Float, cor: Color, fase: Float, inclina: Float) {
        val dy = onda(t, fase) * 3f * u
        rotate(inclina + onda(t, fase + 0.2f) * 2.5f, Offset((x + 11) * u, 86 * u)) {
            drawRoundRect(TintaSuave, Offset((x + 6) * u, 18 * u + dy), Size(10 * u, 30 * u), CornerRadius(3 * u))
            drawRoundRect(cor, Offset(x * u, 46 * u + dy), Size(22 * u, 36 * u), CornerRadius(7 * u))
            drawLine(Color.White.copy(alpha = 0.45f), Offset((x + 5) * u, 54 * u + dy), Offset((x + 5) * u, 70 * u + dy), 2.4f * u, StrokeCap.Round)
        }
    }
    vidro(9f, Esmaltes[4], 0f, -5f)
    vidro(39f, Blush, 0.33f, 0f)
    vidro(69f, Esmaltes[2], 0.66f, 5f)
}

/**
 * Tesoura com as duas lâminas presas no parafuso. [abertura] vai de 0 (fechada) a 1 (aberta);
 * [traco] desenha o contorno aos poucos, de 0 a 1.
 */
fun DrawScope.tesoura(cor: Color, abertura: Float, traco: Float = 1f) {
    val u = size.minDimension / 100f
    val centro = Offset(50 * u, 46 * u)
    val angulo = 5f + 19f * abertura
    val espessura = 6.4f * u
    fun lamina(sinal: Float) = rotate(sinal * angulo, centro) {
        val topo = Offset(50 * u, (46 - 38 * traco) * u)
        drawLine(cor, centro, topo, espessura, StrokeCap.Round)
        val cabo = Offset(50 * u, (46 + 22 * traco) * u)
        drawLine(cor, centro, cabo, espessura, StrokeCap.Round)
        drawArc(
            cor, startAngle = -90f, sweepAngle = 360f * traco, useCenter = false,
            topLeft = Offset(39.5f * u, 66 * u), size = Size(21 * u, 23 * u), style = Stroke(espessura, cap = StrokeCap.Round),
        )
    }
    lamina(1f)
    lamina(-1f)
    drawCircle(PainelAlto, 2.6f * u, centro)
}
