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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.StatusAgendamento
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val FORMATO_DIA: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, dd 'de' MMM yyyy", Locale.forLanguageTag("pt-BR"))
val MODALIDADES = listOf("Pix", "Dinheiro", "Débito", "Crédito", "Outros")

@Composable
fun AgendaScreen(vm: SalaoViewModel) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val servicos by vm.servicos.collectAsStateWithLifecycle()
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    var diaIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val dia = LocalDate.parse(diaIso)
    var novo by rememberSaveable { mutableStateOf(false) }
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }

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
                Text(dia.format(FORMATO_DIA), style = MaterialTheme.typography.titleMedium)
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
            AgendamentoDialog(vm, clientes, servicos, diaIso, pedido = null, aoFechar = { novo = false })
        }
    }

    pedidos.firstOrNull { it.id == editandoId }?.let { p ->
        AgendamentoDialog(vm, clientes, servicos, p.data, pedido = p, aoFechar = { editandoId = null })
    }

    if (editandoId == null) {
        pedidos.firstOrNull { it.id == abertoId }?.let { p ->
            PedidoDialog(vm, p, aoEditar = { editandoId = p.id }, aoFechar = { abertoId = null })
        }
    }
}

