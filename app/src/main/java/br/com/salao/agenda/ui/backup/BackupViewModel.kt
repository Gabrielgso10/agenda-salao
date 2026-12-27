package br.com.salao.agenda.ui.backup

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.backup.BackupWorker
import br.com.salao.agenda.backup.ContaGoogle
import br.com.salao.agenda.backup.EstadoBackup
import br.com.salao.agenda.backup.PlanilhaInacessivelException
import br.com.salao.agenda.backup.PlanilhasApi
import br.com.salao.agenda.backup.PlanilhasHttp
import br.com.salao.agenda.domain.RegraNegocioException
import java.io.IOException
import java.time.LocalDateTime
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

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado.asStateFlow()

    private val _mensagens = Channel<String>(Channel.BUFFERED)
    val mensagens: Flow<String> = _mensagens.receiveAsFlow()

    /** Quando o Google pede consentimento, a tela abre este PendingIntent e devolve o resultado em [aoConsentir]. */
    private val _consentimento = Channel<PendingIntent>(Channel.CONFLATED)
    val consentimento: Flow<PendingIntent> = _consentimento.receiveAsFlow()

    private sealed interface Acao {
        data object Backup : Acao
        data class Restaurar(val id: String?) : Acao
    }
    private var pendente: Acao? = null

    fun fazerBackup() = iniciar(Acao.Backup)
    fun restaurar() = iniciar(Acao.Restaurar(estado.value.planilhaId))
    fun restaurar(id: String) = iniciar(Acao.Restaurar(id))

    private fun iniciar(acao: Acao) {
        if (_ocupado.value) return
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
        pendente = null
        viewModelScope.launch {
            try {
                if (!ok || acao == null) {
                    _mensagens.send("Conexão com a conta Google cancelada.")
                } else {
                    executar(acao, ContaGoogle.tokenDoConsentimento(app, dados))
                }
            } catch (e: Exception) {
                falhou(e)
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
            Acao.Backup -> {
                val id = app.backupService.enviar(api, estado.value.planilhaId, agora, aoCriar = prefs::registrarPlanilhaCriada)
                prefs.registrarSucesso(id, agora)
                _mensagens.send("Backup salvo na planilha.")
            }
            is Acao.Restaurar -> {
                val id = acao.id ?: throw RegraNegocioException("Nenhuma planilha de backup conectada ainda.")
                app.backupService.restaurar(api, id)
                prefs.registrarRestauracao(id)
                _mensagens.send("Dados restaurados da planilha.")
            }
        }
    }

    private suspend fun falhou(e: Exception) {
        Log.w("Backup", "Falha", e)
        val msg = when (e) {
            is RegraNegocioException -> e.message ?: "Não foi possível concluir."
            is PlanilhaInacessivelException -> "A planilha de backup não foi encontrada. Confira o link e use a mesma conta Google."
            is PlanilhasHttp.ErroHttp -> if (e.codigo == 401) "A conta Google precisa ser reconectada. Tente de novo." else "O Google recusou a operação (erro ${e.codigo})."
            is IOException -> "Sem conexão com a internet. Tente de novo."
            else -> "Não foi possível falar com a conta Google. Confira a configuração e tente de novo."
        }
        prefs.registrarErro(msg)
        _mensagens.send(msg)
    }

    fun definirAutomatico(ligado: Boolean) {
        prefs.definirAutomatico(ligado)
        BackupWorker.configurar(app, ligado)
    }

    fun desconectar() {
        BackupWorker.configurar(app, false)
        prefs.desconectar()
        viewModelScope.launch { _mensagens.send("Planilha desconectada. Os dados no celular não mudaram.") }
    }
}
