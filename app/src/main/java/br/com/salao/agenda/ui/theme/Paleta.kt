package br.com.salao.agenda.ui.theme

import androidx.annotation.StyleRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import br.com.salao.agenda.R

/**
 * Todas as cores que mudam com o tema. As superfícies vão de [fundo] a [painelTopo], da mais distante à mais
 * próxima da pessoa. Todo texto tem contraste de pelo menos 4,5 sobre qualquer uma delas, e o [contorno] dos
 * controles, de pelo menos 3 (PaletaTest).
 */
@Immutable
data class Paleta(
    val clara: Boolean,
    val fundo: Color,
    val painel: Color,
    val painelAlto: Color,
    val painelTopo: Color,
    val traco: Color,
    val contorno: Color,
    val destaque: Color,
    val sobreDestaque: Color,
    val destaqueSuave: Color,
    val sobreDestaqueSuave: Color,
    val tinta: Color,
    val tintaSuave: Color,
) {
    val verde = if (clara) Color(0xFF0B6B45) else Color(0xFF82E3B6)
    val sobreVerde = if (clara) Color.White else Color(0xFF07301F)
    val ambar = if (clara) Color(0xFF7E4F00) else Color(0xFFFFCB70)
    val vermelho = if (clara) Color(0xFFB3231A) else Color(0xFFFF8178)
    val sobreVermelho = if (clara) Color.White else Color(0xFF3D0805)
    val esmaltes get() = if (clara) EsmaltesClaros else EsmaltesEscuros
}

private val EsmaltesEscuros = listOf(
    Color(0xFFFFB5C5), Color(0xFFF2976F), Color(0xFFF5C76B), Color(0xFFA9D18E),
    Color(0xFF6FD0C5), Color(0xFF8DBDF5), Color(0xFFBCA8F2), Color(0xFFE97F9E),
)

/** As mesmas oito cores, na mesma ordem, mais fechadas para aparecerem sobre branco. */
private val EsmaltesClaros = listOf(
    Color(0xFFDC6881), Color(0xFFD47449), Color(0xFFB3862A), Color(0xFF649B3F),
    Color(0xFF409C91), Color(0xFF5490D7), Color(0xFF977DDE), Color(0xFFCC486F),
)

/**
 * Temas de cores que a pessoa escolhe em Configurações, cada um com versão escura e clara.
 * O nome da constante fica salvo no celular: não renomeie. As aberturas ([aberturaEscura] e [aberturaClara])
 * pintam a tela que o Android mostra antes de o app desenhar.
 */
