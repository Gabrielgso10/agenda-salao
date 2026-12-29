package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
    private val dia = LocalDate.now().plusDays(2).toString()

    private fun alarmeDe(hora: String): Pair<Long, Intent> = runBlocking {
        val repo = app.repository
        val cliente = repo.cadastrarCliente("Teste", "")
        val id = repo.agendar(cliente, "Corte", dia, hora, 30, 1000)
        val pendente = PendingIntent.getBroadcast(
            app, id.toInt(), Intent(app, LembreteReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        id to Intent(shadowOf(pendente).savedIntent)
    }

    @Test fun semPermissaoNaoPublica() {
        val (id, intent) = alarmeDe("14:30")
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        entregarAgora(app, intent)
        assertTrue(avisos.activeNotifications.none { it.id == id.toInt() })
    }

    @Test fun versaoPublicaNaoMostraClienteNemServico() {
        val (id, intent) = alarmeDe("14:30")
        assertTrue("o alarme não carrega nome nem serviço", intent.extras!!.keySet().none { it in setOf("titulo", "texto", "servico") })
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        entregarAgora(app, intent)
        val aviso = avisos.activeNotifications.single { it.id == id.toInt() }.notification
        assertEquals(Notification.VISIBILITY_PRIVATE, aviso.visibility)
        assertEquals("14:30 · Teste", aviso.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Corte em 30 minutos", aviso.extras.getCharSequence(Notification.EXTRA_TEXT))
        val publica = aviso.publicVersion
        assertEquals("Atendimento em breve", publica.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertNull(publica.extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test fun cadaNotificacaoAbreOProprioAtendimento() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val (a, primeiro) = alarmeDe("14:30")
        val (b, segundo) = alarmeDe("16:30")
        entregarAgora(app, primeiro)
        entregarAgora(app, segundo)
        val destinos = avisos.activeNotifications.associate { it.id to shadowOf(it.notification.contentIntent).savedIntent.dataString }
        assertEquals(listOf(a, b).associate { it.toInt() to "agendasalao:atendimento/$it" }, destinos)
    }

    @Test fun avisoUsaONomeAtualDaCliente() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val (id, intent) = alarmeDe("14:30")
        runBlocking { app.repository.editarCliente(app.repository.agendamento(id)!!.clienteId, "Nome Novo", "") }
        entregarAgora(app, intent)
        assertEquals("14:30 · Nome Novo", avisos.activeNotifications.single().notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    /** O caminho real: o Android entrega ao receptor registrado, que consulta a agenda em segundo plano. */
    @Test fun entregaPeloAndroidPublica() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val (id, intent) = alarmeDe("14:30")
        app.sendBroadcast(intent)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        withTimeout(5000) { while (avisos.activeNotifications.none { it.id == id.toInt() }) delay(20) }
    }
}
