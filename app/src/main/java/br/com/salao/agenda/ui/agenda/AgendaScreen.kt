package br.com.salao.agenda.ui.agenda

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.backup.EstadoBackup
import br.com.salao.agenda.backup.avisoDeBackup
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.data.StatusAgendamento
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.RegraNegocioException
import br.com.salao.agenda.ui.FOLGA_DA_BARRA
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.SombraDaBarra
import br.com.salao.agenda.ui.components.BotaoFlutuante
import br.com.salao.agenda.ui.components.CHAVE_BOTAO
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Desenho
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.NumeroRolante
import br.com.salao.agenda.ui.components.Origens
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.components.origem
import br.com.salao.agenda.ui.components.rememberVolta
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.pedido.lembrarPedido
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Traco
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.encolhe
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.esmalteDoServico
import br.com.salao.agenda.ui.theme.rememberCascata
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
val FORMATO_DIA: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, dd 'de' MMM yyyy", PT_BR)
private val DIA_E_MES = DateTimeFormatter.ofPattern("d 'de' MMMM", PT_BR)
private val DIA_COMPLETO = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", PT_BR)
val MODALIDADES = listOf("Pix", "Dinheiro", "Débito", "Crédito", "Outros")

/** Domingo de referência: as páginas de dias e semanas contam a partir dele. */
private val DOMINGO_ZERO: LocalDate = LocalDate.of(1899, 12, 31)
// Mesmo intervalo do DatePicker Material. A primeira semana começa no domingo anterior.
private val PRIMEIRO = LocalDate.of(1900, 1, 1)
private val DIAS = ChronoUnit.DAYS.between(DOMINGO_ZERO, LocalDate.of(2101, 1, 1)).toInt()
private val SEMANAS = (DIAS + 6) / 7

private fun paginaDoDia(dia: LocalDate) = ChronoUnit.DAYS.between(DOMINGO_ZERO, dia).toInt().coerceIn(1, DIAS - 1)

/**
 * Pager que segue [pagina] e avisa quando a pessoa o arrasta. Só o arrasto do dedo muda o dia: assim
 * uma animação em andamento nunca desfaz a escolha feita por botão.
 */
@Composable
private fun rememberPagerLigado(pagina: Int, total: Int, aoArrastar: (Int) -> Unit): PagerState {
    val pager = rememberPagerState(initialPage = pagina) { total }
    val paginaAtual by rememberUpdatedState(pagina)
    val avisar by rememberUpdatedState(aoArrastar)
    LaunchedEffect(pagina) {
        if (kotlin.math.abs(pager.currentPage - pagina) > 1) {
            pager.scrollToPage(pagina)
        } else if (pager.currentPage != pagina || pager.currentPageOffsetFraction != 0f) {
            pager.animateScrollToPage(pagina)
        }
    }
    LaunchedEffect(pager) {
        var arrastou = false
        launch { pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) arrastou = true } }
        snapshotFlow { pager.isScrollInProgress }.collect { rolando ->
            if (!rolando && arrastou) {
                arrastou = false
                if (pager.currentPage != paginaAtual) avisar(pager.currentPage)
            }
        }
    }
    return pager
}

