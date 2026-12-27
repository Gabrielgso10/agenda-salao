package br.com.salao.agenda.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Traco

/**
 * Gráfico de barras desenhado no Canvas. As barras vão da altura antiga para a nova em onda, e
 * tocar ou arrastar o dedo mostra o valor de cada uma na linha de cima.
 * [rotulos] com string vazia não mostra rótulo naquela barra. [legenda] descreve a barra tocada.
 */
@Composable
fun GraficoBarras(
    valores: List<Long>,
    rotulos: List<String>,
    cor: Color,
    descricao: String,
    legenda: (Int) -> String,
    dica: String,
    modifier: Modifier = Modifier,
    destaque: Int? = null,
) {
    val medidor = rememberTextMeasurer()
    val estilo = MaterialTheme.typography.labelSmall.copy(color = TintaSuave)
    val vibrar = LocalHapticFeedback.current
    var tocada by remember(valores) { mutableStateOf<Int?>(null) }
    val quantidade by rememberUpdatedState(valores.size)

    val maximo = (valores.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val alvo = remember(valores) { FloatArray(valores.size) { (valores[it].toDouble() / maximo).toFloat() } }
    val avanco = remember { Animatable(0f) }
    // De onde cada barra parte: o que estava na tela quando os valores mudaram.
    val faixa = remember { Faixa() }
    LaunchedEffect(alvo) {
        faixa.partirPara(alvo, avanco.value)
        avanco.snapTo(0f)
        avanco.animateTo(1f, tween(900, easing = LinearEasing))
    }

    fun escolher(x: Float, largura: Int) {
        if (quantidade == 0 || largura == 0) return
        val i = (x / largura * quantidade).toInt().coerceIn(0, quantidade - 1)
        if (i != tocada) {
            tocada = i
            vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Column(modifier) {
        val escolhida = tocada?.takeIf { it in valores.indices }
        Text(
            escolhida?.let(legenda) ?: dica,
            style = if (escolhida != null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = if (escolhida != null) Tinta else TintaSuave,
            modifier = Modifier.height(24.dp),
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        val foco by animateFloatAsState(if (escolhida != null) 1f else 0f, label = "foco")
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(168.dp)
                .semantics { contentDescription = descricao }
                .pointerInput(Unit) { detectTapGestures { escolher(it.x, size.width) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragStart = { escolher(it.x, size.width) }) { change, _ ->
                        change.consume()
                        escolher(change.position.x, size.width)
                    }
                }
        ) {
            if (valores.isEmpty()) return@Canvas
            val area = size.height - 22.dp.toPx()
            val passo = size.width / valores.size
            val largura = (passo - 2.dp.toPx()).coerceIn(2f, 34.dp.toPx())
            val raio = CornerRadius(minOf(4.dp.toPx(), largura / 2))
            drawLine(Traco, Offset(0f, area), Offset(size.width, area), strokeWidth = 1.dp.toPx())
            valores.forEachIndexed { i, v ->
                val altura = area * faixa.altura(i, avanco.value)
                val x = i * passo + (passo - largura) / 2
                if (escolhida == i) {
                    drawRoundRect(Tinta.copy(alpha = 0.08f), Offset(i * passo, 0f), Size(passo, area), CornerRadius(6.dp.toPx()))
                }
                if (altura > 0.5f) {
                    val forte = if (escolhida != null) escolhida == i else destaque == null || destaque == i
                    val barra = Path().apply {
                        addRoundRect(RoundRect(Rect(x, area - altura, x + largura, area), topLeft = raio, topRight = raio))
                    }
                    drawPath(barra, cor, alpha = if (forte) 1f else 0.5f - 0.12f * foco)
                } else if (v == 0L && largura > 6.dp.toPx()) {
                    drawCircle(Traco, 1.5.dp.toPx(), Offset(x + largura / 2, area - 5.dp.toPx()))
                }
                val r = rotulos.getOrNull(i).orEmpty()
                if (r.isNotEmpty()) {
                    val medida = medidor.measure(r, estilo)
                    drawText(
                        medida,
                        topLeft = Offset(
                            (i * passo + passo / 2 - medida.size.width / 2).coerceIn(0f, (size.width - medida.size.width).coerceAtLeast(0f)),
                            area + 5.dp.toPx(),
                        ),
                    )
                }
            }
        }
    }
}

private class Faixa {
    private var de = FloatArray(0)
    private var para = FloatArray(0)

    fun partirPara(alvo: FloatArray, avanco: Float) {
        de = FloatArray(alvo.size) { altura(it, avanco) }
        para = alvo
    }

    fun altura(i: Int, avanco: Float): Float {
        val fim = para.getOrElse(i) { 0f }
        val inicio = de.getOrElse(i) { 0f }
        // Cada barra começa um pouco depois da anterior.
        val atraso = 0.45f * i / para.size.coerceAtLeast(1)
        val t = Movimento.saida.transform(((avanco - atraso) / 0.55f).coerceIn(0f, 1f))
        return inicio + (fim - inicio) * t
    }
}

/** Uma barra só, dividida por [partes] (cor e valor). Os pedaços se abrem juntos ao aparecer. */
@Composable
fun BarraDividida(partes: List<Pair<Color, Long>>, descricao: String, modifier: Modifier = Modifier) {
    val avanco = remember(partes) { Animatable(0f) }
    LaunchedEffect(partes) { avanco.animateTo(1f, Movimento.calmo()) }
    Canvas(modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = descricao }) {
        val total = partes.sumOf { it.second.toDouble() }
        if (total <= 0.0) return@Canvas
        val vao = 2.dp.toPx()
        val util = size.width - vao * (partes.size - 1)
        val raio = CornerRadius(4.dp.toPx())
        var x = 0f
        partes.forEach { (cor, valor) ->
            val largura = (util * (valor / total)).toFloat() * avanco.value
            drawRoundRect(cor, Offset(x, 0f), Size(largura.coerceAtLeast(2f), size.height), raio)
            x += largura + vao
        }
    }
}
