package br.com.salao.agenda.ui.servicos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.theme.Vermelho

@Composable
fun ServicosScreen(vm: SalaoViewModel) {
    val servicos by vm.servicos.collectAsStateWithLifecycle()
    var novo by rememberSaveable { mutableStateOf(false) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var removendoId by rememberSaveable { mutableStateOf<Long?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (servicos.isEmpty()) {
                Vazio("Cadastre os serviços do salão com duração e preço. Na hora de agendar, é só escolher.")
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(servicos, key = { it.id }) { s ->
                    Cartao {
                        Text(s.nome, fontWeight = FontWeight.Bold)
                        Text("${s.duracaoMin} min · ${Dinheiro.formatar(s.valorCentavos)}")
                        Row {
                            TextButton(onClick = { editandoId = s.id }) { Text("EDITAR") }
                            TextButton(onClick = { removendoId = s.id }) { Text("REMOVER", color = Vermelho) }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { novo = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Novo serviço") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (novo) ServicoDialog(vm, servico = null, aoFechar = { novo = false })
    servicos.firstOrNull { it.id == editandoId }?.let { ServicoDialog(vm, it, aoFechar = { editandoId = null }) }
    servicos.firstOrNull { it.id == removendoId }?.let { s ->
        AlertDialog(
            onDismissRequest = { removendoId = null },
            title = { Text("Remover ${s.nome}?") },
            text = { Text("O serviço sai da lista. Agendamentos já feitos com ele não mudam.") },
            confirmButton = {
                TextButton(onClick = { vm.removerServico(s.id); removendoId = null }) { Text("REMOVER", color = Vermelho) }
            },
            dismissButton = { TextButton(onClick = { removendoId = null }) { Text("VOLTAR") } },
        )
    }
}

@Composable
private fun ServicoDialog(vm: SalaoViewModel, servico: Servico?, aoFechar: () -> Unit) {
    var nome by rememberSaveable { mutableStateOf(servico?.nome ?: "") }
    var duracao by rememberSaveable { mutableStateOf(servico?.duracaoMin?.toString() ?: "60") }
    var valor by rememberSaveable {
        mutableStateOf(servico?.let { Dinheiro.formatar(it.valorCentavos).removePrefix("R$").trim() } ?: "")
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(if (servico == null) "Novo serviço" else "Editar serviço") },
        text = {
            Column {
                Campo(nome, { nome = it }, "Nome (ex.: Escova)")
                Campo(duracao, { duracao = it }, "Duração em minutos", KeyboardType.Number)
                Campo(valor, { valor = it }, "Preço (R$)", KeyboardType.Decimal)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.salvarServico(servico?.id, nome, duracao, valor, aoFechar) }) { Text("SALVAR") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("CANCELAR") } },
    )
}
