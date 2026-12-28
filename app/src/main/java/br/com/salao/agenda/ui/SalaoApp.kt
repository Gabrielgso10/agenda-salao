package br.com.salao.agenda.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.backup.AvisoBackup
import br.com.salao.agenda.backup.avisoDeBackup
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.preferencias.Preferencias
import br.com.salao.agenda.ui.agenda.AgendaScreen
import br.com.salao.agenda.ui.ajustes.AjustesScreen
import br.com.salao.agenda.ui.backup.BackupScreen
import br.com.salao.agenda.ui.clientes.ClientesScreen
import br.com.salao.agenda.ui.components.Avisos
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.components.LocalFotos
import br.com.salao.agenda.ui.components.fotosDe
import br.com.salao.agenda.ui.components.rememberTrocaDeTema
import br.com.salao.agenda.ui.components.revelarTema
import br.com.salao.agenda.ui.financeiro.FinanceiroScreen
import br.com.salao.agenda.ui.servicos.ServicosScreen
import br.com.salao.agenda.ui.theme.Esmaltes
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.LocalCoresServicos
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.esmaltePorOrdem
import java.time.LocalDateTime
import kotlinx.coroutines.flow.collectLatest

private const val BACKUP = "backup"

/** Espaço que as listas deixam embaixo para a barra flutuante e o botão. */
val FOLGA_DA_BARRA = 184.dp

/** Textos das mensagens prontas, que a pessoa pode mudar em Configurações. */
@Immutable
data class ModelosWhatsApp(val confirmacao: String = WhatsApp.MODELO_CONFIRMACAO, val cobranca: String = WhatsApp.MODELO_COBRANCA)

val LocalModelosWhatsApp = staticCompositionLocalOf { ModelosWhatsApp() }

private fun ordem(rota: String?) = ABAS.indexOfFirst { it.rota == rota }

private typealias Troca = AnimatedContentTransitionScope<NavBackStackEntry>

/** Abas deslizam no sentido da barra; o backup nasce do ícone de nuvem, no canto de cima. */
private fun Troca.entrar(): EnterTransition {
    val de = initialState.destination.route
    val para = targetState.destination.route
    return when {
        para == BACKUP -> scaleIn(Movimento.amplo(), 0.3f, CANTO_DA_NUVEM) + fadeIn(tween(180))
        de == BACKUP -> scaleIn(Movimento.amplo(), 0.94f) + fadeIn(tween(220))
        else -> {
            val sentido = if (ordem(para) >= ordem(de)) 1 else -1
            slideInHorizontally(Movimento.amplo()) { sentido * it / 3 } + fadeIn(tween(220, 40)) + scaleIn(Movimento.amplo(), 0.96f)
        }
    }
}

private fun Troca.sair(): ExitTransition {
    val de = initialState.destination.route
    val para = targetState.destination.route
    return when {
        de == BACKUP -> scaleOut(Movimento.amplo(), 0.3f, CANTO_DA_NUVEM) + fadeOut(tween(200))
        para == BACKUP -> scaleOut(Movimento.amplo(), 0.94f) + fadeOut(tween(160))
        else -> {
            val sentido = if (ordem(para) >= ordem(de)) -1 else 1
            slideOutHorizontally(Movimento.amplo()) { sentido * it / 3 } + fadeOut(tween(140)) + scaleOut(Movimento.amplo(), 0.96f)
        }
    }
}

private val CANTO_DA_NUVEM = TransformOrigin(0.92f, 0f)

