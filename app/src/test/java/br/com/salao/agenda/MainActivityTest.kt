package br.com.salao.agenda

import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {
    // O relógio do Compose controla a animação infinita da tela de bloqueio no Robolectric.
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /**
     * Regressão: com a fragment 1.2.5 (trazida pela biometria), pedir permissão por um launcher do Compose
     * derrubava o app com "Can only use lower 16 bits for requestCode" logo após o desbloqueio.
     */
    @Test
    fun pedirPermissaoPeloLauncherNaoDerrubaOApp() {
        compose.runOnUiThread {
            compose.activity.activityResultRegistry
                .register("teste", ActivityResultContracts.RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
