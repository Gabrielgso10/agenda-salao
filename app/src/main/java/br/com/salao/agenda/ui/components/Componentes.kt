package br.com.salao.agenda.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.FonteTitulo
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.Painel
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.PainelTopo
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.SobreVermelho
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Traco
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.encolhe
import br.com.salao.agenda.ui.theme.esmalteDe
import kotlin.math.roundToInt

/** Com [linhas] maior que 1, aceita texto corrido e cresce junto com ele. */
@Composable
fun Campo(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    teclado: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
    erro: Boolean = false,
    linhas: Int = 1,
    ajuda: String? = null,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        label = { Text(rotulo) },
        leadingIcon = icone?.let { { Icon(it, contentDescription = null) } },
        modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
        singleLine = linhas == 1,
        minLines = linhas,
        isError = erro,
        supportingText = ajuda?.let { { Text(it) } },
        shape = RoundedCornerShape(18.dp),
        colors = coresDoCampo(),
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
    )
}

@Composable
fun coresDoCampo() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = PainelAlto,
    focusedContainerColor = PainelAlto,
    errorContainerColor = PainelAlto,
    unfocusedBorderColor = Color.Transparent,
    focusedBorderColor = Blush,
    unfocusedLeadingIconColor = TintaSuave,
    focusedLeadingIconColor = Blush,
)

enum class EstiloBotao { CHEIO, SUAVE, TEXTO, PERIGO }

/** Botão do app: encolhe ao toque e os cantos ficam mais retos enquanto o dedo está em cima. */
@Composable
fun Botao(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    estilo: EstiloBotao = EstiloBotao.CHEIO,
    icone: ImageVector? = null,
    enabled: Boolean = true,
    corTexto: Color? = null,
) {
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    val canto by animateFloatAsState(if (pressionado) 16f else 27f, Movimento.agil(), label = "canto")
    val ligado by animateFloatAsState(if (enabled) 1f else 0.42f, label = "ligado")
    val fundo = when (estilo) {
        EstiloBotao.CHEIO -> Blush
        EstiloBotao.SUAVE -> PainelTopo
        EstiloBotao.PERIGO -> Vermelho
        EstiloBotao.TEXTO -> Color.Transparent
    }
    val cor = corTexto ?: when (estilo) {
        EstiloBotao.CHEIO -> SobreBlush
        EstiloBotao.SUAVE -> Tinta
        EstiloBotao.PERIGO -> SobreVermelho
        EstiloBotao.TEXTO -> Blush
    }
    Row(
        modifier
            .encolhe(interacao)
            .graphicsLayer {
                alpha = ligado
                shape = RoundedCornerShape(canto.coerceAtLeast(0f).dp)
                clip = true
            }
            .background(fundo)
            .clickable(interacao, indication = ripple(color = cor), enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(20.dp))
        Text(texto, color = cor, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), textAlign = TextAlign.Center)
    }
}

/** Superfície padrão. Com [aoTocar], o cartão inteiro é o botão. */
@Composable
fun Cartao(
    modifier: Modifier = Modifier,
    aoTocar: (() -> Unit)? = null,
    rotuloToque: String? = null,
    cor: Color = Painel,
    margem: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interacao = remember { MutableInteractionSource() }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (aoTocar != null) Modifier.encolhe(interacao) else Modifier)
            .clip(RoundedCornerShape(24.dp))
            .background(cor)
            .then(
                if (aoTocar != null) {
                    Modifier.clickable(interacao, ripple(), onClickLabel = rotuloToque, role = Role.Button, onClick = aoTocar)
                } else Modifier
            )
            .padding(margem),
        content = content,
    )
}

/** Anotação da ficha ou do atendimento, destacada para ser lida antes de começar. */
@Composable
fun Observacao(titulo: String, texto: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(lerp(PainelAlto, Ambar, 0.10f), RoundedCornerShape(18.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.EditNote, contentDescription = null, tint = Ambar, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = MaterialTheme.typography.labelMedium, color = TintaSuave)
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = Tinta)
        }
    }
}

/** Pílula pequena de estado ou categoria, com um ponto da cor ao lado do texto. */
@Composable
fun Etiqueta(texto: String, cor: Color, modifier: Modifier = Modifier) {
    val corAnimada by animateColorAsState(cor, label = "etiqueta")
    Row(
        modifier.background(corAnimada.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(corAnimada, CircleShape))
        Text(texto, color = lerp(corAnimada, Tinta, 0.25f), style = MaterialTheme.typography.labelMedium)
    }
}

/** Foto da cliente ou, sem ela, as iniciais sobre a cor de esmalte dela. [foto] é um endereço file:// ou content://. */
@Composable
fun Avatar(nome: String, modifier: Modifier = Modifier, tamanho: Dp = 46.dp, foto: String? = null) {
    val imagem = lembrarFoto(foto)
    val cor = esmalteDe(nome)
    val iniciais = nome.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        .let { p -> listOfNotNull(p.firstOrNull(), p.drop(1).lastOrNull()) }
        .joinToString("") { it.take(1).uppercase() }
    Box(
        modifier.size(tamanho).background(cor, CircleShape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            iniciais,
            color = lerp(cor, Color.Black, 0.74f),
            style = TextStyle(fontFamily = FonteTitulo, fontWeight = FontWeight.Bold, fontSize = (tamanho.value * 0.36f).sp),
        )
        Crossfade(imagem, label = "foto") {
            if (it != null) Image(it, contentDescription = null, Modifier.size(tamanho).clip(CircleShape), contentScale = ContentScale.Crop)
        }
    }
}

