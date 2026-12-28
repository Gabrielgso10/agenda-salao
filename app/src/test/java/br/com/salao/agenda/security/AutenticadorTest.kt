package br.com.salao.agenda.security

import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import androidx.fragment.app.FragmentActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutenticadorTest {
    @Test fun credencialConfiguradaContinuaObrigatoriaSemBiometriaDisponivel() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        shadowOf(activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        val biometria = activity.getSystemService(BiometricManager::class.java)
        Shadow.extract<ShadowBiometricManager>(biometria).setCanAuthenticate(false)
        assertTrue(Autenticador.celularTemBloqueio(activity))
    }
}
