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
            if (e.codigo == 404 || e.codigo == 403) throw PlanilhaInacessivelException("Planilha não encontrada.")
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
        // Primeiro grava por cima (nunca deixa a planilha vazia se algo falhar no meio)...
        val dados = JSONArray(conteudo.map { (aba, linhas) ->
            JSONObject()
                .put("range", "'$aba'!A1")
                .put("values", JSONArray(linhas.map { linha -> JSONArray(linha.map { it ?: "" }) }))
        })
        chamar(
            "POST", "$base/${enc(id)}/values:batchUpdate",
            JSONObject().put("valueInputOption", "RAW").put("data", dados),
        )
        // ...depois apaga o que sobrou de backups antigos maiores.
        val sobras = JSONArray(conteudo.map { (aba, linhas) -> "'$aba'!A${linhas.size + 1}:Z" })
        chamar("POST", "$base/${enc(id)}/values:batchClear", JSONObject().put("ranges", sobras))
    }

    override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> {
        val ranges = abas.joinToString("&") { "ranges=" + enc("'$it'") }
        val resp = try {
            chamar("GET", "$base/${enc(id)}/values:batchGet?$ranges&valueRenderOption=UNFORMATTED_VALUE", null)
        } catch (e: ErroHttp) {
            if (e.codigo == 404 || e.codigo == 403) throw PlanilhaInacessivelException("Planilha não encontrada.")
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
            if (codigo !in 200..299) throw ErroHttp(codigo, texto.take(300))
            if (texto.isBlank()) JSONObject() else JSONObject(texto)
        } finally {
            conexao.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    class ErroHttp(val codigo: Int, detalhe: String) : IOException("Google Sheets respondeu $codigo: $detalhe")

    companion object {
        const val BASE_PADRAO = "https://sheets.googleapis.com/v4/spreadsheets"
    }
}
