package br.com.salao.agenda.ui.pedido

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Financeiro
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.agenda.FORMATO_DIA
import br.com.salao.agenda.ui.agenda.MODALIDADES
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DD_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

fun abrirWhatsApp(context: Context, vm: SalaoViewModel, link: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    } catch (e: ActivityNotFoundException) {
        vm.avisar("Não encontrei o WhatsApp neste celular.")
    }
}

/** Detalhe de um pedido. [aoEditar] nulo esconde o botão Editar (ex.: quando aberto pelo Financeiro). */
@Composable
fun PedidoDialog(vm: SalaoViewModel, p: PedidoResumo, aoEditar: (() -> Unit)?, aoFechar: () -> Unit) {
    val context = LocalContext.current
    val todasParcelas by vm.parcelas.collectAsStateWithLifecycle()
    val parcelas = todasParcelas.filter { it.agendamentoId == p.id }
    val todosPagamentos by vm.pagamentos.collectAsStateWithLifecycle()
    val pagamentos = todosPagamentos.filter { it.agendamentoId == p.id }
    var desfazerId by rememberSaveable { mutableStateOf<Long?>(null) }
    val situacoes = Financeiro.situacoes(parcelas, p.recebido, LocalDate.now())
    var pagar by rememberSaveable { mutableStateOf(false) }
    var excluir by rememberSaveable { mutableStateOf(false) }
    var cancelar by rememberSaveable { mutableStateOf(false) }
    var parcelar by rememberSaveable { mutableStateOf(false) }
    val linkConfirmacao = WhatsApp.link(p.telefone, WhatsApp.mensagemConfirmacao(p.nome, p.servico, p.data, p.hora))
    val atrasadas = situacoes.filter { it.atrasada }
    val linkCobranca = atrasadas.firstOrNull()?.let {
        WhatsApp.link(p.telefone, WhatsApp.mensagemCobranca(p.nome, atrasadas.sumOf { a -> a.faltando }, it.parcela.vencimento))
    }

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(p.codigo + if (p.cancelado) " · CANCELADO" else "") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${p.nome} · ${p.servico}")
                Text("${LocalDate.parse(p.data).format(FORMATO_DIA)} · ${p.hora} · ${p.duracaoMin} min")
                Text("Total: ${Dinheiro.formatar(p.valorCentavos)}")
                Text("Recebido: ${Dinheiro.formatar(p.recebido)}", color = Verde)
                Text("A receber: ${Dinheiro.formatar(p.saldo)}", color = Vermelho)

                if (pagamentos.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Pagamentos", fontWeight = FontWeight.Bold)
                    pagamentos.forEach { pg ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${LocalDate.parse(pg.data).format(DD_MM_AAAA)} · ${pg.modalidade} · ${Dinheiro.formatar(pg.valorCentavos)}",
                                Modifier.weight(1f),
                            )
                            TextButton(onClick = { desfazerId = pg.id }) { Text("DESFAZER") }
                        }
                    }
                }
                if (situacoes.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Parcelas", fontWeight = FontWeight.Bold)
                    situacoes.forEach { s ->
                        val venc = s.vencimento.format(DD_MM_AAAA)
                        Text(
                            "${s.parcela.numero}ª · $venc · ${Dinheiro.formatar(s.parcela.valorCentavos)} · " + when {
                                s.quitada -> "paga"
                                s.atrasada -> "ATRASADA ${s.diasAtraso} dia(s)"
                                s.pagoCentavos > 0 -> "falta ${Dinheiro.formatar(s.faltando)}"
                                else -> "a vencer"
                            },
                            color = when {
                                s.quitada -> Verde
                                s.atrasada -> Vermelho
                                else -> androidx.compose.ui.graphics.Color.Unspecified
                            },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                if (!p.quitado) TextButton(onClick = { pagar = true }) { Text("RECEBER PAGAMENTO") }
                if (!p.quitado && !p.cancelado) {
                    TextButton(onClick = { parcelar = true }) {
                        Text(if (situacoes.isEmpty()) "PARCELAR SALDO" else "REFAZER PARCELAMENTO")
                    }
                }
                if (situacoes.isNotEmpty() && !p.quitado) {
                    TextButton(onClick = { vm.removerParcelamento(p.id) }) { Text("REMOVER PARCELAMENTO") }
                }
                if (linkCobranca != null) {
                    TextButton(onClick = { abrirWhatsApp(context, vm, linkCobranca) }) { Text("COBRAR PELO WHATSAPP") }
                }
                if (linkConfirmacao != null && !p.cancelado && !LocalDate.parse(p.data).isBefore(LocalDate.now())) {
                    TextButton(onClick = { abrirWhatsApp(context, vm, linkConfirmacao) }) { Text("CONFIRMAR PELO WHATSAPP") }
                }
                if (aoEditar != null && !p.cancelado) TextButton(onClick = aoEditar) { Text("EDITAR") }
                if (!p.cancelado) TextButton(onClick = { cancelar = true }) { Text("CANCELAR AGENDAMENTO", color = Vermelho) }
                if (p.recebido == 0L) TextButton(onClick = { excluir = true }) { Text("EXCLUIR", color = Vermelho) }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("FECHAR") } },
    )

    if (pagar) PagamentoDialog(vm, p, aoFechar = { pagar = false })
    if (parcelar) ParcelarDialog(vm, p, aoFechar = { parcelar = false })

    pagamentos.firstOrNull { it.id == desfazerId }?.let { pg ->
        AlertDialog(
            onDismissRequest = { desfazerId = null },
            title = { Text("Desfazer pagamento?") },
            text = {
                Text(
                    "O pagamento de ${Dinheiro.formatar(pg.valorCentavos)} (${pg.modalidade}) será apagado e o valor sai do caixa. " +
                        "Use só para corrigir um lançamento errado." +
                        if (Financeiro.anteriorAoParcelamento(pg, pagamentos, parcelas)) {
                            "\n\nO parcelamento deste pedido também será removido, porque foi calculado com este pagamento. " +
                                "Depois, parcele o saldo de novo."
                        } else ""
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.desfazerPagamento(pg.id) { desfazerId = null } }) { Text("DESFAZER PAGAMENTO", color = Vermelho) }
            },
            dismissButton = { TextButton(onClick = { desfazerId = null }) { Text("VOLTAR") } },
        )
    }

    if (cancelar) {
        AlertDialog(
            onDismissRequest = { cancelar = false },
            title = { Text("Cancelar agendamento?") },
            text = {
                Text(
                    "O horário de ${p.nome} às ${p.hora} fica livre. O pedido continua no histórico" +
                        if (p.recebido > 0) " e o valor já recebido (${Dinheiro.formatar(p.recebido)}) continua registrado." else "."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.cancelarAgendamento(p.id) { cancelar = false; aoFechar() } }) {
                    Text("CANCELAR AGENDAMENTO", color = Vermelho)
                }
            },
            dismissButton = { TextButton(onClick = { cancelar = false }) { Text("VOLTAR") } },
        )
    }

    if (excluir) {
        AlertDialog(
            onDismissRequest = { excluir = false },
            title = { Text("Excluir agendamento?") },
            text = { Text("O agendamento de ${p.nome} às ${p.hora} será apagado de vez, sem ficar no histórico.") },
            confirmButton = {
                TextButton(onClick = { vm.excluirPedido(p.id) { excluir = false; aoFechar() } }) {
                    Text("EXCLUIR", color = Vermelho)
                }
            },
            dismissButton = { TextButton(onClick = { excluir = false }) { Text("VOLTAR") } },
        )
    }
}

