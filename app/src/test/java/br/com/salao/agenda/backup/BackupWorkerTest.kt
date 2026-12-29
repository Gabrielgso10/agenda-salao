package br.com.salao.agenda.backup

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import br.com.salao.agenda.SalaoApplication
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val prefs = app.preferenciasBackup
    private val descartados = mutableListOf<String>()

    @Before fun preparar() {
        prefs.registrarSucesso("anterior", "2026-01-01")
        prefs.definirAutomatico(true)
    }

    private fun executar(
        tentativa: Int = 0,
        api: (String) -> PlanilhasApi = { error("API inesperada") },
        token: suspend () -> String? = { "token-ficticio" },
    ): Result = runBlocking {
        val fabrica = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                BackupWorker(appContext, workerParameters, token, api) { descartados.add(it) }
        }
        TestListenableWorkerBuilder<BackupWorker>(app).setWorkerFactory(fabrica)
            .setRunAttemptCount(tentativa).build().doWork()
    }

    private fun mensagem(): String {
        val estado = PreferenciasBackup(app).estado.value
        assertEquals("anterior", estado.planilhaId)
        assertEquals("2026-01-01", estado.ultimoBackup)
        return requireNotNull(estado.ultimoErro).also { assertFalse(it.contains("ficticio")) }
    }

    @Test fun construtorPadraoRespeitaBackupDesligado() = runBlocking {
        prefs.definirAutomatico(false)
        val antes = prefs.estado.value
        val worker = TestListenableWorkerBuilder<BackupWorker>(app).build()
        assertEquals(Result.success(), worker.doWork())
        assertEquals(antes, prefs.estado.value)
    }

    @Test fun redeAoObterTokenRepeteAteOLimite() {
        val erro = ApiException(Status(CommonStatusCodes.NETWORK_ERROR, "ficticio"))
        assertEquals(Result.retry(), executar { throw erro })
        assertTrue(mensagem().contains("internet"))
        assertEquals(traduzirFalha(erro).mensagem, mensagem())
        assertEquals(Result.success(), executar(3) { throw erro })
        assertTrue(descartados.isEmpty())
    }

    @Test fun consentimentoPendenteEquivaleAContaQueExigeLogin() {
        assertEquals(Result.success(), executar { null })
        val aviso = mensagem()
        assertTrue(aviso.contains("reconectada"))
        assertEquals(Result.success(), executar { throw ApiException(Status(CommonStatusCodes.SIGN_IN_REQUIRED)) })
        assertEquals(aviso, mensagem())
    }

    @Test fun falhaDesconhecidaNaoViraReconexaoNemExibeDetalhes() {
        assertEquals(Result.success(), executar { error("token-ficticio") })
        assertFalse(mensagem().contains("reconectada"))
    }

    @Test fun cancelamentoPropagaSemRegistrarErro() {
        val antes = prefs.estado.value
        assertThrows(CancellationException::class.java) { executar { throw CancellationException() } }
        assertEquals(antes, prefs.estado.value)
    }

    private fun resposta(codigo: Int, corpo: String, resultado: Result): String =
        MockWebServer().use { servidor ->
            servidor.start()
            servidor.enqueue(MockResponse().setResponseCode(codigo).setBody(corpo))
            assertEquals(resultado, executar(api = { token -> PlanilhasHttp(servidor.url("/").toString()) { token } }))
            assertEquals(1, servidor.requestCount)
            assertEquals("GET", servidor.takeRequest().method)
            mensagem()
        }

    @Test fun diferenciaApiDesativadaDeRecusaComum() {
        val corpo = """{"error":{"message":"ficticio","details":[{"reason":"SERVICE_DISABLED","metadata":{"service":"sheets.googleapis.com"}}]}}"""
        assertTrue(resposta(403, corpo, Result.success()).contains("Google Sheets API está desativada"))
        assertEquals(traduzirFalha(PlanilhasHttp.ErroHttp(403, corpo)).mensagem, mensagem())
        assertTrue(resposta(403, "ficticio", Result.success()).contains("erro 403"))
        assertTrue(descartados.isEmpty())
    }

    @Test fun durantePreviaAdiaSemEscreverNemMudarVinculo() {
        val antes = prefs.estado.value
        val dados = runBlocking { app.repository.exportar() }
        val api = object : PlanilhasApi by PlanilhasHttpQueRecusa {
            override suspend fun ler(id: String, abas: List<String>) =
                ModeloPlanilha.paraAbas(dados, "2026-12-18T12:00", "t")
        }
        val previa = runBlocking { app.backupService.preparar(api, "anterior") }
        try {
            assertEquals(Result.retry(), executar(api = { api }))
            assertEquals(antes, prefs.estado.value)
            assertTrue(descartados.isEmpty())
        } finally {
            app.backupService.cancelar(previa)
        }
    }

    @Test fun somente401DescartaToken() {
        assertTrue(resposta(503, "ficticio", Result.retry()).contains("503"))
        assertTrue(descartados.isEmpty())
        assertTrue(resposta(401, "ficticio", Result.retry()).contains("reconectada"))
        assertEquals(listOf("token-ficticio"), descartados)
    }

    /** O token guardado pode ter vencido: descartado o antigo, a nova tentativa recebe outro sem a pessoa fazer nada. */
    @Test fun depoisDo401ANovaTentativaUsaOutroTokenEOLimiteEncerra() {
        val recusa = { _: String -> PlanilhasHttpQueRecusa }
        assertEquals(Result.retry(), executar(tentativa = 2, api = recusa))
        assertEquals(Result.success(), executar(tentativa = 3, api = recusa))
        assertTrue(mensagem().contains("reconectada"))
    }

    @Test fun copiaAutomaticaRetiraOAvisoDeBackupParado() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val avisos = app.getSystemService(NotificationManager::class.java)
        runBlocking {
            app.repository.cadastrarCliente("Teste", "")
            prefs.registrarSucesso("anterior", "2026-01-01T10:00")
            AvisoBackup.conferir(app, LocalDateTime.now().plusDays(1))
        }
        assertEquals(1, avisos.activeNotifications.size)
        val api = object : PlanilhasApi by PlanilhasHttpQueRecusa {
            override suspend fun garantirAbas(id: String, abas: List<String>) = Unit
            override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) = Unit
        }
        assertEquals(Result.success(), executar(api = { api }))
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    private object PlanilhasHttpQueRecusa : PlanilhasApi {
        override suspend fun contaAtual() = "dono-teste"
        override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
        override suspend fun copias() = emptyList<CopiaPorData>()
        override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
        override suspend fun descartarCopia(copia: CopiaPorData) = Unit
        override suspend fun proprietario(id: String) = "dono-teste"
        private fun recusar(): Nothing = throw PlanilhasHttp.ErroHttp(401, "ficticio")
        override suspend fun criar(titulo: String, abas: List<String>) = recusar()
        override suspend fun garantirAbas(id: String, abas: List<String>) = recusar()
        override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) = recusar()
        override suspend fun ler(id: String, abas: List<String>) = recusar()
    }

    @Test fun tokenAtrasadoNaoEscreveAposDesconexao() {
        executar(api = { PlanilhasHttpQueRecusa }, token = { prefs.desconectar(); "atrasado" })
        assertEquals(null, prefs.estado.value.planilhaId)
        assertEquals("anterior", prefs.estado.value.anterior)
        assertEquals(null, prefs.estado.value.ultimoErro)
    }

    @Test fun removidaOuCompartilhadaNaoGeraOutraCopia() {
        assertTrue(resposta(404, "", Result.success()).contains("não encontrada"))
        MockWebServer().use { servidor ->
            servidor.start()
            servidor.enqueue(MockResponse().setBody("""{"id":"anterior","trashed":false,"ownedByMe":false,"owners":[{"me":false,"permissionId":"A"}]}"""))
            assertEquals(Result.success(), executar(api = { PlanilhasHttp(servidor.url("/").toString()) { "B" } }))
            assertEquals(1, servidor.requestCount)
            assertEquals("GET", servidor.takeRequest().method)
            assertTrue(mensagem().contains("mesma conta"))
        }
    }

    @Test fun pendenteNaoRecebeEnvioAutomatico() {
        prefs.desconectar()
        prefs.registrarPlanilhaCriada("nova", "B")
        prefs.definirAutomatico(true)
        assertFalse(prefs.estado.value.automatico)
        assertEquals(Result.success(), executar(token = { error("token inesperado") }))
        assertEquals(null, prefs.estado.value.ultimoErro)
        assertEquals("anterior", prefs.estado.value.anterior)
    }
}
