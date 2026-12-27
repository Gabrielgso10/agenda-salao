package br.com.salao.agenda.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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

// Eucalipto escuro com blush. As superfícies sobem em claridade conforme chegam mais perto da pessoa.
val Fundo = Color(0xFF0E1716)
val Painel = Color(0xFF172322)
val PainelAlto = Color(0xFF20302E)
val PainelTopo = Color(0xFF2B3E3B)
val Traco = Color(0xFF354A47)

val Blush = Color(0xFFFFB5C5)
val SobreBlush = Color(0xFF43101F)
val Tinta = Color(0xFFF3F7F5)
val TintaSuave = Color(0xFFA9BBB7)

// Cores de estado. Sempre acompanham um texto ou ícone, nunca informam sozinhas.
val Verde = Color(0xFF82E3B6)
val Ambar = Color(0xFFFFCB70)
val Vermelho = Color(0xFFFF8178)

/** Cores de esmalte: cada serviço e cada cliente fica sempre com a mesma. */
val Esmaltes = listOf(
    Color(0xFFFFB5C5), Color(0xFFF2976F), Color(0xFFF5C76B), Color(0xFFA9D18E),
    Color(0xFF6FD0C5), Color(0xFF8DBDF5), Color(0xFFBCA8F2), Color(0xFFE97F9E),
)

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

private val esquema = darkColorScheme(
    primary = Blush,
    onPrimary = SobreBlush,
    primaryContainer = Color(0xFF5B2A38),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = Verde,
    onSecondary = Color(0xFF07301F),
    secondaryContainer = PainelTopo,
    onSecondaryContainer = Tinta,
    background = Fundo,
    onBackground = Tinta,
    surface = Painel,
    onSurface = Tinta,
    surfaceVariant = PainelAlto,
    onSurfaceVariant = TintaSuave,
    surfaceContainerLowest = Fundo,
    surfaceContainerLow = Painel,
    surfaceContainer = PainelAlto,
    surfaceContainerHigh = PainelAlto,
    surfaceContainerHighest = PainelTopo,
    outline = Color(0xFF6F8580),
    outlineVariant = Traco,
    error = Vermelho,
    onError = Color(0xFF470B08),
)

@Composable
fun TemaSalao(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquema, typography = tipografia, shapes = formas, content = content)
}
