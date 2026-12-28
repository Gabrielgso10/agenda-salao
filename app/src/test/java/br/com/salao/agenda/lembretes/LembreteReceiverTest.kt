package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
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
class LembreteReceiverTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val avisos = app.getSystemService(NotificationManager::class.java)
    private val intent = Intent(app, LembreteReceiver::class.java)
        .putExtra(LembreteReceiver.EXTRA_ID, 73L)
        .putExtra(LembreteReceiver.EXTRA_TITULO, "14:30 · Teste")
        .putExtra(LembreteReceiver.EXTRA_TEXTO, "Corte em 30 minutos")

    @org.junit.Before fun registrar() { Entregas.marcar(app, 73L, intent) }

    @Test fun semPermissaoNaoPublica() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        LembreteReceiver().onReceive(app, intent)
        assertTrue(avisos.activeNotifications.none { it.id == 73 })
    }

    @Test fun versaoPublicaNaoMostraClienteNemServico() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        LembreteReceiver().onReceive(app, intent)
        val aviso = avisos.activeNotifications.single { it.id == 73 }.notification
        assertEquals(Notification.VISIBILITY_PRIVATE, aviso.visibility)
        assertEquals("14:30 · Teste", aviso.extras.getCharSequence(Notification.EXTRA_TITLE))
        val publica = aviso.publicVersion
        assertEquals("Atendimento em breve", publica.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertNull(publica.extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test fun cadaNotificacaoAbreOProprioAtendimento() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        LembreteReceiver().onReceive(app, intent)
        LembreteReceiver().onReceive(app, Entregas.marcar(app, 74L, Intent(intent).putExtra(LembreteReceiver.EXTRA_ID, 74L)))
        val destinos = avisos.activeNotifications.associate { it.id to shadowOf(it.notification.contentIntent).savedIntent.dataString }
        assertEquals(mapOf(73 to "agendasalao:atendimento/73", 74 to "agendasalao:atendimento/74"), destinos)
    }
}
