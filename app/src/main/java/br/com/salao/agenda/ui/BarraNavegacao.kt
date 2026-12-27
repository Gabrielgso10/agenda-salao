package br.com.salao.agenda.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Traco
import br.com.salao.agenda.ui.theme.encolhe

/** A lista se apaga antes de chegar atrás da barra. Fica abaixo do botão flutuante. */
@Composable
fun BoxScope.SombraDaBarra() {
    Box(
        Modifier.fillMaxWidth().height(170.dp).align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(0f to Fundo.copy(alpha = 0f), 0.6f to Fundo.copy(alpha = 0.94f), 1f to Fundo))
    )
}

/** [gesto] é o movimento próprio do ícone quando a aba é escolhida; recebe de 1 (impulso) até 0 (repouso). */
internal class Aba(
    val rota: String,
    val rotulo: String,
    val icone: ImageVector,
    val titulo: String = rotulo,
    val gesto: GraphicsLayerScope.(Float) -> Unit,
)

internal val ABAS = listOf(
    // O calendário pula, a nota vira, as pessoas crescem, a tesoura dá um corte e a engrenagem gira.
    Aba("agenda", "Agenda", Icons.Rounded.CalendarMonth) { translationY = -9.dp.toPx() * it; rotationZ = -10f * it },
    Aba("financeiro", "Financeiro", Icons.Rounded.Payments) { rotationY = 180f * it; cameraDistance = 12f * density },
    Aba("clientes", "Clientes", Icons.Rounded.Groups) { scaleX = 1f + 0.35f * it; scaleY = 1f + 0.35f * it },
    Aba("servicos", "Serviços", Icons.Rounded.ContentCut) { rotationZ = -55f * it },
    Aba("ajustes", "Ajustes", Icons.Rounded.Settings, titulo = "Configurações") { rotationZ = -120f * it },
)

/**
 * Barra flutuante. A marca da aba escolhida é elástica: a borda da frente corre mais que a de trás,
 * então ela estica no caminho e se recompõe ao chegar.
 */
@Composable
internal fun BarraNavegacao(rotaAtual: String?, aoEscolher: (String) -> Unit, modifier: Modifier = Modifier) {
    val vibrar = LocalHapticFeedback.current
    // Com cinco abas, letra muito ampliada cortaria os nomes. O leitor de tela não depende do tamanho.
    val densidade = LocalDensity.current.let { Density(it.density, it.fontScale.coerceAtMost(1.2f)) }
    val indice = ABAS.indexOfFirst { it.rota == rotaAtual }.coerceAtLeast(0)
    val anterior = remember { intArrayOf(indice) }
    val indoDireita = indice >= anterior[0]
    LaunchedEffect(indice) { anterior[0] = indice }
    val rapida = spring<Float>(dampingRatio = 0.78f, stiffness = 620f)
    val lenta = spring<Float>(dampingRatio = 0.74f, stiffness = 210f)
    val esquerda by animateFloatAsState(indice.toFloat(), if (indoDireita) lenta else rapida, label = "esquerda")
    val direita by animateFloatAsState(indice + 1f, if (indoDireita) rapida else lenta, label = "direita")

    Row(
        modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(PainelAlto)
            .border(1.dp, Traco, RoundedCornerShape(30.dp))
            .padding(7.dp)
            .drawBehind {
                val passo = size.width / ABAS.size
                val x = esquerda * passo
                val largura = ((direita - esquerda) * passo).coerceAtLeast(size.height * 0.6f)
                // Esticada, ela também afina um pouco.
                val aperto = ((largura / passo - 1f) * 5.dp.toPx()).coerceIn(0f, 9.dp.toPx())
                drawRoundRect(Blush, Offset(x, aperto), Size(largura, size.height - 2 * aperto), CornerRadius(23.dp.toPx()))
            }
            .selectableGroup(),
    ) {
        ABAS.forEachIndexed { i, aba ->
            val escolhida = aba.rota == rotaAtual
            val interacao = remember { MutableInteractionSource() }
            val cor by animateColorAsState(if (escolhida) SobreBlush else TintaSuave, label = "cor")
            val impulso = remember { Animatable(0f) }
            LaunchedEffect(escolhida) {
                if (escolhida) {
                    impulso.snapTo(1f)
                    impulso.animateTo(0f, spring(dampingRatio = 0.38f, stiffness = 260f))
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .encolhe(interacao, 0.9f)
                    .selectable(
                        selected = escolhida,
                        interactionSource = interacao,
                        indication = null,
                        role = Role.Tab,
                        onClick = {
                            if (i != indice || !escolhida) vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            aoEscolher(aba.rota)
                        },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    aba.icone, contentDescription = null, tint = cor,
                    modifier = Modifier.size(24.dp).graphicsLayer { aba.gesto(this, impulso.value) },
                )
                CompositionLocalProvider(LocalDensity provides densidade) {
                    Text(aba.rotulo, color = cor, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
