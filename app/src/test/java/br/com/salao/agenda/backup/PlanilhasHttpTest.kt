package br.com.salao.agenda.backup

import kotlinx.coroutines.async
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

    private val inicio = 1_800_000_000_000L
    private fun envio(limite: Int = 10, instalacao: String = "meu") =
        PlanilhasHttp(servidor.url("/v4/spreadsheets").toString().trimEnd('/'), limite, instalacao) { "t" }

    /** O formato completo da marca, presa à aba [id]. */
    private fun marca(dono: String, id: Int, hora: Long = 5, operacao: String = "0000aaaa") = "$dono|$operacao|$hora|$id"

    private fun aba(titulo: String, id: Int, marca: String? = null) = """{"properties":{"title":"$titulo","sheetId":$id,"gridProperties":{"rowCount":100,"columnCount":26}}""" +
        (marca?.let { ""","developerMetadata":[{"metadataKey":"agendaSalao.envio","metadataValue":"$it","visibility":"PROJECT","location":{"locationType":"SHEET","sheetId":$id}}]""" } ?: "") + "}"

    private fun abas(vararg extras: String) {
        servidor.enqueue(MockResponse().setBody("""{"sheets":[${(listOf(aba("Info", 0), aba("Clientes", 7)) + extras).joinToString(",")}]}""").setHeader("Date", hora(inicio)))
    }

    private fun hora(ms: Long) = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
        .format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC))

    private fun JSONObject.pedidos() = getJSONArray("requests").let { lista -> (0 until lista.length()).map(lista::getJSONObject) }
    private fun List<JSONObject>.apagadas() = mapNotNull { it.optJSONObject("deleteSheet")?.getInt("sheetId") }

    private val conteudo = mapOf("Info" to listOf(listOf("chave", "valor")), "Clientes" to listOf(listOf("id", "nome"), listOf(1, "=x")))

    /** Limite pequeno: cada linha vira uma parte. */
    @Test fun envioGrandeVaiEmPartesESoNoFimTrocaAsAbas() = runTest {
        abas(aba("Enviando Info (0000aaaa)", 9, marca("meu", 9)))
        repeat(5) { servidor.enqueue(MockResponse().setBody("{}")) }
        envio().substituir("abc", conteudo)
        assertEquals(6, servidor.requestCount)
        assertTrue("developerMetadata" in servidor.takeRequest().path!!)
        val preparo = corpo().pedidos()
        assertEquals(listOf(9), preparo.apagadas())
        val novas = preparo.mapNotNull { it.optJSONObject("addSheet")?.getJSONObject("properties") }
        val (info, clientes) = novas.map { it.getInt("sheetId") }
        val marcas = preparo.mapNotNull { it.optJSONObject("createDeveloperMetadata")?.getJSONObject("developerMetadata") }
        assertEquals(listOf(info, clientes), marcas.map { it.getJSONObject("location").getInt("sheetId") })
        assertTrue(marcas.all { it.getString("visibility") == "PROJECT" })
        val campos = marcas.map { it.getString("metadataValue").split("|") }
        assertEquals(listOf("$info", "$clientes"), campos.map { it[3] })
        val operacao = campos.map { it.take(3) }.distinct().single()
        assertEquals("meu" to "$inicio", operacao[0] to operacao[2])
        assertEquals(listOf("Enviando Info (${operacao[1]})", "Enviando Clientes (${operacao[1]})"), novas.map { it.getString("title") })
        assertEquals(2, novas[1].getJSONObject("gridProperties").getInt("rowCount"))
        val partes = List(3) { corpo().pedidos().single().getJSONObject("updateCells") }
        assertEquals(listOf(info to 0, clientes to 0, clientes to 1), partes.map { it.getJSONObject("start").let { s -> s.getInt("sheetId") to s.getInt("rowIndex") } })
        val valor = partes[2].getJSONArray("rows").getJSONObject(0).getJSONArray("values").getJSONObject(1)
        assertEquals("=x", valor.getJSONObject("userEnteredValue").getString("stringValue"))
        val troca = corpo().pedidos()
        assertEquals(listOf(0, 7), troca.apagadas())
        val nomes = troca.mapNotNull { it.optJSONObject("updateSheetProperties")?.getJSONObject("properties") }
        assertEquals(listOf(info to "Info", clientes to "Clientes"), nomes.map { it.getInt("sheetId") to it.getString("title") })
    }

    @Test fun parteQueFalhaNaoTocaNasAbasValidasEOProximoEnvioPequenoLimpa() = runTest {
        abas()
        repeat(2) { servidor.enqueue(MockResponse().setBody("{}")) }
        servidor.enqueue(MockResponse().setResponseCode(503))
        assertTrue(runCatching { envio().substituir("abc", conteudo) }.exceptionOrNull() is PlanilhasHttp.ErroHttp)
        assertEquals(4, servidor.requestCount)
        servidor.takeRequest()
        val enviados = List(3) { corpo().pedidos() }
        assertTrue(enviados.all { it.apagadas().isEmpty() && it.none { p -> p.has("updateSheetProperties") } })
        // O que ficou na planilha, exatamente como o envio interrompido criou.
        val marcas = enviados[0].mapNotNull { it.optJSONObject("createDeveloperMetadata") }
            .map { it.getJSONObject("developerMetadata").getString("metadataValue") }
        val criadas = enviados[0].mapNotNull { it.optJSONObject("addSheet")?.getJSONObject("properties") }
        abas(*criadas.mapIndexed { i, it -> aba(it.getString("title"), it.getInt("sheetId"), marcas[i]) }.toTypedArray())
        servidor.enqueue(MockResponse().setBody("{}"))
        envio(limite = 100_000).substituir("abc", conteudo)
        servidor.takeRequest()
        val pequeno = corpo().pedidos()
        assertEquals(criadas.map { it.getInt("sheetId") }, pequeno.apagadas())
        assertEquals("limpeza e dados no mesmo pedido", 2, pequeno.count { it.has("updateCells") })
    }

    @Test fun abaSemProvaDeSerDoAppNuncaEApagada() = runTest {
        for (limite in listOf(10, 100_000)) {
            abas(
                aba("Enviando Info", 91), // da pessoa, ou de uma versão que não marcava
                aba("Minhas anotações", 92, marca("meu", 92)), // provisória que a pessoa renomeou
                aba("Enviando Clientes (0000aaaa)", 93), // nome igual, sem marca
                aba("Enviando Info (0000aaaa)", 94, "invalida"),
                aba("Enviando Info (0000aaab)", 95, "meu|0000aaab|erro|95"),
                aba("Enviando Info (0000aaac)", 96, "meu|0000aaac|5"), // sem o número da aba
                aba("Enviando Info (0000aaad)", 97, marca("meu", 98, operacao = "0000aaad")), // número de outra aba
                aba("Enviando Info (0000aaae)", 99, marca("meu", 99, operacao = "0000aaae")).replace("PROJECT", "DOCUMENT"),
                aba("Enviando Info (0000aaaf)", 100, marca("meu", 100, operacao = "0000aaaf")).replace("\"SHEET\",\"sheetId\":100", "\"SPREADSHEET\""),
                aba("Enviando Info (0000aab0)", 101, marca("meu", 101, operacao = "0000aab0")).replace(Regex("Metadata\":\\[(.*)]"), "Metadata\":[$1,$1]"), // duas marcas
            )
            repeat(5) { servidor.enqueue(MockResponse().setBody("{}")) }
            val antes = servidor.requestCount
            envio(limite).substituir("abc", conteudo)
            val apagadas = List(servidor.requestCount - antes) { servidor.takeRequest().body.readUtf8() }
                .filter { it.isNotEmpty() }.flatMap { JSONObject(it).pedidos().apagadas() }
            assertEquals(if (limite == 10) listOf(0, 7) else emptyList<Int>(), apagadas)
            servidor.shutdown()
            setUp()
        }
    }

    @Test fun abaOficialQueJaFoiProvisoriaNaoEApagada() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"sheets":[${aba("Info", 0, marca("outro", 0, inicio))},${aba("Clientes", 7, marca("meu", 7))}]}"""))
        servidor.enqueue(MockResponse().setBody("{}"))
        envio(100_000).substituir("abc", conteudo)
        servidor.takeRequest()
        assertTrue(corpo().pedidos().apagadas().isEmpty())
    }

    @Test fun envioDeOutroCelularEmAndamentoParaAntesDeGravar() = runTest {
        // Recente, com a hora no futuro e sem hora conhecida: nada prova que o outro envio parou.
        for (comeco in listOf(inicio - 60_000, inicio + 7_200_000, 0)) for (limite in listOf(10, 100_000)) {
            abas(aba("Enviando Info (0000aaaa)", 9, marca("outro", 9, comeco)))
            val antes = servidor.requestCount
            val erro = runCatching { envio(limite).substituir("abc", conteudo) }.exceptionOrNull()
            assertTrue("$erro", erro is br.com.salao.agenda.domain.RegraNegocioException && "Outro celular" in erro.message!! && "apague" !in erro.message!!)
            assertEquals("só a consulta", antes + 1, servidor.requestCount)
            servidor.takeRequest()
        }
        // Sem a hora do Google na resposta, o relógio deste celular não serve de prova.
        servidor.enqueue(MockResponse().setBody("""{"sheets":[${aba("Info", 0)},${aba("Clientes", 7)},${aba("Enviando Info (0000aaaa)", 9, marca("outro", 9, 5))}]}"""))
        assertTrue(runCatching { envio().substituir("abc", conteudo) }.isFailure)
        servidor.takeRequest()
        // Duas horas depois, pela hora do Google, é resto de um envio que morreu.
        abas(aba("Enviando Info (0000aaaa)", 9, marca("outro", 9, inicio - 7_200_000)))
        servidor.enqueue(MockResponse().setBody("{}"))
        envio(100_000).substituir("abc", conteudo)
        servidor.takeRequest()
        assertEquals(listOf(9), corpo().pedidos().apagadas())
    }

    /** Os dois consultaram a planilha antes de qualquer um criar as provisórias. */
    @Test fun doisEnviosIntercaladosNaoMisturamAbas() = runTest {
        val folhas = mutableMapOf(0 to "Info", 7 to "Clientes")
        val dados = mutableMapOf<Int, String>()
        servidor.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            @Synchronized override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                if (request.method == "GET") return MockResponse().setBody("""{"sheets":[${aba("Info", 0)},${aba("Clientes", 7)}]}""")
                val novas = folhas.toMutableMap()
                val gravados = mutableMapOf<Int, String>()
                for (p in JSONObject(request.body.readUtf8()).pedidos()) {
                    p.optJSONObject("addSheet")?.getJSONObject("properties")?.let {
                        if (it.getInt("sheetId") in novas || it.getString("title") in novas.values) return MockResponse().setResponseCode(400)
                        novas[it.getInt("sheetId")] = it.getString("title")
                    }
                    p.optJSONObject("updateCells")?.let { u ->
                        val id = u.getJSONObject("start").getInt("sheetId")
                        if (id !in novas) return MockResponse().setResponseCode(400)
                        gravados[id] = (dados[id] ?: "") + u.getJSONArray("rows")
                    }
                    p.optJSONObject("deleteSheet")?.let { novas.remove(it.getInt("sheetId")) ?: return MockResponse().setResponseCode(400) }
                    p.optJSONObject("updateSheetProperties")?.getJSONObject("properties")?.let { novas[it.getInt("sheetId")] = it.getString("title") }
                }
                folhas.clear(); folhas.putAll(novas); dados.putAll(gravados)
                return MockResponse().setBody("{}")
            }
        }
        fun de(nome: String) = mapOf("Info" to listOf(listOf(nome)), "Clientes" to listOf(listOf(nome), listOf(nome)))
        val a = async(kotlinx.coroutines.Dispatchers.IO) { runCatching { envio(instalacao = "a").substituir("abc", de("do-a")) } }
        val b = async(kotlinx.coroutines.Dispatchers.IO) { runCatching { envio(instalacao = "b").substituir("abc", de("do-b")) } }
        val resultados = listOf(a.await(), b.await())
        assertEquals("um vence e o outro é recusado inteiro", 1, resultados.count { it.isSuccess })
        val vencedor = if (resultados[0].isSuccess) "do-a" else "do-b"
        val perdedor = if (vencedor == "do-a") "do-b" else "do-a"
        val oficiais = folhas.filterValues { it == "Info" || it == "Clientes" }.keys
        assertEquals(2, oficiais.size)
        assertTrue(oficiais.all { vencedor in dados.getValue(it) && perdedor !in dados.getValue(it) })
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

    /** Drive e Sheets de mentira para as cópias: guarda marcas, nomes e o que foi gravado em cada arquivo. */
    private inner class DriveFalso(var falharEm: (okhttp3.mockwebserver.RecordedRequest) -> Boolean = { false }) : okhttp3.mockwebserver.Dispatcher() {
        val arquivos = linkedMapOf<String, JSONObject>()
        val folhas = mutableMapOf<String, MutableMap<Int, String>>()
        val dados = mutableMapOf<String, String>()
        val feitos = mutableListOf<String>()

        @Synchronized override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
            val url = request.requestUrl!!
            val caminho = url.encodedPath.removePrefix("/v4/spreadsheets")
            val metodo = request.getHeader("X-HTTP-Method-Override") ?: request.method!!
            feitos += "$metodo $caminho"
            if (falharEm(request)) return MockResponse().setResponseCode(503)
            val texto = request.body.readUtf8()
            val corpo = if (texto.isEmpty()) JSONObject() else JSONObject(texto)
            val id = caminho.removePrefix("/files").trim('/').removeSuffix(":batchUpdate")
            val resposta = when {
                metodo == "GET" && caminho == "/files" -> {
                    val tipo = Regex("value='([^']+)'").find(url.queryParameter("q")!!)!!.groupValues[1]
                    val achados = arquivos.values.filter { it.getJSONObject("appProperties").optString("agendaSalao") == tipo && !it.optBoolean("trashed") }
                    JSONObject().put("files", org.json.JSONArray(achados))
                }
                metodo == "POST" && caminho == "/files" -> {
                    val novo = "arq${arquivos.size}"
                    arquivos[novo] = corpo.put("id", novo).put("createdTime", "2026-12-28T22:10:06Z")
                    folhas[novo] = mutableMapOf(0 to "Página1")
                    corpo
                }
                metodo == "PATCH" -> arquivos.getValue(id).also { a ->
                    corpo.optJSONObject("appProperties")?.let { p -> p.keys().forEach { a.getJSONObject("appProperties").put(it, p.get(it)) } }
                    if (corpo.optBoolean("trashed")) a.put("trashed", true)
                }
                metodo == "GET" && caminho.startsWith("/files/") -> arquivos.getValue(id)
                metodo == "GET" -> JSONObject("""{"sheets":[${folhas.getValue(id).map { aba(it.value, it.key) }.joinToString(",")}]}""")
                else -> JSONObject().also {
                    val abas = folhas.getValue(id)
                    for (p in corpo.pedidos()) {
                        p.optJSONObject("addSheet")?.getJSONObject("properties")?.let { abas[it.optInt("sheetId", abas.size + 100)] = it.getString("title") }
                        p.optJSONObject("updateSheetProperties")?.getJSONObject("properties")?.let { abas[it.getInt("sheetId")] = it.getString("title") }
                        p.optJSONObject("deleteSheet")?.let { abas.remove(it.getInt("sheetId")) }
                        if (p.has("updateCells")) dados[id] = (dados[id] ?: "") + p
                    }
                }
            }
            return MockResponse().setBody(resposta.toString()).setHeader("Date", hora(inicio))
        }
    }

    private fun DriveFalso.marcas(id: String) = arquivos.getValue(id).getJSONObject("appProperties")

    @Test fun copiaNasceSoComOsDadosEnviadosESoDepoisEPublicada() = runTest {
        val quando = java.time.LocalDateTime.parse("2026-12-28T22:10:05")
        for (limite in listOf(10, 100_000)) {
            val drive = DriveFalso()
            servidor.dispatcher = drive
            // A planilha principal tem uma aba da pessoa e o resto de outro celular: nada disso é lido.
            drive.folhas["abc"] = mutableMapOf(0 to "Info", 7 to "Clientes", 91 to "Particular", 92 to "Enviando Info (0000aaaa)")
            val copia = envio(limite).guardarCopia("abc", quando, conteudo)
            assertEquals("Agenda do Salão - Cópia de 2026-12-28", copia.nome)
            assertEquals("2026-12-28T22:10:06Z", copia.criadaEm)
            assertTrue("${drive.feitos}", drive.feitos.none { "abc" in it })
            assertEquals(setOf("Info", "Clientes"), drive.folhas.getValue(copia.id).values.toSet())
            assertTrue("=x" in drive.dados.getValue(copia.id))
            val arquivo = drive.arquivos.getValue(copia.id)
            assertEquals("application/vnd.google-apps.spreadsheet", arquivo.getString("mimeType"))
            assertEquals("arq0", arquivo.getJSONArray("parents").getString(0))
            assertEquals("a publicação é o último pedido", "PATCH /files/${copia.id}", drive.feitos.last())
            assertEquals(listOf(copia), envio().copias())
            // A pasta é criada uma vez só.
            envio(limite).guardarCopia("abc", quando.plusDays(1), conteudo)
            assertEquals(3, drive.arquivos.size)
        }
    }

    @Test fun copiaIncompletaNaoApareceESoOProprioCelularLimpa() = runTest {
        val quando = java.time.LocalDateTime.parse("2026-12-28T22:10:05")
        val drive = DriveFalso()
        servidor.dispatcher = drive
        for (falha in listOf<(okhttp3.mockwebserver.RecordedRequest) -> Boolean>(
            { it.path!!.endsWith(":batchUpdate") }, { it.getHeader("X-HTTP-Method-Override") != null },
        )) {
            drive.falharEm = falha
            assertTrue(runCatching { envio(100_000).guardarCopia("abc", quando, conteudo) }.exceptionOrNull() is PlanilhasHttp.ErroHttp)
            assertTrue(envio().copias().isEmpty())
        }
        val restos = drive.arquivos.keys.filter { drive.marcas(it).getString("agendaSalao") == "copia-incompleta" }
        assertEquals(2, restos.size)
        drive.falharEm = { false }
        assertEquals("não vira origem nem destino", OrigemDaPlanilha.Incompleta, envio().origem(restos[0]))

        envio(100_000, "outro").guardarCopia("abc", quando, conteudo)
        envio(100_000).guardarCopia("outra-planilha", quando, conteudo)
        assertTrue("resto de outro celular ou de outra planilha fica", restos.none { drive.arquivos.getValue(it).optBoolean("trashed") })

        drive.arquivos.getValue(restos[0]).put("name", "Quero guardar")
        envio(100_000).guardarCopia("abc", quando, conteudo)
        assertEquals(listOf(false, true), restos.map { drive.arquivos.getValue(it).optBoolean("trashed") })
        assertEquals(3, envio().copias().size)
    }

    @Test fun descartaCopiaParaALixeira() = runTest {
        val quando = java.time.LocalDateTime.parse("2026-12-28T22:10:05")
        val guardada = CopiaPorData("copia", "abc", quando, "Agenda do Salão - Cópia de 2026-12-28")
        fun noDrive(nome: String) = MockResponse().setBody(
            """{"name":"$nome","trashed":false,"appProperties":{"agendaSalao":"copia","origem":"abc"}}""")
        servidor.enqueue(noDrive("Antes de mexer nos preços"))
        api.descartarCopia(guardada)
        assertEquals("renomeada depois da listagem: só consulta", 1, servidor.requestCount)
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

    @Test fun limiteContaBytesDoPedidoInteiro() = runTest {
        for (texto in listOf("ã".repeat(450), "ã".repeat(600))) {
            abas()
            repeat(9) { servidor.enqueue(MockResponse().setBody("{}")) }
            val linhas = mapOf("Info" to List(5) { listOf(texto) })
            envio(limite = 2_000).substituir("abc", linhas)
            val tamanhos = List(servidor.requestCount) { servidor.takeRequest() }.filter { it.method == "POST" }.map { it.bodySize }
            assertTrue("$tamanhos", tamanhos.size > 2 && tamanhos.all { it <= 2_000 })
            servidor.shutdown()
            setUp()
        }
        abas()
        servidor.enqueue(MockResponse().setBody("{}"))
        envio(limite = 2_000).substituir("abc", mapOf("Info" to listOf(listOf("ã".repeat(450)))))
        assertEquals("cabe num pedido só", 2, servidor.requestCount)
    }

    @Test fun marcaIncoerenteNaoIndicaOrigemNemRecebeEnvio() = runTest {
        val incoerentes = listOf(
            """{"agendaSalao":"copia","origem":"b"}""", "\"invalido\"", """{"agendaSalao":"copia","origem":null}""",
            """{"agendaSalao":"copia","origem":7}""", """{"agendaSalao":"copia","origem":"../x"}""", """{"agendaSalao":"pasta"}""", "null",
        )
        for (marcas in incoerentes) {
            servidor.enqueue(MockResponse().setBody("""{"id":"b","appProperties":$marcas}"""))
            assertEquals(marcas, OrigemDaPlanilha.Desconhecida, api.origem("b"))
            servidor.enqueue(MockResponse().setBody("""{"id":"b","trashed":false,"ownedByMe":true,"owners":[{"me":true,"permissionId":"A"}],"appProperties":$marcas}"""))
            assertTrue(marcas, runCatching { api.proprietario("b") }.exceptionOrNull() is br.com.salao.agenda.domain.RegraNegocioException)
            servidor.enqueue(MockResponse().setBody("""{"files":[{"id":"b","name":"x","appProperties":$marcas}]}"""))
            assertTrue(marcas, api.copias().isEmpty())
        }
        val incompleta = """{"agendaSalao":"copia-incompleta","origem":"abc"}"""
        servidor.enqueue(MockResponse().setBody("""{"id":"b","appProperties":$incompleta}"""))
        assertEquals(OrigemDaPlanilha.Incompleta, api.origem("b"))
        servidor.enqueue(MockResponse().setBody("""{"id":"b","trashed":false,"ownedByMe":true,"owners":[{"me":true,"permissionId":"A"}],"appProperties":$incompleta}"""))
        assertTrue(runCatching { api.proprietario("b") }.exceptionOrNull() is br.com.salao.agenda.domain.RegraNegocioException)
        servidor.enqueue(MockResponse().setBody("""{"id":"b","appProperties":{"outra":"coisa"}}"""))
        assertEquals(OrigemDaPlanilha.Principal, api.origem("b"))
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
