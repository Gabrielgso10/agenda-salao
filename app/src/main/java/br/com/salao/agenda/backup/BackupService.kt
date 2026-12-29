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

    /** A reserva inclui a escolha, a escrita e a publicação do resultado local. */
    internal fun alterarVinculo(acao: () -> Unit): Boolean {
        if (!acesso.tryLock()) return false
        try {
            acao()
            return true
        } finally {
            acesso.unlock()
        }
    }

    internal suspend fun enviarVinculado(
        api: PlanilhasApi, prefs: PreferenciasBackup, esperado: EstadoBackup, agora: String,
        retomar: Boolean = false, nova: Boolean = false,
    ) {
        if (!acesso.tryLock()) throw BackupOcupado()
        try {
            if (prefs.estado.value !== esperado) throw BackupOcupado()
            val id = when {
                retomar && !nova && esperado.planilhaId == null && esperado.anterior != null -> esperado.anterior
                nova && !retomar && esperado.planilhaId == null -> null
                !retomar && !nova && esperado.planilhaId != null -> esperado.planilhaId
                !retomar && !nova && esperado.pendente != null -> esperado.pendente
                else -> throw RegraNegocioException("Escolha a planilha antes de enviar.")
            }
            // O vínculo pode ser legado. Mesmo sem identificador salvo, a API exige o dono atual.
            val conta = when {
                nova -> api.contaAtual().takeIf { it.isNotBlank() }
                    ?: throw PlanilhaInacessivelException("Conta não identificada.")
                id == esperado.pendente -> esperado.donoPendente
                    ?: throw PlanilhaInacessivelException("Conta pendente não identificada.")
                else -> esperado.dono
            }
            val destino = id ?: criarPendente(api, prefs, requireNotNull(conta))
            val dono = api.proprietario(destino)
            if (dono.isBlank() || (conta != null && dono != conta)) {
                throw RegraNegocioException("Use a conta original ou escolha uma nova planilha.")
            }
            if (id != null) api.garantirAbas(destino, ModeloPlanilha.ABAS)
            api.substituir(destino, ModeloPlanilha.paraAbas(repo.exportar(), agora, versaoApp))
            prefs.registrarSucesso(destino, agora, dono)
        } finally {
            acesso.unlock()
        }
    }

    private suspend fun criarPendente(api: PlanilhasApi, prefs: PreferenciasBackup, conta: String): String {
        val id = try {
            api.criar(TITULO, ModeloPlanilha.ABAS).also { require(it.isNotBlank()) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is PlanilhasHttp.ErroHttp && e.codigo in 400..499 && e.codigo != 408) throw e
            throw RegraNegocioException("Criação sem confirmação. Confira o Drive antes de criar outra planilha.")
        }
        prefs.registrarPlanilhaCriada(id, conta)
        return id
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
