package br.com.salao.agenda.backup

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Cliente da API REST do Google Sheets v4. Só HTTPS; o token vem da conta Google autorizada no celular. */
class PlanilhasHttp(
    private val base: String = BASE_PADRAO,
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
        val arquivo = chamar("GET", "$drive/files/${enc(id)}?fields=id,trashed,ownedByMe,owners(me,permissionId)", null)
        val donos = arquivo.optJSONArray("owners")
        val dono = donos?.optJSONObject(0)
        if (arquivo.optString("id") != id || arquivo.optBoolean("trashed", true) ||
            !arquivo.optBoolean("ownedByMe") || donos?.length() != 1 || dono?.optBoolean("me") != true
        ) throw PlanilhaInacessivelException("Propriedade não confirmada.")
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

        val pedidos = JSONArray()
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
            val dados = JSONArray(linhas.map { linha ->
                JSONObject().put("values", JSONArray(linha.map { valor ->
                    val campo = when (valor) {
                        is Number -> "numberValue"
                        is Boolean -> "boolValue"
                        else -> "stringValue"
                    }
                    JSONObject().put("userEnteredValue", JSONObject().put(campo, valor ?: ""))
                }))
            })
            pedidos.put(JSONObject().put("updateCells", JSONObject()
                .put("range", faixa).put("fields", "userEnteredValue").put("rows", dados)))
        }
        chamar("POST", "$url:batchUpdate", JSONObject().put("requests", pedidos))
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
            conexao.requestMethod = metodo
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
        /** 403 porque a Sheets API não foi ativada no projeto do Google Cloud, e não por falta de acesso à planilha. */
        val driveDesativado = codigo == 403 && "drive.googleapis.com" in detalhe && "SERVICE_DISABLED" in detalhe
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

        const val BASE_PADRAO = "https://sheets.googleapis.com/v4/spreadsheets"
    }
}
