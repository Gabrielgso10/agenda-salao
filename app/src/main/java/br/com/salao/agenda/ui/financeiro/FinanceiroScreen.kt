package br.com.salao.agenda.ui.financeiro

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Financeiro
import br.com.salao.agenda.domain.ResumoMes
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.FOLGA_DA_BARRA
import br.com.salao.agenda.ui.LocalModelosWhatsApp
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.SombraDaBarra
import br.com.salao.agenda.ui.components.Avatar
import br.com.salao.agenda.ui.components.BarraDividida
import br.com.salao.agenda.ui.components.BarraProgresso
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.GraficoBarras
import br.com.salao.agenda.ui.components.NumeroRolante
import br.com.salao.agenda.ui.components.Origens
import br.com.salao.agenda.ui.components.TituloSecao
import br.com.salao.agenda.ui.components.origem
import br.com.salao.agenda.ui.components.fotoDaCliente
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.pedido.abrirWhatsApp
import br.com.salao.agenda.ui.pedido.lembrarPedido
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.corDaModalidade
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.rememberCascata
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
private val FORMATO_MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT_BR)
private val DD_MM = DateTimeFormatter.ofPattern("dd/MM")
private val DD_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun YearMonth.porExtenso() = format(FORMATO_MES).replaceFirstChar { it.uppercase() }

