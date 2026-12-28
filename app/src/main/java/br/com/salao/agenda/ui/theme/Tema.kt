package br.com.salao.agenda.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.salao.agenda.R

/**
 * Paleta em uso. É um estado do Compose: quem lê as cores abaixo, na composição ou no desenho, se atualiza
 * sozinho quando o tema muda. Só [TemaSalao] escreve aqui.
 */
private var paletaAtual by mutableStateOf(TemaCor.EUCALIPTO.escura)

// As superfícies se destacam mais do fundo conforme chegam mais perto da pessoa.
val Fundo get() = paletaAtual.fundo
val Painel get() = paletaAtual.painel
val PainelAlto get() = paletaAtual.painelAlto
val PainelTopo get() = paletaAtual.painelTopo
val Traco get() = paletaAtual.traco

/** Cor de destaque do tema; é blush no Eucalipto, o tema original. */
val Blush get() = paletaAtual.destaque
val SobreBlush get() = paletaAtual.sobreDestaque
val Tinta get() = paletaAtual.tinta
val TintaSuave get() = paletaAtual.tintaSuave

// Cores de estado. Sempre acompanham um texto ou ícone, nunca informam sozinhas.
val Verde get() = paletaAtual.verde
val SobreVerde get() = paletaAtual.sobreVerde
val Ambar get() = paletaAtual.ambar
val Vermelho get() = paletaAtual.vermelho
val SobreVermelho get() = paletaAtual.sobreVermelho

/** Cores de esmalte: cada serviço e cada cliente fica sempre com a mesma. */
val Esmaltes get() = paletaAtual.esmaltes

fun esmalteDe(nome: String): Color = Esmaltes[Math.floorMod(nome.trim().lowercase().hashCode(), Esmaltes.size)]

/** Cor de cada serviço do catálogo, em sequência, para os primeiros oito nunca se repetirem. */
val LocalCoresServicos = staticCompositionLocalOf<Map<String, Color>> { emptyMap() }

fun esmaltePorOrdem(id: Long): Color = Esmaltes[Math.floorMod(id - 1, Esmaltes.size.toLong()).toInt()]

/** Serviço avulso, fora do catálogo, recebe uma cor tirada do próprio nome. */
@Composable
fun esmalteDoServico(nome: String): Color = LocalCoresServicos.current[nome.trim().lowercase()] ?: esmalteDe(nome)

/** Ordem fixa, conferida para daltonismo sobre [Painel]. */
private val CoresModalidade = mapOf(
    "Pix" to Color(0xFF23A48C),
    "Dinheiro" to Color(0xFFC28524),
    "Débito" to Color(0xFF5B8FE6),
    "Crédito" to Color(0xFFDE7390),
)

fun corDaModalidade(modalidade: String): Color = CoresModalidade[modalidade] ?: Color(0xFF7F62D0)

@OptIn(ExperimentalTextApi::class)
private fun familia(recurso: Int, vararg pesos: FontWeight) = FontFamily(
    pesos.map { Font(recurso, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) }
)

val FonteTitulo = familia(R.font.titulo, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
val FonteTexto = familia(R.font.texto, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/** Algarismos de mesma largura, para valores e horários não tremerem quando mudam. */
const val NUMEROS_FIXOS = "tnum"

private fun titulo(tamanho: Int, linha: Int, peso: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = FonteTitulo, fontWeight = peso, fontSize = tamanho.sp, lineHeight = linha.sp,
    letterSpacing = (-0.01 * tamanho).sp, fontFeatureSettings = NUMEROS_FIXOS,
)

private fun texto(tamanho: Int, linha: Int, peso: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FonteTexto, fontWeight = peso, fontSize = tamanho.sp, lineHeight = linha.sp,
    fontFeatureSettings = NUMEROS_FIXOS,
)

private val tipografia = Typography(
    displayLarge = titulo(44, 48, FontWeight.ExtraBold),
    displayMedium = titulo(36, 40, FontWeight.ExtraBold),
    displaySmall = titulo(30, 36),
    headlineLarge = titulo(28, 34),
    headlineMedium = titulo(26, 32),
    headlineSmall = titulo(24, 30),
    titleLarge = titulo(20, 26),
    titleMedium = titulo(17, 23, FontWeight.SemiBold),
    titleSmall = titulo(15, 20, FontWeight.SemiBold),
    bodyLarge = texto(16, 23),
    bodyMedium = texto(15, 21),
    bodySmall = texto(13, 18),
    labelLarge = texto(15, 20, FontWeight.SemiBold),
    labelMedium = texto(13, 17, FontWeight.Medium),
    labelSmall = texto(12, 15, FontWeight.Medium),
)

private val formas = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun esquema(p: Paleta) = (if (p.clara) lightColorScheme() else darkColorScheme()).copy(
    primary = p.destaque,
    onPrimary = p.sobreDestaque,
    primaryContainer = p.destaqueSuave,
    onPrimaryContainer = p.sobreDestaqueSuave,
    secondary = p.verde,
    onSecondary = p.sobreVerde,
    secondaryContainer = p.painelTopo,
    onSecondaryContainer = p.tinta,
    background = p.fundo,
    onBackground = p.tinta,
    surface = p.painel,
    onSurface = p.tinta,
    surfaceVariant = p.painelAlto,
    onSurfaceVariant = p.tintaSuave,
    surfaceContainerLowest = p.fundo,
    surfaceContainerLow = p.painel,
    surfaceContainer = p.painelAlto,
    surfaceContainerHigh = p.painelAlto,
    surfaceContainerHighest = p.painelTopo,
    outline = p.contorno,
    outlineVariant = p.traco,
    error = p.vermelho,
    onError = p.sobreVermelho,
)

@Composable
fun TemaSalao(paleta: Paleta = TemaCor.EUCALIPTO.escura, content: @Composable () -> Unit) {
    // Antes do conteúdo, para ele já ser composto com as cores novas.
    if (paletaAtual != paleta) paletaAtual = paleta
    val esquema = remember(paleta) { esquema(paleta) }
    MaterialTheme(colorScheme = esquema, typography = tipografia, shapes = formas, content = content)
}
