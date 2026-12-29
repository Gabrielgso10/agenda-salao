package br.com.salao.agenda.backup

import br.com.salao.agenda.domain.RegraNegocioException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Cliente da API REST do Google Sheets v4. Só HTTPS; o token vem da conta Google autorizada no celular. */
class PlanilhasHttp(
    private val base: String = BASE_PADRAO,
    private val limitePorEnvio: Int = LIMITE_POR_ENVIO,
    private val token: suspend () -> String,
) : PlanilhasApi {

    private val drive = if (base == BASE_PADRAO) "https://www.googleapis.com/drive/v3" else base.trimEnd('/')

    override suspend fun contaAtual(): String {
        val resposta = chamar("GET", "$drive/about?fields=user(permissionId)", null)
        return (resposta.optJSONObject("user")?.opt("permissionId") as? String)?.takeIf { it.isNotBlank() }
            ?: throw PlanilhaInacessivelException("Conta não identificada.")
    }

    // Mesmo token e escopo drive.file. Ser editor de uma planilha compartilhada não basta.
    override suspend fun proprietario(id: String): String {
        val arquivo = chamar("GET", "$drive/files/${enc(id)}?fields=id,trashed,ownedByMe,owners(me,permissionId),appProperties", null)
        val donos = arquivo.optJSONArray("owners")
        val dono = donos?.optJSONObject(0)
        if (arquivo.optString("id") != id || arquivo.optBoolean("trashed", true) ||
            !arquivo.optBoolean("ownedByMe") || donos?.length() != 1 || dono?.optBoolean("me") != true
        ) throw PlanilhaInacessivelException("Propriedade não confirmada.")
        if (arquivo.optJSONObject("appProperties")?.optString(MARCA) == COPIA) {
            throw RegraNegocioException("Esta é uma cópia por data e não recebe envios. Desconecte e escolha a planilha de backup.")
        }
        return (dono.opt("permissionId") as? String)?.takeIf { it.isNotBlank() }
            ?: throw PlanilhaInacessivelException("Conta não identificada.")
    }

    override suspend fun criar(titulo: String, abas: List<String>): String {
        val corpo = JSONObject()
            .put("properties", JSONObject().put("title", titulo))
            .put("sheets", JSONArray(abas.map { JSONObject().put("properties", JSONObject().put("title", it)) }))
        return chamar("POST", base, corpo).getString("spreadsheetId")
    }

    override suspend fun garantirAbas(id: String, abas: List<String>) {
        val atual = try {
            chamar("GET", "$base/${enc(id)}?fields=sheets.properties.title", null)
        } catch (e: ErroHttp) {
            if (e.codigo == 404) throw PlanilhaInacessivelException("Planilha não encontrada.")
            throw e
        }
        val existentes = atual.optJSONArray("sheets")?.let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it).getJSONObject("properties").getString("title") }
        }.orEmpty()
        val faltando = abas - existentes.toSet()
        if (faltando.isEmpty()) return
        val pedidos = JSONArray(faltando.map {
            JSONObject().put("addSheet", JSONObject().put("properties", JSONObject().put("title", it)))
        })
        chamar("POST", "$base/${enc(id)}:batchUpdate", JSONObject().put("requests", pedidos))
    }

    override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) {
        val url = "$base/${enc(id)}"
        val folhas = chamar("GET", "$url?fields=sheets(properties(sheetId,title,gridProperties))", null)
            .getJSONArray("sheets")
        val porNome = (0 until folhas.length()).map {
            folhas.getJSONObject(it).getJSONObject("properties")
        }.associateBy { it.getString("title") }

        // Restos de um envio em partes interrompido. Sem a limpeza, iriam também para as cópias por data.
        // Só o nome exato que o app cria: uma aba da pessoa, com outro nome, fica como está.
        val sobras = conteudo.keys.mapNotNull { porNome[PROVISORIA + it] }.map { excluirAba(it.getInt("sheetId")) }
        val linhasJson = conteudo.mapValues { (_, linhas) -> linhas.map(::linhaJson) }
        // O Google recomenda até 2 MB por envio. Abaixo disso, um único pedido já troca tudo ou nada.
        if (linhasJson.values.sumOf { linhas -> linhas.sumOf { it.bytes() } } > limitePorEnvio) {
            return substituirEmPartes(url, porNome, sobras, conteudo, linhasJson)
        }
        val pedidos = JSONArray(sobras)
        for ((nome, linhas) in conteudo) {
            val aba = porNome.getValue(nome)
            val folha = aba.getInt("sheetId")
            val grade = aba.getJSONObject("gridProperties")
            val largura = linhas.maxOf { it.size }
            for ((dimensao, extra) in listOf(
                "ROWS" to linhas.size - grade.getInt("rowCount"),
                "COLUMNS" to largura - grade.getInt("columnCount"),
            )) {
                if (extra > 0) pedidos.put(JSONObject().put("appendDimension", JSONObject()
                    .put("sheetId", folha).put("dimension", dimensao).put("length", extra)))
            }
            // Sem limite de linhas, updateCells limpa também as sobras nas colunas do backup.
            val faixa = JSONObject().put("sheetId", folha).put("endColumnIndex", largura)
            pedidos.put(gravar(linhasJson.getValue(nome)).apply { getJSONObject("updateCells").put("range", faixa) })
        }
        chamar("POST", "$url:batchUpdate", JSONObject().put("requests", pedidos))
    }

    /**
     * As partes vão para abas provisórias. Só depois de todas chegarem, um último pedido, que o Google aplica
     * por inteiro ou recusa, põe as novas no lugar das antigas. Até lá, a cópia anterior continua válida.
     */
    private suspend fun substituirEmPartes(
        url: String, porNome: Map<String, JSONObject>, sobras: List<JSONObject>,
        conteudo: Map<String, List<Linha>>, linhasJson: Map<String, List<String>>,
    ) {
        val preparo = JSONArray(sobras)
        for ((nome, linhas) in conteudo) {
            val grade = JSONObject().put("rowCount", linhas.size).put("columnCount", linhas.maxOf { it.size })
            preparo.put(JSONObject().put("addSheet", JSONObject().put("properties",
                JSONObject().put("title", PROVISORIA + nome).put("gridProperties", grade))))
        }
        val respostas = chamar("POST", "$url:batchUpdate", JSONObject().put("requests", preparo)).getJSONArray("replies")
        val provisorias = conteudo.keys.mapIndexed { i, nome ->
            nome to respostas.getJSONObject(sobras.size + i).getJSONObject("addSheet").getJSONObject("properties").getInt("sheetId")
        }

        for ((nome, folha) in provisorias) {
            var inicio = 0
            for (parte in emPartes(linhasJson.getValue(nome))) {
                val posicao = JSONObject().put("sheetId", folha).put("rowIndex", inicio).put("columnIndex", 0)
                val pedido = gravar(parte).apply { getJSONObject("updateCells").put("start", posicao) }
                chamar("POST", "$url:batchUpdate", JSONObject().put("requests", JSONArray().put(pedido)))
                inicio += parte.size
            }
        }

        val troca = JSONArray()
        provisorias.forEach { (nome, _) -> troca.put(excluirAba(porNome.getValue(nome).getInt("sheetId"))) }
        provisorias.forEachIndexed { i, (nome, folha) ->
            troca.put(JSONObject().put("updateSheetProperties", JSONObject().put("fields", "title,index")
                .put("properties", JSONObject().put("sheetId", folha).put("title", nome).put("index", i))))
        }
        chamar("POST", "$url:batchUpdate", JSONObject().put("requests", troca))
    }

    private fun emPartes(linhas: List<String>): List<List<String>> {
        val partes = mutableListOf(mutableListOf<String>())
        var tamanho = 0
        for (linha in linhas) {
            val bytes = linha.bytes()
            if (tamanho + bytes > limitePorEnvio && partes.last().isNotEmpty()) {
                partes += mutableListOf<String>()
                tamanho = 0
            }
            partes.last() += linha
            tamanho += bytes
        }
        return partes
    }

    private fun String.bytes() = toByteArray(Charsets.UTF_8).size

    private fun linhaJson(linha: Linha): String = JSONObject().put("values", JSONArray(linha.map { valor ->
        val campo = when (valor) {
            is Number -> "numberValue"
            is Boolean -> "boolValue"
            else -> "stringValue"
        }
        JSONObject().put("userEnteredValue", JSONObject().put(campo, valor ?: ""))
    })).toString()

    private fun gravar(linhas: List<String>) = JSONObject().put("updateCells", JSONObject()
        .put("fields", "userEnteredValue").put("rows", JSONArray(linhas.map { JSONObject(it) })))

    private fun excluirAba(folha: Int) = JSONObject().put("deleteSheet", JSONObject().put("sheetId", folha))

    override suspend fun copias(): List<CopiaPorData> = arquivos(COPIA).mapNotNull { arquivo ->
        val dados = arquivo.optJSONObject("appProperties") ?: return@mapNotNull null
        val quando = runCatching { LocalDateTime.parse(dados.optString("quando")) }.getOrNull() ?: return@mapNotNull null
        val origem = dados.optString("origem").ifBlank { return@mapNotNull null }
        CopiaPorData(arquivo.getString("id"), origem, quando, arquivo.optString("name"), arquivo.optString("createdTime"))
    }

    override suspend fun origem(id: String): OrigemDaPlanilha {
        val arquivo = chamar("GET", "$drive/files/${enc(id)}?fields=id,appProperties", null)
        if (arquivo.optString("id") != id) return OrigemDaPlanilha.Desconhecida
        val marcas = arquivo.optJSONObject("appProperties")
        if (marcas?.optString(MARCA) != COPIA) return OrigemDaPlanilha.Principal
        return marcas.optString("origem").ifBlank { null }?.let(OrigemDaPlanilha::Copia) ?: OrigemDaPlanilha.Desconhecida
    }

    override suspend fun guardarCopia(origem: String, quando: LocalDateTime): CopiaPorData {
        val pasta = arquivos(PASTA).firstOrNull()?.getString("id") ?: chamar("POST", "$drive/files?fields=id", JSONObject()
            .put("name", "Agenda do Salão - Cópias por data").put("mimeType", "application/vnd.google-apps.folder")
            .put("appProperties", JSONObject().put(MARCA, PASTA))).getString("id")
        val nome = nomeDaCopia(quando)
        val marcas = JSONObject().put(MARCA, COPIA).put("origem", origem).put("quando", quando.toString())
        val corpo = JSONObject().put("name", nome).put("parents", JSONArray().put(pasta)).put("appProperties", marcas)
        val copia = chamar("POST", "$drive/files/${enc(origem)}/copy?fields=id,createdTime", corpo)
        return CopiaPorData(copia.getString("id"), origem, quando, nome, copia.optString("createdTime"))
    }

    override suspend fun descartarCopia(copia: CopiaPorData) {
        val url = "$drive/files/${enc(copia.id)}"
        val atual = chamar("GET", "$url?fields=name,trashed,appProperties", null)
        val marcas = atual.optJSONObject("appProperties")
        if (atual.optString("name") != copia.nome || atual.optBoolean("trashed") ||
            marcas?.optString(MARCA) != COPIA || marcas.optString("origem") != copia.origem
        ) return
        chamar("PATCH", "$url?fields=id", JSONObject().put("trashed", true))
    }

    /** Só os arquivos que o próprio app marcou, da conta conectada. */
    private suspend fun arquivos(tipo: String): List<JSONObject> {
        val filtro = enc("appProperties has { key='$MARCA' and value='$tipo' } and trashed=false and 'me' in owners")
        val achados = mutableListOf<JSONObject>()
        var pagina = ""
        do {
            val url = "$drive/files?q=$filtro&pageSize=100&fields=nextPageToken,files(id,name,createdTime,appProperties)"
            val resposta = chamar("GET", if (pagina.isEmpty()) url else "$url&pageToken=${enc(pagina)}", null)
            resposta.optJSONArray("files")?.let { lista -> (0 until lista.length()).mapTo(achados) { lista.getJSONObject(it) } }
            pagina = resposta.optString("nextPageToken")
        } while (pagina.isNotEmpty())
        return achados
    }

    override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> {
        val ranges = abas.joinToString("&") { "ranges=" + enc("'$it'") }
        val resp = try {
            chamar("GET", "$base/${enc(id)}/values:batchGet?$ranges&valueRenderOption=UNFORMATTED_VALUE", null)
        } catch (e: ErroHttp) {
            if (e.codigo == 404 || (e.codigo == 403 && !e.apiDesativada)) throw PlanilhaInacessivelException("Planilha não encontrada.")
            throw e
        }
        val faixas = resp.optJSONArray("valueRanges") ?: JSONArray()
        return abas.mapIndexed { i, aba ->
            val valores = faixas.optJSONObject(i)?.optJSONArray("values") ?: JSONArray()
            aba to (0 until valores.length()).map { r ->
                val linha = valores.getJSONArray(r)
                (0 until linha.length()).map { c -> linha.get(c).takeUnless { it == JSONObject.NULL } }
            }
        }.toMap()
    }

    private suspend fun chamar(metodo: String, url: String, corpo: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val conexao = URL(url).openConnection() as HttpURLConnection
        try {
            conexao.instanceFollowRedirects = false
            // O HttpURLConnection do Java não aceita PATCH. O Google lê o método verdadeiro deste cabeçalho.
            conexao.requestMethod = if (metodo == "PATCH") "POST" else metodo
            if (metodo == "PATCH") conexao.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            conexao.connectTimeout = 15_000
            conexao.readTimeout = 30_000
            conexao.setRequestProperty("Authorization", "Bearer ${token()}")
            conexao.setRequestProperty("Accept", "application/json")
            if (corpo != null) {
                conexao.doOutput = true
                conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conexao.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
            }
            val codigo = conexao.responseCode
            val texto = (if (codigo in 200..299) conexao.inputStream else conexao.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (codigo !in 200..299) throw ErroHttp(codigo, texto)
            if (texto.isBlank()) JSONObject() else JSONObject(texto)
        } finally {
            conexao.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    class ErroHttp(val codigo: Int, detalhe: String) : IOException("Google Sheets respondeu $codigo.") {
        val semEspaco = codigo == 403 && "storageQuotaExceeded" in detalhe
        val driveDesativado = codigo == 403 && "drive.googleapis.com" in detalhe && "SERVICE_DISABLED" in detalhe
        /** 403 porque a Sheets API não foi ativada no projeto do Google Cloud, e não por falta de acesso à planilha. */
        val apiDesativada = codigo == 403 && sheetsDesativado(detalhe)
    }

    companion object {
        private fun sheetsDesativado(corpo: String): Boolean {
            val erro = try {
                JSONObject(corpo).optJSONObject("error")
            } catch (_: org.json.JSONException) {
                null
            }
            val detalhes = erro?.optJSONArray("details")
            if (detalhes != null) {
                for (i in 0 until detalhes.length()) {
                    val item = detalhes.optJSONObject(i) ?: continue
                    if (item.optString("reason") == "SERVICE_DISABLED" &&
                        item.optJSONObject("metadata")?.optString("service") == "sheets.googleapis.com"
                    ) return true
                }
            }
            val antigos = erro?.optJSONArray("errors")
            if (antigos != null && (0 until antigos.length()).any {
                    antigos.optJSONObject(it)?.optString("reason") == "accessNotConfigured"
                }) return true
            return "Google Sheets API has not been used" in (erro?.optString("message") ?: corpo)
        }

        private const val LIMITE_POR_ENVIO = 1_500_000
        private const val PROVISORIA = "Enviando "
        private const val MARCA = "agendaSalao"
        private const val COPIA = "copia"
        private const val PASTA = "pasta"
        const val BASE_PADRAO = "https://sheets.googleapis.com/v4/spreadsheets"
    }
}