/** Escolha entre poucas opções. A selecionada infla e muda de cor. */
@Composable
fun Ficha(texto: String, selecionada: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icone: ImageVector? = null, ponto: Color? = null) {
    val interacao = remember { MutableInteractionSource() }
    val fundo by animateColorAsState(if (selecionada) Blush else PainelAlto, label = "ficha")
    val cor by animateColorAsState(if (selecionada) SobreBlush else Tinta, label = "fichaTexto")
    val canto by animateFloatAsState(if (selecionada) 24f else 15f, Movimento.agil(), label = "fichaCanto")
    val escala by animateFloatAsState(if (selecionada) 1f else 0.96f, Movimento.elastico(), label = "fichaEscala")
    Row(
        modifier
            .encolhe(interacao, 0.93f)
            .graphicsLayer {
                scaleX = escala
                scaleY = escala
                shape = RoundedCornerShape(canto.coerceAtLeast(0f).dp)
                clip = true
            }
            .background(fundo)
            .clickable(interacao, ripple(), role = Role.RadioButton, onClick = onClick)
            .semantics { selected = selecionada }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(18.dp))
        if (ponto != null) {
            Box(Modifier.size(12.dp).background(ponto, CircleShape).border(BorderStroke(1.dp, Color.Black.copy(alpha = 0.25f)), CircleShape))
        }
        Text(texto, color = cor, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Texto cujos algarismos rolam ao mudar, como um contador. Alinha pela direita, para as unidades
 * continuarem no lugar quando o número ganha casas. O leitor de tela recebe o texto inteiro.
 */
@Composable
fun NumeroRolante(texto: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, cor: Color = LocalContentColor.current) {
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(texto) }.cabeNaLargura()) {
        // Só o trecho com algarismos se move; "R$" e palavras ficam parados.
        val inicio = texto.indexOfFirst { it.isDigit() }
        val fim = texto.indexOfLast { it.isDigit() } + 1
        if (inicio < 0) {
            Text(texto, style = style, color = cor)
            return@Row
        }
        if (inicio > 0) Text(texto.substring(0, inicio), style = style, color = cor, softWrap = false)
        for (i in inicio until fim) {
            val c = texto[i]
            val lugar = fim - i
            key(lugar) {
                AnimatedContent(
                    c,
                    transitionSpec = {
                        val sobe = targetState > initialState
                        val sentido = if (sobe) 1 else -1
                        (slideInVertically(Movimento.amplo()) { it * sentido } + fadeIn()) togetherWith
                            (slideOutVertically(Movimento.amplo()) { -it * sentido } + fadeOut()) using SizeTransform(clip = false)
                    },
                    label = "algarismo",
                ) { Text(it.toString(), style = style, color = cor, softWrap = false) }
            }
        }
        if (fim < texto.length) Text(texto.substring(fim), style = style, color = cor, softWrap = false)
    }
}

/** Se o conteúdo for mais largo que o espaço, encolhe por igual. Um valor em reais nunca pode aparecer cortado. */
private fun Modifier.cabeNaLargura() = layout { medivel, limites ->
    val item = medivel.measure(limites.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val escala = if (limites.hasBoundedWidth && item.width > limites.maxWidth) limites.maxWidth / item.width.toFloat() else 1f
    val largura = (item.width * escala).roundToInt().coerceAtLeast(limites.minWidth)
    layout(largura, item.height) {
        item.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = escala
            scaleY = escala
        }
    }
}

/** Barra fina que cresce até [fracao]. */
@Composable
fun BarraProgresso(fracao: Float, cor: Color, modifier: Modifier = Modifier, altura: Dp = 8.dp, trilho: Color = Traco) {
    // Começa do zero na primeira vez que aparece.
    val avanco = remember { Animatable(0f) }
    LaunchedEffect(fracao) { avanco.animateTo(fracao.coerceIn(0f, 1f), Movimento.calmo()) }
    Canvas(modifier.fillMaxWidth().heightIn(min = altura, max = altura)) {
        val raio = CornerRadius(size.height / 2)
        drawRoundRect(trilho, cornerRadius = raio)
        val largura = size.width * avanco.value.coerceIn(0f, 1f)
        if (largura > 0.5f) {
            drawRoundRect(cor, size = Size(largura.coerceAtLeast(size.height), size.height), cornerRadius = raio)
        }
    }
}

@Composable
fun TituloSecao(texto: String, modifier: Modifier = Modifier) {
    Text(texto, style = MaterialTheme.typography.titleLarge, color = Tinta, modifier = modifier.padding(top = 20.dp, bottom = 10.dp))
}

@Composable
fun Vazio(titulo: String, texto: String, desenho: Desenho, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ilustracao(desenho, Modifier.size(150.dp))
        Text(titulo, style = MaterialTheme.typography.titleLarge, color = Tinta, textAlign = TextAlign.Center)
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = TintaSuave, textAlign = TextAlign.Center)
    }
}
