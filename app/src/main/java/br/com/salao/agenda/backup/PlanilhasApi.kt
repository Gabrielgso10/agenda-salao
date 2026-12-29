package br.com.salao.agenda.backup

import java.time.LocalDateTime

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

    /** Troca o conteúdo de todas as abas de uma vez: se falhar no meio, a cópia que já estava lá continua inteira. */
    suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>)

    suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>>

    /** Cópias por data guardadas pelo app nesta conta, fora da lixeira, de qualquer planilha de origem. */
    suspend fun copias(): List<CopiaPorData>

    /** Consulta só este arquivo e diz se ele é uma cópia por data. Falha se o Drive não responder. */
    suspend fun origem(id: String): OrigemDaPlanilha

    /** Guarda [conteudo], o mesmo enviado para [origem], numa planilha nova na pasta de cópias do app. */
    suspend fun guardarCopia(origem: String, quando: LocalDateTime, conteudo: Map<String, List<Linha>>): CopiaPorData

    /**
     * Manda a cópia para a lixeira do Drive, de onde ainda pode ser recuperada por 30 dias.
     * Não faz nada se ela mudou no Drive desde a listagem, como quando a pessoa a renomeia.
     */
    suspend fun descartarCopia(copia: CopiaPorData)
}

class PlanilhaInacessivelException(mensagem: String) : Exception(mensagem)