/** Com [backup], avisa no alto da tela quando a agenda está há dias sem cópia. */
@Composable
fun AgendaScreen(vm: SalaoViewModel, backup: EstadoBackup? = null, aoAbrirBackup: () -> Unit = {}) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val servicos by vm.servicos.collectAsStateWithLifecycle()
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    var diaIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val dia = LocalDate.parse(diaIso)
    val agora by rememberAgora()
    val hoje = agora.toLocalDate()
    var novo by rememberSaveable { mutableStateOf(false) }
    /** Espaço livre tocado: linha, minuto de início e fim. Null quando o agendamento vem do botão. */
    var vagaChave by rememberSaveable { mutableStateOf<String?>(null) }
    var vagaInicio by rememberSaveable { mutableStateOf<Int?>(null) }
    var vagaFim by rememberSaveable { mutableStateOf<Int?>(null) }
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }
    val origens = remember { Origens() }
    val vibrar = LocalHapticFeedback.current

    val porDia = remember(pedidos) {
        pedidos.filter { it.status == StatusAgendamento.ATIVO }.groupBy { it.data }.mapValues { (_, l) -> l.sortedBy { it.hora } }
    }
    val aviso = backup?.let { b ->
        val primeira = remember(clientes) { clientes.minOfOrNull { it.cadastradoEm } }
        avisoDeBackup(b.ultimoBackup, primeira, agora)
    }
    var avisoAdiadoEm by rememberSaveable { mutableStateOf<String?>(null) }

    // Veio de um toque no lembrete: mostra o dia e abre o atendimento.
    val destino by vm.destino.collectAsStateWithLifecycle()
    LaunchedEffect(destino) {
        val alvo = destino as? SalaoViewModel.Destino.Atendimento ?: return@LaunchedEffect
        diaIso = alvo.data
        abertoId = alvo.id
        vm.destinoAberto(alvo)
    }

    fun irPara(novoDia: LocalDate) {
        val limitado = DOMINGO_ZERO.plusDays(paginaDoDia(novoDia).toLong())
        if (limitado == dia) return
        diaIso = limitado.toString()
        vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val lista = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AvisoBackupParado(aviso.takeIf { avisoAdiadoEm != hoje.toString() }, aoAbrirBackup) { avisoAdiadoEm = hoje.toString() }
            CabecaDoDia(dia, hoje, porDia, ::irPara)
            Semana(dia, hoje, porDia, ::irPara)
            ResumoDoDia(porDia[diaIso].orEmpty())
            val pager = rememberPagerLigado(paginaDoDia(dia) - 1, DIAS - 1) { irPara(PRIMEIRO.plusDays(it.toLong())) }
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { pagina ->
                val data = PRIMEIRO.plusDays(pagina.toLong())
                LinhaDoTempo(
                    doDia = porDia[data.toString()].orEmpty(),
                    minutoAtual = if (data == hoje) agora.hour * 60 + agora.minute else null,
                    passado = data < hoje,
                    lista = if (data == dia) lista else rememberLazyListState(),
                    origens = origens,
                    aoAbrir = { abertoId = it },
                    aoAgendar = { chave, inicio, fim -> vagaChave = chave; vagaInicio = inicio; vagaFim = fim; novo = true },
                )
            }
        }
        SombraDaBarra()
        BotaoFlutuante(
            "Agendar", Icons.Rounded.Add, onClick = { vagaChave = null; vagaInicio = null; vagaFim = null; novo = true }, origens = origens, lista = lista,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding(),
        )
    }

    if (novo) {
        val inicio = vagaInicio
        val cabe = inicio?.let { (vagaFim ?: FIM_DO_DIA) - it } ?: DURACAO_PADRAO
        AgendamentoDialog(
            vm, clientes, servicos, diaIso, pedido = null,
            origem = { origens.de(vagaChave ?: CHAVE_BOTAO) },
            horaInicial = inicio?.let(::comoHora) ?: "",
            duracaoInicial = minOf(DURACAO_PADRAO, cabe),
            aoFechar = { novo = false },
        )
    }

    lembrarPedido(pedidos, abertoId)?.let { p ->
        // Um lembrete pode trocar o pedido com a folha aberta: cada um tem o próprio estado.
        key(p.id) {
            PedidoDialog(vm, p, aoEditar = { editandoId = p.id }, origem = { origens.de(p.id) }, aoFechar = { abertoId = null })
        }
    }

    lembrarPedido(pedidos, editandoId)?.let { p ->
        AgendamentoDialog(vm, clientes, servicos, p.data, pedido = p, aoFechar = { editandoId = null })
    }
}

/** Hora atual, atualizada na virada de cada minuto. */
@Composable
private fun rememberAgora() = produceState(LocalDateTime.now()) {
    while (true) {
        delay(60_000L - System.currentTimeMillis() % 60_000L)
        value = LocalDateTime.now()
    }
}

