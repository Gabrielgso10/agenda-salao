package br.com.salao.agenda.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.data.StatusAgendamento
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoDia = DateTimeFormatter.ofPattern("EEE, dd 'de' MMM yyyy", Locale.forLanguageTag("pt-BR"))
val MODALIDADES = listOf("Pix", "Dinheiro", "Débito", "Crédito", "Outros")

@Composable
fun AgendaScreen(vm: SalaoViewModel) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    var diaIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val dia = LocalDate.parse(diaIso)
    var novo by rememberSaveable { mutableStateOf(false) }
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }

    val doDia = pedidos.filter { it.data == diaIso && it.status == StatusAgendamento.ATIVO }.sortedBy { it.hora }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { diaIso = dia.minusDays(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Dia anterior")
                }
                Text(dia.format(formatoDia), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { diaIso = dia.plusDays(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo dia")
                }
            }
            if (dia != LocalDate.now()) {
                OutlinedButton(onClick = { diaIso = LocalDate.now().toString() }) { Text("Voltar para hoje") }
            }
            if (doDia.isEmpty()) Vazio("Nenhum atendimento neste dia.")
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(doDia, key = { it.id }) { p ->
                    Cartao {
                        Text("${p.hora} · ${p.nome}", fontWeight = FontWeight.Bold)
                        Text("${p.codigo} · ${p.servico} · ${p.duracaoMin} min")
                        Text(
                            if (p.quitado) "PAGO" else "A receber: ${Dinheiro.formatar(p.saldo)}",
                            color = if (p.quitado) Verde else Vermelho,
                        )
                        TextButton(onClick = { abertoId = p.id }) { Text("ABRIR PEDIDO") }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { novo = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Agendar") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (novo) {
        if (clientes.isEmpty()) {
            AlertDialog(
                onDismissRequest = { novo = false },
                title = { Text("Cadastre uma cliente primeiro") },
                text = { Text("Para agendar, cadastre a cliente na aba Clientes.") },
                confirmButton = { TextButton(onClick = { novo = false }) { Text("OK") } },
            )
        } else {
            NovoAgendamentoDialog(vm, clientes, diaIso, aoFechar = { novo = false })
        }
    }

    pedidos.firstOrNull { it.id == abertoId }?.let { p -> PedidoDialog(vm, p, aoFechar = { abertoId = null }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovoAgendamentoDialog(vm: SalaoViewModel, clientes: List<Cliente>, diaIso: String, aoFechar: () -> Unit) {
    var clienteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var menuAberto by remember { mutableStateOf(false) }
    var servico by rememberSaveable { mutableStateOf("") }
    var hora by rememberSaveable { mutableStateOf("") }
    var duracao by rememberSaveable { mutableStateOf("60") }
    var valor by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Novo agendamento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Dia: ${LocalDate.parse(diaIso).format(formatoDia)}")
                ExposedDropdownMenuBox(expanded = menuAberto, onExpandedChange = { menuAberto = it }) {
                    OutlinedTextField(
                        value = clientes.firstOrNull { it.id == clienteId }?.nome ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Cliente") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuAberto) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().padding(vertical = 4.dp),
                    )
                    ExposedDropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                        clientes.forEach { c ->
                            DropdownMenuItem(text = { Text(c.nome) }, onClick = { clienteId = c.id; menuAberto = false })
                        }
                    }
                }
                Campo(servico, { servico = it }, "Serviço")
                Campo(hora, { hora = it }, "Horário (ex.: 14:30)", KeyboardType.Number)
                Campo(duracao, { duracao = it }, "Duração em minutos", KeyboardType.Number)
                Campo(valor, { valor = it }, "Valor (R$)", KeyboardType.Decimal)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.agendar(clienteId, servico, diaIso, hora, duracao, valor, aoFechar) }) {
                Text("SALVAR")
            }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )
}

@Composable
private fun PedidoDialog(vm: SalaoViewModel, p: PedidoResumo, aoFechar: () -> Unit) {
    var pagar by rememberSaveable { mutableStateOf(false) }
    var excluir by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(p.codigo) },
        text = {
            Column {
                Text("${p.nome} · ${p.servico}")
                Text("${p.hora} · ${p.duracaoMin} min")
                Text("Total: ${Dinheiro.formatar(p.valorCentavos)}")
                Text("Recebido: ${Dinheiro.formatar(p.recebido)}", color = Verde)
                Text("A receber: ${Dinheiro.formatar(p.saldo)}", color = Vermelho)
                if (!p.quitado) TextButton(onClick = { pagar = true }) { Text("RECEBER PAGAMENTO") }
                if (p.recebido == 0L) TextButton(onClick = { excluir = true }) { Text("EXCLUIR", color = Vermelho) }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("FECHAR") } },
    )

    if (pagar) PagamentoDialog(vm, p, aoFechar = { pagar = false })

    if (excluir) {
        AlertDialog(
            onDismissRequest = { excluir = false },
            title = { Text("Excluir agendamento?") },
            text = { Text("O agendamento de ${p.nome} às ${p.hora} será removido.") },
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