@Composable
fun FinanceiroScreen(vm: SalaoViewModel) {
    val context = LocalContext.current
    val modelos = LocalModelosWhatsApp.current
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    val pagamentos by vm.pagamentos.collectAsStateWithLifecycle()
    val parcelas by vm.parcelas.collectAsStateWithLifecycle()
    var mesTexto by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val mes = YearMonth.parse(mesTexto)
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Um pedido pode estar nas duas listas; a folha volta para o cartão de onde saiu.
    var origemAberta by remember { mutableStateOf<String?>(null) }
    val origens = remember { Origens() }

    val hoje = LocalDate.now()
    val resumo = remember(mes, pedidos, pagamentos) { Financeiro.resumoDoMes(mes, pedidos, pagamentos) }
    val seisMeses = remember(mes, pagamentos) { Financeiro.recebidoPorMes(pagamentos, mes) }
    val atrasadas = remember(pedidos, parcelas, hoje) { Financeiro.atrasadas(pedidos, parcelas, hoje) }
    val emAberto = remember(pedidos) { pedidos.filter { !it.cancelado && it.saldo > 0 }.sortedBy { it.data } }
    val parcelados = remember(parcelas) { parcelas.mapTo(HashSet()) { it.agendamentoId } }
    val cascata = rememberCascata()

    fun abrir(id: Long, chave: String) {
        origemAberta = chave
        abertoId = id
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = FOLGA_DA_BARRA - 60.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("mes") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { mesTexto = mes.minusMonths(1).toString() }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mês anterior")
                    }
                    AnimatedContent(
                        mes,
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            val sentido = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(Movimento.amplo()) { sentido * it / 2 } + fadeIn()) togetherWith
                                (slideOutHorizontally(Movimento.amplo()) { -sentido * it / 2 } + fadeOut()) using SizeTransform(clip = false)
                        },
                        label = "mes",
                    ) { Text(it.porExtenso(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) }
                    IconButton(onClick = { mesTexto = mes.plusMonths(1).toString() }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo mês")
                    }
                }
            }
            item("caixa") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp).entrada(cascata, 0), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Recebido no mês", style = MaterialTheme.typography.labelLarge, color = TintaSuave)
                        val valor = Dinheiro.formatar(resumo.recebido)
                        NumeroRolante(
                            valor,
                            style = if (valor.length > 12) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayLarge,
                            cor = Verde,
                        )
                    }
                    IconButton(onClick = { compartilhar(context, resumo) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Compartilhar fechamento do mês")
                    }
                }
            }
            item("indicadores") {
                Column(Modifier.entrada(cascata, 1), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Indicador("Atendimentos", "${resumo.atendimentos}", Modifier.weight(1f))
                        Indicador("Ticket médio", Dinheiro.formatar(resumo.ticketMedio), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Indicador("Valor dos atendimentos", Dinheiro.formatar(resumo.faturado), Modifier.weight(1f))
                        Indicador("A receber (todos)", Dinheiro.formatar(emAberto.sumOf { it.saldo }), Modifier.weight(1f))
                    }
                }
            }
            item("dias") {
                Cartao(Modifier.entrada(cascata, 2)) {
                    Text("Recebido por dia", style = MaterialTheme.typography.titleMedium)
                    GraficoBarras(
                        valores = resumo.porDia,
                        rotulos = resumo.porDia.indices.map { d -> if (d == 0 || (d + 1) % 5 == 0) "${d + 1}" else "" },
                        cor = Verde,
                        descricao = "Recebido por dia em ${mes.format(FORMATO_MES)}. " + porExtenso(
                            resumo.porDia.mapIndexed { d, v -> "dia ${d + 1}" to v }.filter { it.second > 0 },
                        ),
                        legenda = { d -> "Dia ${d + 1}: ${Dinheiro.formatar(resumo.porDia[d])}" },
                        dica = "Toque nas barras para ver o valor.",
                        destaque = if (YearMonth.from(hoje) == mes) hoje.dayOfMonth - 1 else null,
                    )
                }
            }
            item("meses") {
                Cartao(Modifier.entrada(cascata, 3)) {
                    Text("Últimos 6 meses", style = MaterialTheme.typography.titleMedium)
                    GraficoBarras(
                        valores = seisMeses.map { it.second },
                        rotulos = seisMeses.map { it.first.month.getDisplayName(TextStyle.SHORT, PT_BR) },
                        cor = Blush,
                        descricao = "Recebido nos últimos 6 meses. " + porExtenso(seisMeses.map { it.first.format(FORMATO_MES) to it.second }),
                        legenda = { i -> "${seisMeses[i].first.porExtenso()}: ${Dinheiro.formatar(seisMeses[i].second)}" },
                        dica = seisMeses.lastOrNull()?.let { "${it.first.porExtenso()}: ${Dinheiro.formatar(it.second)}" }.orEmpty(),
                        destaque = seisMeses.lastIndex,
                    )
                }
            }
            if (resumo.porModalidade.isNotEmpty()) {
                item("modalidades") {
                    Cartao(Modifier.animateItem(fadeInSpec = cascata.surgir).entrada(cascata, 4)) { FormasDePagamento(resumo) }
                }
            }

            item("titulo-atraso") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    TituloSecao("Cobranças atrasadas")
                    if (atrasadas.isNotEmpty()) {
                        Text(
                            Dinheiro.formatar(atrasadas.sumOf { it.second.faltando }), color = Vermelho,
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
                AnimatedVisibility(atrasadas.isEmpty()) { Etiqueta("Nenhuma parcela atrasada", Verde) }
            }
            items(atrasadas, key = { "atraso-${it.second.parcela.id}" }) { (pedido, s) ->
                val chave = "atraso-${s.parcela.id}"
                Cartao(Modifier.animateItem().origem(origens, chave), aoTocar = { abrir(pedido.id, chave) }, rotuloToque = "Abrir pedido", margem = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(pedido.nome, foto = fotoDaCliente(pedido.clienteId))
                        Column(Modifier.weight(1f)) {
                            Text(pedido.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${s.parcela.numero}ª parcela, venceu ${s.vencimento.format(DD_MM)}", style = MaterialTheme.typography.bodyMedium, color = TintaSuave)
                        }
                        Text(Dinheiro.formatar(s.faltando), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Etiqueta(if (s.diasAtraso == 1L) "1 dia de atraso" else "${s.diasAtraso} dias de atraso", Vermelho)
                        WhatsApp.link(pedido.telefone, WhatsApp.mensagemCobranca(pedido.nome, s.faltando, s.parcela.vencimento, modelos.cobranca))?.let { link ->
                            Botao("Cobrar", onClick = { abrirWhatsApp(context, vm, link) }, estilo = EstiloBotao.SUAVE, icone = Icons.AutoMirrored.Rounded.Chat)
                        }
                    }
                }
            }
            item("titulo-aberto") {
                TituloSecao("Em aberto")
                AnimatedVisibility(emAberto.isEmpty()) { Etiqueta("Tudo recebido", Verde) }
            }
            items(emAberto, key = { "aberto-${it.id}" }) { p ->
                val chave = "aberto-${p.id}"
                Cartao(Modifier.animateItem().origem(origens, chave), aoTocar = { abrir(p.id, chave) }, rotuloToque = "Abrir pedido", margem = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(p.nome, foto = fotoDaCliente(p.clienteId))
                        Column(Modifier.weight(1f)) {
                            Text(p.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${p.servico} · ${LocalDate.parse(p.data).format(DD_MM_AAAA)}",
                                style = MaterialTheme.typography.bodyMedium, color = TintaSuave, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (p.id in parcelados) "Parcelado, falta" else "Falta", style = MaterialTheme.typography.labelSmall, color = TintaSuave)
                            Text(Dinheiro.formatar(p.saldo), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (p.recebido > 0) {
                        BarraProgresso((p.recebido.toDouble() / p.valorCentavos.coerceAtLeast(1)).toFloat(), Verde, Modifier.padding(top = 12.dp), altura = 6.dp)
                        Text(
                            "Recebido ${Dinheiro.formatar(p.recebido)} de ${Dinheiro.formatar(p.valorCentavos)}",
                            style = MaterialTheme.typography.bodySmall, color = TintaSuave, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        SombraDaBarra()
    }

    lembrarPedido(pedidos, abertoId)?.let { p ->
        PedidoDialog(vm, p, aoEditar = null, origem = { origens.de(origemAberta) }, aoFechar = { abertoId = null })
    }
}

private fun porExtenso(valores: List<Pair<String, Long>>) =
    if (valores.isEmpty()) "Nada recebido." else valores.joinToString("; ") { (nome, v) -> "$nome, ${Dinheiro.formatar(v)}" } + "."

@Composable
private fun Indicador(titulo: String, valor: String, modifier: Modifier = Modifier) {
    Cartao(modifier, margem = 16.dp) {
        Text(titulo, style = MaterialTheme.typography.labelMedium, color = TintaSuave, maxLines = 2, overflow = TextOverflow.Ellipsis)
        NumeroRolante(
            valor, Modifier.padding(top = 4.dp),
            style = if (valor.length > 12) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
        )
    }
}

@Composable
private fun FormasDePagamento(resumo: ResumoMes) {
    Text("Por forma de pagamento", style = MaterialTheme.typography.titleMedium)
    val porcentagens = Financeiro.porcentagens(resumo.porModalidade.map { it.second })
    val partes = remember(resumo.porModalidade) { resumo.porModalidade.map { (m, v) -> corDaModalidade(m) to v } }
    BarraDividida(
        partes,
        "Divisão por forma de pagamento",
        Modifier.padding(top = 14.dp, bottom = 8.dp),
    )
    resumo.porModalidade.forEachIndexed { i, (modalidade, valor) ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(Modifier.size(12.dp)) { drawCircle(corDaModalidade(modalidade)) }
            Text(modalidade, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("${porcentagens[i]}%", style = MaterialTheme.typography.bodyMedium, color = TintaSuave)
            Text(Dinheiro.formatar(valor), style = MaterialTheme.typography.titleSmall)
        }
    }
}

private fun compartilhar(context: Context, r: ResumoMes) {
    val texto = buildString {
        appendLine("Fechamento de ${r.mes.format(FORMATO_MES)}")
        appendLine("Recebido: ${Dinheiro.formatar(r.recebido)}")
        r.porModalidade.forEach { (m, v) -> appendLine("  $m: ${Dinheiro.formatar(v)}") }
        appendLine("Atendimentos: ${r.atendimentos}")
        appendLine("Valor dos atendimentos: ${Dinheiro.formatar(r.faturado)}")
        appendLine("Ticket médio: ${Dinheiro.formatar(r.ticketMedio)}")
        append("Ainda a receber destes atendimentos: ${Dinheiro.formatar(r.emAbertoDoMes)}")
    }
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    context.startActivity(Intent.createChooser(envio, "Compartilhar fechamento"))
}