@Composable
private fun CabecaDoDia(dia: LocalDate, hoje: LocalDate, porDia: Map<String, List<PedidoResumo>>, irPara: (LocalDate) -> Unit) {
    var calendario by rememberSaveable { mutableStateOf(false) }
    if (calendario) {
        Calendario(dia, porDia, irPara) { calendario = false }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            dia,
            modifier = Modifier.weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Abrir calendário") { calendario = true }
                .semantics { contentDescription = "Calendário, ${dia.format(DIA_COMPLETO)}" },
            transitionSpec = {
                val sentido = if (targetState > initialState) 1 else -1
                (slideInVertically(Movimento.amplo()) { sentido * it / 2 } + fadeIn()) togetherWith
                    (slideOutVertically(Movimento.amplo()) { -sentido * it / 2 } + fadeOut()) using SizeTransform(clip = false)
            },
            label = "dia",
        ) { d ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DateRange, null, Modifier.size(18.dp), tint = Blush)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when (ChronoUnit.DAYS.between(hoje, d)) {
                            0L -> "Hoje"
                            1L -> "Amanhã"
                            -1L -> "Ontem"
                            else -> d.dayOfWeek.getDisplayName(TextStyle.FULL, PT_BR).replaceFirstChar { it.uppercase() }
                        } + if (d.year != hoje.year) " · ${d.year}" else "",
                        style = MaterialTheme.typography.labelLarge, color = Blush,
                    )
                }
                Text(d.format(DIA_E_MES), style = MaterialTheme.typography.titleLarge)

            }
        }
        AnimatedVisibility(
            dia != hoje,
            enter = expandHorizontally(Movimento.amplo()) + scaleIn(Movimento.elastico()) + fadeIn(),
            exit = shrinkHorizontally(Movimento.amplo()) + scaleOut() + fadeOut(),
        ) {
            Botao("Hoje", onClick = { irPara(hoje) }, estilo = EstiloBotao.TEXTO, modifier = Modifier.semantics { contentDescription = "Voltar para hoje" })
        }
        IconButton(onClick = { irPara(dia.minusDays(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Dia anterior")
        }
        IconButton(onClick = { irPara(dia.plusDays(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo dia")
        }
    }
}

@Composable
private fun Semana(dia: LocalDate, hoje: LocalDate, porDia: Map<String, List<PedidoResumo>>, irPara: (LocalDate) -> Unit) {
    val pagina = paginaDoDia(dia)
    val coluna = pagina % 7
    val pager = rememberPagerLigado(pagina / 7, SEMANAS) { irPara(DOMINGO_ZERO.plusDays(it * 7L + coluna)) }
    val marca by animateFloatAsState(coluna.toFloat(), Movimento.agil(), label = "marca")
    HorizontalPager(pager, Modifier.fillMaxWidth().padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp), pageSpacing = 14.dp) { semana ->
        val inicio = DOMINGO_ZERO.plusDays(semana * 7L)
        val temEscolhido = semana == pagina / 7
        // Ao trocar de semana, a marca cresce no lugar novo em vez de atravessar a tela.
        val presenca by animateFloatAsState(if (temEscolhido) 1f else 0f, Movimento.agil(), label = "presenca")
        Row(
            Modifier.fillMaxWidth().drawBehind {
                if (presenca <= 0.01f) return@drawBehind
                val celula = size.width / 7
                val largura = (celula - 6.dp.toPx()) * presenca
                val altura = size.height * presenca
                drawRoundRect(
                    Blush,
                    Offset((marca + 0.5f) * celula - largura / 2, (size.height - altura) / 2),
                    Size(largura, altura),
                    CornerRadius(20.dp.toPx()),
                    alpha = presenca.coerceIn(0f, 1f),
                )
            }
        ) {
            repeat(7) { i ->
                val d = inicio.plusDays(i.toLong())
                CelulaDia(d, d == dia, d == hoje, porDia[d.toString()].orEmpty(), Modifier.weight(1f)) { irPara(d) }
            }
        }
    }
}

@Composable
private fun CelulaDia(d: LocalDate, escolhido: Boolean, hoje: Boolean, doDia: List<PedidoResumo>, modifier: Modifier, aoTocar: () -> Unit) {
    val interacao = remember { MutableInteractionSource() }
    val realce by animateFloatAsState(if (escolhido) 1f else 0f, Movimento.agil(), label = "realce")
    val cor = lerp(if (hoje) Blush else Tinta, SobreBlush, realce.coerceIn(0f, 1f))
    val descricao = buildString {
        append(d.format(DIA_COMPLETO))
        append(if (doDia.isEmpty()) ", livre" else ", ${contagem(doDia.size)}")
    }
    Column(
        modifier
            .encolhe(interacao, 0.88f)
            .clickable(interacao, indication = null, onClick = aoTocar)
            .clearAndSetSemantics {
                contentDescription = descricao
                selected = escolhido
                role = Role.Tab
                onClick { aoTocar(); true }
            }
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, PT_BR).take(3),
            style = MaterialTheme.typography.labelSmall,
            color = lerp(TintaSuave, SobreBlush, realce.coerceIn(0f, 1f)),
        )
        Text(
            "${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = cor,
            modifier = Modifier.graphicsLayer { val e = 1f + 0.08f * realce; scaleX = e; scaleY = e },
        )
        // Um ponto por atendimento, na cor do serviço, até três.
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            doDia.take(3).forEach { p ->
                val corPonto = lerp(esmalteDoServico(p.servico), SobreBlush, realce.coerceIn(0f, 1f))
                Canvas(Modifier.size(5.dp)) { drawCircle(corPonto) }
            }
        }
    }
}

