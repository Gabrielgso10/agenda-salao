package br.com.salao.agenda.ui.agenda

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Campo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Formulário de agendamento. Com [pedido] nulo cria um novo; senão edita o existente. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendamentoDialog(
    vm: SalaoViewModel,
    clientes: List<Cliente>,
    servicos: List<Servico>,
    diaInicial: String,
    pedido: PedidoResumo?,
    aoFechar: () -> Unit,
) {
    var clienteId by rememberSaveable { mutableStateOf(pedido?.clienteId) }
    var servicoId by rememberSaveable { mutableStateOf(pedido?.servicoId) }
    var servico by rememberSaveable { mutableStateOf(pedido?.servico ?: "") }
    var data by rememberSaveable { mutableStateOf(pedido?.data ?: diaInicial) }
    var hora by rememberSaveable { mutableStateOf(pedido?.hora?.let(Horarios::horaParaEdicao) ?: "") }
    var duracao by rememberSaveable { mutableStateOf(pedido?.duracaoMin?.toString() ?: "60") }
    var valor by rememberSaveable {
        mutableStateOf(pedido?.let { Dinheiro.formatar(it.valorCentavos).removePrefix("R$").trim() } ?: "")
    }
    var menuCliente by remember { mutableStateOf(false) }
    var menuServico by remember { mutableStateOf(false) }
    var escolhendoData by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(if (pedido == null) "Novo agendamento" else "Editar ${pedido.codigo}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (pedido == null) {
                    ExposedDropdownMenuBox(expanded = menuCliente, onExpandedChange = { menuCliente = it }) {
                        OutlinedTextField(
                            value = clientes.firstOrNull { it.id == clienteId }?.nome ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Cliente") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuCliente) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().padding(vertical = 4.dp),
                        )
                        ExposedDropdownMenu(expanded = menuCliente, onDismissRequest = { menuCliente = false }) {
                            clientes.forEach { c ->
                                DropdownMenuItem(text = { Text(c.nome) }, onClick = { clienteId = c.id; menuCliente = false })
                            }
                        }
                    }
                } else {
                    Text("Cliente: ${pedido.nome}")
                }

                // Serviço: escolhe do catálogo (preenche duração e preço) ou digita um avulso.
                ExposedDropdownMenuBox(expanded = menuServico, onExpandedChange = { menuServico = it && servicos.isNotEmpty() }) {
                    OutlinedTextField(
                        value = servico,
                        onValueChange = { servico = it; servicoId = null },
                        label = { Text("Serviço") },
                        singleLine = true,
                        trailingIcon = {
                            if (servicos.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuServico)
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth().padding(vertical = 4.dp),
                    )
                    ExposedDropdownMenu(expanded = menuServico, onDismissRequest = { menuServico = false }) {
                        servicos.forEach { s ->
                            DropdownMenuItem(
                                text = { Text("${s.nome} · ${s.duracaoMin} min · ${Dinheiro.formatar(s.valorCentavos)}") },
                                onClick = {
                                    servicoId = s.id
                                    servico = s.nome
                                    duracao = s.duracaoMin.toString()
                                    valor = Dinheiro.formatar(s.valorCentavos).removePrefix("R$").trim()
                                    menuServico = false
                                },
                            )
                        }
                    }
                }

                OutlinedButton(onClick = { escolhendoData = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                    Text("  " + LocalDate.parse(data).format(FORMATO_DIA))
                }
                Campo(hora, { hora = it }, "Horário (ex.: 1430 ou 14:30)", KeyboardType.Number)
                Campo(duracao, { duracao = it }, "Duração em minutos", KeyboardType.Number)
                Campo(valor, { valor = it }, "Valor (R$)", KeyboardType.Decimal)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.salvarAgendamento(pedido?.id, clienteId, servicoId, servico, data, hora, duracao, valor, aoFechar)
            }) { Text("SALVAR") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )

    if (escolhendoData) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(data).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { escolhendoData = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let {
                        data = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    escolhendoData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolhendoData = false }) { Text("CANCELAR") } },
        ) { DatePicker(state = estado) }
    }
}
