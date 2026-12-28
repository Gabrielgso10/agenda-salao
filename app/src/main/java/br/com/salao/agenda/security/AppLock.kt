package br.com.salao.agenda.security

import android.app.KeyguardManager
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class EstadoBloqueio { BLOQUEADO, LIBERADO, CELULAR_SEM_BLOQUEIO }

/**
 * Controla o bloqueio do app com a digital, rosto ou o PIN/padrão do próprio celular.
 * O app bloqueia ao abrir e quando volta do segundo plano depois de [limiteMs].
 */
class AppLockViewModel(
    private val limiteMs: () -> Long = { TEMPO_LIMITE_MS },
    private val relogio: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoBloqueio.BLOQUEADO)
    val estado: StateFlow<EstadoBloqueio> = _estado.asStateFlow()
    private var saiuEm: Long? = null

    fun aoIrParaSegundoPlano() {
        saiuEm = relogio()
    }

    fun aoVoltar() {
        val saida = saiuEm ?: return
        saiuEm = null
        if (_estado.value == EstadoBloqueio.LIBERADO && relogio() - saida >= limiteMs()) {
            _estado.value = EstadoBloqueio.BLOQUEADO
        }
    }

    fun liberar() {
        _estado.value = EstadoBloqueio.LIBERADO
    }

    fun celularSemBloqueio() {
        _estado.value = EstadoBloqueio.CELULAR_SEM_BLOQUEIO
    }

    companion object {
        const val TEMPO_LIMITE_MS = 60_000L
    }
}

object Autenticador {
    private const val AUTENTICADORES = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun celularTemBloqueio(activity: FragmentActivity): Boolean =
        // A indisponibilidade da biometria não invalida um PIN ou padrão configurado.
        activity.getSystemService(KeyguardManager::class.java).isDeviceSecure ||
            BiometricManager.from(activity).canAuthenticate(AUTENTICADORES) == BiometricManager.BIOMETRIC_SUCCESS

    fun pedir(activity: FragmentActivity, aoLiberar: () -> Unit, aoFalhar: (String) -> Unit) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = aoLiberar()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                    aoFalhar(errString.toString())
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Agenda do Salão")
            .setSubtitle("Use a digital ou a senha do celular para entrar")
            .setAllowedAuthenticators(AUTENTICADORES)
            .build()
        prompt.authenticate(info)
    }
}