private fun contagem(n: Int) = if (n == 1) "1 atendimento" else "$n atendimentos"

/** Some sozinho quando uma cópia nova é enviada. [aoAdiar] esconde até amanhã. */
@Composable
private fun AvisoBackupParado(texto: String?, aoAbrir: () -> Unit, aoAdiar: () -> Unit) {
    // Guarda o texto para o cartão ainda ter conteúdo enquanto se fecha.
    val ultimo = remember { arrayOfNulls<String>(1) }
    if (texto != null) ultimo[0] = texto
    AnimatedVisibility(
        texto != null,
        enter = expandVertically(Movimento.amplo()) + fadeIn(),
        exit = shrinkVertically(Movimento.amplo()) + fadeOut(),
    ) {
        Cartao(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), cor = lerp(PainelAlto, Ambar, 0.10f), margem = 0.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(onClickLabel = "Abrir o backup", role = Role.Button, onClick = aoAbrir)
                        .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Ambar)
                    Column(Modifier.weight(1f)) {
                        Text(ultimo[0].orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Text("Fazer backup", style = MaterialTheme.typography.labelLarge, color = Blush)
                    }
                }
                IconButton(onClick = aoAdiar) { Icon(Icons.Rounded.Close, contentDescription = "Lembrar do backup amanhã", tint = TintaSuave) }
            }
        }
    }
}

/** Quanto do dia já entrou no caixa. Os números rolam ao trocar de dia. */
@Composable
private fun ResumoDoDia(doDia: List<PedidoResumo>) {
    val total = doDia.sumOf { it.valorCentavos }
    val recebido = doDia.sumOf { it.recebido }
    val fracao by animateFloatAsState(
        if (total == 0L) 0f else (recebido.toDouble() / total).toFloat().coerceIn(0f, 1f), Movimento.calmo(), label = "recebido",
    )
    Cartao(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 6.dp), margem = 16.dp, cor = PainelAlto) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Com letra grande, o espaço do anel fica para o texto.
            if (LocalDensity.current.fontScale <= 1.3f) {
                Canvas(Modifier.size(50.dp)) {
                    val traco = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                    val margem = traco.width / 2
                    val area = Size(size.width - traco.width, size.height - traco.width)
                    drawArc(Traco, 0f, 360f, false, Offset(margem, margem), area, style = traco)
                    if (fracao > 0.005f) drawArc(Verde, -90f, 360f * fracao, false, Offset(margem, margem), area, style = traco)
                }
            }
            Column(Modifier.weight(1f)) {
                NumeroRolante(contagem(doDia.size), style = MaterialTheme.typography.titleMedium)
                Text("Recebido ${Dinheiro.formatar(recebido)}", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
            }
            Column(horizontalAlignment = Alignment.End) {
                NumeroRolante(Dinheiro.formatar(total), style = MaterialTheme.typography.titleLarge)
                Text("no dia", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
            }
        }
    }
}

private const val FIM_DO_DIA = 24 * 60
private const val DURACAO_PADRAO = 60
private const val VAGA_MINIMA = 15

/** Hora sugerida ao tocar num espaço livre: o começo dele ou, se já passou, os próximos 5 minutos redondos. */
internal fun inicioDaVaga(inicio: Int, fim: Int?, minutoAtual: Int?): Int {
    if (minutoAtual == null || minutoAtual <= inicio) return inicio
    val proximo = (minutoAtual + 4) / 5 * 5
    return if (proximo < (fim ?: FIM_DO_DIA)) proximo else inicio
}

