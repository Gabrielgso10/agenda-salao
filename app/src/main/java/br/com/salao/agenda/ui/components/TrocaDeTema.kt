package br.com.salao.agenda.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Troca de tema que se abre em círculo a partir da cor tocada. Uma foto da tela antiga fica por cima e o
 * círculo a recorta, revelando o app já com as cores novas. A foto só existe na memória e some com o app
 * quando ele é bloqueado. Se não der para fotografar, a troca é imediata.
 */
@Stable
class TrocaDeTema internal constructor(
    private val escopo: CoroutineScope,
    internal val camada: GraphicsLayer,
    private val revelar: suspend (GraphicsLayer) -> ImageBitmap = { it.toImageBitmap() },
) {
    internal var gravar by mutableStateOf(false)
    internal var foto by mutableStateOf<ImageBitmap?>(null)
    internal val avanco = Animatable(0f)
    internal var centro = Offset.Zero
    private var trabalho: Job? = null

    fun trocar(de: Offset?, aplicar: () -> Unit) {
        trabalho?.cancel()
        foto = null
        trabalho = escopo.launch {
            val tirada = if (de == null) null else fotografar()
            if (tirada == null) {
                aplicar()
                return@launch
            }
            try {
                avanco.snapTo(0f)
                centro = de!!
                foto = tirada
                aplicar()
                withFrameNanos { }
                avanco.animateTo(1f, tween(720, easing = FastOutSlowInEasing))
            } finally {
                if (foto === tirada) foto = null
            }
        }
    }

    private suspend fun fotografar(): ImageBitmap? = try {
        withTimeoutOrNull(400) {
            gravar = true
            // O primeiro quadro percebe o pedido; no segundo a gravação já foi desenhada.
            repeat(2) { withFrameNanos { } }
            revelar(camada)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    } finally {
        gravar = false
    }
}

@Composable
fun rememberTrocaDeTema(): TrocaDeTema {
    val escopo = rememberCoroutineScope()
    val camada = rememberGraphicsLayer()
    return remember { TrocaDeTema(escopo, camada) }
}

/** Vai na raiz da tela, antes do fundo. */
fun Modifier.revelarTema(troca: TrocaDeTema) = drawWithContent {
    // Grava à parte, sem desenhar a camada na tela: uma tela em software não aceitaria.
    if (troca.gravar) troca.camada.record { this@drawWithContent.drawContent() }
    drawContent()
    troca.foto?.let { foto ->
        val furo = Path().apply { addOval(circulo(troca.centro, size, troca.avanco.value)) }
        clipPath(furo, ClipOp.Difference) { drawImage(foto) }
    }
}

/** Em t = 1 alcança o canto mais distante. */
private fun circulo(centro: Offset, tela: Size, t: Float) =
    Rect(centro, hypot(max(centro.x, tela.width - centro.x), max(centro.y, tela.height - centro.y)) * t)
