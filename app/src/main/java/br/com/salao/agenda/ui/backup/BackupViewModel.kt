package br.com.salao.agenda.ui.backup

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.backup.BackupOcupado
import br.com.salao.agenda.backup.PreviaRestauracao
import br.com.salao.agenda.backup.BackupWorker
import br.com.salao.agenda.backup.ContaGoogle
import br.com.salao.agenda.backup.CopiaPorData
import br.com.salao.agenda.backup.EstadoBackup
import br.com.salao.agenda.backup.traduzirFalha
import br.com.salao.agenda.backup.PlanilhasApi
import br.com.salao.agenda.backup.PlanilhasHttp
import br.com.salao.agenda.domain.RegraNegocioException
import br.com.salao.agenda.lembretes.AvisoAtrasos
import br.com.salao.agenda.preferencias.Ajustes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import java.time.LocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class BackupViewModel internal constructor(
    application: Application,
    private val autorizar: suspend () -> ContaGoogle.Resultado,
    private val criarApi: (String) -> PlanilhasApi,
    private val descartarToken: suspend (String) -> Unit,
    private val tokenConsentido: (Intent?) -> String = { ContaGoogle.tokenDoConsentimento(application, it) },
) : AndroidViewModel(application) {
    constructor(application: Application) : this(
        application,
        { ContaGoogle.autorizar(application) },
        { token -> PlanilhasHttp { token } },
        { token -> ContaGoogle.descartarToken(application, token) },
    )

    private val app = application as SalaoApplication
    private val prefs = app.preferenciasBackup
    val estado: StateFlow<EstadoBackup> = prefs.estado

    private val _previa = MutableStateFlow<PreviaRestauracao?>(null)
    val previa = _previa.asStateFlow()

    /** Cópias por data encontradas na conta, da mais nova para a mais antiga; null com a lista fechada. */
    private val _copias = MutableStateFlow<List<CopiaPorData>?>(null)
    val copias: StateFlow<List<CopiaPorData>?> = _copias.asStateFlow()

    /** Celular recém-instalado: vale sugerir que as configurações da cópia venham junto. */
    val ajustesOriginais: Boolean get() = app.preferencias.ajustes.value == Ajustes()

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado.asStateFlow()

    /** Depois da primeira cópia, ou ao reconectar, a tela oferece ligar o envio diário, que começa desligado. */
    private val _sugerirAutomatico = MutableStateFlow(false)
    val sugerirAutomatico: StateFlow<Boolean> = _sugerirAutomatico.asStateFlow()

    fun sugestaoVista() {
        _sugerirAutomatico.value = false
    }

    private val _mensagens = Channel<String>(Channel.BUFFERED)
    val mensagens: Flow<String> = _mensagens.receiveAsFlow()

    /** Quando o Google pede consentimento, a tela abre este PendingIntent e devolve o resultado em [aoConsentir]. */
    private val _consentimento = Channel<PendingIntent>(Channel.CONFLATED)
    val consentimento: Flow<PendingIntent> = _consentimento.receiveAsFlow()

    private sealed interface Acao {
        data class Backup(val estado: EstadoBackup, val nova: Boolean, val retomar: Boolean) : Acao
        data class Restaurar(val id: String?, val origem: String? = null) : Acao
        data object ProcurarCopias : Acao
    }
    private var pendente: Acao? = null

    fun fazerBackup() {
        val atual = estado.value
        if (atual.planilhaId != null || atual.pendente != null || atual.anterior == null) {
            iniciar(Acao.Backup(atual, nova = atual.planilhaId == null && atual.pendente == null, retomar = false))
        }
    }

    fun reconectar(escolha: EstadoBackup, nova: Boolean) {
        if (escolha === estado.value && (escolha.anterior != null || (nova && escolha.pendente != null)) && escolha.planilhaId == null) {
            iniciar(Acao.Backup(escolha, nova, !nova))
        }
    }

    fun restaurar() = iniciar(Acao.Restaurar(estado.value.planilhaId))
    fun restaurar(id: String) = iniciar(Acao.Restaurar(id))

    fun procurarCopias() = iniciar(Acao.ProcurarCopias)
    fun restaurar(copia: CopiaPorData) = iniciar(Acao.Restaurar(copia.id, copia.origem))
    fun fecharCopias() {
        _copias.value = null
    }

    private fun iniciar(acao: Acao) {
        if (_ocupado.value || _previa.value != null) return
        viewModelScope.launch {
            _ocupado.value = true
            try {
                when (val r = autorizar()) {
                    is ContaGoogle.Resultado.Token -> executar(acao, r.valor)
                    is ContaGoogle.Resultado.PrecisaConsentimento -> {
                        pendente = acao
                        _consentimento.send(r.intent)
                        return@launch // continua em aoConsentir
                    }
                }
            } catch (e: Exception) {
                falhou(e)
            }
            _ocupado.value = false
        }
    }

    fun aoConsentir(dados: Intent?, ok: Boolean) {
        val acao = pendente
        if (acao == null && _ocupado.value) return
        pendente = null
        viewModelScope.launch {
            try {
                when {
                    // Mesmo sem RESULT_OK, o Google manda em "dados" o motivo da recusa; só a falta dele é desistência.
                    !ok && dados == null -> _mensagens.send(CONEXAO_NAO_CONCLUIDA)
                    // O app foi recriado enquanto a tela do Google estava aberta: o pedido original se perdeu.
                    ok && acao == null -> _mensagens.send("A tela do Google foi concluída. Toque de novo no botão para continuar.")
                    else -> {
                        val token = tokenConsentido(dados)
                        if (ok && acao != null) executar(acao, token)
                        else _mensagens.send(CONEXAO_NAO_CONCLUIDA)
                    }
                }
            } catch (e: Exception) {
                if (e is ApiException && e.statusCode == CommonStatusCodes.CANCELED) {
                    _mensagens.send(CONEXAO_NAO_CONCLUIDA)
                } else {
                    falhou(e)
                }
            }
            _ocupado.value = false
        }
    }

    private suspend fun executar(acao: Acao, token: String) {
        try {
            executar(acao, criarApi(token))
        } catch (e: PlanilhasHttp.ErroHttp) {
            if (e.codigo == 401) descartarToken(token)
            throw e
        }
    }

    private suspend fun executar(acao: Acao, api: PlanilhasApi) {
        val agora = LocalDateTime.now().withNano(0).toString()
        when (acao) {
            is Acao.Backup -> {
                val primeira = estado.value.ultimoBackup == null
                app.backupService.enviarVinculado(api, prefs, acao.estado, agora, acao.retomar, acao.nova)
                _mensagens.send("Backup salvo na planilha.")
                _sugerirAutomatico.value = primeira && !estado.value.automatico
            }
            is Acao.Restaurar -> {
                val id = acao.id ?: throw RegraNegocioException("Nenhuma planilha de backup conectada ainda.")
                _previa.value = app.backupService.preparar(api, id) { acao.origem ?: origemDaCopia(api, id) }
            }
            Acao.ProcurarCopias -> _copias.value = api.copias().sortedByDescending { it.quando }
        }
    }

    /** O link colado também pode ser de uma cópia por data, que não deve virar o destino dos envios. */
    private suspend fun origemDaCopia(api: PlanilhasApi, id: String): String? {
        if (id == estado.value.planilhaId) return null
        return try {
            api.copias().firstOrNull { it.id == id }?.origem
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Sem a resposta do Drive, a restauração segue; o envio ainda recusa gravar por cima de uma cópia.
            null
        }
    }

    fun cancelarPrevia() {
        _previa.value?.let(app.backupService::cancelar)
        _previa.value = null
    }

    override fun onCleared() = cancelarPrevia()

    /** [comAjustes] troca também as configurações deste celular pelas da cópia. */
    fun confirmarRestauracao(exibida: PreviaRestauracao, comAjustes: Boolean = false) {
        if (_ocupado.value || _previa.value !== exibida) return
        viewModelScope.launch {
            _ocupado.value = true
            _previa.value = null
            try {
                var lembretesRefeitos = app.backupService.confirmar(exibida) {
                    val origem = it.origem
                    if (origem == null) prefs.registrarRestauracao(it.id) else prefs.registrarRestauracaoDeCopia(origem)
                }
                val ajustes = exibida.ajustes.takeIf { comAjustes }
                if (ajustes != null) {
                    app.preferencias.mudar { ajustes }
                    lembretesRefeitos = refazerLembretes()
                }
                _mensagens.send(
                    when {
                        !lembretesRefeitos -> "Dados restaurados, mas os lembretes não foram refeitos. O app tenta de novo em até um dia."
                        estado.value.planilhaId != null -> "Dados restaurados da planilha."
                        else -> "Dados restaurados. Para voltar a fazer backup, escolha a planilha nesta tela."
                    },
                )
            } catch (e: Exception) {
                falhou(e)
            } finally {
                _ocupado.value = false
            }
        }
    }

    /** Os dados já voltaram: uma falha aqui é avisada à parte, e a manutenção diária tenta de novo. */
    private suspend fun refazerLembretes(): Boolean = try {
        app.repository.reagendarLembretesFuturos()
        AvisoAtrasos.agendar(app, recriar = true)
        true
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        false
    }

    private suspend fun falhou(e: Exception) {
        if (e is BackupOcupado) {
            _mensagens.send("Há outra operação de backup em andamento. Tente de novo em instantes.")
            return
        }
        val msg = traduzirFalha(e).mensagem
        prefs.registrarErro(msg)
        _mensagens.send(msg)
    }

    fun definirAutomatico(ligado: Boolean) {
        if (estado.value.planilhaId == null || estado.value.pendente != null || _ocupado.value) return
        alterarVinculo {
            prefs.definirAutomatico(ligado)
            BackupWorker.configurar(app, ligado)
        }
    }

    fun desconectar() {
        if (_ocupado.value) return
        alterarVinculo {
            prefs.desconectar()
            _sugerirAutomatico.value = false
            BackupWorker.configurar(app, false)
            _mensagens.trySend("Planilha desconectada. Os dados no celular não mudaram.")
        }
    }

    private fun alterarVinculo(acao: () -> Unit) {
        if (!app.backupService.alterarVinculo(acao)) {
            _mensagens.trySend("Há um backup em andamento. Aguarde e tente novamente.")
        }
    }

    private companion object {
        /** O Google às vezes também encerra assim quando o cadastro do app está errado, sem dizer o motivo. */
        const val CONEXAO_NAO_CONCLUIDA = "A conexão com a conta Google não foi concluída. " +
            "Se você não cancelou, confira o cadastro do app no Google Cloud."
    }
}
