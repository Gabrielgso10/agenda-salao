package br.com.salao.agenda.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.salao.agenda.ui.agenda.AgendaScreen
import br.com.salao.agenda.ui.clientes.ClientesScreen
import br.com.salao.agenda.ui.financeiro.FinanceiroScreen
import br.com.salao.agenda.ui.servicos.ServicosScreen
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.Painel

private data class Aba(val rota: String, val rotulo: String, val icone: ImageVector)

private val ABAS = listOf(
    Aba("agenda", "Agenda", Icons.Default.CalendarMonth),
    Aba("financeiro", "Financeiro", Icons.Default.Payments),
    Aba("clientes", "Clientes", Icons.Default.Groups),
    Aba("servicos", "Serviços", Icons.Default.ContentCut),
)

@Composable
fun SalaoApp(vm: SalaoViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.mensagens.collect { snackbar.showSnackbar(it) } }
    val rotaAtual = nav.currentBackStackEntryAsState().value?.destination?.route

    Scaffold(
        containerColor = Fundo,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Painel) {
                ABAS.forEach { aba ->
                    NavigationBarItem(
                        selected = rotaAtual == aba.rota,
                        onClick = {
                            nav.navigate(aba.rota) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(aba.icone, contentDescription = null) },
                        label = { Text(aba.rotulo) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Agenda do Salão",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            NavHost(nav, startDestination = "agenda") {
                composable("agenda") { AgendaScreen(vm) }
                composable("financeiro") { FinanceiroScreen(vm) }
                composable("clientes") { ClientesScreen(vm) }
                composable("servicos") { ServicosScreen(vm) }
            }
        }
    }
}
