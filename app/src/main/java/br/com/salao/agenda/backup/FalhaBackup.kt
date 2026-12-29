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
        e.driveDesativado -> FalhaBackup("A Google Drive API está desativada no Google Cloud. Ative, espere alguns minutos e tente de novo.")
        e.apiDesativada -> FalhaBackup(
            "A Google Sheets API está desativada no Google Cloud. Ative, espere alguns minutos e tente de novo.",
        )
        e.semEspaco -> FalhaBackup("O Google Drive está sem espaço. Libere espaço e tente de novo.")
        e.codigo == 403 -> FalhaBackup("O Google recusou o acesso (erro 403). Confira a conta. Para escolher outra planilha, desconecte a atual.")
        e.codigo == 404 -> FalhaBackup("Planilha não encontrada. Confira a conta ou desconecte para escolher outra planilha.")
        e.codigo == 408 || e.codigo == 429 || e.codigo in 500..599 ->
            FalhaBackup("O Google não concluiu a operação (erro ${e.codigo}). Tente de novo em alguns minutos.", true)
        else -> FalhaBackup("O Google recusou a operação (erro ${e.codigo}).")
    }
    is IOException -> rede
    else -> FalhaBackup("Não foi possível concluir o backup ou a restauração. Tente de novo.")
}

private fun falhaGoogle(e: ApiException): FalhaBackup {
    val codigo = e.statusCode
    val texto = e.status.statusMessage.orEmpty()
    val cadastro = "28444" in texto
    // Do texto do Google só aproveita o número entre colchetes, como em "[28444] ..."; o resto pode ter dados da conta.
    val detalhe = Regex("""\[(\d{1,6})]""").find(texto)?.let { ", detalhe ${it.groupValues[1]}" }.orEmpty()
    return when {
        cadastro || codigo == CommonStatusCodes.DEVELOPER_ERROR -> {
            val erro = if (cadastro) 28444 else codigo
            FalhaBackup("O Google não reconheceu este app (erro $erro). Confira no Google Cloud o cliente OAuth do tipo Android: pacote e SHA-1.")
        }
        codigo == CommonStatusCodes.NETWORK_ERROR || codigo == CommonStatusCodes.TIMEOUT -> rede
        codigo == CommonStatusCodes.SIGN_IN_REQUIRED -> reconectar
        // O erro 8 é genérico, mas é também o que chega quando falta o cliente OAuth no Google Cloud.
        codigo == CommonStatusCodes.INTERNAL_ERROR -> FalhaBackup(
            "O Google não concluiu a conexão (erro $codigo$detalhe). Tente de novo. Se continuar, confira no Google Cloud " +
                "se há um cliente OAuth do tipo Android e se o público é Externo e publicado.",
            transitoria = true,
        )
        else -> FalhaBackup("O Google não concluiu a conexão (erro $codigo$detalhe). Tente de novo.")
    }
}
