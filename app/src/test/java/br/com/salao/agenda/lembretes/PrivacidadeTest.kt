package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacidadeTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val gerente = app.getSystemService(NotificationManager::class.java)

    @Test fun manifestoNaoAutorizaBackupAutomaticoDoAndroid() {
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test fun semPermissaoNaoExibeCobranca() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AvisoAtrasos.notificar(app, 3, 7825)
        assertTrue(gerente.activeNotifications.isEmpty())
    }

    @Test fun versaoPublicaDaCobrancaOmiteQuantidadesEValores() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AvisoAtrasos.notificar(app, 3, 7825)
        val aviso = gerente.activeNotifications.single().notification
        assertEquals(Notification.VISIBILITY_PRIVATE, aviso.visibility)
        assertEquals("3 parcelas atrasadas", aviso.extras.getCharSequence(Notification.EXTRA_TITLE))
        val publica = aviso.publicVersion
        assertEquals("Cobranças pendentes", publica.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertNull(publica.extras.getCharSequence(Notification.EXTRA_TEXT))
    }
}
