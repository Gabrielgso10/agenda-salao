package br.com.salao.agenda.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.Painel
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.Traco
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Quanto a folha está aberta: 0 na origem, 1 no lugar. Fecha sempre com animação, uma única vez. */
@Stable
class Abertura internal constructor(private val escopo: CoroutineScope) {
    internal val avanco = Animatable(0f)
    internal var arrasto by mutableFloatStateOf(0f)
    internal var fechando = false
        private set

    /** Usa o escopo da folha: ao desistir do gesto, a corrotina dele já está cancelada e não anima mais nada. */
    internal fun voltarAoLugar() {
        if (!fechando) escopo.launch { avanco.animateTo(1f, Movimento.agil()) }
    }

    fun fechar(depois: () -> Unit) {
        if (fechando) return
        fechando = true
        escopo.launch {
            avanco.animateTo(0f, Movimento.amplo(), initialVelocity = 0f)
            depois()
        }
    }
}

@Composable
private fun rememberAbertura(): Abertura {
    val escopo = rememberCoroutineScope()
    val abertura = remember { Abertura(escopo) }
    val foco = LocalFocusManager.current
    LaunchedEffect(Unit) {
        foco.clearFocus()
        abertura.avanco.animateTo(1f, Movimento.amplo())
    }
    return abertura
}

/** O gesto de voltar encolhe a folha junto com o dedo; soltar confirma, desistir devolve ao lugar. */
@Composable
private fun VoltarFecha(abertura: Abertura, fechar: () -> Unit) {
    PredictiveBackHandler { progresso ->
        try {
            // Mexer no avanço durante a saída cancelaria a animação que remove a folha, e ela ficaria presa.
            progresso.collect { if (!abertura.fechando) abertura.avanco.snapTo(1f - it.progress * 0.16f) }
            fechar()
        } catch (e: CancellationException) {
            abertura.voltarAoLugar()
            throw e
        }
    }
}

private class Retangulo(private val altura: Float, private val raio: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(0f, 0f, size.width, altura, CornerRadius(raio)))
}

/**
 * Folha que cresce a partir do que foi tocado ([origem]) e volta para lá ao fechar.
 * Com [rolavel] falso, o conteúdo cuida da própria rolagem, como uma lista longa em LazyColumn.
 * Os botões devem fechar por [EscopoFolha.fechar], para a saída também ser animada.
 */
