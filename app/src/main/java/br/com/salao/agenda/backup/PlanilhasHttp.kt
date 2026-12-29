package br.com.salao.agenda.backup

import br.com.salao.agenda.domain.RegraNegocioException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Cliente da API REST do Google Sheets v4. Só HTTPS; o token vem da conta Google autorizada no celular. */
class PlanilhasHttp(
    private val base: String = BASE_PADRAO,
    private val limitePorEnvio: Int = LIMITE_POR_ENVIO,
    /** Código aleatório deste celular, para reconhecer as abas e cópias incompletas que ele mesmo criou. */
    private val instalacao: String = "",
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
        when (classificar(arquivo)) {
            OrigemDaPlanilha.Principal -> Unit
            is OrigemDaPlanilha.Copia ->
                throw RegraNegocioException("Esta é uma cópia por data e não recebe envios. Desconecte e escolha a planilha de backup.")
            OrigemDaPlanilha.Desconhecida, OrigemDaPlanilha.Incompleta ->
                throw RegraNegocioException("O Google Drive não confirmou que este arquivo é a planilha de backup. Desconecte e escolha outra planilha.")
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
        // Os relógios dos celulares podem estar errados. A idade de um envio é medida só pela hora do Google.
        var horaDoGoogle = 0L
        val campos = "sheets(properties(sheetId,title,gridProperties),developerMetadata(metadataKey,metadataValue,visibility,location))"
        val folhas = chamar("GET", "$url?fields=$campos", null) { horaDoGoogle = it.date }
            .getJSONArray("sheets").let { lista -> (0 until lista.length()).map(lista::getJSONObject) }
        val porNome = folhas.map { it.getJSONObject("properties") }.associateBy { it.getString("title") }

        val sobras = sobrasDeEnvio(folhas, conteudo.keys, horaDoGoogle).map(::excluirAba)
        val linhasJson = conteudo.mapValues { (_, linhas) -> linhas.map(::linhaJson) }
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
        val corpo = JSONObject().put("requests", pedidos)
        // O Google recomenda até 2 MB por envio. Abaixo disso, um único pedido já troca tudo ou nada.
        if (corpo.toString().bytes() > limitePorEnvio) return substituirEmPartes(url, porNome, sobras, conteudo, linhasJson, horaDoGoogle)
        chamar("POST", "$url:batchUpdate", corpo)
    }

    /**
     * Abas provisórias de envios interrompidos. Só vale a prova completa: uma única marca do app, que só ele
     * grava e lê, presa a esta aba, com o número dela e o nome daquela operação. Na dúvida, a aba é da pessoa e fica.
     * A provisória de outro celular só sai uma hora depois, pela hora do Google. Antes disso, este envio não grava nada.
     */
    private fun sobrasDeEnvio(folhas: List<JSONObject>, abas: Set<String>, horaDoGoogle: Long): List<Int> = folhas.mapNotNull { folha ->
        val aba = folha.getJSONObject("properties")
        val id = aba.getInt("sheetId")
        val marcas = folha.optJSONArray("developerMetadata") ?: return@mapNotNull null
        val marca = (0 until marcas.length()).mapNotNull(marcas::optJSONObject)
            .filter { it.opt("metadataKey") == MARCA_ENVIO }.singleOrNull() ?: return@mapNotNull null
        if (marca.opt("visibility") != "PROJECT" || marca.optJSONObject("location")?.opt("sheetId") != id) return@mapNotNull null
        val partes = FORMATO_ENVIO.matchEntire(marca.opt("metadataValue") as? String ?: "") ?: return@mapNotNull null
        val (dono, operacao, inicio, numero) = partes.destructured
        // Depois da troca, a aba oficial continua com a marca, mas já não tem o nome provisório.
        if (numero != "$id" || abas.none { nomeProvisorio(it, operacao) == aba.getString("title") }) return@mapNotNull null
        val expirou = horaDoGoogle > 0 && inicio.toLong() > 0 && horaDoGoogle - inicio.toLong() > PRAZO_DE_ENVIO
        if (dono != instalacao && !expirou) {
            throw RegraNegocioException(
                "Outro celular pode estar enviando um backup para esta planilha, e nada foi gravado. " +
                    "Confira a internet do outro celular, espere o envio dele terminar e tente de novo em uma hora.",
            )
        }
        id
    }

    private fun nomeProvisorio(aba: String, operacao: String) = "Enviando $aba ($operacao)"

    /**
     * As partes vão para abas provisórias. Só depois de todas chegarem, um último pedido, que o Google aplica
     * por inteiro ou recusa, põe as novas no lugar das antigas. Até lá, a cópia anterior continua válida.
     */
    private suspend fun substituirEmPartes(
        url: String, porNome: Map<String, JSONObject>, sobras: List<JSONObject>,
        conteudo: Map<String, List<Linha>>, linhasJson: Map<String, List<String>>, horaDoGoogle: Long,
    ) {
        val operacao = UUID.randomUUID().toString().take(8)
        val usados = porNome.values.map { it.getInt("sheetId") }.toMutableSet()
        // O número da aba é escolhido aqui para a aba e a marca nascerem no mesmo pedido.
        val provisorias = conteudo.keys.map { nome ->
            nome to generateSequence { Random.nextInt(1, Int.MAX_VALUE) }.first(usados::add)
        }
        val preparo = JSONArray(sobras)
        for ((nome, folha) in provisorias) {
            val linhas = conteudo.getValue(nome)
            val grade = JSONObject().put("rowCount", linhas.size).put("columnCount", linhas.maxOf { it.size })
            preparo.put(JSONObject().put("addSheet", JSONObject().put("properties", JSONObject()
                .put("sheetId", folha).put("title", nomeProvisorio(nome, operacao)).put("gridProperties", grade))))
            preparo.put(JSONObject().put("createDeveloperMetadata", JSONObject().put("developerMetadata", JSONObject()
                .put("metadataKey", MARCA_ENVIO).put("metadataValue", "$instalacao|$operacao|$horaDoGoogle|$folha").put("visibility", "PROJECT")
                .put("location", JSONObject().put("sheetId", folha)))))
        }
        chamar("POST", "$url:batchUpdate", JSONObject().put("requests", preparo))

        for ((nome, folha) in provisorias) {
            var inicio = 0
            for (parte in emPartes(linhasJson.getValue(nome), corpoDaParte(folha, Int.MAX_VALUE, emptyList()).toString().bytes())) {
                chamar("POST", "$url:batchUpdate", corpoDaParte(folha, inicio, parte))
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

    private fun corpoDaParte(folha: Int, inicio: Int, linhas: List<String>): JSONObject {
        val posicao = JSONObject().put("sheetId", folha).put("rowIndex", inicio).put("columnIndex", 0)
        return JSONObject().put("requests", JSONArray().put(gravar(linhas).apply { getJSONObject("updateCells").put("start", posicao) }))
    }

    /** [envelope] são os bytes do pedido sem nenhuma linha. Uma linha nunca é dividida: sozinha, pode passar do limite. */
    private fun emPartes(linhas: List<String>, envelope: Int): List<List<String>> {
        val partes = mutableListOf(mutableListOf<String>())
        var tamanho = envelope
        for (linha in linhas) {
            val bytes = linha.bytes() + 1 // a vírgula entre as linhas
            if (tamanho + bytes > limitePorEnvio && partes.last().isNotEmpty()) {
                partes += mutableListOf<String>()
                tamanho = envelope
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
        val origem = classificar(arquivo) as? OrigemDaPlanilha.Copia ?: return@mapNotNull null
        val quando = runCatching { LocalDateTime.parse(arquivo.getJSONObject("appProperties").getString("quando")) }.getOrNull()
            ?: return@mapNotNull null
        CopiaPorData(arquivo.getString("id"), origem.de, quando, arquivo.optString("name"), arquivo.optString("createdTime"))
    }

    override suspend fun origem(id: String): OrigemDaPlanilha {
        val arquivo = chamar("GET", "$drive/files/${enc(id)}?fields=id,appProperties", null)
        return if (arquivo.opt("id") == id) classificar(arquivo) else OrigemDaPlanilha.Desconhecida
    }

    /** O Drive omite appProperties num arquivo sem marcas, como a planilha principal. Qualquer resposta incoerente é desconhecida. */
    private fun classificar(arquivo: JSONObject): OrigemDaPlanilha {
        if (!arquivo.has("appProperties")) return OrigemDaPlanilha.Principal
        val marcas = arquivo.optJSONObject("appProperties") ?: return OrigemDaPlanilha.Desconhecida
        if (!marcas.has(MARCA)) return OrigemDaPlanilha.Principal
        if (marcas.opt(MARCA) == COPIA_INCOMPLETA) return OrigemDaPlanilha.Incompleta
        val origem = marcas.opt("origem") as? String
        return if (marcas.opt(MARCA) == COPIA && origem != null && ID.matches(origem) && origem != arquivo.opt("id")) {
            OrigemDaPlanilha.Copia(origem)
        } else OrigemDaPlanilha.Desconhecida
    }

    /**
     * A cópia nasce num arquivo novo, só com [conteudo]. Duplicar a planilha levaria junto o que outro celular
     * estivesse gravando nela. Até ficar completa, a marca é outra: não aparece na lista nem conta para a limpeza.
     */
    override suspend fun guardarCopia(origem: String, quando: LocalDateTime, conteudo: Map<String, List<Linha>>): CopiaPorData {
        descartarIncompletas(origem)
        val pasta = arquivos(PASTA).firstOrNull()?.getString("id") ?: chamar("POST", "$drive/files?fields=id", JSONObject()
            .put("name", "Agenda do Salão - Cópias por data").put("mimeType", "application/vnd.google-apps.folder")
            .put("appProperties", JSONObject().put(MARCA, PASTA))).getString("id")
        val nome = nomeDaCopia(quando)
        val marcas = JSONObject().put(MARCA, COPIA_INCOMPLETA).put("origem", origem).put("quando", quando.toString())
            .put("instalacao", instalacao)
        val copia = chamar("POST", "$drive/files?fields=id,createdTime", JSONObject()
            .put("name", nome).put("mimeType", "application/vnd.google-apps.spreadsheet")
            .put("parents", JSONArray().put(pasta)).put("appProperties", marcas))
        val id = copia.getString("id")

        // O Drive cria a planilha com uma aba só, de nome conforme o idioma da conta.
        val url = "$base/${enc(id)}"
        val inicial = chamar("GET", "$url?fields=sheets.properties(sheetId,title)", null)
            .getJSONArray("sheets").getJSONObject(0).getJSONObject("properties").getInt("sheetId")
        val abas = conteudo.keys.toList()
        val preparo = JSONArray().put(JSONObject().put("updateSheetProperties", JSONObject().put("fields", "title")
            .put("properties", JSONObject().put("sheetId", inicial).put("title", abas.first()))))
        abas.drop(1).forEach { preparo.put(JSONObject().put("addSheet", JSONObject().put("properties", JSONObject().put("title", it)))) }
        chamar("POST", "$url:batchUpdate", JSONObject().put("requests", preparo))
        substituir(id, conteudo)

        chamar("PATCH", "$drive/files/${enc(id)}?fields=id", JSONObject().put("appProperties", JSONObject().put(MARCA, COPIA)))
        return CopiaPorData(id, origem, quando, nome, copia.optString("createdTime"))
    }

    /** Restos de cópias que este celular começou e não terminou. As de outro celular ficam: podem estar em andamento. */
    private suspend fun descartarIncompletas(origem: String) {
        if (instalacao.isEmpty()) return
        try {
            for (arquivo in arquivos(COPIA_INCOMPLETA)) {
                // O nome vem da data marcada: se a pessoa renomeou o arquivo, ele fica.
                val quando = runCatching { LocalDateTime.parse(arquivo.getJSONObject("appProperties").getString("quando")) }.getOrNull() ?: continue
                paraLixeira(arquivo.getString("id"), nomeDaCopia(quando), COPIA_INCOMPLETA, origem) {
                    it.opt("instalacao") == instalacao
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Um resto a mais não impede a cópia de hoje; a limpeza é refeita no próximo envio.
        }
    }

    override suspend fun descartarCopia(copia: CopiaPorData) = paraLixeira(copia.id, copia.nome, COPIA, copia.origem)

    /** Consulta o arquivo de novo, porque a lista do Drive pode estar atrasada e a pessoa pode ter mudado o nome. */
    private suspend fun paraLixeira(
        id: String, nome: String, tipo: String, origem: String, confere: (JSONObject) -> Boolean = { true },
    ) {
        val url = "$drive/files/${enc(id)}"
        val atual = chamar("GET", "$url?fields=name,trashed,appProperties", null)
        val marcas = atual.optJSONObject("appProperties") ?: return
        if (atual.optString("name") != nome || atual.optBoolean("trashed") ||
            marcas.opt(MARCA) != tipo || marcas.opt("origem") != origem || !confere(marcas)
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

    private suspend fun chamar(
        metodo: String, url: String, corpo: JSONObject?, aoResponder: (HttpURLConnection) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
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
            aoResponder(conexao)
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
        private const val MARCA_ENVIO = "agendaSalao.envio"
        private const val PRAZO_DE_ENVIO = 60 * 60_000L
        /** Celular, operação, hora do Google e número da própria aba. */
        private val FORMATO_ENVIO = Regex("([A-Za-z0-9-]+)\\|([0-9a-f]{8})\\|(\\d{1,15})\\|(\\d+)")
        private val ID = Regex("[A-Za-z0-9_-]+")
        private const val MARCA = "agendaSalao"
        private const val COPIA = "copia"
        private const val COPIA_INCOMPLETA = "copia-incompleta"
        private const val PASTA = "pasta"
        const val BASE_PADRAO = "https://sheets.googleapis.com/v4/spreadsheets"
    }
}
