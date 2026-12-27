package br.com.salao.agenda.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import br.com.salao.agenda.ui.theme.Movimento
import kotlin.math.hypot

/**
 * Ao desbloquear, o app se abre num círculo a partir da tesoura. Ao bloquear, o conteúdo some no mesmo
 * quadro, sem transição, para não deixar clientes nem valores visíveis por nenhum instante.
 */
@Composable
fun Portaria(liberado: Boolean, bloqueio: @Composable () -> Unit, conteudo: @Composable () -> Unit) {
    // Já começa aberta quando a tela é recriada com o app desbloqueado (girar o celular, por exemplo).
    var recriada by remember { mutableStateOf(liberado) }
    val abertura = remember(liberado) { Animatable(if (liberado && recriada) 1f else 0f) }
    LaunchedEffect(liberado) {
        if (liberado) abertura.animateTo(1f, tween(620, easing = Movimento.saida))
        recriada = false
    }
    val aberta by remember(abertura) { derivedStateOf { abertura.value >= 1f } }

    Box(Modifier.fillMaxSize()) {
        if (!liberado || !aberta) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val escala = 1f + 0.25f * abertura.value
                    scaleX = escala
                    scaleY = escala
                }
            ) { bloqueio() }
        }
        if (liberado) {
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    val t = abertura.value
                    if (t >= 1f) {
                        drawContent()
                    } else {
                        val centro = Offset(size.width / 2, size.height * 0.4f)
                        val raio = hypot(size.width / 2, size.height * 0.6f) * t
                        clipPath(Path().apply { addOval(Rect(centro, raio)) }) { this@drawWithContent.drawContent() }
                    }
                }
            ) { conteudo() }
        }
    }
}
