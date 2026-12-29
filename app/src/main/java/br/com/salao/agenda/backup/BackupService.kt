package br.com.salao.agenda.backup

import br.com.salao.agenda.data.DadosBackup
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.domain.RegraNegocioException
import br.com.salao.agenda.preferencias.Ajustes
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex

internal class BackupOcupado : IllegalStateException()

class PreviaRestauracao internal constructor(
    internal val id: String,
    private val dados: DadosBackup,
    geradoEm: LocalDateTime?,
    /** Null quando a cópia não traz as configurações do app. */
    val ajustes: Ajustes? = null,
    internal val origem: OrigemDaPlanilha = OrigemDaPlanilha.Principal,
) {
    /** Sem a origem confirmada, o arquivo pode estar pela metade: a restauração não pode apagar nada deste celular. */
    internal suspend fun aplicar(repo: SalaoRepository) = repo.importar(dados, semPerda = origem == OrigemDaPlanilha.Desconhecida)

    private val data = geradoEm?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) ?: "não informada"
    val resumo = with(dados) {
        "Data da cópia: $data\nClientes: ${clientes.size} · Serviços: ${servicos.size}\n" +
            "Agendamentos: ${agendamentos.size} · Pagamentos: ${pagamentos.size} · Parcelas: ${parcelas.size}"
    }
}

class BackupService(
    private val repo: SalaoRepository,
    private val versaoApp: String,
    private val ajustes: () -> Ajustes? = { null },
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
            val conteudo = ModeloPlanilha.paraAbas(repo.exportar(), agora, versaoApp, ajustes())
            api.substituir(destino, conteudo)
            prefs.registrarSucesso(destino, agora, dono)
            prefs.registrarCopia(guardarCopiaDoDia(api, destino, agora, conteudo))
        } finally {
            acesso.unlock()
        }
    }

    /** A planilha já está salva: uma falha aqui não desfaz o envio. Devolve o aviso para a tela, ou null se deu certo. */
    private suspend fun guardarCopiaDoDia(
        api: PlanilhasApi, planilhaId: String, agora: String, conteudo: Map<String, List<Linha>>,
    ): String? {
        val todas = try {
            val antes = api.copias().filter { it.origem == planilhaId }
            antes + api.guardarCopia(planilhaId, LocalDateTime.parse(agora), conteudo)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val semEspaco = e is PlanilhasHttp.ErroHttp && e.semEspaco
            return COPIA_NAO_GUARDADA + if (semEspaco) " O Google Drive está sem espaço. Libere espaço e faça outro backup." else " O app tenta de novo no próximo backup."
        }
        for (copia in copiasParaDescartar(todas)) {
            try {
                api.descartarCopia(copia)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Uma cópia a mais não atrapalha; a limpeza é refeita no próximo envio.
                break
            }
        }
        return null
    }

    private suspend fun criarPendente(api: PlanilhasApi, prefs: PreferenciasBackup, conta: String): String {
        val id = try {
            api.criar(TITULO, ModeloPlanilha.ABAS).also { require(it.isNotBlank()) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is PlanilhasHttp.ErroHttp && e.codigo in 400..499 && e.codigo != 408) throw e
            throw RegraNegocioException("Criação sem confirmação. Confira o Drive antes de criar outra planilha.")
        }
        prefs.registrarPlanilhaCriada(id, conta)
        return id
    }

    /**
     * [origem] diz se o arquivo é uma cópia por data, e só é consultada depois de a leitura dar certo.
     * A reserva permanece até cancelar ou aplicar exatamente esta prévia.
     */
    suspend fun preparar(api: PlanilhasApi, planilhaId: String, origem: suspend () -> OrigemDaPlanilha = { OrigemDaPlanilha.Principal }): PreviaRestauracao {
        if (!acesso.tryLock()) throw BackupOcupado()
        try {
            val abas = api.ler(planilhaId, ModeloPlanilha.ABAS)
            val dados = ModeloPlanilha.dasAbas(abas)
            val data = abas[ModeloPlanilha.ABA_INFO]?.firstOrNull { it.firstOrNull() == "geradoEm" }?.getOrNull(1)
            val geradoEm = (data as? String)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            val ajustes = ajustesDaAba(abas[ModeloPlanilha.ABA_INFO].orEmpty())
            val deOnde = origem()
            if (deOnde == OrigemDaPlanilha.Incompleta) throw RegraNegocioException(COPIA_INCOMPLETA)
            return PreviaRestauracao(planilhaId, dados, geradoEm, ajustes, deOnde).also { pendente.set(it) }
        } catch (erro: Throwable) {
            acesso.unlock()
            throw erro
        }
    }

    fun cancelar(previa: PreviaRestauracao) {
        if (pendente.compareAndSet(previa, null)) acesso.unlock()
    }

    /** Devolve false se os dados voltaram, mas os lembretes não puderam ser refeitos. */
    suspend fun confirmar(previa: PreviaRestauracao, aoConcluir: (PreviaRestauracao) -> Unit = {}): Boolean {
        if (!pendente.compareAndSet(previa, null)) throw RegraNegocioException("Confira a planilha novamente.")
        try {
            return previa.aplicar(repo).also { aoConcluir(previa) }
        } finally {
            acesso.unlock()
        }
    }

    companion object {
        const val TITULO = "Agenda do Salão - Backup"
        const val COPIA_INCOMPLETA = "Esta cópia por data não ficou completa, e nada mudou no celular. " +
            "Procure as cópias por data nesta tela e escolha a mais recente da lista."
        const val COPIA_NAO_GUARDADA = "O envio deu certo, mas a cópia separada deste dia não foi guardada."
    }
}
