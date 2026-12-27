package br.com.salao.agenda.backup

import br.com.salao.agenda.domain.RegraNegocioException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import java.io.IOException
import kotlinx.coroutines.CancellationException

internal data class FalhaBackup(val mensagem: String, val transitoria: Boolean = false)

internal val reconectar = FalhaBackup(
    "A conta Google precisa ser reconectada. Abra a tela de backup e toque no botão de fazer backup.",
)
private val rede = FalhaBackup("Não foi possível falar com o Google. Confira a internet e tente de novo.", true)

// Só mensagens locais de validação e códigos conhecidos podem chegar à tela e às preferências.
internal fun traduzirFalha(e: Exception): FalhaBackup = when (e) {
    is CancellationException -> throw e
    is RegraNegocioException -> FalhaBackup(e.message ?: "Não foi possível concluir.")
    is PlanilhaInacessivelException ->
        FalhaBackup("A planilha de backup não foi encontrada. Confira o link e use a mesma conta Google.")
    is ApiException -> falhaGoogle(e)
    is PlanilhasHttp.ErroHttp -> when {
        e.codigo == 401 -> reconectar
        e.apiDesativada -> FalhaBackup(
            "A Google Sheets API está desativada no Google Cloud. Ative, espere alguns minutos e tente de novo.",
        )
        e.codigo == 408 || e.codigo == 429 || e.codigo in 500..599 ->
            FalhaBackup("O Google não concluiu a operação (erro ${e.codigo}). Tente de novo em alguns minutos.", true)
        else -> FalhaBackup("O Google recusou a operação (erro ${e.codigo}).")
    }
    is IOException -> rede
    else -> FalhaBackup("Não foi possível concluir o backup ou a restauração. Tente de novo.")
}

private fun falhaGoogle(e: ApiException): FalhaBackup {
    val codigo = e.statusCode
    val cadastro = "28444" in e.status.statusMessage.orEmpty()
    return when {
        cadastro || codigo == CommonStatusCodes.DEVELOPER_ERROR -> {
            val erro = if (cadastro) 28444 else codigo
            FalhaBackup("O Google não reconheceu este app (erro $erro). Confira no Google Cloud o cliente OAuth do tipo Android: pacote e SHA-1.")
        }
        codigo == CommonStatusCodes.NETWORK_ERROR || codigo == CommonStatusCodes.TIMEOUT -> rede
        codigo == CommonStatusCodes.SIGN_IN_REQUIRED -> reconectar
        else -> FalhaBackup("O Google não concluiu a conexão (erro $codigo). Tente de novo.", codigo == CommonStatusCodes.INTERNAL_ERROR)
    }
}
