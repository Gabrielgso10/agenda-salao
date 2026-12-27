package br.com.salao.agenda.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.encolhe
import kotlinx.coroutines.delay

const val CHAVE_BOTAO = "botao-flutuante"

/** Ação principal da tela. Recolhe para só o ícone ao descer a lista [lista] e abre de novo ao subir. */
@Composable
fun BotaoFlutuante(
    texto: String,
    icone: ImageVector,
    onClick: () -> Unit,
    origens: Origens,
    lista: LazyListState,
    modifier: Modifier = Modifier,
) {
    var aberto by remember { mutableStateOf(true) }
    LaunchedEffect(lista) {
        var antes = 0
        snapshotFlow { lista.firstVisibleItemIndex * 10_000 + lista.firstVisibleItemScrollOffset }.collect {
            if (it > antes + 6) aberto = false else if (it < antes - 6 || it == 0) aberto = true
            antes = it
        }
    }
    val chegada = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(180)
        chegada.animateTo(1f, Movimento.elastico())
    }
    val interacao = remember { MutableInteractionSource() }
    Row(
        modifier
            // Fica logo acima da barra de abas.
            .padding(end = 18.dp, bottom = 100.dp)
            .graphicsLayer { scaleX = chegada.value; scaleY = chegada.value }
            .origem(origens, CHAVE_BOTAO)
            .encolhe(interacao, 0.92f)
            .clip(RoundedCornerShape(24.dp))
            .background(Blush)
            .clickable(interacao, ripple(color = SobreBlush), role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (!aberto) contentDescription = texto }
            .height(62.dp)
            .widthIn(min = 62.dp)
            .padding(horizontal = 19.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, tint = SobreBlush)
        AnimatedVisibility(
            aberto,
            enter = expandHorizontally(Movimento.agil()) + fadeIn(),
            exit = shrinkHorizontally(Movimento.agil()) + fadeOut(),
        ) {
            Text(texto, color = SobreBlush, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp), maxLines = 1, softWrap = false)
        }
    }
}
