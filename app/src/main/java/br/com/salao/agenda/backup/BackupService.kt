package br.com.salao.agenda.backup

import br.com.salao.agenda.data.DadosBackup
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.domain.RegraNegocioException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.sync.Mutex

internal class BackupOcupado : IllegalStateException()

class PreviaRestauracao internal constructor(
    internal val id: String,
    private val dados: DadosBackup,
    geradoEm: LocalDateTime?,
) {
    internal suspend fun aplicar(repo: SalaoRepository) = repo.importar(dados)

    private val data = geradoEm?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) ?: "não informada"
    val resumo = with(dados) {
        "Data da cópia: $data\nClientes: ${clientes.size} · Serviços: ${servicos.size}\n" +
            "Agendamentos: ${agendamentos.size} · Pagamentos: ${pagamentos.size} · Parcelas: ${parcelas.size}"
    }
}

class BackupService(
    private val repo: SalaoRepository,
    private val versaoApp: String,
) {
    // Compartilhado pelo Worker e pela tela. Nunca enfileirar um envio para depois do cancelamento.
    private val acesso = Mutex()
    private val pendente = AtomicReference<PreviaRestauracao?>()

    /**
     * Envia tudo para a planilha. Cria uma planilha nova se [planilhaId] for nulo ou não existir mais. Devolve o id usado.
     * [aoCriar] recebe o id assim que a planilha nasce: se a gravação falhar, a próxima tentativa usa a mesma.
     */
    suspend fun enviar(api: PlanilhasApi, planilhaId: String?, agoraIso: String, aoCriar: (String) -> Unit = {}): String {
        if (!acesso.tryLock()) throw BackupOcupado()
        try {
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
        } finally {
            acesso.unlock()
        }
    }

    /** A reserva permanece até cancelar ou aplicar exatamente esta prévia. */
    suspend fun preparar(api: PlanilhasApi, planilhaId: String): PreviaRestauracao {
        if (!acesso.tryLock()) throw BackupOcupado()
        try {
            val abas = api.ler(planilhaId, ModeloPlanilha.ABAS)
            val dados = ModeloPlanilha.dasAbas(abas)
            val data = abas[ModeloPlanilha.ABA_INFO]?.firstOrNull { it.firstOrNull() == "geradoEm" }?.getOrNull(1)
            val geradoEm = (data as? String)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            return PreviaRestauracao(planilhaId, dados, geradoEm).also { pendente.set(it) }
        } catch (erro: Throwable) {
            acesso.unlock()
            throw erro
        }
    }

    fun cancelar(previa: PreviaRestauracao) {
        if (pendente.compareAndSet(previa, null)) acesso.unlock()
    }

    suspend fun confirmar(previa: PreviaRestauracao, aoConcluir: (String) -> Unit = {}) {
        if (!pendente.compareAndSet(previa, null)) throw RegraNegocioException("Confira a planilha novamente.")
        try {
            previa.aplicar(repo)
            aoConcluir(previa.id)
        } finally {
            acesso.unlock()
        }
    }

    companion object {
        const val TITULO = "Agenda do Salão - Backup"
    }
}
