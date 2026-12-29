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
            override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(copia: CopiaPorData) = Unit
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
            override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
            override suspend fun copias() = emptyList<CopiaPorData>()
            override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
            override suspend fun descartarCopia(copia: CopiaPorData) = Unit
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

    /** O Drive não responde sobre o link colado: os dados voltam, e nada do vínculo muda. */
    @Test fun linkSemOrigemConfirmadaNaoTrocaAPlanilhaConectada() {
        val preparos = mapOf<String, (PreferenciasBackup) -> Unit>(
            "conectada" to { it.registrarSucesso("boa", "2026-12-28T10:00", "A"); it.definirAutomatico(true) },
            "desconectada" to { it.registrarSucesso("boa", "2026-12-28T10:00", "A"); it.desconectar() },
            "pendente" to {
                it.registrarSucesso("boa", "2026-12-28T10:00", "A"); it.desconectar(); it.registrarPlanilhaCriada("nova", "B")
            },
            "nova" to {},
        )
        for ((caso, preparar) in preparos) for (erro in listOf(java.io.IOException(), java.net.SocketTimeoutException(), PlanilhasHttp.ErroHttp(403, ""), PlanilhasHttp.ErroHttp(503, ""))) {
            val (antes, depois, msg) = restaurarLink(preparar) { throw erro }
            assertEquals(caso, antes, depois)
            assertTrue(msg, "não confirmou" in msg && ("não mudou" in msg || "nenhuma planilha foi conectada" in msg))
        }
    }

    /** O arquivo pode ser uma cópia pela metade, e o Drive não respondeu para dizer. */
    @Test fun origemNaoConfirmadaNaoApagaNadaDoCelular() = runBlocking {
        val app = app()
        val repo = app.repository
        val ana = repo.cadastrarCliente("Ana", "")
        val servico = repo.salvarServico(null, "Corte", 30, 5000)
        val pedido = repo.agendar(ana, "Corte", java.time.LocalDate.now().plusDays(3).toString(), "14:00", 30, 5000)
        repo.parcelar(pedido, 2, java.time.LocalDate.now().plusDays(3).toString())
        repo.registrarPagamento(pedido, 1000, "Pix")
        val local = repo.exportar()
        assertTrue(listOf(local.clientes, local.servicos, local.agendamentos, local.pagamentos, local.parcelas).none { it.isEmpty() })
        val bia = local.clientes.first().copy(id = 99, nome = "Bia")
        val iguais = local.copy(clientes = local.clientes + bia)
        app.preferenciasBackup.registrarSucesso("boa", "2026-12-28T10:00", "A")
        app.preferenciasBackup.definirAutomatico(true)
        app.preferenciasBackup.registrarErro("x")
        val vinculo = app.preferenciasBackup.estado.value.copy(ultimoErro = null)
        val ajustes = app.preferencias.ajustes.value
        val outrosAjustes = ajustes.copy(antecedenciaMin = 60)
        var remoto = local
        var origem: () -> OrigemDaPlanilha = { throw PlanilhasHttp.ErroHttp(503, "") }
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlanilhasApi::class.java)) { _, metodo, _ ->
            when (metodo.name) {
                "ler" -> ModeloPlanilha.paraAbas(remoto, "2026-12-28T12:00", "t", outrosAjustes)
                "origem" -> origem()
                else -> error("chamada indevida: ${metodo.name}")
            }
        } as PlanilhasApi
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("ficticio") }, { api }, {})
            suspend fun restaurar(antes: suspend () -> Unit = {}): String {
                vm.restaurar("link")
                val previa = withTimeout(10000) { vm.previa.first { it != null }!!.also { vm.ocupado.first { !it } } }
                antes()
                vm.confirmarRestauracao(previa, comAjustes = true)
                return withTimeout(10000) { vm.mensagens.first().also { vm.ocupado.first { !it } } }
            }
            val recusa = br.com.salao.agenda.data.SalaoRepository.RESTAURACAO_COM_PERDA
            val perdas = mapOf(
                "clientes" to local.copy(clientes = listOf(bia), agendamentos = emptyList(), pagamentos = emptyList(), parcelas = emptyList()),
                "outra pessoa no mesmo número" to local.copy(clientes = local.clientes.map { it.copy(nome = "Outra") }),
                "serviços" to local.copy(servicos = emptyList()),
                "agendamentos" to local.copy(agendamentos = emptyList(), pagamentos = emptyList(), parcelas = emptyList()),
                "pagamentos" to local.copy(pagamentos = emptyList()),
                "parcelas" to local.copy(parcelas = emptyList()),
            )
            for ((caso, copia) in perdas) {
                remoto = copia
                assertEquals(caso, recusa, restaurar())
                assertEquals(caso, local, repo.exportar())
                assertEquals(caso, vinculo, vm.estado.value.copy(ultimoErro = null))
                assertEquals(caso, ajustes, app.preferencias.ajustes.value)
            }
            // A cliente cadastrada depois da prévia também conta.
            remoto = iguais
            assertEquals(recusa, restaurar { repo.cadastrarCliente("Depois da prévia", "") })
            assertEquals(local.clientes.size + 1, repo.exportar().clientes.size)
            repo.importar(local)

            assertTrue(restaurar().startsWith("Dados restaurados."))
            assertEquals(iguais, repo.exportar())
            assertEquals(outrosAjustes, app.preferencias.ajustes.value)

            // Com a origem confirmada, a escolha da pessoa vale, mesmo para uma cópia menor.
            origem = { OrigemDaPlanilha.Copia("boa") }
            remoto = perdas.getValue("clientes")
            assertTrue(restaurar().startsWith("Dados restaurados"))
            assertEquals(remoto, repo.exportar())
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** Todas as abas foram escritas, vazias e válidas, mas a publicação da cópia falhou. */
    @Test fun linkDeCopiaIncompletaNaoAbrePreviaEOProximoLinkFunciona() = runBlocking {
        val app = app()
        app.repository.cadastrarCliente("Sintetica", "")
        val dados = app.repository.exportar()
        app.preferenciasBackup.registrarSucesso("boa", "2026-12-28T10:00", "A")
        app.preferenciasBackup.definirAutomatico(true)
        val antes = app.preferenciasBackup.estado.value
        val vazio = br.com.salao.agenda.data.DadosBackup(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
        )
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlanilhasApi::class.java)) { _, metodo, args ->
            when (metodo.name) {
                "ler" -> ModeloPlanilha.paraAbas(vazio, "2026-12-28T12:00", "t", null)
                "origem" -> if (args[0] == "incompleta") OrigemDaPlanilha.Incompleta else OrigemDaPlanilha.Copia("boa")
                else -> error("chamada indevida: ${metodo.name}")
            }
        } as PlanilhasApi
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("ficticio") }, { api }, {})
            vm.restaurar("incompleta")
            val msg = withTimeout(10000) { vm.mensagens.first().also { vm.ocupado.first { !it } } }
            assertEquals(BackupService.COPIA_INCOMPLETA, msg)
            assertNull(vm.previa.value)
            assertEquals(dados, app.repository.exportar())
            assertEquals(antes.copy(ultimoErro = msg), vm.estado.value)
            // A reserva foi liberada: outro link abre a prévia normalmente.
            vm.restaurar("completa")
            withTimeout(10000) { vm.previa.first { it != null } }
            vm.cancelarPrevia()
            assertEquals(dados, app.repository.exportar())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun linkConfirmadoConectaSoAPlanilhaPrincipal() {
        val (_, principal, _) = restaurarLink({}) { OrigemDaPlanilha.Principal }
        assertEquals("link", principal.planilhaId)
        val (_, copia, _) = restaurarLink({}) { OrigemDaPlanilha.Copia("mae") }
        assertNull(copia.planilhaId)
        assertEquals("mae", copia.anterior)
    }

    /** Lembrete antigo que não pôde ser limpo: trazer as configurações não esconde o aviso. */
    @Test fun trazerConfiguracoesNaoEscondeFalhaNaLimpezaDosLembretes() {
        for (comAjustes in listOf(false, true)) {
            val (_, _, msg) = restaurarLink({}, comAjustes, limpezaFalha = true) { OrigemDaPlanilha.Principal }
            assertTrue(msg, "Dados restaurados" in msg && "lembretes podem estar desatualizados" in msg)
        }
    }

    @Test fun falhaAoTrazerConfiguracoesNaoViraFalhaDaRestauracao() {
        val (_, estado, msg) = restaurarLink({ quebrarGravacao(app().preferencias) }, comAjustes = true) { OrigemDaPlanilha.Principal }
        assertEquals("link", estado.planilhaId)
        assertEquals("Dados restaurados. As configurações não puderam ser trazidas.", msg)
        assertNull(estado.ultimoErro)
    }

    @Test fun falhaAoGuardarOVinculoNaoViraFalhaDaRestauracao() {
        val (_, _, msg) = restaurarLink({}, antesDeConfirmar = { quebrarGravacao(app().preferenciasBackup) }) { OrigemDaPlanilha.Principal }
        assertTrue(msg, msg.startsWith("Dados restaurados. A planilha conectada não pôde ser atualizada."))
    }

    private fun app() = ApplicationProvider.getApplicationContext<SalaoApplication>()

    private fun quebrarGravacao(dono: Any) {
        val campo = dono.javaClass.getDeclaredField("prefs").apply { isAccessible = true }
        val original = campo.get(dono) as android.content.SharedPreferences
        campo.set(dono, object : android.content.SharedPreferences by original {
            override fun edit() = throw IllegalStateException("gravação recusada")
        })
    }

    private fun restaurarLink(
        preparar: (PreferenciasBackup) -> Unit, comAjustes: Boolean = false, limpezaFalha: Boolean = false,
        antesDeConfirmar: () -> Unit = {},
        origem: () -> OrigemDaPlanilha,
    ): Triple<EstadoBackup, EstadoBackup, String> = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val dados = app.repository.exportar()
        app.getSharedPreferences("backup", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        app.preferenciasBackup.registrarErro("recarrega o estado limpo")
        preparar(app.preferenciasBackup)
        app.preferenciasBackup.registrarRestauracaoSemOrigem()
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlanilhasApi::class.java)) { _, metodo, _ ->
            when (metodo.name) {
                "ler" -> ModeloPlanilha.paraAbas(dados, "2026-12-27T22:10", "t", br.com.salao.agenda.preferencias.Ajustes())
                "origem" -> origem()
                else -> error("chamada indevida: ${metodo.name}")
            }
        } as PlanilhasApi
        if (limpezaFalha) {
            val quebrada = object : br.com.salao.agenda.data.Lembretes by br.com.salao.agenda.data.Lembretes.Nenhum {
                var falhas = 1
                override fun cancelarTodos() { if (falhas-- > 0) throw SecurityException() }
            }
            val campo = br.com.salao.agenda.data.SalaoRepository::class.java.getDeclaredField("lembretes")
            campo.isAccessible = true
            campo.set(app.repository, quebrada)
        }
        val antes = app.preferenciasBackup.estado.value
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = BackupViewModel(app, { ContaGoogle.Resultado.Token("t") }, { api }, {})
            vm.restaurar("link")
            val previa = withTimeout(10000) { vm.previa.first { it != null }!! }
            withTimeout(10000) { vm.ocupado.first { !it } }
            antesDeConfirmar()
            vm.confirmarRestauracao(previa, comAjustes)
            val msg = withTimeout(10000) { vm.mensagens.first() }
            Triple(antes, app.preferenciasBackup.estado.value, msg)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
