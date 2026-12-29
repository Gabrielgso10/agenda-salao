package br.com.salao.agenda.lembretes

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.data.Agendamento
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReagendamentoTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val alarmes = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val avisos = app.getSystemService(NotificationManager::class.java)
    private val original = TimeZone.getDefault()

    @After fun restaurarFuso() = TimeZone.setDefault(original)

    @Test fun manifestoRecebeAjustesDeRelogioEFuso() {
        for (acao in listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val receptores = app.packageManager.queryBroadcastReceivers(Intent(acao).setPackage(app.packageName), 0)
            assertTrue(acao, receptores.any { it.activityInfo.name == ReagendarLembretesReceiver::class.java.name })
        }
    }

    @Test fun cobrancaUsaDataDoNovoFusoMesmoComRepositorioAberto() = runBlocking {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-12:00"))
        val repo = app.repository
        val dia = LocalDate.now().toString()
        val cliente = repo.cadastrarCliente("Teste", "")
        val id = repo.agendar(cliente, "Corte", dia, "14:00", 30, 1000)
        repo.parcelar(id, 1, dia)
        assertTrue(repo.parcelasAtrasadas().isEmpty())
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+14:00"))
        assertEquals(1, repo.parcelasAtrasadas().size)
    }

    @Test fun alarmeEntregueDepoisDoInicioNaoPrometeAtendimentoEmTrintaMinutos() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val intent = Intent(app, LembreteReceiver::class.java)
            .putExtra(LembreteReceiver.EXTRA_ID, 77L)
            .putExtra(LembreteReceiver.EXTRA_INICIO, System.currentTimeMillis() - 1)
        entregarAgora(app, Entregas.marcar(app, 77L, intent))
        assertTrue(avisos.activeNotifications.none { it.id == 77 })
    }

    @Suppress("DEPRECATION")
    private fun atendimentos() = alarmes.scheduledAlarms.filter {
        shadowOf(it.operation).savedIntent.component?.className == LembreteReceiver::class.java.name
    }

    @Suppress("DEPRECATION")
    private fun cobranca() = alarmes.scheduledAlarms.singleOrNull {
        shadowOf(it.operation).savedIntent.component?.className == AtrasosReceiver::class.java.name
    }

    @Test fun trocaDeFusoRecalculaAtendimentoECobrancaSemDuplicar() = runBlocking {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        AvisoAtrasos.agendar(app, recriar = true)
        val repo = app.repository
        val dia = LocalDate.now().plusDays(3)
        val cliente = repo.cadastrarCliente("Teste", "")
        repo.agendar(cliente, "Corte", dia.toString(), "14:00", 30, 1000)
        val cancelado = repo.agendar(cliente, "Corte", dia.toString(), "16:00", 30, 1000)
        repo.cancelarAgendamento(cancelado)
        assertEquals(1, atendimentos().size)
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-05:00"))
        val fuso = ZoneId.systemDefault()
        val previsto = dia.atTime(13, 30).atZone(fuso).toInstant().toEpochMilli()
        app.sendBroadcast(Intent(app, ReagendarLembretesReceiver::class.java).setAction(Intent.ACTION_TIMEZONE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        withTimeout(5000) {
            while (atendimentos().singleOrNull()?.triggerAtMs != previsto ||
                cobranca()?.let { Instant.ofEpochMilli(it.triggerAtMs).atZone(fuso).hour } != 9
            ) delay(20)
        }
        assertEquals(2, alarmes.scheduledAlarms.size)
    }

    /** Como se a limpeza da restauração tivesse falhado ou o app tivesse sido encerrado antes dela. */
    @Test fun manutencaoRemoveAlarmeDeAtendimentoQueNaoExisteMais() = runBlocking {
        val repo = app.repository
        val dia = LocalDate.now().plusDays(3).toString()
        val cliente = repo.cadastrarCliente("Teste", "")
        val id = repo.agendar(cliente, "Corte", dia, "14:00", 30, 1000)
        val orfao = repo.exportar().agendamentos.single().copy(id = 900)
        LembretesAndroid(app).agendar(orfao)
        assertEquals(2, atendimentos().size)
        repo.reagendarLembretesFuturos()
        assertEquals(id, shadowOf(atendimentos().single().operation).savedIntent.getLongExtra(LembreteReceiver.EXTRA_ID, 0))
        assertEquals(listOf(id), Entregas.atendimentosPendentes(app))
    }

    @Test fun trocaDeFusoQueDeixaAtendimentoNoDiaAnteriorRemoveAlarmeAntigo() = runBlocking {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-12:00"))
        val repo = app.repository
        val inicio = LocalDateTime.now().plusHours(2).withMinute(0).withSecond(0).withNano(0)
        val cliente = repo.cadastrarCliente("Teste", "")
        repo.agendar(cliente, "Corte", inicio.toLocalDate().toString(), inicio.toLocalTime().toString(), 30, 1000)
        assertEquals(1, atendimentos().size)
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+14:00"))
        assertTrue(inicio.toLocalDate().isBefore(LocalDate.now()))
        repo.reagendarLembretesFuturos()
        assertTrue(atendimentos().isEmpty())
    }

    @Test fun reinicioAtualizacaoEAjusteDoRelogioRecuperamSomenteAtivos() = runBlocking {
        val repo = app.repository
        val dia = LocalDate.now().plusDays(3).toString()
        val cliente = repo.cadastrarCliente("Teste", "")
        repo.agendar(cliente, "Corte", dia, "14:00", 30, 1000)
        val excluido = repo.agendar(cliente, "Corte", dia, "16:00", 30, 1000)
        repo.excluirPedido(excluido)
        val previsto = atendimentos().single().triggerAtMs
        for (acao in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED)) {
            app.getSystemService(AlarmManager::class.java).cancelAll()
            app.sendBroadcast(Intent(app, ReagendarLembretesReceiver::class.java).setAction(acao))
            shadowOf(Looper.getMainLooper()).idle()
            withTimeout(5000) {
                while (cobranca() == null) delay(20)
            }
            assertEquals(previsto, atendimentos().single().triggerAtMs)
        }
    }

    @Test fun restaurarComMesmoIdInvalidaAvisoEmTransito() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val repo = app.repository
        val cliente = repo.cadastrarCliente("Teste", "")
        val dia = LocalDate.now().plusDays(3).toString()
        val id = repo.agendar(cliente, "Corte", dia, "14:00", 30, 1000)
        val antigo = copia(id)
        val dados = repo.exportar()
        repo.importar(dados.copy(agendamentos = listOf(dados.agendamentos.single().copy(hora = "16:00"))))
        entregarAgora(app, antigo)
        assertTrue(avisos.activeNotifications.isEmpty())
        assertEquals(1, atendimentos().size)
        val novo = copia(id)
        entregarAgora(app, novo)
        assertEquals(1, avisos.activeNotifications.size)
        avisos.cancelAll()
        entregarAgora(app, novo)
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    @Test fun restaurarDepoisDeMudarOFusoNaoDeixaAvisoDaBaseAnterior() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-12:00"))
        val repo = app.repository
        val inicio = LocalDateTime.now().plusHours(2).withMinute(0).withSecond(0).withNano(0)
        val id = repo.agendar(repo.cadastrarCliente("Teste", ""), "Corte", inicio.toLocalDate().toString(), inicio.toLocalTime().toString(), 30, 1000)
        val antigo = copia(id)
        val dados = repo.exportar()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+14:00"))
        repo.importar(dados.copy(agendamentos = emptyList()))
        repo.reagendarLembretesFuturos()
        assertTrue(atendimentos().isEmpty())
        entregarAgora(app, antigo)
        assertTrue(avisos.activeNotifications.isEmpty())
    }

    @Test fun restaurarInvalidaAvisoPendenteDeQualquerDataSemMexerNaCobranca() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AvisoAtrasos.agendar(app, recriar = true)
        val repo = app.repository
        val dados = repo.exportar()
        // Relógio adiantado em vários dias: o horário parece antigo, mas o alarme ainda espera.
        LembretesAndroid(app).agendar(
            Agendamento(id = 88, clienteId = 1, servico = "Corte", data = LocalDate.now().plusDays(3).toString(), hora = "14:00", duracaoMin = 30, valorCentavos = 1000),
        )
        val antigo = copia(88)
        repo.importar(dados)
        assertTrue(atendimentos().isEmpty())
        entregarAgora(app, antigo)
        assertTrue(avisos.activeNotifications.isEmpty())
        assertTrue(cobranca() != null)
    }

    @Test fun atualizarSemAbrirOAppLigaARenovacaoDiaria() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val repo = app.repository
        repo.agendar(repo.cadastrarCliente("Teste", ""), "Corte", LocalDate.now().plusDays(20).toString(), "14:00", 30, 1000)
        assertTrue(atendimentos().isEmpty())
        app.sendBroadcast(Intent(app, ReagendarLembretesReceiver::class.java).setAction(Intent.ACTION_MY_PACKAGE_REPLACED))
        shadowOf(Looper.getMainLooper()).idle()
        val trabalhos = WorkManager.getInstance(app)
        withTimeout(5000) {
            while (trabalhos.getWorkInfosForUniqueWork(ManutencaoWorker.NOME).get().none { !it.state.isFinished }) delay(20)
        }
    }

    private fun copia(id: Long): Intent {
        val pendente = PendingIntent.getBroadcast(
            app, id.toInt(), Intent(app, LembreteReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        val intent = shadowOf(requireNotNull(pendente)).savedIntent
        assertTrue(intent.hasExtra(LembreteReceiver.EXTRA_INICIO))
        return Intent(intent)
    }

    private fun entregar(id: Long) {
        entregarAgora(app, copia(id))
        assertTrue(avisos.activeNotifications.any { it.id == id.toInt() })
    }

    @Test fun editarECancelarRemovemTambemOAvisoJaExibido() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val repo = app.repository
        val cliente = repo.cadastrarCliente("Teste", "")
        val dia = LocalDate.now().plusDays(2).toString()
        val id = repo.agendar(cliente, "Corte", dia, "14:00", 30, 1000)
        entregar(id)
        repo.editarAgendamento(id, "Corte", dia, "15:00", 30, 1000, null)
        val alarme = atendimentos().single()
        val esperado = LocalDateTime.parse("${dia}T14:30").atZone(ZoneId.systemDefault()).toInstant()
        assertEquals(esperado.toEpochMilli(), alarme.triggerAtMs)
        assertTrue(avisos.activeNotifications.none { it.id == id.toInt() })
        entregar(id)
        repo.cancelarAgendamento(id)
        assertTrue(atendimentos().isEmpty())
        assertTrue(avisos.activeNotifications.none { it.id == id.toInt() })
    }

    // Provas do GPT no PR 28: a base foi trocada e o app encerrado antes de limpar os alarmes.
    @Test fun trocaSemLimpezaComMesmoIdNaoMostraAvisoAntigo() = trocarSemLimpar { listOf(it.copy(servico = "Novo", hora = "19:00")) }
    @Test fun trocaSemLimpezaComAgendaVaziaNaoMostraAvisoAntigo() = trocarSemLimpar { emptyList() }
    @Test fun trocaSemLimpezaComAtendimentoCanceladoNaoMostraAviso() =
        trocarSemLimpar { listOf(it.copy(status = br.com.salao.agenda.data.StatusAgendamento.CANCELADO)) }

    private fun trocarSemLimpar(nova: (Agendamento) -> List<Agendamento>) = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val repo = app.repository
        val cliente = repo.cadastrarCliente("Sintetica", "")
        repo.agendar(cliente, "Antigo", LocalDate.now().plusDays(1).toString(), "14:00", 30, 1000)
        val intent = Intent(shadowOf(atendimentos().single().operation).savedIntent)
        val dados = repo.exportar()
        val db = repo.javaClass.getDeclaredField("db").apply { isAccessible = true }.get(repo) as br.com.salao.agenda.data.SalaoDatabase
        br.com.salao.agenda.data.SalaoRepository(db).importar(dados.copy(agendamentos = nova(dados.agendamentos.single())))
        entregarAgora(app, intent)
        assertTrue(avisos.activeNotifications.isEmpty())
        // A manutenção ainda deixa certo o que a base nova pede.
        repo.reagendarLembretesFuturos()
        assertEquals(repo.exportar().agendamentos.count { it.status == br.com.salao.agenda.data.StatusAgendamento.ATIVO }, atendimentos().size)
    }
}