@Composable
private fun PagamentoDialog(vm: SalaoViewModel, p: PedidoResumo, aoFechar: () -> Unit) {
    var valor by rememberSaveable { mutableStateOf(Dinheiro.formatar(p.saldo).removePrefix("R$").trim()) }
    var modalidade by rememberSaveable { mutableStateOf(MODALIDADES.first()) }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Registrar pagamento") },
        text = {
            Column {
                Text("Saldo: ${Dinheiro.formatar(p.saldo)}")
                Campo(valor, { valor = it }, "Valor recebido (R$)", KeyboardType.Decimal)
                Text("Forma de pagamento")
                MODALIDADES.chunked(3).forEach { linha ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        linha.forEach { m ->
                            FilterChip(selected = modalidade == m, onClick = { modalidade = m }, label = { Text(m) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.receber(p.id, valor, modalidade, aoFechar) }) { Text("REGISTRAR") } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParcelarDialog(vm: SalaoViewModel, p: PedidoResumo, aoFechar: () -> Unit) {
    var quantidade by rememberSaveable { mutableStateOf("2") }
    var primeiro by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var escolhendoData by remember { mutableStateOf(false) }
    val n = quantidade.trim().toIntOrNull()
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Parcelar saldo") },
        text = {
            Column {
                Text("Saldo: ${Dinheiro.formatar(p.saldo)}")
                Campo(quantidade, { quantidade = it }, "Número de parcelas (1 a 24)", KeyboardType.Number)
                Text("Primeiro vencimento (as demais vencem a cada mês)")
                OutlinedButton(onClick = { escolhendoData = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                    Text("  " + LocalDate.parse(primeiro).format(DD_MM_AAAA))
                }
                if (n != null && n in 1..24 && p.saldo >= n) {
                    val valores = Financeiro.dividir(p.saldo, n)
                    Text(
                        if (valores.distinct().size == 1) "$n x ${Dinheiro.formatar(valores[0])}"
                        else "1ª de ${Dinheiro.formatar(valores[0])} e ${n - 1} x ${Dinheiro.formatar(valores[1])}"
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.parcelar(p.id, quantidade, primeiro, aoFechar) }) { Text("SALVAR") } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )
    if (escolhendoData) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(primeiro).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { escolhendoData = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { primeiro = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    escolhendoData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolhendoData = false }) { Text("CANCELAR") } },
        ) { DatePicker(state = estado) }
    }
}
