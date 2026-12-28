package br.com.salao.agenda.lembretes

import android.app.AlarmManager
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AvisoAtrasosTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val alarmes = shadowOf(app.getSystemService(AlarmManager::class.java))

    private fun disparos() = alarmes.scheduledAlarms.map { it.triggerAtMs }
    private fun ms(iso: String) = LocalDateTime.parse(iso).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun abrirOAppDepoisDasNoveNaoAdiaOAvisoPendente() {
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-18T08:00"))
        assertEquals(listOf(ms("2026-12-18T09:00")), disparos())
        // O alarme é inexato e ainda não tocou; a pessoa abre o app às 9h05.
        AvisoAtrasos.agendar(app, agora = LocalDateTime.parse("2026-12-18T09:05"))
        assertEquals(listOf(ms("2026-12-18T09:00")), disparos())
    }

    @Test fun reinicioRecriaParaOProximoDia() {
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-18T09:05"))
        assertEquals(listOf(ms("2026-12-19T09:00")), disparos())
    }

    @Test fun reabrirVariasVezesDepoisDasNovePreservaUmUnicoAlarmeDiario() {
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-31T08:59"))
        for (hora in listOf("09:00", "09:05", "09:30")) {
            AvisoAtrasos.agendar(app, agora = LocalDateTime.parse("2026-12-31T$hora"))
        }
        assertEquals(listOf(ms("2026-12-31T09:00")), disparos())
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-31T09:30"))
        assertEquals(listOf(ms("2027-01-01T09:00")), disparos())
    }

    @Test fun usaAHoraEscolhida() {
        app.preferencias.mudar { it.copy(horaAvisoAtrasos = 18) }
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-18T09:05"))
        assertEquals(listOf(ms("2026-12-18T18:00")), disparos())
    }

    @Test fun desligadoRetiraOAlarmeEReligarMarcaDeNovo() {
        AvisoAtrasos.agendar(app, recriar = true, agora = LocalDateTime.parse("2026-12-18T08:00"))
        app.preferencias.mudar { it.copy(avisoAtrasos = false) }
        AvisoAtrasos.agendar(app, agora = LocalDateTime.parse("2026-12-18T08:01"))
        assertEquals(emptyList<Long>(), disparos())
        app.preferencias.mudar { it.copy(avisoAtrasos = true) }
        // Sem recriar: o alarme retirado não pode parecer que ainda está marcado.
        AvisoAtrasos.agendar(app, agora = LocalDateTime.parse("2026-12-18T08:02"))
        assertEquals(listOf(ms("2026-12-18T09:00")), disparos())
    }
}