enum class TemaCor(
    val rotulo: String,
    val escura: Paleta,
    val clara: Paleta,
    @StyleRes val aberturaEscura: Int,
    @StyleRes val aberturaClara: Int,
) {
    EUCALIPTO(
        "Eucalipto",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF0E1716), painel = Color(0xFF172322), painelAlto = Color(0xFF20302E), painelTopo = Color(0xFF2B3E3B),
            traco = Color(0xFF354A47), contorno = Color(0xFF768D88),
            destaque = Color(0xFFFFB5C5), sobreDestaque = Color(0xFF43101F),
            destaqueSuave = Color(0xFF5B2A38), sobreDestaqueSuave = Color(0xFFFFD9E1),
            tinta = Color(0xFFF3F7F5), tintaSuave = Color(0xFFA9BBB7),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFECF7F5), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFE2F1ED), painelTopo = Color(0xFFD0E5E0),
            traco = Color(0xFFC2D6D1), contorno = Color(0xFF6C7F7B),
            destaque = Color(0xFFA53458), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFFED0D9), sobreDestaqueSuave = Color(0xFF561A2D),
            tinta = Color(0xFF11221E), tintaSuave = Color(0xFF475C57),
        ),
        aberturaEscura = R.style.Abertura_EucaliptoEscuro,
        aberturaClara = R.style.Abertura_EucaliptoClaro,
    ),
    ROSE(
        "Rosé",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF1C1012), painel = Color(0xFF2B1B1F), painelAlto = Color(0xFF3A262A), painelTopo = Color(0xFF4A3438),
            traco = Color(0xFF563F44), contorno = Color(0xFF998287),
            destaque = Color(0xFFFAA2A8), sobreDestaque = Color(0xFF3E0E16),
            destaqueSuave = Color(0xFF5E2B30), sobreDestaqueSuave = Color(0xFFFCD7D8),
            tinta = Color(0xFFFAF4F5), tintaSuave = Color(0xFFC4B0B4),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFFCF1F3), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFF8E8EB), painelTopo = Color(0xFFEEDADD),
            traco = Color(0xFFDFCBCF), contorno = Color(0xFF897578),
            destaque = Color(0xFFAA374F), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFFFD0D5), sobreDestaqueSuave = Color(0xFF571A26),
            tinta = Color(0xFF28191C), tintaSuave = Color(0xFF645155),
        ),
        aberturaEscura = R.style.Abertura_RoseEscuro,
        aberturaClara = R.style.Abertura_RoseClaro,
    ),
    ORQUIDEA(
        "Orquídea",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF1A101A), painel = Color(0xFF281B29), painelAlto = Color(0xFF362637), painelTopo = Color(0xFF453346),
            traco = Color(0xFF523F52), contorno = Color(0xFF938194),
            destaque = Color(0xFFEE9DE7), sobreDestaque = Color(0xFF361033),
            destaqueSuave = Color(0xFF542C51), sobreDestaqueSuave = Color(0xFFF7D5F3),
            tinta = Color(0xFFF9F4F9), tintaSuave = Color(0xFFC0B0C0),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFFAF1FA), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFF4E9F4), painelTopo = Color(0xFFE9DAEA),
            traco = Color(0xFFDACBDB), contorno = Color(0xFF837584),
            destaque = Color(0xFF9A2A95), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFF8CFF3), sobreDestaqueSuave = Color(0xFF51164E),
            tinta = Color(0xFF251A25), tintaSuave = Color(0xFF605160),
        ),
        aberturaEscura = R.style.Abertura_OrquideaEscuro,
        aberturaClara = R.style.Abertura_OrquideaClaro,
    ),
    LAVANDA(
        "Lavanda",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF14121E), painel = Color(0xFF211E2F), painelAlto = Color(0xFF2D293E), painelTopo = Color(0xFF3B374E),
            traco = Color(0xFF47435A), contorno = Color(0xFF89859D),
            destaque = Color(0xFFC5B0F9), sobreDestaque = Color(0xFF261840),
            destaqueSuave = Color(0xFF41345F), sobreDestaqueSuave = Color(0xFFE4DCFB),
            tinta = Color(0xFFF6F5FB), tintaSuave = Color(0xFFB6B3C7),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFF4F3FD), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFEDEBF9), painelTopo = Color(0xFFDFDDF0),
            traco = Color(0xFFD1CEE2), contorno = Color(0xFF7B788C),
            destaque = Color(0xFF6646B7), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFDED8FF), sobreDestaqueSuave = Color(0xFF352561),
            tinta = Color(0xFF1E1C2A), tintaSuave = Color(0xFF575467),
        ),
        aberturaEscura = R.style.Abertura_LavandaEscuro,
        aberturaClara = R.style.Abertura_LavandaClaro,
    ),
    OCEANO(
        "Oceano",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF0A151F), painel = Color(0xFF14222F), painelAlto = Color(0xFF1D2E3E), painelTopo = Color(0xFF2A3C4F),
            traco = Color(0xFF35485B), contorno = Color(0xFF788B9D),
            destaque = Color(0xFF85CEF9), sobreDestaque = Color(0xFF002538),
            destaqueSuave = Color(0xFF10425B), sobreDestaqueSuave = Color(0xFFCAE6F7),
            tinta = Color(0xFFF2F6FB), tintaSuave = Color(0xFFA8B8C8),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFEEF5FC), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFE4EEF8), painelTopo = Color(0xFFD4E1EE),
            traco = Color(0xFFC6D3E0), contorno = Color(0xFF6F7C88),
            destaque = Color(0xFF0E629A), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFC9E2F8), sobreDestaqueSuave = Color(0xFF0D3653),
            tinta = Color(0xFF151F29), tintaSuave = Color(0xFF4B5865),
        ),
        aberturaEscura = R.style.Abertura_OceanoEscuro,
        aberturaClara = R.style.Abertura_OceanoClaro,
    ),
    CORAL(
        "Coral",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF19120E), painel = Color(0xFF281E19), painelAlto = Color(0xFF362924), painelTopo = Color(0xFF453731),
            traco = Color(0xFF51433C), contorno = Color(0xFF94857F),
            destaque = Color(0xFFFF9E7C), sobreDestaque = Color(0xFF3F0F00),
            destaqueSuave = Color(0xFF5F2C1A), sobreDestaqueSuave = Color(0xFFFFD7CA),
            tinta = Color(0xFFF9F5F3), tintaSuave = Color(0xFFBFB3AD),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFFCF2EE), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFF7EAE4), painelTopo = Color(0xFFF2E2DB),
            traco = Color(0xFFDFCDC5), contorno = Color(0xFF8C7B74),
            destaque = Color(0xFFA93F1C), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFFED3C5), sobreDestaqueSuave = Color(0xFF571E0B),
            tinta = Color(0xFF281B15), tintaSuave = Color(0xFF64524B),
        ),
        aberturaEscura = R.style.Abertura_CoralEscuro,
        aberturaClara = R.style.Abertura_CoralClaro,
    ),
    DOURADO(
        "Dourado",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF080706), painel = Color(0xFF141310), painelAlto = Color(0xFF201E1A), painelTopo = Color(0xFF2D2B27),
            traco = Color(0xFF383632), contorno = Color(0xFF82807B),
            destaque = Color(0xFFEAC578), sobreDestaque = Color(0xFF2E1F00),
            destaqueSuave = Color(0xFF4F3900), sobreDestaqueSuave = Color(0xFFEEE0C2),
            tinta = Color(0xFFF6F6F5), tintaSuave = Color(0xFFB7B5B2),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFF8F4EC), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFF2ECE0), painelTopo = Color(0xFFE7DFCF),
            traco = Color(0xFFD8D0C1), contorno = Color(0xFF827A6C),
            destaque = Color(0xFF7E5912), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFEADCC6), sobreDestaqueSuave = Color(0xFF432F0C),
            tinta = Color(0xFF231D11), tintaSuave = Color(0xFF5D5646),
        ),
        aberturaEscura = R.style.Abertura_DouradoEscuro,
        aberturaClara = R.style.Abertura_DouradoClaro,
    ),
    GRAFITE(
        "Grafite",
        escura = Paleta(
            clara = false,
            fundo = Color(0xFF0D0E10), painel = Color(0xFF191B1C), painelAlto = Color(0xFF252629), painelTopo = Color(0xFF333437),
            traco = Color(0xFF3E4042), contorno = Color(0xFF808284),
            destaque = Color(0xFFE6E8EA), sobreDestaque = Color(0xFF212223),
            destaqueSuave = Color(0xFF3C3D3F), sobreDestaqueSuave = Color(0xFFE0E1E2),
            tinta = Color(0xFFF5F6F6), tintaSuave = Color(0xFFB4B6B8),
        ),
        clara = Paleta(
            clara = true,
            fundo = Color(0xFFF3F4F6), painel = Color(0xFFFFFFFF), painelAlto = Color(0xFFEBEDF0), painelTopo = Color(0xFFDDE0E3),
            traco = Color(0xFFCFD1D5), contorno = Color(0xFF787A7E),
            destaque = Color(0xFF32363B), sobreDestaque = Color(0xFFFFFFFF),
            destaqueSuave = Color(0xFFDDDEE0), sobreDestaqueSuave = Color(0xFF313336),
            tinta = Color(0xFF1C1E21), tintaSuave = Color(0xFF54575A),
        ),
        aberturaEscura = R.style.Abertura_GrafiteEscuro,
        aberturaClara = R.style.Abertura_GrafiteClaro,
    ),
    ;

    fun paleta(clara: Boolean) = if (clara) this.clara else escura
    fun abertura(clara: Boolean) = if (clara) aberturaClara else aberturaEscura
}
