package br.com.salao.agenda.backup

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.lembretes.ManutencaoWorker
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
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
class AvisoBackupTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val agora = LocalDateTime.now().withNano(0)

    private fun avisos() = app.getSystemService(NotificationManager::class.java).activeNotifications
        .filter { it.id == AvisoBackup.ID_NOTIFICACAO }

    @Test fun avisaSoDepoisDeTresDiasDaUltimaCopia() {
        val ultimo = "2026-12-10T10:00"
        assertNull(avisoDeBackup(ultimo, "2026-01-01", LocalDateTime.parse("2026-12-13T10:00")))
        assertEquals("A última cópia da agenda foi há 3 dias.", avisoDeBackup(ultimo, "2026-01-01", LocalDateTime.parse("2026-12-13T10:01")))
        assertEquals("A última cópia da agenda foi há 30 dias.", avisoDeBackup(ultimo, "2026-01-01", LocalDateTime.parse("2027-01-09T10:00")))
        // Relógio corrigido para trás: a cópia parece ser do futuro.
        assertNull(avisoDeBackup(ultimo, "2026-01-01", LocalDateTime.parse("2026-12-01T10:00")))
    }

    @Test fun semNenhumaCopiaEsperaTresDiasDeUso() {
        val dia = LocalDateTime.parse("2026-12-10T10:00")
        assertNull(avisoDeBackup(null, null, dia))
        assertNull(avisoDeBackup(null, "2026-12-08", dia))
        assertEquals("Este celular ainda não enviou nenhuma cópia da agenda.", avisoDeBackup(null, "2026-12-01", dia))
    }

    @Test fun notificaUmaVezACadaTresDiasEParaQuandoHaCopia() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AvisoBackup.conferir(app, agora)
        assertTrue("sem clientes não há o que perder", avisos().isEmpty())

        app.repository.cadastrarCliente("Teste", "")
        app.preferenciasBackup.registrarSucesso("abc", agora.toString())
        val parado = agora.plusDays(5)
        AvisoBackup.conferir(app, parado)
        val aviso = avisos().single().notification
        assertEquals("Backup parado", aviso.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("agendasalao:backup", shadowOf(aviso.contentIntent).savedIntent.dataString)

        app.getSystemService(NotificationManager::class.java).cancelAll()
        AvisoBackup.conferir(app, parado.plusDays(1))
        assertTrue(avisos().isEmpty())
        AvisoBackup.conferir(app, parado.plusDays(3))
        assertEquals(1, avisos().size)

        app.preferenciasBackup.registrarSucesso("abc", parado.plusDays(3).toString())
        AvisoBackup.conferir(app, parado.plusDays(4))
        assertTrue(avisos().isEmpty())
    }

    @Test fun semPermissaoNaoGastaOAviso() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.repository.cadastrarCliente("Teste", "")
        AvisoBackup.conferir(app, agora.plusDays(10))
        assertTrue(avisos().isEmpty())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AvisoBackup.conferir(app, agora.plusDays(10))
        assertEquals(1, avisos().size)
    }

    @Test fun conferenciaDiariaTerminaBem() = runBlocking {
        assertEquals(Result.success(), TestListenableWorkerBuilder<ManutencaoWorker>(app).build().doWork())
    }
}
