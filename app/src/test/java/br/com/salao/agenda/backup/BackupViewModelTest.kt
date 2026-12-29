package br.com.salao.agenda.backup

import android.app.PendingIntent
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.ui.backup.BackupViewModel
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.google.android.gms.common.internal.safeparcel.SafeParcelableSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupViewModelTest {
    @Test fun restaurarCom401DescartaTokenSemAlterarAgenda() = verificarFalha(401, true)

    @Test fun enviarCom403PreservaVinculoSemCriarOutraPlanilha() = verificarFalha(403, false)

    @Test fun erroDeCadastroNoGoogleNaoApareceComoCancelamento() {
        val (msg, erro) = consentir(respostaDoGoogle(Status(CommonStatusCodes.DEVELOPER_ERROR)), ok = false)
        assertTrue(msg, msg.contains("Google Cloud") && msg.contains("erro 10"))
        assertEquals(msg, erro)
    }

    @Test fun consoleMalConfiguradoEReconhecidoPelaMensagemDoGoogle() {
        val status = Status(CommonStatusCodes.INTERNAL_ERROR, "[28444] Developer console is not set up correctly.")
        val (msg, _) = consentir(respostaDoGoogle(status), ok = false)
        assertTrue(msg, msg.contains("Google Cloud") && msg.contains("28444"))
    }

    @Test fun faltaDeInternetNoConsentimentoEInformada() {
        val (msg, _) = consentir(respostaDoGoogle(Status(CommonStatusCodes.NETWORK_ERROR)), ok = false)
        assertTrue(msg, msg.contains("internet"))
    }

    @Test fun outroErroMostraOCodigoDoGoogle() {
        val (msg, _) = consentir(respostaDoGoogle(Status(CommonStatusCodes.INTERNAL_ERROR)), ok = false)
        assertTrue(msg, msg.contains("erro 8"))
    }

    @Test fun cancelamentoNaoFicaRegistradoComoErro() {
        for (dados in listOf(null, Intent(), respostaDoGoogle(Status.RESULT_CANCELED))) {
            val (msg, erro) = consentir(dados, ok = false)
            assertTrue(msg, msg.startsWith("A conexão com a conta Google não foi concluída."))
            assertNull(erro)
        }
    }

    @Test fun telaDoGoogleQueNaoAbriuNaoECancelamento() {
        val dados = Intent(ActivityResultContracts.StartIntentSenderForResult.ACTION_INTENT_SENDER_REQUEST)
        val (msg, erro) = consentir(dados, ok = false)
        assertTrue(msg, msg.contains("abrir a tela"))
        assertEquals(msg, erro)
    }

    /** O Android pode encerrar o app enquanto a tela do Google está aberta; a ação pedida se perde, a autorização não. */
    @Test fun autorizacaoDepoisDeOAppSerRecriadoPedeParaTocarDeNovo() {
        val (msg, erro) = consentir(Intent(), ok = true, comPedido = false)
        assertTrue(msg, msg.contains("Toque de novo"))
        assertNull(erro)
    }

    @Test fun erroAoPedirAcessoTambemMostraOMotivo() {
        val (msg, _) = comViewModel({ throw ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR)) }) { it.fazerBackup() }
        assertTrue(msg, msg.contains("Google Cloud"))
    }

    @Test fun tokenSemRedeOuComLoginObrigatorioMostraAMesmaOrientacaoDoWorker() {
        for (codigo in listOf(CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.SIGN_IN_REQUIRED)) {
            val erro = ApiException(Status(codigo, "ficticio"))
            val (msg, salvo) = comViewModel({ throw erro }) { it.fazerBackup() }
            assertEquals(traduzirFalha(erro).mensagem, msg)
            assertEquals(msg, salvo)
            assertTrue(msg.contains(if (codigo == CommonStatusCodes.NETWORK_ERROR) "internet" else "reconectada"))
        }
    }

    @Test fun sheetsApiDesativadaEInformadaNoBackupENaRestauracao() {
        val corpo = """{"error": {"code": 403, "message": "Google Sheets API has not been used in project 1 before or it is disabled.", "status": "PERMISSION_DENIED"}}"""
        for (acao in listOf<(BackupViewModel) -> Unit>({ it.fazerBackup() }, { it.restaurar("abc") })) {
            MockWebServer().use { servidor ->
                servidor.start()
                servidor.enqueue(MockResponse().setResponseCode(403).setBody(corpo))
                val api = PlanilhasHttp(servidor.url("/sheets").toString()) { "ficticio" }
                val (msg, _) = comViewModel({ ContaGoogle.Resultado.Token("ficticio") }, api, acao)
                assertEquals(traduzirFalha(PlanilhasHttp.ErroHttp(403, corpo)).mensagem, msg)
                assertTrue(msg, msg.contains("Google Sheets API está desativada"))
            }
        }
    }

    @Test fun sugereBackupDiarioSoDepoisDaPrimeiraCopia() {
        val api = object : PlanilhasApi {
            override suspend fun contaAtual() = "dono-teste"
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(id: String) = Unit
            override suspend fun proprietario(id: String) = "dono-teste"
            override suspend fun criar(titulo: String, abas: List<String>) = "nova"
            override suspend fun garantirAbas(id: String, abas: List<String>) = Unit
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) = Unit
            override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> = error("não deveria ler")
        }
        lateinit var vm: BackupViewModel
        comViewModel({ ContaGoogle.Resultado.Token("ficticio") }, api) { vm = it; it.fazerBackup() }
        assertTrue(vm.sugerirAutomatico.value)
        vm.sugestaoVista()
        runBlocking {
            Dispatchers.setMain(Dispatchers.Unconfined)
            try {
                vm.fazerBackup()
                withTimeout(10000) { vm.mensagens.first(); vm.ocupado.first { !it } }
            } finally {
                Dispatchers.resetMain()
            }
        }
        assertEquals(false, vm.sugerirAutomatico.value)
    }

    private fun respostaDoGoogle(status: Status) =
        Intent().also { SafeParcelableSerializer.serializeToIntentExtra(status, it, "status") }

    private fun consentir(dados: Intent?, ok: Boolean, comPedido: Boolean = true): Pair<String, String?> {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val tela = PendingIntent.getActivity(app, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        return comViewModel({ ContaGoogle.Resultado.PrecisaConsentimento(tela) }) {
            if (comPedido) it.fazerBackup()
            it.aoConsentir(dados, ok)
        }
    }

    /** Devolve a mensagem mostrada e o erro que ficou registrado na tela de backup. */
    private fun comViewModel(
        autorizar: suspend () -> ContaGoogle.Resultado,
        api: PlanilhasApi? = null,
        acao: (BackupViewModel) -> Unit,
    ): Pair<String, String?> = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        app.preferenciasBackup.desconectar()
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = BackupViewModel(app, autorizar, criarApi = { api ?: error("não deveria chamar a planilha") }, descartarToken = {})
            acao(vm)
            withTimeout(10000) {
                val aviso = vm.mensagens.first()
                vm.ocupado.first { !it }
                aviso to vm.estado.value.ultimoErro
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun verificarFalha(codigo: Int, restaurar: Boolean) = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        app.repository.cadastrarCliente("Teste local", "")
        val antes = app.repository.exportar()
        app.preferenciasBackup.registrarSucesso("original", "2026-12-19T09:00")
        val anterior = app.preferenciasBackup.estado.value
        val descartados = mutableListOf<String>()
        MockWebServer().use { servidor ->
            servidor.start()
            servidor.enqueue(MockResponse().setResponseCode(codigo))
            servidor.enqueue(MockResponse().setResponseCode(500))
            Dispatchers.setMain(Dispatchers.Unconfined)
            try {
                val vm = BackupViewModel(
                    app,
                    autorizar = { ContaGoogle.Resultado.Token("ficticio") },
                    criarApi = { token -> PlanilhasHttp(servidor.url("/sheets").toString()) { token } },
                    descartarToken = { descartados.add(it) },
                )
                if (restaurar) vm.restaurar("outra") else vm.fazerBackup()
                val mensagem = withTimeout(10000) {
                    val aviso = vm.mensagens.first()
                    vm.ocupado.first { !it }
                    aviso
                }
                assertEquals(antes, app.repository.exportar())
                assertEquals(anterior.copy(ultimoErro = mensagem), vm.estado.value)
                assertEquals(1, servidor.requestCount)
                assertEquals("GET", servidor.takeRequest().method)
                assertEquals(if (codigo == 401) listOf("ficticio") else emptyList<String>(), descartados)
                assertTrue(mensagem.contains(if (codigo == 401) "reconectada" else "403"))
            } finally {
                Dispatchers.resetMain()
            }
        }
    }

    @Test fun consentimentoParaRetomarNaoPodeSerReutilizado() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val tela = PendingIntent.getActivity(app, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        app.preferenciasBackup.registrarSucesso("abc", "2026-03-04T12:00", "A")
        app.preferenciasBackup.desconectar()
        var envios = 0
        val api = object : PlanilhasApi {
            override suspend fun contaAtual() = "dono-teste"
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(id: String) = Unit
            override suspend fun proprietario(id: String) = "A"
            override suspend fun criar(titulo: String, abas: List<String>) = error("criação indevida")
            override suspend fun garantirAbas(id: String, abas: List<String>) = Unit
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) { envios++ }
            override suspend fun ler(id: String, abas: List<String>) = error("leitura indevida")
        }
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = BackupViewModel(app, { ContaGoogle.Resultado.PrecisaConsentimento(tela) }, { api }, {}, { "teste" })
            val escolha = vm.estado.value
            vm.reconectar(escolha, nova = false)
            vm.aoConsentir(Intent(), false)
            assertEquals(0, envios)
            vm.reconectar(escolha, nova = false)
            vm.aoConsentir(Intent(), true)
            withTimeout(10000) { vm.ocupado.first { !it } }
            vm.aoConsentir(Intent(), true)
            assertEquals(1, envios)
            assertEquals("abc", vm.estado.value.planilhaId)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
