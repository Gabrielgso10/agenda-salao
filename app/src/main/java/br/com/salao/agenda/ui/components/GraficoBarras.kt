package br.com.salao.agenda.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Gráfico de barras simples, desenhado direto no Canvas (sem bibliotecas externas).
 * [rotulos] com string vazia não mostra rótulo naquela barra.
 */
@Composable
fun GraficoBarras(
    valores: List<Long>,
    rotulos: List<String>,
    cor: Color,
    descricao: String,
    modifier: Modifier = Modifier,
    destaque: Int? = null,
) {
    val medidor = rememberTextMeasurer()
    val estilo = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
    val maximo = (valores.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(160.dp)
            .semantics { contentDescription = descricao }
    ) {
        if (valores.isEmpty()) return@Canvas
        val alturaRotulo = 16.dp.toPx()
        val area = size.height - alturaRotulo
        val passo = size.width / valores.size
        val largura = (passo * 0.7f).coerceAtLeast(2f)
        drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, area), Offset(size.width, area), strokeWidth = 1f)
        valores.forEachIndexed { i, v ->
            val altura = area * v / maximo
            val x = i * passo + (passo - largura) / 2
            if (v > 0) {
                drawRoundRect(
                    color = if (destaque == null || destaque == i) cor else cor.copy(alpha = 0.45f),
                    topLeft = Offset(x, area - altura),
                    size = Size(largura, altura),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
            val r = rotulos.getOrNull(i).orEmpty()
            if (r.isNotEmpty()) {
                val medida = medidor.measure(r, estilo)
                drawText(
                    medida,
                    topLeft = Offset(
                        (i * passo + passo / 2 - medida.size.width / 2).coerceIn(0f, size.width - medida.size.width),
                        area + 2.dp.toPx(),
                    ),
                )
            }
        }
    }
}
