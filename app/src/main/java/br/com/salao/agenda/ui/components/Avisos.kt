package br.com.salao.agenda.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Esmaltes
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.SobreVerde
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.Verde
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Avisos descem do alto da tela, onde não cobrem teclado, botões nem a barra de abas.
 * Textos longos ficam mais tempo; tocar dispensa.
 */
@Composable
fun Avisos(estado: SnackbarHostState, modifier: Modifier = Modifier) {
    val atual = estado.currentSnackbarData
    var exibido by remember { mutableStateOf<SnackbarData?>(null) }
    val avanco = remember { Animatable(0f) }
    LaunchedEffect(atual) {
        if (atual != null) {
            if (exibido != null) avanco.animateTo(0f, Movimento.agil())
            exibido = atual
            avanco.animateTo(1f, Movimento.agil())
            delay((2600L + 45L * atual.visuals.message.length).coerceAtMost(10_000L))
            atual.dismiss()
        } else if (exibido != null) {
            avanco.animateTo(0f, Movimento.amplo())
            exibido = null
        }
    }
    val dados = exibido ?: return
    Box(modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .widthIn(max = 520.dp)
                .graphicsLayer {
                    val t = avanco.value
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = (1f - t) * -64.dp.toPx()
                    scaleX = 0.35f + 0.65f * t
                    scaleY = 0.55f + 0.45f * t
                    alpha = (t * 2f).coerceIn(0f, 1f)
                    shape = RoundedCornerShape(26.dp)
                    clip = true
                }
                .background(Tinta)
                .pointerInput(dados) { detectTapGestures { dados.dismiss() } }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).background(Color(0xFFC2476A), CircleShape))
            Text(dados.visuals.message, color = Fundo, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private class Confete(sorteio: Random) {
    val angulo = -PI / 2 + (sorteio.nextDouble() - 0.5) * PI * 1.25
    val forca = 0.45f + sorteio.nextFloat() * 0.75f
    val cor = Esmaltes[sorteio.nextInt(Esmaltes.size)]
    val giro = (sorteio.nextFloat() - 0.5f) * 1400f
    val tamanho = 0.7f + sorteio.nextFloat() * 0.8f
    val redondo = sorteio.nextInt(3) == 0
}

/** Comemoração do pagamento: o visto se desenha, o valor sobe e o confete cai. Some sozinha ou ao toque. */
@Composable
fun Celebracao(titulo: String, detalhe: String, aoTerminar: () -> Unit) {
    val terminar by rememberUpdatedState(aoTerminar)
    val fundo = remember { Animatable(0f) }
    val visto = remember { Animatable(0f) }
    val texto = remember { Animatable(0f) }
    val queda = remember { Animatable(0f) }
    val confetes = remember { Random(System.nanoTime()).let { r -> List(70) { Confete(r) } } }
    LaunchedEffect(Unit) {
        launch { queda.animateTo(1f, tween(1900, easing = LinearEasing)) }
        launch { fundo.animateTo(1f, Movimento.elastico()) }
        delay(140)
        launch { visto.animateTo(1f, tween(380, easing = Movimento.saida)) }
        delay(160)
        texto.animateTo(1f, Movimento.agil())
        delay(1250)
        fundo.animateTo(0f, tween(260))
        terminar()
    }
    NoPalco {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Fundo, alpha = 0.965f * fundo.value.coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { terminar() } },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { confete(confetes, queda.value) }
            Column(
                Modifier.graphicsLayer { alpha = fundo.value.coerceIn(0f, 1f) }.padding(32.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(132.dp).graphicsLayer { scaleX = fundo.value; scaleY = fundo.value }) {
                    drawCircle(Verde)
                    visto(visto.value, SobreVerde)
                }
                Spacer(Modifier.height(24.dp))
                Column(
                    Modifier.graphicsLayer {
                        alpha = texto.value.coerceIn(0f, 1f)
                        translationY = (1f - texto.value) * 28.dp.toPx()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(titulo, style = MaterialTheme.typography.displayMedium, color = Tinta, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(detalhe, style = MaterialTheme.typography.bodyLarge, color = Blush, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun DrawScope.confete(confetes: List<Confete>, t: Float) {
    if (t <= 0f || t >= 1f) return
    val lado = 8.dp.toPx()
    val origem = Offset(size.width / 2, size.height * 0.42f)
    confetes.forEach { c ->
        val impulso = size.width * 0.95f * c.forca * (1 - (1 - t) * (1 - t) * (1 - t))
        val x = origem.x + cos(c.angulo).toFloat() * impulso
        val y = origem.y + sin(c.angulo).toFloat() * impulso * 1.1f + size.height * 0.62f * t * t
        val transparencia = ((1f - t) * 3f).coerceIn(0f, 1f)
        val p = lado * c.tamanho
        rotate(c.giro * t, Offset(x, y)) {
            if (c.redondo) {
                drawCircle(c.cor, p * 0.55f, Offset(x, y), alpha = transparencia)
            } else {
                // A altura oscila para parecer papel virando no ar.
                val altura = p * (0.35f + 0.65f * kotlin.math.abs(cos(t * 14f + c.giro)))
                drawRect(c.cor, Offset(x - p / 2, y - altura / 2), Size(p, altura), alpha = transparencia)
            }
        }
    }
}

/** Visto desenhado aos poucos, no centro da área. */
fun DrawScope.visto(avanco: Float, cor: Color) {
    if (avanco <= 0f) return
    val u = size.minDimension / 100f
    val caminho = Path().apply {
        moveTo(29 * u, 52 * u)
        lineTo(44 * u, 67 * u)
        lineTo(72 * u, 36 * u)
    }
    val medida = PathMeasure().apply { setPath(caminho, false) }
    val parte = Path()
    medida.getSegment(0f, medida.length * avanco, parte)
    drawPath(parte, cor, style = Stroke(9 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
