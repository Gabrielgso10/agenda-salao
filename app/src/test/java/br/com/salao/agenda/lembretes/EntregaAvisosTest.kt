package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EntregaAvisosTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val avisos = app.getSystemService(NotificationManager::class.java)
    private val alarmes = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val original = TimeZone.getDefault()

    @Before fun permitir() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    @After fun restaurar() = TimeZone.setDefault(original)

    @Suppress("DEPRECATION")
    @Test fun entregaDeAtendimentoDepoisDeDesligarNaoPublica() {
        kotlinx.coroutines.runBlocking {
            app.repository.agendar(app.repository.cadastrarCliente("Teste", ""), "Corte", java.time.LocalDate.now().plusDays(2).toString(), "14:00", 30, 1000)
        }
        val pendente = shadowOf(alarmes.scheduledAlarms.last().operation).savedIntent.let(::Intent)
        assertEquals(LembreteReceiver::class.java.name, pendente.component?.className)
        app.preferencias.mudar { it.copy(lembretes = false) }
        entregarAgora(app, pendente)
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    @Suppress("DEPRECATION")
    private fun aviso() = Intent(shadowOf(alarmes.scheduledAlarms.single().operation).savedIntent)

    @Test fun desligarCobrancaIgnoraDisparoPendenteENaoReagenda() {
        val pendente = aviso()
        app.preferencias.mudar { it.copy(avisoAtrasos = false) }
        AvisoAtrasos.agendar(app)
        AtrasosReceiver().onReceive(app, pendente)
        assertTrue(alarmes.scheduledAlarms.isEmpty())
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    @Test fun desligarCobrancaDuranteConsultaImpedePublicacao() {
        app.preferencias.mudar { it.copy(avisoAtrasos = false) }
        AvisoAtrasos.notificar(app, 1, 1000)
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    @Test fun mudarAHoraInvalidaConsultaAnteriorESegundoDisparoDoMesmoDia() {
        val hoje = LocalDateTime.parse("2026-12-31T09:00")
        AvisoAtrasos.agendar(app, true, hoje.minusHours(1))
        assertTrue(AvisoAtrasos.receber(app, aviso(), hoje))
        app.preferencias.mudar { it.copy(horaAvisoAtrasos = 18) }
        AvisoAtrasos.agendar(app, true, hoje)
        AvisoAtrasos.notificar(app, 1, 1000, hora = 9)
        assertTrue(avisos.activeNotifications.isEmpty())
        assertTrue(!AvisoAtrasos.receber(app, aviso(), hoje.withHour(18)))
        val amanha = hoje.plusDays(1).withHour(18).atZone(ZoneId.systemDefault()).toInstant()
        assertEquals(amanha.toEpochMilli(), alarmes.scheduledAlarms.single().triggerAtMs)
    }

    @Test fun proximaCobrancaUsaHoraCivilNaMudancaDeHorarioDeVerao() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        app.preferencias.mudar { it.copy(horaAvisoAtrasos = 18) }
        val sabado = LocalDateTime.parse("2026-03-07T18:00")
        AvisoAtrasos.agendar(app, true, sabado.minusHours(1))
        val alarme = alarmes.scheduledAlarms.single()
        assertEquals(0L, alarme.intervalMs)
        val enviado = aviso()
        assertTrue(AvisoAtrasos.receber(app, enviado, sabado))
        assertTrue(!AvisoAtrasos.receber(app, enviado, sabado))
        val domingo = alarmes.scheduledAlarms.single()
        assertEquals(sabado.plusDays(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), domingo.triggerAtMs)
        assertEquals(23L * 3600000, domingo.triggerAtMs - alarme.triggerAtMs)
    }

    @Test fun diaDe25HorasEEntregaDepoisDaMeiaNoite() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val sabado = LocalDateTime.parse("2026-10-31T09:00")
        AvisoAtrasos.agendar(app, true, sabado.minusHours(1))
        val inicio = alarmes.scheduledAlarms.single().triggerAtMs
        assertTrue(AvisoAtrasos.receber(app, aviso(), sabado))
        assertEquals(25L * 3600000, alarmes.scheduledAlarms.single().triggerAtMs - inicio)
        val segunda = sabado.plusDays(2)
        assertTrue(!AvisoAtrasos.receber(app, aviso(), segunda.minusHours(8)))
        assertEquals(segunda.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarmes.scheduledAlarms.single().triggerAtMs)
    }
}
