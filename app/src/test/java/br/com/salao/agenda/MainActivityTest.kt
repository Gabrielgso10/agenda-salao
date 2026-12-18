package br.com.salao.agenda

import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {
    /**
     * Regressão: com a fragment 1.2.5 (trazida pela biometria), pedir permissão por um launcher do Compose
     * derrubava o app com "Can only use lower 16 bits for requestCode" logo após o desbloqueio.
     */
    @Test
    fun pedirPermissaoPeloLauncherNaoDerrubaOApp() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.activityResultRegistry
            .register("teste", ActivityResultContracts.RequestPermission()) { }
            .launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
