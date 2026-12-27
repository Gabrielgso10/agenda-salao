package br.com.salao.agenda.ui.financeiro

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Financeiro
import br.com.salao.agenda.domain.ResumoMes
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.GraficoBarras
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.pedido.abrirWhatsApp
import br.com.salao.agenda.ui.theme.Azul
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
private val FORMATO_MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT_BR)
private val DD_MM = DateTimeFormatter.ofPattern("dd/MM")

@Composable
fun FinanceiroScreen(vm: SalaoViewModel) {
    val context = LocalContext.current
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    val pagamentos by vm.pagamentos.collectAsStateWithLifecycle()
    val parcelas by vm.parcelas.collectAsStateWithLifecycle()
    var mesTexto by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val mes = YearMonth.parse(mesTexto)
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }

    val hoje = LocalDate.now()
    val resumo = Financeiro.resumoDoMes(mes, pedidos, pagamentos)
    val seisMeses = Financeiro.recebidoPorMes(pagamentos, mes)
    val atrasadas = Financeiro.atrasadas(pedidos, parcelas, hoje)
    val emAberto = pedidos.filter { !it.cancelado && it.saldo > 0 }.sortedBy { it.data }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { mesTexto = mes.minusMonths(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mês anterior")
                }
                Text(mes.format(FORMATO_MES).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                Row {
                    IconButton(onClick = { compartilhar(context, resumo) }) {
                        Icon(Icons.Default.Share, contentDescription = "Compartilhar fechamento do mês")
                    }
                    IconButton(onClick = { mesTexto = mes.plusMonths(1).toString() }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo mês")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Indicador("Recebido no mês", Dinheiro.formatar(resumo.recebido), Verde, Modifier.weight(1f))
                Indicador("Atendimentos", "${resumo.atendimentos}", Azul, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Indicador("Valor dos atendimentos", Dinheiro.formatar(resumo.faturado), Azul, Modifier.weight(1f))
                Indicador("Ticket médio", Dinheiro.formatar(resumo.ticketMedio), Azul, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Indicador("A receber (todos)", Dinheiro.formatar(emAberto.sumOf { it.saldo }), Vermelho, Modifier.weight(1f))
                Indicador("Em atraso", Dinheiro.formatar(atrasadas.sumOf { it.second.faltando }), Vermelho, Modifier.weight(1f))
            }

            Cartao {
                Text("Recebido por dia", fontWeight = FontWeight.Bold)
                GraficoBarras(
                    valores = resumo.porDia,
                    rotulos = resumo.porDia.indices.map { d -> if (d == 0 || (d + 1) % 5 == 0) "${d + 1}" else "" },
                    cor = Verde,
                    descricao = "Gráfico do recebido por dia em ${mes.format(FORMATO_MES)}",
                    destaque = if (YearMonth.from(hoje) == mes) hoje.dayOfMonth - 1 else null,
                )
            }
            Cartao {
                Text("Últimos 6 meses", fontWeight = FontWeight.Bold)
                GraficoBarras(
                    valores = seisMeses.map { it.second },
                    rotulos = seisMeses.map { it.first.month.getDisplayName(TextStyle.SHORT, PT_BR) },
                    cor = Azul,
                    descricao = "Gráfico do recebido nos últimos 6 meses",
                    destaque = seisMeses.lastIndex,
                )
                seisMeses.lastOrNull()?.let { Text("${it.first.format(FORMATO_MES).replaceFirstChar { c -> c.uppercase() }}: ${Dinheiro.formatar(it.second)}") }
            }

            if (resumo.porModalidade.isNotEmpty()) {
                Cartao {
                    Text("Por forma de pagamento", fontWeight = FontWeight.Bold)
                    val porcentagens = Financeiro.porcentagens(resumo.porModalidade.map { it.second })
                    resumo.porModalidade.forEachIndexed { i, (modalidade, valor) ->
                        val fracao = valor.toFloat() / resumo.recebido.coerceAtLeast(1)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(modalidade)
                            Text("${Dinheiro.formatar(valor)} (${porcentagens[i]}%)")
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(3.dp))) {
                            Box(Modifier.fillMaxWidth(fracao).fillMaxHeight().background(Verde, RoundedCornerShape(3.dp)))
                        }
                    }
                }
            }

            Text(
                "Cobranças atrasadas (${atrasadas.size})",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            if (atrasadas.isEmpty()) Text("Nenhuma parcela atrasada.", color = Verde)
        }
        items(atrasadas, key = { "atraso-${it.second.parcela.id}" }) { (pedido, s) ->
            Cartao {
                Text("${pedido.nome} · ${pedido.codigo}", fontWeight = FontWeight.Bold)
                Text(
                    "${s.parcela.numero}ª parcela · venceu ${s.vencimento.format(DD_MM)} (${s.diasAtraso} dia(s))",
                    color = Vermelho,
                )
                Text("Falta: ${Dinheiro.formatar(s.faltando)}")
                Row {
                    TextButton(onClick = { abertoId = pedido.id }) { Text("ABRIR") }
                    WhatsApp.link(pedido.telefone, WhatsApp.mensagemCobranca(pedido.nome, s.faltando, s.parcela.vencimento))
                        ?.let { link -> TextButton(onClick = { abrirWhatsApp(context, vm, link) }) { Text("COBRAR NO WHATSAPP") } }
                }
            }
        }
        item {
            Text(
                "Em aberto (${emAberto.size})",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            if (emAberto.isEmpty()) Text("Tudo recebido.", color = Verde)
        }
        items(emAberto, key = { "aberto-${it.id}" }) { p ->
            Cartao {
                Text("${p.codigo} · ${p.nome}", fontWeight = FontWeight.Bold)
                Text("${p.servico} · ${LocalDate.parse(p.data).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}")
                Text("Recebido: ${Dinheiro.formatar(p.recebido)}", color = Verde)
                Text("Falta: ${Dinheiro.formatar(p.saldo)}", color = Vermelho)
                if (parcelas.any { it.agendamentoId == p.id }) Text("Parcelado")
                TextButton(onClick = { abertoId = p.id }) { Text("ABRIR") }
            }
        }
    }

    pedidos.firstOrNull { it.id == abertoId }?.let { p -> PedidoDialog(vm, p, aoEditar = null, aoFechar = { abertoId = null }) }
}

@Composable
private fun Indicador(titulo: String, valor: String, cor: Color, modifier: Modifier = Modifier) {
    Cartao(modifier) {
        Text(titulo, style = MaterialTheme.typography.labelMedium)
        Text(valor, color = cor, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

private fun compartilhar(context: android.content.Context, r: ResumoMes) {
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
