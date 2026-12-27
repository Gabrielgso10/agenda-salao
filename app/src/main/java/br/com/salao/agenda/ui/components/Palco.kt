package br.com.salao.agenda.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * Onde folhas e confirmações são desenhadas: por cima da tela inteira, mas na mesma janela.
 * Por ficarem na mesma janela, elas conseguem nascer do cartão tocado, e os avisos aparecem por cima delas.
 */
@Stable
class Palco internal constructor() {
    internal val camadas = mutableStateListOf<Camada>()
}

@Stable
internal class Camada(conteudo: @Composable () -> Unit) {
    var conteudo by mutableStateOf(conteudo)
}

private val LocalPalco = staticCompositionLocalOf<Palco> { error("Use ComPalco em volta da tela") }

/** [avisos] fica acima de tudo, inclusive das folhas abertas. */
@Composable
fun ComPalco(avisos: @Composable BoxScope.() -> Unit = {}, conteudo: @Composable () -> Unit) {
    val palco = remember { Palco() }
    CompositionLocalProvider(LocalPalco provides palco) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().escondidoSe(palco.camadas.isNotEmpty())) { conteudo() }
            palco.camadas.forEachIndexed { i, camada ->
                key(camada) {
                    Box(Modifier.fillMaxSize().escondidoSe(i < palco.camadas.lastIndex)) { camada.conteudo() }
                }
            }
            avisos()
        }
    }
}

/** O leitor de tela só percorre a camada de cima. */
private fun Modifier.escondidoSe(coberto: Boolean) = if (coberto) clearAndSetSemantics { } else this

@Composable
internal fun NoPalco(conteudo: @Composable () -> Unit) {
    val palco = LocalPalco.current
    val camada = remember { Camada(conteudo) }
    SideEffect { camada.conteudo = conteudo }
    DisposableEffect(palco) {
        palco.camadas += camada
        onDispose { palco.camadas -= camada }
    }
}

/** Guarda onde cada item está na tela, para a folha nascer dele e voltar para ele. */
@Stable
class Origens {
    private val posicoes = HashMap<Any, LayoutCoordinates>()

    internal fun marcar(chave: Any, onde: LayoutCoordinates) {
        posicoes[chave] = onde
    }

    /** Nulo se o item saiu da tela; a folha então sobe da borda de baixo. */
    fun de(chave: Any?): Rect? =
        posicoes[chave]?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 1f && it.height > 1f }
}

fun Modifier.origem(origens: Origens, chave: Any) = onGloballyPositioned { origens.marcar(chave, it) }