@Composable
fun Folha(
    titulo: String,
    aoFechar: () -> Unit,
    origem: () -> Rect? = { null },
    corOrigem: Color = Painel,
    subtitulo: String? = null,
    lateral: (@Composable () -> Unit)? = null,
    rolavel: Boolean = true,
    rodape: (@Composable ColumnScope.(fechar: () -> Unit) -> Unit)? = null,
    conteudo: @Composable ColumnScope.(fechar: () -> Unit) -> Unit,
) {
    val abertura = rememberAbertura()
    val fecharAtual by rememberUpdatedState(aoFechar)
    val fechar = remember(abertura) { { abertura.fechar { fecharAtual() } } }
    NoPalco {
        VoltarFecha(abertura, fechar)
        var tela by remember { mutableStateOf(IntSize.Zero) }
        val partida = remember { arrayOfNulls<Rect>(1) }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.62f * abertura.avanco.value.coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { fechar() } }
                .statusBarsPadding()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().imePadding().onSizeChanged { tela = it }) {
                val maxima = maxHeight - 12.dp
                val topoBarra = WindowInsets.statusBars
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .heightIn(max = maxima)
                        .graphicsLayer {
                            val t = abertura.avanco.value
                            val topo = topoBarra.getTop(this).toFloat()
                            // Coordenadas do dono da camada: descontam a barra de status.
                            val esquerda = (tela.width - size.width) / 2f
                            val fim = Rect(esquerda, tela.height - size.height, esquerda + size.width, tela.height.toFloat())
                            partida[0] = origem()?.translate(0f, -topo) ?: partida[0]
                            val inicio = partida[0]
                            if (inicio == null) {
                                translationY = (1f - t.coerceAtMost(1f)) * size.height + abertura.arrasto
                                shape = Retangulo(size.height + 64.dp.toPx(), 32.dp.toPx())
                                clip = true
                            } else {
                                val r = lerp(inicio, fim, t)
                                val escala = r.width / size.width
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = escala
                                scaleY = escala
                                translationX = r.left - fim.left
                                translationY = r.top - fim.top + abertura.arrasto
                                val raio = 24.dp.toPx() + (32.dp.toPx() - 24.dp.toPx()) * t
                                val sobra = 64.dp.toPx() * t.coerceIn(0f, 1f)
                                shape = Retangulo((r.height + sobra) / escala, raio / escala)
                                clip = true
                                alpha = (t / 0.12f).coerceIn(0f, 1f)
                            }
                        }
                        .drawBehind {
                            val cor = lerp(corOrigem, Painel, (abertura.avanco.value * 2.5f).coerceIn(0f, 1f))
                            drawRect(cor, size = Size(size.width, size.height + 64.dp.toPx()))
                        }
                        // Toques na folha não chegam ao fundo.
                        .pointerInput(Unit) { detectTapGestures { } }
                        .graphicsLayer {
                            alpha = if (partida[0] == null) 1f else ((abertura.avanco.value - 0.22f) / 0.45f).coerceIn(0f, 1f)
                        }
                        .navigationBarsPadding()
                        .semantics { paneTitle = titulo }
                ) {
                    Cabeca(titulo, subtitulo, lateral, abertura, fechar)
                    CompositionLocalProvider(LocalContentColor provides Tinta) {
                        Column(
                            Modifier
                                .weight(1f, fill = false)
                                .then(if (rolavel) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                .padding(horizontal = 20.dp)
                                .padding(bottom = if (rodape == null) 20.dp else 8.dp)
                        ) { conteudo(fechar) }
                        if (rodape != null) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp)) {
                                rodape(fechar)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Alça e título; arrastar para baixo daqui fecha. */
@Composable
private fun Cabeca(
    titulo: String,
    subtitulo: String?,
    lateral: (@Composable () -> Unit)?,
    abertura: Abertura,
    fechar: () -> Unit,
) {
    val escopo = rememberCoroutineScope()
    val densidade = LocalDensity.current
    Column(
        Modifier.draggable(
            state = rememberDraggableState { abertura.arrasto = (abertura.arrasto + it).coerceAtLeast(0f) },
            orientation = Orientation.Vertical,
            onDragStopped = { velocidade ->
                if (with(densidade) { abertura.arrasto.toDp() > 90.dp || velocidade.toDp() > 560.dp }) {
                    fechar()
                } else {
                    escopo.launch {
                        Animatable(abertura.arrasto).animateTo(0f, Movimento.agil(), velocidade) { abertura.arrasto = value }
                    }
                }
            },
        )
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp, 4.dp).background(Traco, CircleShape))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (lateral != null) {
                lateral()
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    titulo,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Tinta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitulo != null) {
                    Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = fechar) { Icon(Icons.Rounded.Close, contentDescription = "Fechar") }
        }
    }
}

/** Pergunta curta no centro da tela. [perigo] pinta a ação principal de vermelho. */
@Composable
fun Confirmacao(
    titulo: String,
    texto: String,
    acao: String,
    aoConfirmar: (fechar: () -> Unit) -> Unit,
    aoFechar: () -> Unit,
    voltar: String? = "Voltar",
    perigo: Boolean = false,
    acaoLiberada: Boolean = true,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val abertura = rememberAbertura()
    val fecharAtual by rememberUpdatedState(aoFechar)
    val fechar = remember(abertura) { { abertura.fechar { fecharAtual() } } }
    NoPalco {
        VoltarFecha(abertura, fechar)
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.66f * abertura.avanco.value.coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { fechar() } }
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = abertura.avanco.value
                        alpha = (t * 1.6f).coerceIn(0f, 1f)
                        val escala = 0.82f + 0.18f * t
                        scaleX = escala
                        scaleY = escala
                        translationY = (1f - t) * 40.dp.toPx()
                        shape = RoundedCornerShape(32.dp)
                        clip = true
                    }
                    .background(PainelAlto)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
                    .semantics { paneTitle = titulo }
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(titulo, style = MaterialTheme.typography.titleLarge, color = Tinta, modifier = Modifier.semantics { heading() })
                Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CompositionLocalProvider(LocalContentColor provides Tinta) { extra?.invoke(this) }
                Spacer(Modifier.height(4.dp))
                Botao(
                    acao,
                    onClick = { aoConfirmar(fechar) },
                    estilo = if (perigo) EstiloBotao.PERIGO else EstiloBotao.CHEIO,
                    enabled = acaoLiberada,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (voltar != null) {
                    Botao(voltar, onClick = fechar, estilo = EstiloBotao.TEXTO, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
