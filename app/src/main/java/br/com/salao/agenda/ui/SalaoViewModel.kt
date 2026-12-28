package br.com.salao.agenda.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.salao.agenda.contatos.Contato
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.NovaCliente
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.data.ResultadoImportacao
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.Parcela
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.RegraNegocioException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SalaoViewModel(private val repo: SalaoRepository) : ViewModel() {
    val clientes: StateFlow<List<Cliente>> =
        repo.clientes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val servicos: StateFlow<List<Servico>> =
        repo.servicos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val pedidos: StateFlow<List<PedidoResumo>> =
        repo.pedidos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pagamentos: StateFlow<List<Pagamento>> =
        repo.pagamentos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val parcelas: StateFlow<List<Parcela>> =
        repo.parcelas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _mensagens = Channel<String>(Channel.BUFFERED)
    /** Mensagens curtas (sucesso ou erro) para mostrar na barra inferior. */
    val mensagens: Flow<String> = _mensagens.receiveAsFlow()

    /** Executa a ação; só chama [aoConcluir] se deu certo, para o formulário fechar apenas nesse caso. */
    private fun executar(sucesso: String, aoConcluir: () -> Unit = {}, acao: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                acao()
                aoConcluir()
                _mensagens.send(sucesso)
            } catch (e: RegraNegocioException) {
                _mensagens.send(e.message ?: "Não foi possível concluir.")
            } catch (e: Exception) {
                Log.e("SalaoViewModel", "Falha inesperada", e)
                _mensagens.send("Não foi possível salvar. Tente de novo.")
            }
        }
    }

    fun avisar(msg: String) = erro(msg)

    private fun erro(msg: String) {
        viewModelScope.launch { _mensagens.send(msg) }
    }

    /** O que a notificação tocada pede para abrir. Fica guardado até o app ser desbloqueado. */
    sealed interface Destino {
        data class Atendimento(val id: Long, val data: String) : Destino
        data object Backup : Destino
    }

    private val _destino = MutableStateFlow<Destino?>(null)
    val destino: StateFlow<Destino?> = _destino.asStateFlow()

    fun irParaAtendimento(id: Long) {
        viewModelScope.launch {
            val ag = repo.agendamento(id)
            if (ag == null) _mensagens.send("Esse atendimento não está mais na agenda.") else _destino.value = Destino.Atendimento(id, ag.data)
        }
    }

    fun irParaBackup() {
        _destino.value = Destino.Backup
    }

    fun destinoAberto(aberto: Destino) {
        _destino.compareAndSet(aberto, null)
    }

    /** [aoConcluir] recebe o id da nova cliente. */
    fun cadastrarCliente(nome: String, telefone: String, foto: String?, observacoes: String, aoConcluir: (Long) -> Unit) {
        var id = 0L
        executar("Cliente cadastrada.", { aoConcluir(id) }) {
            id = repo.cadastrarCliente(nome, telefone, foto?.ifEmpty { null }, observacoes)
        }
    }

    /** Copia a imagem escolhida para o app; ela só vai para a ficha quando a pessoa salvar. */
    fun guardarFoto(origem: String, aoGuardar: (String) -> Unit) {
        viewModelScope.launch {
            val nome = repo.guardarFoto(origem)
            if (nome != null) aoGuardar(nome) else _mensagens.send("Não foi possível usar essa imagem. Escolha outra.")
        }
    }

    private val trazendoFotos = Mutex()
    private var fotosConferidas = false

    /** Uma vez por abertura do app, traz dos contatos as fotos que faltam. Em segundo plano e sem avisos. */
    fun conferirFotos(lerContatos: () -> List<Contato>) {
        if (fotosConferidas) return
        fotosConferidas = true
        trazerFotos(lerContatos)
    }

    fun trazerFotos(lerContatos: () -> List<Contato>) {
        viewModelScope.launch {
            try {
                trazendoFotos.withLock { repo.trazerFotos(withContext(Dispatchers.IO) { lerContatos() }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SalaoViewModel", "Falha ao trazer fotos: ${e.javaClass.simpleName}")
            }
        }
    }

    /** [aoTerminar] recebe se deu certo, para a tela fechar ou liberar uma nova tentativa. */
    fun importarClientes(novas: List<NovaCliente>, aoTerminar: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val r = repo.importarClientes(novas)
                aoTerminar(true)
                _mensagens.send(resumoDaImportacao(r))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e !is RegraNegocioException) Log.e("SalaoViewModel", "Falha ao importar contatos: ${e.javaClass.simpleName}")
                aoTerminar(false)
                _mensagens.send((e as? RegraNegocioException)?.message ?: "Não foi possível importar. Tente de novo.")
            }
        }
    }

    private fun resumoDaImportacao(r: ResultadoImportacao): String {
        val novas = when (r.cadastradas) {
            0 -> "Nenhuma cliente nova."
            1 -> "1 cliente importada."
            else -> "${r.cadastradas} clientes importadas."
        }
        return when (r.repetidas) {
            0 -> novas
            1 -> "$novas 1 já estava cadastrada."
            else -> "$novas ${r.repetidas} já estavam cadastradas."
        }
    }

    fun editarCliente(id: Long, nome: String, telefone: String, foto: String?, observacoes: String, aoConcluir: () -> Unit) =
        executar("Cliente atualizada.", aoConcluir) { repo.editarCliente(id, nome, telefone, foto, observacoes) }

    fun excluirCliente(id: Long) = executar("Cliente excluída.") { repo.excluirCliente(id) }

    fun salvarServico(id: Long?, nome: String, duracao: String, valor: String, aoConcluir: () -> Unit) {
        val minutos = duracao.trim().toIntOrNull() ?: return erro("Duração inválida. Informe em minutos, ex.: 60.")
        val centavos = Dinheiro.paraCentavos(valor) ?: return erro("Preço inválido. Exemplo: 80,00.")
        executar(if (id == null) "Serviço cadastrado." else "Serviço atualizado.", aoConcluir) {
            repo.salvarServico(id, nome, minutos, centavos)
        }
    }

    fun removerServico(id: Long) = executar("Serviço removido da lista.") { repo.removerServico(id) }

    /** Cria (pedidoId == null) ou edita um agendamento. */
    fun salvarAgendamento(
        pedidoId: Long?,
        clienteId: Long?,
        servicoId: Long?,
        servico: String,
        data: String,
        hora: String,
        duracao: String,
        valor: String,
        observacoes: String,
        aoConcluir: () -> Unit,
    ) {
        if (pedidoId == null && clienteId == null) return erro("Escolha a cliente.")
        val horaNormal = Horarios.normalizar(hora) ?: return erro("Horário inválido. Use, por exemplo, 14:30.")
        val minutos = duracao.trim().toIntOrNull() ?: return erro("Duração inválida. Informe em minutos, ex.: 60.")
        val centavos = Dinheiro.paraCentavos(valor) ?: return erro("Valor inválido. Exemplo: 80,00.")
        if (pedidoId == null) {
            executar("Agendamento salvo.", aoConcluir) {
                repo.agendar(clienteId!!, servico, data, horaNormal, minutos, centavos, servicoId, observacoes)
            }
        } else {
            executar("Agendamento atualizado.", aoConcluir) {
                repo.editarAgendamento(pedidoId, servico, data, horaNormal, minutos, centavos, servicoId, observacoes)
            }
        }
    }

    fun cancelarAgendamento(id: Long, aoConcluir: () -> Unit) =
        executar("Agendamento cancelado.", aoConcluir) { repo.cancelarAgendamento(id) }

    /** [data] null registra com a data de hoje. */
    fun receber(pedidoId: Long, valor: String, modalidade: String, data: String?, aoConcluir: () -> Unit) {
        val centavos = Dinheiro.paraCentavos(valor) ?: return erro("Valor inválido. Exemplo: 50,00.")
        executar("Pagamento registrado.", aoConcluir) { repo.registrarPagamento(pedidoId, centavos, modalidade, data) }
    }

    fun desfazerPagamento(id: Long, aoConcluir: () -> Unit) =
        executar("Pagamento desfeito.", aoConcluir) { repo.desfazerPagamento(id) }

    fun excluirPedido(id: Long, aoConcluir: () -> Unit) =
        executar("Agendamento excluído.", aoConcluir) { repo.excluirPedido(id) }

    /** Refaz os alarmes já marcados com a antecedência escolhida em Configurações. */
    fun remarcarLembretes() {
        viewModelScope.launch {
            try {
                repo.reagendarLembretesFuturos()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e("SalaoViewModel", "Falha ao remarcar lembretes: ${e.javaClass.simpleName}")
                _mensagens.send("Não foi possível atualizar os lembretes já marcados. Tente de novo.")
            }
        }
    }

    fun parcelar(pedidoId: Long, quantidade: String, primeiroVencimento: String, aoConcluir: () -> Unit) {
        val n = quantidade.trim().toIntOrNull() ?: return erro("Informe o número de parcelas.")
        executar("Parcelamento salvo.", aoConcluir) { repo.parcelar(pedidoId, n, primeiroVencimento) }
    }

    fun removerParcelamento(pedidoId: Long) =
        executar("Parcelamento removido.") { repo.removerParcelamento(pedidoId) }
}
