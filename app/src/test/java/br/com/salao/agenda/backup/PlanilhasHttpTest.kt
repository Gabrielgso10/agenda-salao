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

    private fun metadados() {
        servidor.enqueue(MockResponse().setBody("""
            {"sheets":[
                {"properties":{"title":"Info","sheetId":0,"gridProperties":{"rowCount":100,"columnCount":26}}},
                {"properties":{"title":"Clientes","sheetId":7,"gridProperties":{"rowCount":1,"columnCount":26}}}
            ]}
        """.trimIndent()))
    }

    @Test fun substituiTodasAsAbasEmUmaGravacao() = runTest {
        metadados()
        servidor.enqueue(MockResponse().setBody("{}"))
        api.substituir("abc", mapOf(
            "Clientes" to listOf(listOf("id", "nome"), listOf(1, "=x")),
            "Info" to listOf(listOf("chave", "valor")),
        ))
        assertEquals(2, servidor.requestCount)
        assertEquals("GET", servidor.takeRequest().method)
        val gravar = servidor.takeRequest()
        assertTrue(gravar.path!!.endsWith("/abc:batchUpdate"))
        val pedidos = JSONObject(gravar.body.readUtf8()).getJSONArray("requests")
        assertEquals(3, pedidos.length())
        assertEquals(1, pedidos.getJSONObject(0).getJSONObject("appendDimension").getInt("length"))
        val clientes = pedidos.getJSONObject(1).getJSONObject("updateCells")
        assertEquals(7, clientes.getJSONObject("range").getInt("sheetId"))
        assertEquals("userEnteredValue", clientes.getString("fields"))
        val valores = clientes.getJSONArray("rows").getJSONObject(1).getJSONArray("values")
        assertEquals(1, valores.getJSONObject(0).getJSONObject("userEnteredValue").getInt("numberValue"))
        assertEquals("=x", valores.getJSONObject(1).getJSONObject("userEnteredValue").getString("stringValue"))
        val faixa = pedidos.getJSONObject(2).getJSONObject("updateCells").getJSONObject("range")
        assertEquals(0, faixa.getInt("sheetId"))
        assertEquals(2, faixa.getInt("endColumnIndex"))
        assertTrue(!faixa.has("endRowIndex"))
    }

    @Test fun falhaNoLoteNaoDisparaLimpezaSeparada() = runTest {
        metadados()
        servidor.enqueue(MockResponse().setResponseCode(500))
        val erro = runCatching { api.substituir("abc", mapOf("Info" to listOf(listOf("x")))) }.exceptionOrNull()
        assertTrue(erro is PlanilhasHttp.ErroHttp)
        assertEquals(2, servidor.requestCount)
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

    private suspend fun falha(codigo: Int, corpo: String): Throwable? {
        servidor.enqueue(MockResponse().setResponseCode(codigo).setBody(corpo))
        return runCatching { api.ler("abc", listOf("Info")) }.exceptionOrNull()
    }

    @Test fun reconheceServicoDesativadoMesmoDepoisDeMensagemLonga() = runTest {
        val corpo = """{"error":{"message":"${"Aviso ".repeat(60)}","details":[{},
            {"reason":"SERVICE_DISABLED","metadata":{"service":"sheets.googleapis.com"}}]}}"""
        val erro = falha(403, corpo)
        assertTrue(erro is PlanilhasHttp.ErroHttp && erro.apiDesativada)
        assertTrue(falha(403, corpo.replace("sheets.", "drive.")) is PlanilhaInacessivelException)
    }

    @Test fun reconheceFormatoAntigoSemConfundirComPermissao() = runTest {
        val erro = falha(403, """{"error":{"errors":[{"reason":"accessNotConfigured"}]}}""")
        assertTrue(erro is PlanilhasHttp.ErroHttp && erro.apiDesativada)
        assertTrue(falha(403, "Forbidden") is PlanilhaInacessivelException)
    }

    @Test fun naoExpoeCorpoNaMensagemPersistida() = runTest {
        val erro = falha(400, """{"error":{"message":"marcador-ficticio"}}""")
        assertTrue(erro is PlanilhasHttp.ErroHttp && erro.codigo == 400)
        assertTrue("marcador-ficticio" !in erro?.message.orEmpty())
    }

    @Test fun exigeProprietarioAtualMesmoComPermissaoDeEdicao() = runTest {
        val ok = """{"id":"abc","trashed":false,"ownedByMe":true,"owners":[{"me":true,"permissionId":"A"}]}"""
        for (corpo in listOf("{}", ok.replace("abc","outra"), ok.replace("false","true"),
            ok.replace("true","false"), ok.replace("A",""))) {
            servidor.enqueue(MockResponse().setBody(corpo))
            assertTrue(runCatching { api.proprietario("abc") }.exceptionOrNull() is PlanilhaInacessivelException)
        }
        servidor.enqueue(MockResponse().setBody(ok))
        assertEquals("A", api.proprietario("abc"))
        repeat(6) { assertEquals("GET", servidor.takeRequest().method) }
    }

    @Test fun consultaSoIdentidadeAntesDeCriar() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"user":{"permissionId":"B"}}"""))
        assertEquals("B", api.contaAtual())
        val pedido = servidor.takeRequest()
        assertEquals("GET", pedido.method)
        assertEquals("user(permissionId)", pedido.requestUrl!!.queryParameter("fields"))
        assertTrue(pedido.requestUrl!!.encodedPath.endsWith("/about"))
        servidor.enqueue(MockResponse().setBody("{}"))
        assertTrue(runCatching { api.contaAtual() }.exceptionOrNull() is PlanilhaInacessivelException)
    }
}
