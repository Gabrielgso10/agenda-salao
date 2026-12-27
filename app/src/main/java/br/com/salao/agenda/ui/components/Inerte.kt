package br.com.salao.agenda.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** Deixa visível, mas fora do alcance do leitor de tela e do teclado. Toques ficam com [barrarToques]. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.inerte(sim: Boolean) =
    focusProperties { if (sim) enter = { FocusRequester.Cancel } }
        .focusGroup()
        .then(if (sim) Modifier.clearAndSetSemantics { } else Modifier)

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
