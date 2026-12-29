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

    private fun corpo() = JSONObject(servidor.takeRequest().body.readUtf8())

    /** Limite pequeno: cada linha vira uma parte. A aba "Enviando Info" sobrou de um envio interrompido. */
    private fun prepararPartes(): PlanilhasHttp {
        servidor.enqueue(MockResponse().setBody("""{"sheets":[
            {"properties":{"title":"Info","sheetId":0,"gridProperties":{"rowCount":100,"columnCount":26}}},
            {"properties":{"title":"Clientes","sheetId":7,"gridProperties":{"rowCount":1,"columnCount":26}}},
            {"properties":{"title":"Enviando Info","sheetId":9,"gridProperties":{"rowCount":1,"columnCount":2}}}]}"""))
        servidor.enqueue(MockResponse().setBody("""{"replies":[{},{"addSheet":{"properties":{"sheetId":20}}},{"addSheet":{"properties":{"sheetId":21}}}]}"""))
        return PlanilhasHttp(servidor.url("/v4/spreadsheets").toString().trimEnd('/'), 10) { "t" }
    }

    private val conteudo = mapOf("Info" to listOf(listOf("chave", "valor")), "Clientes" to listOf(listOf("id", "nome"), listOf(1, "=x")))

    @Test fun envioGrandeVaiEmPartesESoNoFimTrocaAsAbas() = runTest {
        val api = prepararPartes()
        repeat(4) { servidor.enqueue(MockResponse().setBody("{}")) }
        api.substituir("abc", conteudo)
        assertEquals(6, servidor.requestCount)
        servidor.takeRequest()
        val preparo = corpo().getJSONArray("requests")
        assertEquals(9, preparo.getJSONObject(0).getJSONObject("deleteSheet").getInt("sheetId"))
        val nova = preparo.getJSONObject(2).getJSONObject("addSheet").getJSONObject("properties")
        assertEquals("Enviando Clientes", nova.getString("title"))
        assertEquals(2, nova.getJSONObject("gridProperties").getInt("rowCount"))
        val partes = List(3) { corpo().getJSONArray("requests").getJSONObject(0).getJSONObject("updateCells") }
        assertEquals(listOf(20 to 0, 21 to 0, 21 to 1), partes.map { it.getJSONObject("start").let { s -> s.getInt("sheetId") to s.getInt("rowIndex") } })
        val valor = partes[2].getJSONArray("rows").getJSONObject(0).getJSONArray("values").getJSONObject(1)
        assertEquals("=x", valor.getJSONObject("userEnteredValue").getString("stringValue"))
        val troca = corpo().getJSONArray("requests")
        assertEquals(listOf(0, 7), List(2) { troca.getJSONObject(it).getJSONObject("deleteSheet").getInt("sheetId") })
        val nomes = List(2) { troca.getJSONObject(it + 2).getJSONObject("updateSheetProperties").getJSONObject("properties") }
        assertEquals(listOf(20 to "Info", 21 to "Clientes"), nomes.map { it.getInt("sheetId") to it.getString("title") })
    }

    @Test fun parteQueFalhaNaoTocaNasAbasValidas() = runTest {
        val api = prepararPartes()
        servidor.enqueue(MockResponse().setBody("{}"))
        servidor.enqueue(MockResponse().setResponseCode(503))
        assertTrue(runCatching { api.substituir("abc", conteudo) }.exceptionOrNull() is PlanilhasHttp.ErroHttp)
        assertEquals(4, servidor.requestCount)
        servidor.takeRequest()
        val pedidos = List(3) { corpo().toString() }
        assertTrue(pedidos.none { "updateSheetProperties" in it || "\"deleteSheet\":{\"sheetId\":0}" in it || "\"deleteSheet\":{\"sheetId\":7}" in it })
    }

    @Test fun listaSoCopiasDoAppEmTodasAsPaginas() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nextPageToken":"p2","files":[
            {"id":"c1","name":"Um","appProperties":{"agendaSalao":"copia","origem":"abc","quando":"2026-12-28T22:10"}},{"id":"x"}]}"""))
        servidor.enqueue(MockResponse().setBody("""{"files":[
            {"id":"c2","name":"Dois","appProperties":{"agendaSalao":"copia","origem":"abc","quando":"invalida"}},
            {"id":"c3","name":"Tres","appProperties":{"agendaSalao":"copia","origem":"def","quando":"2026-12-27T22:10"}}]}"""))
        val quando = java.time.LocalDateTime.parse("2026-12-28T22:10")
        assertEquals(listOf(CopiaPorData("c1", "abc", quando, "Um"), CopiaPorData("c3", "def", quando.minusDays(1), "Tres")), api.copias())
        val filtro = servidor.takeRequest().requestUrl!!.queryParameter("q")!!
        assertTrue("value='copia'" in filtro && "trashed=false" in filtro && "'me' in owners" in filtro)
        assertEquals("p2", servidor.takeRequest().requestUrl!!.queryParameter("pageToken"))
    }

    @Test fun guardaCopiaNaPastaCriadaUmaVezEDescartaParaALixeira() = runTest {
        val quando = java.time.LocalDateTime.parse("2026-12-28T22:10:05")
        servidor.enqueue(MockResponse().setBody("{}"))
        servidor.enqueue(MockResponse().setBody("""{"id":"pasta"}"""))
        servidor.enqueue(MockResponse().setBody("""{"id":"copia"}"""))
        assertEquals("copia", api.guardarCopia("abc", quando).id)
        servidor.takeRequest()
        assertEquals("application/vnd.google-apps.folder", corpo().getString("mimeType"))
        val copiar = servidor.takeRequest()
        assertTrue(copiar.requestUrl!!.encodedPath.endsWith("/files/abc/copy"))
        val dados = JSONObject(copiar.body.readUtf8())
        assertEquals("pasta", dados.getJSONArray("parents").getString(0))
        assertEquals("Agenda do Salão - Cópia de 2026-12-28", dados.getString("name"))
        assertEquals("2026-12-28T22:10:05", dados.getJSONObject("appProperties").getString("quando"))

        servidor.enqueue(MockResponse().setBody("""{"files":[{"id":"pasta"}]}"""))
        servidor.enqueue(MockResponse().setBody("""{"id":"copia2"}"""))
        api.guardarCopia("abc", quando)
        assertEquals(5, servidor.requestCount)
        repeat(2) { servidor.takeRequest() }

        val guardada = CopiaPorData("copia", "abc", quando, "Agenda do Salão - Cópia de 2026-12-28")
        fun noDrive(nome: String) = MockResponse().setBody(
            """{"name":"$nome","trashed":false,"appProperties":{"agendaSalao":"copia","origem":"abc"}}""")
        servidor.enqueue(noDrive("Antes de mexer nos preços"))
        api.descartarCopia(guardada)
        assertEquals("renomeada depois da listagem: só consulta", 6, servidor.requestCount)
        servidor.takeRequest()

        servidor.enqueue(noDrive(guardada.nome))
        servidor.enqueue(MockResponse().setBody("{}"))
        api.descartarCopia(guardada)
        servidor.takeRequest()
        val lixeira = servidor.takeRequest()
        assertEquals("PATCH", lixeira.getHeader("X-HTTP-Method-Override"))
        assertTrue(lixeira.requestUrl!!.encodedPath.endsWith("/files/copia"))
        assertEquals("{\"trashed\":true}", lixeira.body.readUtf8())
    }

    @Test fun envioPequenoLimpaSobrasEPreservaAbasDaPessoa() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"sheets":[
            {"properties":{"title":"Info","sheetId":0,"gridProperties":{"rowCount":100,"columnCount":26}}},
            {"properties":{"title":"Clientes","sheetId":7,"gridProperties":{"rowCount":100,"columnCount":26}}},
            {"properties":{"title":"Enviando Clientes","sheetId":9,"gridProperties":{"rowCount":1,"columnCount":2}}},
            {"properties":{"title":"Enviando convites","sheetId":10,"gridProperties":{"rowCount":1,"columnCount":2}}},
            {"properties":{"title":"Minhas contas","sheetId":11,"gridProperties":{"rowCount":1,"columnCount":2}}}]}"""))
        servidor.enqueue(MockResponse().setBody("{}"))
        api.substituir("abc", conteudo)
        assertEquals("limpeza e dados no mesmo pedido", 2, servidor.requestCount)
        servidor.takeRequest()
        val pedidos = corpo().getJSONArray("requests")
        val apagadas = (0 until pedidos.length()).mapNotNull { pedidos.getJSONObject(it).optJSONObject("deleteSheet")?.getInt("sheetId") }
        assertEquals(listOf(9), apagadas)
        assertEquals(2, (0 until pedidos.length()).count { pedidos.getJSONObject(it).has("updateCells") })
    }

    @Test fun limiteContaBytesENaoLetras() = runTest {
        fun abas() = MockResponse().setBody("""{"sheets":[{"properties":{"title":"Info","sheetId":0,"gridProperties":{"rowCount":9,"columnCount":9}}}]}""")
        suspend fun pedidosPara(texto: String): Int {
            val antes = servidor.requestCount
            servidor.enqueue(abas())
            servidor.enqueue(MockResponse().setBody("""{"replies":[{"addSheet":{"properties":{"sheetId":20}}}]}"""))
            repeat(2) { servidor.enqueue(MockResponse().setBody("{}")) }
            val http = PlanilhasHttp(servidor.url("/v4/spreadsheets").toString().trimEnd('/'), 1000) { "t" }
            http.substituir("abc", mapOf("Info" to listOf(listOf(texto))))
            return servidor.requestCount - antes
        }
        assertEquals("acentos passam do limite em bytes", 4, pedidosPara("ã".repeat(600)))
        assertEquals("as mesmas letras sem acento cabem", 2, pedidosPara("a".repeat(600)))
    }

    @Test fun origemConsultaSoOArquivoDoLink() = runTest {
        fun arquivo(extra: String) = MockResponse().setBody("""{"id":"b"$extra}""")
        servidor.enqueue(arquivo(""))
        assertEquals(OrigemDaPlanilha.Principal, api.origem("b"))
        val pedido = servidor.takeRequest()
        assertTrue(pedido.requestUrl!!.encodedPath.endsWith("/files/b"))
        servidor.enqueue(arquivo(""","appProperties":{"agendaSalao":"copia","origem":"abc"}"""))
        assertEquals(OrigemDaPlanilha.Copia("abc"), api.origem("b"))
        servidor.enqueue(arquivo(""","appProperties":{"agendaSalao":"copia"}"""))
        assertEquals(OrigemDaPlanilha.Desconhecida, api.origem("b"))
        servidor.enqueue(MockResponse().setResponseCode(403))
        assertTrue(runCatching { api.origem("b") }.exceptionOrNull() is PlanilhasHttp.ErroHttp)
    }

    @Test fun copiaPorDataNaoPodeReceberEnvios() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"id":"abc","trashed":false,"ownedByMe":true,
            "owners":[{"me":true,"permissionId":"A"}],"appProperties":{"agendaSalao":"copia"}}"""))
        assertTrue(runCatching { api.proprietario("abc") }.exceptionOrNull() is br.com.salao.agenda.domain.RegraNegocioException)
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
