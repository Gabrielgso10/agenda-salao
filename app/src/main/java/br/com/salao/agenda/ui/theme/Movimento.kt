package br.com.salao.agenda.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Vocabulário de movimento do app. Tudo usa molas, que aceitam ser interrompidas no meio sem tranco.
 * O Compose respeita "Remover animações" do Android: com ela ligada, tudo vai direto ao estado final.
 */
object Movimento {
    /** Coisas que atravessam a tela: folhas, transições de aba. */
    fun <T> amplo() = spring<T>(dampingRatio = 0.86f, stiffness = 320f)

    /** Coisas pequenas e próximas do dedo: botões, seleção. */
    fun <T> agil() = spring<T>(dampingRatio = 0.72f, stiffness = 700f)

    /** Para chamar atenção, com um pouco de balanço. */
    fun <T> elastico() = spring<T>(dampingRatio = 0.48f, stiffness = 420f)

    /** Barras e números que crescem devagar. */
    fun <T> calmo() = spring<T>(dampingRatio = 0.8f, stiffness = 130f)

    val saida = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/** Encolhe de leve enquanto o dedo está em cima. */
fun Modifier.encolhe(interacao: InteractionSource, ate: Float = 0.965f): Modifier = composed {
    val pressionado by interacao.collectIsPressedAsState()
    val escala by animateFloatAsState(if (pressionado) ate else 1f, Movimento.agil(), label = "encolhe")
    graphicsLayer { scaleX = escala; scaleY = escala }
}

/**
 * Entrada em cascata de uma lista. Só vale nos primeiros instantes: itens que aparecem depois,
 * ao rolar, já surgem prontos.
 */
@Stable
class Cascata {
    internal var ativa by mutableStateOf(true)

    /** Durante a cascata quem cuida da transparência é [entrada]; somar as duas cortaria o item que ainda sobe. */
    val surgir: FiniteAnimationSpec<Float>? get() = if (ativa) null else spring(stiffness = 400f)
}

/** [pronta] fica verdadeiro quando os dados chegam; a contagem começa aí. */
@Composable
fun rememberCascata(pronta: Boolean = true): Cascata {
    val cascata = remember { Cascata() }
    LaunchedEffect(pronta) {
        if (pronta) {
            delay(650)
            cascata.ativa = false
        }
    }
    return cascata
}

fun Modifier.entrada(cascata: Cascata, indice: Int): Modifier = composed {
    val avanco = remember { Animatable(if (cascata.ativa) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (avanco.value < 1f) {
            delay(45L * indice.coerceAtMost(9))
            avanco.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 260f))
        }
    }
    graphicsLayer {
        val v = avanco.value
        alpha = (v * 1.4f).coerceIn(0f, 1f)
        translationY = (1f - v) * 44.dp.toPx()
        val escala = 0.94f + 0.06f * v
        scaleX = escala
        scaleY = escala
    }
}
