package br.com.salao.agenda.ui.financeiro

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun FinanceiroScreen(vm: SalaoViewModel) {
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    val recebido = pedidos.sumOf { it.recebido }
    val pendente = pedidos.sumOf { it.saldo }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Cartao {
                Text("RECEBIDO (TOTAL)")
                Text(Dinheiro.formatar(recebido), color = Verde, style = MaterialTheme.typography.headlineMedium)
            }
            Cartao {
                Text("A RECEBER (EM ABERTO)")
                Text(Dinheiro.formatar(pendente), color = Vermelho, style = MaterialTheme.typography.headlineMedium)
            }
            Text("Pedidos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp))
            if (pedidos.isEmpty()) Vazio("Nenhum pedido registrado.")
        }
        items(pedidos, key = { it.id }) { p ->
            Cartao {
                Text("${p.codigo} · ${p.nome}" + if (p.cancelado) " · CANCELADO" else "", fontWeight = FontWeight.Bold)
                Text("${p.servico} · ${LocalDate.parse(p.data).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}")
                Text("Recebido: ${Dinheiro.formatar(p.recebido)}", color = Verde)
                Text("Pendente: ${Dinheiro.formatar(p.saldo)}", color = Vermelho)
            }
        }
    }
}
