package br.com.salao.agenda.ui.clientes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val PEDIDOS_RECENTES = 3
private val DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
fun ClientesScreen(vm: SalaoViewModel) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    var busca by rememberSaveable { mutableStateOf("") }
    var novo by rememberSaveable { mutableStateOf(false) }
    var excluir by remember { mutableStateOf<Cliente?>(null) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }

    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var expandidas by remember { mutableStateOf(emptySet<Long>()) }

    val filtradas = clientes.filter {
        busca.isBlank() || it.nome.contains(busca.trim(), ignoreCase = true) || it.telefone.contains(busca.trim())
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = busca,
                onValueChange = { busca = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Buscar por nome ou telefone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            if (filtradas.isEmpty()) {
                Vazio(if (clientes.isEmpty()) "Nenhuma cliente cadastrada ainda." else "Nenhuma cliente encontrada.")
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(filtradas, key = { it.id }) { c ->
                    val seus = pedidos.filter { it.clienteId == c.id }
                    Cartao {
                        Text(c.nome, fontWeight = FontWeight.Bold)
                        if (c.telefone.isNotBlank()) Text(c.telefone)
                        Text(if (seus.isEmpty()) "Nenhum pedido" else "${seus.size} pedido(s) · toque em um para abrir")
                        val expandida = c.id in expandidas
                        (if (expandida) seus else seus.take(PEDIDOS_RECENTES)).forEach { p ->
                            Text(
                                "${p.codigo} · ${LocalDate.parse(p.data).format(DATA)} · ${p.servico} · ${p.situacao}",
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clickable(onClickLabel = "Abrir pedido") { abertoId = p.id }
                                    .wrapContentHeight(Alignment.CenterVertically),
                                color = when {
                                    p.cancelado -> Color.Unspecified
                                    p.quitado -> Verde
                                    else -> Vermelho
                                },
                            )
                        }
                        if (!expandida && seus.size > PEDIDOS_RECENTES) {
                            TextButton(onClick = { expandidas = expandidas + c.id }) { Text("VER TODOS OS ${seus.size} PEDIDOS") }
                        }
                        Row {
                            TextButton(onClick = { editandoId = c.id }) { Text("EDITAR") }
                            TextButton(onClick = { excluir = c }) { Text("EXCLUIR", color = Vermelho) }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { novo = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Nova cliente") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (novo) ClienteDialog(vm, cliente = null, aoFechar = { novo = false })
    clientes.firstOrNull { it.id == editandoId }?.let { ClienteDialog(vm, it, aoFechar = { editandoId = null }) }

    pedidos.firstOrNull { it.id == abertoId }?.let { p -> PedidoDialog(vm, p, aoEditar = null, aoFechar = { abertoId = null }) }

    excluir?.let { c ->
        AlertDialog(
            onDismissRequest = { excluir = null },
            title = { Text("Excluir cliente?") },
            text = { Text("${c.nome} só pode ser excluída se não tiver pedidos. Pagamentos e histórico ficam protegidos.") },
            confirmButton = {
                TextButton(onClick = { vm.excluirCliente(c.id); excluir = null }) { Text("EXCLUIR", color = Vermelho) }
            },
            dismissButton = { TextButton(onClick = { excluir = null }) { Text("CANCELAR") } },
        )
    }
}

@Composable
private fun ClienteDialog(vm: SalaoViewModel, cliente: Cliente?, aoFechar: () -> Unit) {
    var nome by rememberSaveable { mutableStateOf(cliente?.nome ?: "") }
    var telefone by rememberSaveable { mutableStateOf(cliente?.telefone ?: "") }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(if (cliente == null) "Nova cliente" else "Editar cliente") },
        text = {
            Column {
                Campo(nome, { nome = it }, "Nome completo")
                Campo(telefone, { telefone = it }, "Telefone com DDD (WhatsApp)", KeyboardType.Phone)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (cliente == null) vm.cadastrarCliente(nome, telefone, aoFechar)
                else vm.editarCliente(cliente.id, nome, telefone, aoFechar)
            }) { Text("SALVAR") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )
}
