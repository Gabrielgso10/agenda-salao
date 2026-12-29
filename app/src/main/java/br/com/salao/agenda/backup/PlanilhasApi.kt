package br.com.salao.agenda.backup

/** Operações mínimas na API do Google Sheets que o backup usa. */
interface PlanilhasApi {
    /** Consulta apenas o usuário do token, sem listar arquivos. */
    suspend fun contaAtual(): String

    /** Identidade estável do proprietário, somente se for o usuário autenticado. */
    suspend fun proprietario(id: String): String

    /** Cria a planilha com as abas e devolve o id. */
    suspend fun criar(titulo: String, abas: List<String>): String

    /** Garante que as abas existem (cria as que faltarem). Falha se a planilha não existir ou não for acessível. */
    suspend fun garantirAbas(id: String, abas: List<String>)

    /** Limpa cada aba e grava as linhas (valores RAW, sem fórmulas). */
    suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>)

    suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>>
}

class PlanilhaInacessivelException(mensagem: String) : Exception(mensagem)
