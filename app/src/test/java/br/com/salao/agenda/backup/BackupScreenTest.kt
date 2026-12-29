package br.com.salao.agenda.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import br.com.salao.agenda.ui.backup.BackupViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.ui.backup.BackupScreen
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun celularNovoPermiteEscolherBackupSemGravar() {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val snackbar = SnackbarHostState()
        compose.setContent { TemaSalao { ComPalco { BackupScreen(snackbar) } } }
        compose.onNodeWithText("Restaurar backup existente").performClick()
        val confirmar = compose.onNodeWithText("Ver prévia")
        confirmar.assertIsNotEnabled()
        val campo = compose.onNode(hasSetTextAction())
        campo.performTextReplacement("https://outro.example/abc")
        confirmar.assertIsNotEnabled()
        campo.performTextReplacement("https://docs.google.com/spreadsheets/d/abc/edit")
        confirmar.assertIsEnabled()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitForIdle()
        assertNull(app.preferenciasBackup.estado.value.planilhaId)
    }

    @Test fun mostraResumoAntesDeSubstituirEPermiteCancelar() {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val repo = app.repository
        val hoje = LocalDate.now()
        val esperado = runBlocking {
            val vazio = repo.exportar()
            val cliente = repo.cadastrarCliente("Sintética", "")
            val servico = repo.salvarServico(null, "Corte", 60, 12000)
            val id = repo.agendar(cliente, "Corte", hoje.minusDays(2).toString(), "14:00", 60, 12000, servico)
            repo.registrarPagamento(id, 4000, "Pix")
            repo.parcelar(id, 2, hoje.toString())
            val origem = repo.exportar()
            repo.importar(vazio)
            repo.cadastrarCliente("Local", "")
            origem.copy(parcelas = origem.parcelas.map {
                if (it.numero == 1) it.copy(vencimento = hoje.minusDays(1).toString()) else it
            })
        }
        val planilha = ModeloPlanilha.paraAbas(esperado, "2026-01-01T12:00", "teste")
        val antes = runBlocking { repo.exportar() }
        app.preferenciasBackup.registrarRestauracao("abc")
        var leituras = 0
        val api = object : PlanilhasApi {
            override suspend fun contaAtual() = "dono-teste"
            override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(copia: CopiaPorData) = Unit
            override suspend fun proprietario(id: String) = "dono-teste"
            override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> {
                leituras++
                return planilha
            }
            override suspend fun criar(titulo: String, abas: List<String>): String = error("criação indevida")
            override suspend fun garantirAbas(id: String, abas: List<String>) = error("alteração indevida")
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) = error("gravação indevida")
        }
        val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("teste") }, { api }, {})
        val snackbar = SnackbarHostState()
        compose.setContent { TemaSalao { ComPalco { BackupScreen(snackbar, vm) } } }
        fun abrir() {
            compose.onNodeWithText("Restaurar dados da planilha").performScrollTo().performClick()
            compose.onNodeWithText("Ver prévia").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar esta cópia?").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Clientes: 1", substring = true).assertExists()
            compose.onNodeWithText("Parcelas: 2", substring = true).assertExists()
            compose.onNodeWithText("01/01/2026 12:00", substring = true).assertExists()
            compose.onNodeWithText("Fotos não estão", substring = true).assertExists()
        }
        abrir()
        compose.onNodeWithText("Cancelar").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(antes, runBlocking { repo.exportar() })
        assertNull(vm.previa.value)
        abrir()
        compose.onNodeWithText("Restaurar").performScrollTo().performClick()
        compose.waitUntil(10000) {
            compose.waitForIdle()
            vm.previa.value == null && !vm.ocupado.value
        }
        assertEquals(esperado, runBlocking { repo.exportar() })
        assertEquals(8000L, runBlocking { repo.pedidos.first().single().saldo })
        assertEquals(listOf(4000L, 4000L), esperado.parcelas.map { it.valorCentavos })
        assertEquals(1, runBlocking { repo.parcelasAtrasadas().size })
        assertEquals("abc", vm.estado.value.planilhaId)
        assertNull(vm.estado.value.ultimoErro)
        assertEquals(2, leituras)
        assertNull(vm.estado.value.ultimoBackup)
    }

    @Test fun desconectarExplicaEDeixaRetomarSemDuplicar() {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val prefs = app.preferenciasBackup
        prefs.registrarSucesso("abc", "2026-03-01T12:00", "A")
        prefs.definirAutomatico(true)
        val destinos = mutableListOf<String>()
        val api = object : PlanilhasApi {
            override suspend fun contaAtual() = "dono-teste"
            override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(copia: CopiaPorData) = Unit
            override suspend fun proprietario(id: String): String {
                if (id == "pendente") throw PlanilhasHttp.ErroHttp(404, "")
                return "A"
            }
            override suspend fun criar(titulo: String, abas: List<String>) = "pendente"
            override suspend fun garantirAbas(id: String, abas: List<String>) = Unit
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) { destinos.add(id) }
            override suspend fun ler(id: String, abas: List<String>) = error("leitura indevida")
        }
        val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("teste") }, { api }, {})
        val snackbar = SnackbarHostState()
        compose.setContent { TemaSalao { ComPalco { BackupScreen(snackbar, vm) } } }
        compose.onNodeWithText("Desconectar planilha").performScrollTo().performClick()
        compose.onNodeWithText("O backup automático será desligado", substring = true).assertExists()
        compose.onNodeWithText("A planilha continua", substring = true).assertExists()
        compose.onNodeWithText("Desconectar").performClick()
        compose.waitForIdle()
        assertNull(vm.estado.value.planilhaId)
        assertEquals(false, vm.estado.value.automatico)
        compose.onNodeWithText("Criar nova planilha").performScrollTo().performClick()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Criar nova planilha").performScrollTo().performClick()
        compose.onNodeWithText("Criar e enviar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tentar envio pendente").assertExists()
        compose.onNodeWithText("Retomar planilha anterior").assertDoesNotExist()
        compose.onNodeWithText("Backup automático diário").assertDoesNotExist()
        compose.onNodeWithText("Desconectar planilha").performScrollTo().performClick()
        compose.onNodeWithText("Desconectar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tentar envio pendente").assertExists()
        assertEquals("2026-03-01T12:00", vm.estado.value.ultimoEnvio)
        compose.onNodeWithText("Retomar planilha anterior").performScrollTo().performClick()
        compose.onNodeWithText("Substituir cópia").performClick()
        compose.waitUntil(10000) {
            compose.waitForIdle()
            vm.estado.value.planilhaId == "abc"
        }
        assertEquals(listOf("abc"), destinos)
        assertEquals(false, vm.estado.value.automatico)
    }

    @Test fun celularNovoAchaCopiaPorDataETrazConfiguracoes() {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val origem = runBlocking { app.repository.cadastrarCliente("Sintética", ""); app.repository.exportar() }
        runBlocking { app.repository.importar(origem.copy(clientes = emptyList())) }
        val ajustes = br.com.salao.agenda.preferencias.Ajustes(antecedenciaMin = 60)
        val quando = java.time.LocalDateTime.parse("2026-12-27T22:10")
        val lidas = mutableListOf<String>()
        val api = object : PlanilhasApi {
            override suspend fun contaAtual() = "A"
            override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
            override suspend fun copias() = listOf(
                CopiaPorData("velha", "abc", quando.minusDays(9), "v"), CopiaPorData("ontem", "abc", quando, "o"),
            )
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = error("gravação indevida")
            override suspend fun descartarCopia(copia: CopiaPorData) = error("gravação indevida")
            override suspend fun proprietario(id: String) = "A"
            override suspend fun criar(titulo: String, abas: List<String>) = error("criação indevida")
            override suspend fun garantirAbas(id: String, abas: List<String>) = error("alteração indevida")
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) = error("gravação indevida")
            override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> {
                lidas += id
                return ModeloPlanilha.paraAbas(origem, "2026-12-27T22:10", "t", ajustes)
            }
        }
        val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("teste") }, { api }, {})
        val snackbar = SnackbarHostState()
        compose.setContent { TemaSalao { ComPalco { BackupScreen(snackbar, vm) } } }
        compose.onNodeWithText("Procurar cópias por data").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("27 de dezembro de 2026").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("18 de dezembro de 2026").assertExists()
        // Um item só para o leitor de tela: dia e hora no mesmo nó.
        compose.onNodeWithText("27 de dezembro de 2026").assert(hasText("Domingo, às 22:10", substring = true))
        compose.onNodeWithText("27 de dezembro de 2026").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar esta cópia?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Trazer as configurações").performScrollTo().assertIsOn()
        compose.onNodeWithText("Restaurar").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.waitForIdle(); vm.previa.value == null && !vm.ocupado.value }
        assertEquals(listOf("ontem"), lidas)
        assertEquals(1, runBlocking { app.repository.exportar() }.clientes.size)
        assertEquals(60, app.preferencias.ajustes.value.antecedenciaMin)
        assertNull(vm.estado.value.planilhaId)
        assertEquals("abc", vm.estado.value.anterior)
        compose.onNodeWithText("Retomar planilha anterior").assertExists()

        // Já com outra planilha conectada, a prévia diz que a origem da cópia não será conectada.
        compose.runOnUiThread { app.preferenciasBackup.registrarSucesso("outra", "2026-12-28T10:00", "A") }
        compose.onNodeWithText("Ver cópias por data").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("27 de dezembro de 2026").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("27 de dezembro de 2026").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar esta cópia?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("é de outra planilha, que não será conectada", substring = true).assertExists()
        compose.onNodeWithText("Cancelar").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar esta cópia?").fetchSemanticsNodes().isEmpty() }

        // Desconectada, a prévia diz que a anterior continua retomável.
        compose.runOnUiThread { app.preferenciasBackup.desconectar() }
        compose.onNodeWithText("Procurar cópias por data").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("27 de dezembro de 2026").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("27 de dezembro de 2026").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar esta cópia?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("continua disponível em Retomar planilha anterior", substring = true).assertExists()
    }
}
