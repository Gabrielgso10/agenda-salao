package br.com.salao.agenda.backup

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanilhasHttpTest {
    private lateinit var servidor: MockWebServer
    private lateinit var api: PlanilhasHttp

    @Before fun setUp() {
        servidor = MockWebServer().apply { start() }
        api = PlanilhasHttp(servidor.url("/v4/spreadsheets").toString().trimEnd('/')) { "token-teste" }
    }

    @After fun tearDown() = servidor.shutdown()

    @Test fun criaPlanilhaComAsAbasEToken() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"spreadsheetId":"abc123"}"""))
        assertEquals("abc123", api.criar("Backup", listOf("Info", "Clientes")))
        val r = servidor.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("Bearer token-teste", r.getHeader("Authorization"))
        val corpo = JSONObject(r.body.readUtf8())
        assertEquals("Backup", corpo.getJSONObject("properties").getString("title"))
        assertEquals(2, corpo.getJSONArray("sheets").length())
    }

    @Test fun substituirGravaAntesDeLimparAsSobras() = runTest {
        servidor.enqueue(MockResponse().setBody("{}"))
        servidor.enqueue(MockResponse().setBody("{}"))
        api.substituir("abc", mapOf("Clientes" to listOf(listOf("id", "nome"), listOf(1, "=x"))))
        val gravar = servidor.takeRequest()
        assertTrue(gravar.path!!.endsWith("/abc/values:batchUpdate"))
        val corpo = JSONObject(gravar.body.readUtf8())
        assertEquals("RAW", corpo.getString("valueInputOption"))
        val limpar = servidor.takeRequest()
        assertTrue(limpar.path!!.endsWith("/abc/values:batchClear"))
        assertEquals("'Clientes'!A3:Z", JSONObject(limpar.body.readUtf8()).getJSONArray("ranges").getString(0))
    }

    @Test fun planilhaInexistenteViraErroProprio() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":{}}"""))
        val e = runCatching { api.garantirAbas("sumiu", listOf("Info")) }.exceptionOrNull()
        assertTrue(e is PlanilhaInacessivelException)
    }

    @Test fun lerConverteValores() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"valueRanges":[{"values":[["chave","valor"],["formato",1]]},{"values":[["id","nome"],[1,"Ana"]]}]}"""
            )
        )
        val abas = api.ler("abc", listOf("Info", "Clientes"))
        assertEquals(listOf<Any?>(1, "Ana"), abas.getValue("Clientes")[1])
        assertTrue(servidor.takeRequest().path!!.contains("valueRenderOption=UNFORMATTED_VALUE"))
    }
}
