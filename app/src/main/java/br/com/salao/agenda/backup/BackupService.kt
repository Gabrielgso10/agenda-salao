package br.com.salao.agenda.backup

import br.com.salao.agenda.data.SalaoRepository

class BackupService(
    private val repo: SalaoRepository,
    private val versaoApp: String,
) {
    /**
     * Envia tudo para a planilha. Cria uma planilha nova se [planilhaId] for nulo ou não existir mais. Devolve o id usado.
     * [aoCriar] recebe o id assim que a planilha nasce: se a gravação falhar, a próxima tentativa usa a mesma.
     */
    suspend fun enviar(api: PlanilhasApi, planilhaId: String?, agoraIso: String, aoCriar: (String) -> Unit = {}): String {
        val id = planilhaId?.let {
            try {
                api.garantirAbas(it, ModeloPlanilha.ABAS)
                it
            } catch (e: PlanilhaInacessivelException) {
                null
            }
        } ?: api.criar(TITULO, ModeloPlanilha.ABAS).also(aoCriar)
        api.substituir(id, ModeloPlanilha.paraAbas(repo.exportar(), agoraIso, versaoApp))
        return id
    }

    /** Lê a planilha e substitui todos os dados do app. Valida tudo antes de apagar qualquer coisa. */
    suspend fun restaurar(api: PlanilhasApi, planilhaId: String) {
        val dados = ModeloPlanilha.dasAbas(api.ler(planilhaId, ModeloPlanilha.ABAS))
        repo.importar(dados)
    }

    companion object {
        const val TITULO = "Agenda do Salão - Backup"
    }
}
