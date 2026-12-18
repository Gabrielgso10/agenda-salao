package br.com.salao.agenda.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fundo = Color(0xFF11141D)
val Painel = Color(0xFF252B3A)
val Verde = Color(0xFF7CF0AC)
val Vermelho = Color(0xFFFF5B83)
val Azul = Color(0xFF9BBCFF)

private val esquema = darkColorScheme(
    primary = Azul,
    onPrimary = Color(0xFF0B1A33),
    secondaryContainer = Color(0xFF4B5470),
    onSecondaryContainer = Color.White,
    background = Fundo,
    onBackground = Color.White,
    surface = Painel,
    onSurface = Color.White,
    surfaceContainer = Painel,
    surfaceContainerHigh = Painel,
    error = Vermelho,
)

@Composable
fun TemaSalao(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquema, content = content)
}