private sealed interface Linha {
    val chave: Any

    data class Atendimento(val p: PedidoResumo, val inicio: Int?, val passou: Boolean) : Linha {
        override val chave: Any get() = p.id
    }

    /** De [inicio] a [fim], em minutos do dia. [fim] null: livre até o fim do dia. */
    data class Livre(val depoisDe: Long, val inicio: Int, val fim: Int?) : Linha {
        override val chave: String get() = "livre-$depoisDe"
    }

    data object Agora : Linha {
        override val chave: Any get() = "agora"
    }
}

private fun inicioDe(p: PedidoResumo): Int? = try {
    Horarios.minutosDoDia(p.hora)
} catch (_: RegraNegocioException) {
    null
}

/** Atendimentos em ordem, com os intervalos livres entre eles e a marca da hora atual. */
private fun montarLinhas(doDia: List<PedidoResumo>, minutoAtual: Int?, passado: Boolean): List<Linha> = buildList {
    var fimAnterior: Int? = null
    var idAnterior = 0L
    var marcou = minutoAtual == null
    doDia.forEach { p ->
        val inicio = inicioDe(p)
        val fim = inicio?.plus(p.duracaoMin)
        if (!marcou && inicio != null && inicio > minutoAtual!!) {
            add(Linha.Agora)
            marcou = true
        }
        val livre = if (inicio != null && fimAnterior != null) inicio - fimAnterior!! else 0
        if (livre >= VAGA_MINIMA) add(Linha.Livre(idAnterior, fimAnterior!!, inicio))
        add(Linha.Atendimento(p, inicio, minutoAtual != null && fim != null && fim <= minutoAtual))
        if (fim != null) fimAnterior = maxOf(fimAnterior ?: 0, fim)
        idAnterior = p.id
    }
    if (!marcou && doDia.isNotEmpty()) add(Linha.Agora)
    // Depois da última cliente o dia segue livre. Num dia que já passou, isso não ajuda ninguém.
    val fim = fimAnterior
    if (!passado && fim != null) {
        val vaga = inicioDaVaga(fim, null, minutoAtual)
        if (FIM_DO_DIA - vaga >= VAGA_MINIMA) add(Linha.Livre(idAnterior, vaga, null))
    }
}

@Composable
private fun LinhaDoTempo(
    doDia: List<PedidoResumo>,
    minutoAtual: Int?,
    passado: Boolean,
    lista: LazyListState,
    origens: Origens,
    aoAbrir: (Long) -> Unit,
    aoAgendar: (chave: String, inicio: Int, fim: Int?) -> Unit,
) {
    val linhas = remember(doDia, minutoAtual, passado) { montarLinhas(doDia, minutoAtual, passado) }
    val cascata = rememberCascata(doDia.isNotEmpty())
    if (doDia.isEmpty()) {
        // Espera um instante: na abertura do app os dados ainda estão chegando do banco.
        val aparece = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            delay(260)
            aparece.animateTo(1f, Movimento.amplo())
        }
        Vazio(
            "Dia livre", "Nenhum atendimento neste dia.", Desenho.ESPELHO,
            Modifier.graphicsLayer { alpha = aparece.value.coerceIn(0f, 1f); translationY = (1f - aparece.value) * 30.dp.toPx() },
        )
        return
    }
    LazyColumn(state = lista, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FOLGA_DA_BARRA)) {
        itemsIndexed(linhas, key = { _, l -> l.chave }) { i, linha ->
            Box(Modifier.animateItem(fadeInSpec = cascata.surgir).entrada(cascata, i)) {
                when (linha) {
                    is Linha.Atendimento -> LinhaAtendimento(linha, origens) { aoAbrir(linha.p.id) }
                    is Linha.Livre -> {
                        val inicio = inicioDaVaga(linha.inicio, linha.fim, minutoAtual)
                        LinhaLivre(linha, inicio, origens) { aoAgendar(linha.chave, inicio, linha.fim) }
                    }
                    Linha.Agora -> LinhaAgora(minutoAtual ?: 0)
                }
            }
        }
    }
}

/** Acompanha o tamanho da letra escolhido no celular, para o horário nunca quebrar. */
@Composable
private fun colunaHora() = 54.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
private val COLUNA_TRILHO = 22.dp

