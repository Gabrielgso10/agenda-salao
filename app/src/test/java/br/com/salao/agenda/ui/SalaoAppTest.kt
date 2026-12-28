package br.com.salao.agenda.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Percorre os caminhos do dia a dia pela interface inteira, com a barra, as folhas e os avisos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class SalaoAppTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm = SalaoViewModel(repo)

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    private fun abrirApp() = compose.setContent { TemaSalao { SalaoApp(vm) } }

    // O prazo é de relógio real: numa máquina ocupada, só abrir a primeira tela já passou de 5 segundos.
    private fun esperar(texto: String) =
        compose.waitUntil(15_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }

    @Test fun agendaPelaBuscaDeClienteEPeloCatalogo() {
        runBlocking {
            repo.cadastrarCliente("Ana Souza", "")
            repo.cadastrarCliente("Beatriz Lima", "")
            repo.salvarServico(null, "Escova", 45, 8000)
        }
        abrirApp()
        compose.onNodeWithText("Agendar").performClick()
        compose.onNodeWithText("Buscar cliente").performTextInput("bea")
        compose.onNodeWithText("Ana Souza").assertDoesNotExist()
        compose.onNodeWithText("Beatriz Lima").performClick()
        compose.onNodeWithText("Escova").performClick()
        compose.onNodeWithText("Horário (ex.: 1430 ou 14:30)").performTextInput("1430")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first() }.isNotEmpty() }
        val p = runBlocking { repo.pedidos.first().single() }
        assertEquals(listOf("Beatriz Lima", "Escova", "14:30", 45, 8000L), listOf(p.nome, p.servico, p.hora, p.duracaoMin, p.valorCentavos))
        // A folha fecha e o atendimento aparece na linha do tempo.
        esperar("14:30")
        compose.onNodeWithText("Novo agendamento").assertDoesNotExist()
    }

    @Test fun recebePagamentoPeloCartaoDaAgendaEVoltaParaALista() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana Souza", "")
            repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
        }
        abrirApp()
        esperar("Ana Souza")
        compose.onNodeWithText("Ana Souza").performClick()
        compose.onNodeWithText("Receber pagamento").performClick()
        compose.onNodeWithText("Registrar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first().single().quitado } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Fechar").performClick()
        esperar("Pago")
        assertTrue(compose.onAllNodesWithText("Receber pagamento").fetchSemanticsNodes().isEmpty())
    }

    @Test fun excluirPedidoFechaAFolha() {
        runBlocking {
            val cli = repo.cadastrarCliente("Ana Souza", "")
            repo.agendar(cli, "Escova", LocalDate.now().toString(), "10:00", 60, 8000)
        }
        abrirApp()
        esperar("Ana Souza")
        compose.onNodeWithText("Ana Souza").performClick()
        compose.onNodeWithText("Excluir").performClick()
        // Com a confirmação aberta, só ela existe para o leitor de tela.
        compose.onNodeWithText("Excluir").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first() }.isEmpty() }
        esperar("Dia livre")
        compose.onNodeWithText("Receber pagamento").assertDoesNotExist()
    }

    @Test fun trocaDeDiaPelosBotoesEVoltaParaHoje() {
        abrirApp()
        compose.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
        repeat(8) { compose.onNodeWithContentDescription("Próximo dia").performClick() }
        val data = LocalDate.now().plusDays(8).format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("pt-BR")))
        compose.onNodeWithText(data).assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar para hoje").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
        compose.onNodeWithText("Hoje").assertIsDisplayed()
    }

    @Test fun navegaPelasAbasEPeloBackup() {
        abrirApp()
        compose.onNodeWithText("Financeiro").performClick()
        compose.onNodeWithText("Recebido no mês").assertIsDisplayed()
        compose.onNodeWithText("Serviços").performClick()
        esperar("Monte o seu cardápio")
        compose.onNodeWithContentDescription("Backup na planilha Google").performClick()
        compose.onNodeWithText("Restaurar backup existente").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        esperar("Monte o seu cardápio")
    }

    @Test fun cadastraClienteNovaSemSairDoAgendamento() {
        abrirApp()
        compose.onNodeWithText("Agendar").performClick()
        compose.onNodeWithText("Horário (ex.: 1430 ou 14:30)").performTextInput("1430")
        compose.onNodeWithText("Buscar cliente").performTextInput("Carla Dias")
        compose.onNodeWithText("Cadastrar “Carla Dias”").performClick()
        esperar("Nova cliente")
        compose.onNodeWithText("Observações (alergia, tinta, preferência)").performTextInput("Alergia a amônia")
        compose.onAllNodesWithText("Salvar").onLast().performClick()
        // Volta ao agendamento com ela escolhida e o que já estava preenchido.
        esperar("Trocar")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nome completo").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Alergia a amônia").assertExists()
        compose.onNodeWithText("14:30", substring = true).assertExists()
        compose.onNodeWithText("Nome do serviço").performScrollTo().performTextInput("Corte")
        compose.onNodeWithText("Valor (R$)").performScrollTo().performTextInput("50")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pedidos.first() }.isNotEmpty() }
        val p = runBlocking { repo.pedidos.first().single() }
        assertEquals(listOf("Carla Dias", "14:30", "Alergia a amônia"), listOf(p.nome, p.hora, p.observacoesCliente))
    }

    @Test fun telefoneDigitadoNaBuscaVaiParaOCampoDeTelefone() {
        abrirApp()
        compose.onNodeWithText("Agendar").performClick()
        compose.onNodeWithText("Buscar cliente").performTextInput("11987654321")
        compose.onNodeWithText("Cadastrar “11987654321”").performClick()
        esperar("Nome completo")
        compose.onNode(hasText("WhatsApp com DDD (opcional)") and hasText("11987654321")).assertExists()
    }

    @Test fun cadastroRepetidoAvisaEDeixaUsarAClienteQueJaExiste() {
        val ana = runBlocking { repo.cadastrarCliente("Ana Souza", "(11) 98765-4321") }
        abrirApp()
        compose.onNodeWithText("Agendar").performClick()
        esperar("Ana Souza")
        compose.onNodeWithText("Buscar cliente").performTextInput("ana souza")
        compose.onNodeWithText("Cadastrar “ana souza”").performClick()
        esperar("Já existe no cadastro")
        compose.onNodeWithText("Usar cliente já cadastrada").performScrollTo().performClick()
        esperar("Trocar")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nome completo").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Ana Souza").assertExists()
        assertEquals(listOf(ana), runBlocking { repo.clientes.first() }.map { it.id })
    }

    @Test fun nomeIgualNaoImpedeCadastrarOutraCliente() {
        runBlocking { repo.cadastrarCliente("Ana Souza", "") }
        abrirApp()
        compose.onNodeWithText("Clientes").performClick()
        esperar("Ana Souza")
        compose.onNodeWithText("Nova cliente").performClick()
        esperar("Nome completo")
        compose.onNodeWithText("Nome completo").performTextInput("Ana Souza")
        esperar("Já existe no cadastro")
        // Fora do agendamento não há onde usar a cliente existente.
        compose.onNodeWithText("Usar cliente já cadastrada").assertDoesNotExist()
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.clientes.first() }.size == 2 }
    }

    @Test fun tocarNoEspacoLivrePreencheAHora() {
        val amanha = LocalDate.now().plusDays(1).toString()
        runBlocking {
            val cli = repo.cadastrarCliente("Ana Souza", "")
            repo.agendar(cli, "Escova", amanha, "09:00", 60, 8000)
            repo.agendar(cli, "Corte", amanha, "10:40", 60, 8000)
        }
        abrirApp()
        compose.onNodeWithContentDescription("Próximo dia").performClick()
        esperar("40 min livre")
        // Para quem usa o leitor de tela, a hora é dita.
        compose.onNodeWithContentDescription("Livre das 10:00 às 10:40").assertExists()
        compose.onNodeWithText("40 min livre").performClick()
        esperar("Novo agendamento")
        compose.onNode(hasText("Horário (ex.: 1430 ou 14:30)") and hasText("10:00")).assertExists()
        compose.onNode(hasText("Duração (min)") and hasText("40")).assertExists()
        compose.onNodeWithContentDescription("Fechar").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Novo agendamento").fetchSemanticsNodes().isEmpty() }

        compose.onNodeWithText("Livre a partir das 11:40").performClick()
        esperar("Novo agendamento")
        compose.onNode(hasText("Horário (ex.: 1430 ou 14:30)") and hasText("11:40")).assertExists()
        compose.onNodeWithContentDescription("Fechar").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Novo agendamento").fetchSemanticsNodes().isEmpty() }

        // O botão continua abrindo sem hora.
        compose.onNodeWithText("Agendar").performClick()
        esperar("Novo agendamento")
        compose.onNodeWithText("11:40").assertDoesNotExist()
    }

    @Test fun lembreteTocadoAbreOAtendimentoDeQualquerTela() {
        val dia = LocalDate.now().plusDays(9)
        val id = runBlocking { repo.agendar(repo.cadastrarCliente("Bia Reis", "", observacoes = "Prefere silêncio"), "Corte", dia.toString(), "10:00", 60, 8000) }
        abrirApp()
        for (sair in listOf<() -> Unit>(
            { compose.onNodeWithText("Financeiro").performClick() },
            { compose.onNodeWithContentDescription("Backup na planilha Google").performClick() },
            {},
        )) {
            sair()
            compose.waitForIdle()
            compose.runOnIdle { vm.irParaAtendimento(id) }
            esperar("Receber pagamento")
            compose.onNodeWithText("Prefere silêncio").assertExists()
            compose.onNodeWithContentDescription("Fechar").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Receber pagamento").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText(dia.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("pt-BR")))).assertIsDisplayed()
        }
        // Depois disso as abas seguem funcionando.
        compose.onNodeWithText("Financeiro").performClick()
        compose.onNodeWithText("Recebido no mês").assertIsDisplayed()
    }

    @Test fun notificacaoTocadaComOAppFechadoAbreOAtendimento() {
        val id = runBlocking { repo.agendar(repo.cadastrarCliente("Bia Reis", ""), "Corte", LocalDate.now().plusDays(3).toString(), "10:00", 60, 8000) }
        vm.irParaAtendimento(id)
        // Com a tela parada, a resposta do banco só chega se a fila principal andar.
        compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); vm.destino.value != null }
        abrirApp()
        esperar("Receber pagamento")
    }

    @Test fun notificacaoDeBackupComOAppFechadoAbreOBackup() {
        vm.irParaBackup()
        abrirApp()
        esperar("Restaurar backup existente")
        assertEquals(null, vm.destino.value)
    }

    @Test fun lembreteDeAtendimentoExcluidoSoAvisa() {
        abrirApp()
        compose.runOnIdle { vm.irParaAtendimento(99) }
        esperar("Esse atendimento não está mais na agenda.")
        assertEquals(null, vm.destino.value)
    }

    @Test fun avisaBackupParadoEPodeSerAdiado() {
        runBlocking { db.dao().inserirCliente(Cliente(nome = "Ana", cadastradoEm = "2026-01-01")) }
        abrirApp()
        esperar("Fazer backup")
        compose.onNodeWithText("Fazer backup").performClick()
        esperar("Restaurar backup existente")
        compose.onNodeWithContentDescription("Voltar").performClick()
        esperar("Fazer backup")
        compose.onNodeWithContentDescription("Lembrar do backup amanhã").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Fazer backup").fetchSemanticsNodes().isEmpty() }
    }

    @Config(qualifiers = "+pt-rBR")
    @Test fun recebimentoDeOntemFicaComADataDeOntem() {
        val ontem = LocalDate.now().minusDays(1)
        runBlocking { repo.agendar(repo.cadastrarCliente("Ana Souza", ""), "Escova", LocalDate.now().toString(), "10:00", 60, 8000) }
        abrirApp()
        esperar("Ana Souza")
        compose.onNodeWithText("Ana Souza").performClick()
        compose.onNodeWithText("Receber pagamento").performClick()
        compose.onNodeWithText("Hoje").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Usar o modo de entrada de texto").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(ontem.format(DateTimeFormatter.ofPattern("ddMMyyyy")))
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText(ontem.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).assertExists()
        compose.onNodeWithText("Registrar").performClick()
        compose.waitUntil(5_000) { runBlocking { repo.pagamentos.first() }.isNotEmpty() }
        assertEquals(ontem.toString(), runBlocking { repo.pagamentos.first().single().data })
    }

    @Test fun conferenciaMostraOQuePrecisaDeAtencaoELevaAoBackup() {
        abrirApp()
        compose.onNodeWithText("Ajustes").performClick()
        esperar("Está tudo funcionando?")
        compose.onNodeWithText("Está tudo funcionando?").performScrollTo()
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.3f, durationMillis = 500) }
        compose.onNodeWithText("Está tudo funcionando?").performClick()
        esperar("Este celular ainda não enviou nenhuma cópia.")
        compose.onNodeWithText("Abrir backup").performScrollTo().performClick()
        esperar("Restaurar backup existente")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Este celular ainda não enviou nenhuma cópia.").assertDoesNotExist()
    }
}
