package br.com.salao.agenda.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import br.com.salao.agenda.domain.RegraNegocioException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Autorização da conta Google com o escopo drive.file: o app só enxerga os arquivos que ele mesmo criou.
 * Nenhuma senha ou chave fica no app; o token é emitido pelo Google Play Services do celular.
 */
object ContaGoogle {
    private const val ESCOPO_ARQUIVOS_DO_APP = "https://www.googleapis.com/auth/drive.file"

    private fun pedido() = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(ESCOPO_ARQUIVOS_DO_APP)))
        .build()

    sealed interface Resultado {
        data class Token(val valor: String) : Resultado
        data class PrecisaConsentimento(val intent: PendingIntent) : Resultado
    }

    suspend fun autorizar(context: Context): Resultado {
        val r: AuthorizationResult = Identity.getAuthorizationClient(context).authorize(pedido()).await()
        val pendente = r.pendingIntent
        return if (r.hasResolution() && pendente != null) {
            Resultado.PrecisaConsentimento(pendente)
        } else {
            Resultado.Token(r.accessToken ?: throw IllegalStateException("O Google não devolveu o acesso."))
        }
    }

    /** Lê o resultado da tela de consentimento do Google. Recusa ou desistência vira ApiException com o código do Google. */
    fun tokenDoConsentimento(context: Context, dados: Intent?): String {
        if (dados?.action == StartIntentSenderForResult.ACTION_INTENT_SENDER_REQUEST) {
            throw RegraNegocioException("Não foi possível abrir a tela da conta Google. Tente de novo.")
        }
        return Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(dados).accessToken
            ?: throw IllegalStateException("O Google não devolveu o acesso.")
    }

    /** Tira do cache do Play Services um token que o Google recusou (401); sem isso ele seria devolvido de novo. */
    suspend fun descartarToken(context: Context, token: String) {
        try {
            Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Backup", "Não foi possível descartar o token recusado", e)
        }
    }

    /** Token sem interação (para o backup automático). Null se a pessoa precisar autorizar de novo. */
    suspend fun tokenSilencioso(context: Context): String? =
        (autorizar(context) as? Resultado.Token)?.valor
}