@Composable
private fun LinhaAtendimento(linha: Linha.Atendimento, origens: Origens, aoAbrir: () -> Unit) {
    val p = linha.p
    val cor = esmalteDoServico(p.servico)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(colunaHora()).padding(top = 16.dp)) {
            Text(Horarios.horaParaEdicao(p.hora), style = MaterialTheme.typography.titleMedium, color = if (linha.passou) TintaSuave else Tinta)
            linha.inicio?.let {
                Text(comoHora(it + p.duracaoMin), style = MaterialTheme.typography.labelMedium, color = TintaSuave)
            }
        }
        Canvas(Modifier.width(COLUNA_TRILHO).fillMaxHeight()) {
            val x = 6.dp.toPx()
            val no = Offset(x, 27.dp.toPx())
            drawLine(Traco, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            drawCircle(Fundo, 9.dp.toPx(), no)
            if (linha.passou) drawCircle(cor, 5.dp.toPx(), no) else drawCircle(cor, 5.dp.toPx(), no, style = Stroke(2.5.dp.toPx()))
        }
        Cartao(
            Modifier.weight(1f).padding(vertical = 5.dp).origem(origens, p.id),
            aoTocar = aoAbrir,
            rotuloToque = "Abrir pedido",
            margem = 0.dp,
        ) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Canvas(Modifier.width(6.dp).fillMaxHeight()) { drawRect(cor) }
                Column(Modifier.weight(1f).padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(p.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.servico} · ${p.duracaoMin} min", style = MaterialTheme.typography.bodyMedium, color = TintaSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        if (p.quitado) Etiqueta("Pago", Verde) else Etiqueta("Falta ${Dinheiro.formatar(p.saldo)}", Ambar)
                        Text(p.codigo, style = MaterialTheme.typography.labelSmall, color = TintaSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun comoHora(minutos: Int): String = "%02d:%02d".format(PT_BR, minutos / 60 % 24, minutos % 60)

private fun comoDuracao(min: Int): String = when {
    min < 60 -> "$min min"
    min % 60 == 0 -> "${min / 60}h"
    else -> "${min / 60}h${"%02d".format(PT_BR, min % 60)}"
}

/** A linha inteira abre o agendamento já com a hora, em [inicio]. */
@Composable
private fun LinhaLivre(linha: Linha.Livre, inicio: Int, origens: Origens, aoAgendar: () -> Unit) {
    val interacao = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().origem(origens, linha.chave).encolhe(interacao)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interacao, ripple(), onClickLabel = "Agendar às ${comoHora(inicio)}", role = Role.Button, onClick = aoAgendar)
            .height(IntrinsicSize.Min).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(colunaHora()))
        Canvas(Modifier.width(COLUNA_TRILHO).fillMaxHeight()) {
            val x = 6.dp.toPx()
            drawLine(Traco, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
        }
        Text(
            if (linha.fim == null) "Livre a partir das ${comoHora(linha.inicio)}" else "${comoDuracao(linha.fim - linha.inicio)} livre",
            // Na tela, a posição entre os atendimentos mostra a hora. Quem só ouve precisa que ela seja dita.
            Modifier.weight(1f).semantics { linha.fim?.let { contentDescription = "Livre das ${comoHora(linha.inicio)} às ${comoHora(it)}" } },
            style = MaterialTheme.typography.labelMedium, color = TintaSuave,
        )
        Icon(Icons.Rounded.Add, contentDescription = null, tint = Blush, modifier = Modifier.padding(horizontal = 14.dp).size(20.dp))
    }
}

@Composable
private fun LinhaAgora(minuto: Int) {
    val pulso by rememberVolta(1800)
    Row(
        Modifier.fillMaxWidth().height(30.dp).clearAndSetSemantics { contentDescription = "Agora, ${comoHora(minuto)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(comoHora(minuto), Modifier.width(colunaHora()), style = MaterialTheme.typography.labelLarge, color = Blush)
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val c = Offset(6.dp.toPx(), size.height / 2)
            drawLine(Blush, c, Offset(size.width, c.y), 2.dp.toPx(), StrokeCap.Round)
            drawCircle(Blush, (5 + 11 * pulso).dp.toPx(), c, alpha = 0.45f * (1f - pulso))
            drawCircle(Blush, 5.dp.toPx(), c)
        }
    }
}
