package br.com.salao.agenda.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics

/** Deixa visível, mas fora do alcance do leitor de tela e do teclado. Toques ficam com [barrarToques]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.inerte(sim: Boolean): Modifier {
    val foco = LocalFocusManager.current
    var temFoco by remember { mutableStateOf(false) }
    // Impedir a entrada não tira o foco de quem já o tinha. O efeito roda com a entrada já barrada:
    // antes disso, o Android devolveria o foco ao mesmo item.
    LaunchedEffect(sim) { if (sim && temFoco) foco.clearFocus() }
    return onFocusChanged { temFoco = it.hasFocus }
        .focusProperties { if (sim) enter = { FocusRequester.Cancel } }
        .focusGroup()
        .then(if (sim) Modifier.clearAndSetSemantics { } else Modifier)
}

/** Consome, antes dos filhos, os toques nos pontos em que [barrar] é verdadeiro. */
internal fun Modifier.barrarToques(barrar: PointerInputScope.(Offset) -> Boolean) = pointerInput(barrar) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                if (this@pointerInput.barrar(it.position)) it.consume()
            }
        }
    }
}
