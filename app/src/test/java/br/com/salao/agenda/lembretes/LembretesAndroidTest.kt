package br.com.salao.agenda.lembretes

import android.app.AlarmManager
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.preferencias.Ajustes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LembretesAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val alarmes = shadowOf(app.getSystemService(AlarmManager::class.java))
    private var ajustes = Ajustes()
    private val lembretes = LembretesAndroid(app) { ajustes }
    private val amanha = LocalDate.now().plusDays(1)
    private val atendimento = Agendamento(id = 7, clienteId = 1, servico = "Escova", data = amanha.toString(), hora = "14:30", duracaoMin = 60, valorCentavos = 8000)

    private fun doAtendimento() = alarmes.scheduledAlarms.filter {
        shadowOf(it.operation).savedIntent.component?.className == LembreteReceiver::class.java.name
    }

    private fun ms(hora: String) = amanha.atTime(LocalTime.parse(hora)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun usaAAntecedenciaEscolhidaETrocaOAlarmeAntigo() {
        lembretes.agendar(atendimento, "Ana")
        assertEquals(listOf(ms("14:00")), doAtendimento().map { it.triggerAtMs })
        ajustes = Ajustes(antecedenciaMin = 120)
        lembretes.agendar(atendimento, "Ana")
        val alarme = doAtendimento().single()
        assertEquals(ms("12:30"), alarme.triggerAtMs)
        assertEquals("Escova em 2 horas", shadowOf(alarme.operation).savedIntent.getStringExtra(LembreteReceiver.EXTRA_TEXTO))
    }

    @Test fun desligadoRetiraOAlarmeQueJaExistia() {
        lembretes.agendar(atendimento, "Ana")
        ajustes = Ajustes(lembretes = false)
        lembretes.agendar(atendimento, "Ana")
        assertTrue(doAtendimento().isEmpty())
    }

    @Test fun avisoJaDevidoSoERearmadoEnquantoPendente() {
        val inicio = java.time.LocalDateTime.now().plusHours(1).withSecond(0).withNano(0)
        val ag = atendimento.copy(data = inicio.toLocalDate().toString(), hora = inicio.toLocalTime().toString())
        lembretes.agendar(ag, "Teste")
        val antigo = android.content.Intent(shadowOf(doAtendimento().single().operation).savedIntent)
        ajustes = Ajustes(antecedenciaMin = 120)
        val antes = System.currentTimeMillis()
        lembretes.agendar(ag, "Teste")
        val novo = doAtendimento().single()
        assertTrue(novo.triggerAtMs in antes..System.currentTimeMillis())
        assertTrue(!Entregas.consumir(app, ag.id, antigo))
        assertTrue(Entregas.consumir(app, ag.id, shadowOf(novo.operation).savedIntent))
        lembretes.agendar(ag, "Teste")
        assertTrue(doAtendimento().isEmpty())
        lembretes.agendar(ag.copy(id = 99), "Teste")
        assertTrue(doAtendimento().isEmpty())
    }

    @Test fun tempoPorExtenso() =
        assertEquals(listOf("15 minutos", "1 hora", "2 horas"), listOf(15, 60, 120).map(LembretesAndroid::porExtenso))

    @Test fun marcaSoOsProximosQuatorzeDiasERetiraOQueFoiParaLonge() {
        fun em(dias: Long) = atendimento.copy(data = LocalDate.now().plusDays(dias).toString())
        lembretes.agendar(em(16), "Ana")
        assertTrue(doAtendimento().isEmpty())
        lembretes.agendar(em(13), "Ana")
        assertEquals(1, doAtendimento().size)
        lembretes.agendar(em(60), "Ana")
        assertTrue(doAtendimento().isEmpty())
    }
}