@Composable
fun SalaoApp(vm: SalaoViewModel, preferencias: Preferencias = (LocalContext.current.applicationContext as SalaoApplication).preferencias) {
    val contexto = LocalContext.current.applicationContext as SalaoApplication
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    // Um aviso novo substitui o anterior na hora, em vez de esperar na fila.
    LaunchedEffect(Unit) { vm.mensagens.collectLatest { snackbar.showSnackbar(it) } }
    val rota = nav.currentBackStackEntryAsState().value?.destination?.route ?: ABAS.first().rota

    val servicos by vm.servicos.collectAsStateWithLifecycle()
    val esmaltes = Esmaltes
    val cores = remember(servicos, esmaltes) { servicos.associate { it.nome.trim().lowercase() to esmaltePorOrdem(it.id) } }

    val ajustes by preferencias.ajustes.collectAsStateWithLifecycle()
    val modelos = remember(ajustes) { ModelosWhatsApp(ajustes.modeloConfirmacao, ajustes.modeloCobranca) }
    val troca = rememberTrocaDeTema()
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val fotos = remember(clientes) { fotosDe(clientes) }

    val backup by contexto.preferenciasBackup.estado.collectAsStateWithLifecycle()
    // Cópia feita: a notificação de backup parado perdeu o sentido.
    LaunchedEffect(backup.ultimoBackup) {
        val ultimo = backup.ultimoBackup
        if (ultimo != null && avisoDeBackup(ultimo, ultimo, LocalDateTime.now()) == null) AvisoBackup.retirar(contexto)
    }

    fun irParaAba(destino: String) = nav.navigate(destino) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val abrirBackup = { nav.navigate(BACKUP) { launchSingleTop = true } }

    // Notificação tocada. O atendimento é aberto pela própria Agenda.
    val destino by vm.destino.collectAsStateWithLifecycle()
    LaunchedEffect(destino) {
        when (val alvo = destino) {
            is SalaoViewModel.Destino.Atendimento -> {
                // Guardado no estado das abas, o backup reapareceria no lugar da Agenda.
                if (nav.currentDestination?.route == BACKUP) nav.popBackStack()
                if (nav.currentDestination?.route != "agenda") irParaAba("agenda")
            }
            SalaoViewModel.Destino.Backup -> { abrirBackup(); vm.destinoAberto(alvo) }
            null -> Unit
        }
    }

    CompositionLocalProvider(
        LocalContentColor provides Tinta,
        LocalTextStyle provides MaterialTheme.typography.bodyLarge,
        LocalCoresServicos provides cores,
        LocalModelosWhatsApp provides modelos,
        LocalFotos provides fotos,
    ) {
        Box(Modifier.fillMaxSize().revelarTema(troca).background(Fundo)) {
            ComPalco(avisos = { Avisos(snackbar, Modifier.align(Alignment.TopCenter)) }) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Cabecalho(rota, aoVoltar = { nav.popBackStack() }, aoAbrirBackup = abrirBackup)
                    NavHost(
                        nav,
                        startDestination = "agenda",
                        modifier = Modifier.fillMaxSize(),
                        enterTransition = { entrar() },
                        exitTransition = { sair() },
                        popEnterTransition = { entrar() },
                        popExitTransition = { sair() },
                    ) {
                        composable("agenda") { AgendaScreen(vm, backup, abrirBackup) }
                        composable("financeiro") { FinanceiroScreen(vm) }
                        composable("clientes") { ClientesScreen(vm) }
                        composable("servicos") { ServicosScreen(vm) }
                        composable("ajustes") { AjustesScreen(vm, preferencias, troca, aoAbrirBackup = abrirBackup) }
                        composable(BACKUP) { BackupScreen(snackbar) }
                    }
                }
                Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
                    AnimatedVisibility(
                        rota != BACKUP,
                        enter = slideInVertically(Movimento.amplo()) { it * 2 },
                        exit = slideOutVertically(Movimento.amplo()) { it * 2 },
                    ) {
                        BarraNavegacao(
                            rota,
                            aoEscolher = ::irParaAba,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

/** O título da tela rola no mesmo sentido em que as abas deslizam. */
@Composable
private fun Cabecalho(rota: String, aoVoltar: () -> Unit, aoAbrirBackup: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 8.dp, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            rota == BACKUP,
            enter = expandHorizontally(Movimento.amplo()) + fadeIn(),
            exit = shrinkHorizontally(Movimento.amplo()) + fadeOut(),
        ) {
            IconButton(onClick = aoVoltar) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar") }
        }
        AnimatedContent(
            rota,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            transitionSpec = {
                val sentido = if (targetState == BACKUP || ordem(targetState) > ordem(initialState)) 1 else -1
                (slideInVertically(Movimento.amplo()) { sentido * it } + fadeIn()) togetherWith
                    (slideOutVertically(Movimento.amplo()) { -sentido * it } + fadeOut()) using SizeTransform(clip = false)
            },
            label = "titulo",
        ) { r ->
            Text(
                ABAS.firstOrNull { it.rota == r }?.titulo ?: "Backup",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        AnimatedVisibility(rota != BACKUP, enter = scaleIn(Movimento.elastico()) + fadeIn(), exit = scaleOut() + fadeOut()) {
            IconButton(onClick = aoAbrirBackup) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = "Backup na planilha Google")
            }
        }
    }
}
