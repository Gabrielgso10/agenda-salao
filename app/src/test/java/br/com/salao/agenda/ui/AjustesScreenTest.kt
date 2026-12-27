package br.com.salao.agenda.ui

import android.app.AlarmManager
import android.app.NotificationManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.lembretes.LembreteReceiver
import br.com.salao.agenda.lembretes.LembretesAndroid
import br.com.salao.agenda.preferencias.ModoTema
import br.com.salao.agenda.ui.theme.Fundo
import br.com.salao.agenda.ui.theme.TemaCor
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class AjustesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val preferencias = app.preferencias
    private val db = Room.inMemoryDatabaseBuilder(app, SalaoDatabase::class.java).allowMainThreadQueries().build()
    private val repo = SalaoRepository(db, Clock.systemDefaultZone(), LembretesAndroid(app) { preferencias.ajustes.value })
    private val vm = SalaoViewModel(repo)

    @After fun encerrar() = vm.viewModelScope.cancel()

    private fun abrirAjustes() {
        compose.setContent {
            val ajustes by preferencias.ajustes.collectAsState()
            TemaSalao(ajustes.tema.paleta(ajustes.claro(celularEscuro = true))) { SalaoApp(vm, preferencias) }
        }
        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithText("Configurações").assertIsDisplayed()
    }

    private fun lembretesMarcados() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.count {
        shadowOf(it.operation).savedIntent.component?.className == LembreteReceiver::class.java.name
    }

    @Test fun trocaCorEModoNaHora() {
        abrirAjustes()
        compose.onNodeWithText("Eucalipto").assertIsSelected()
        compose.onNodeWithText("Oceano").performClick()
        compose.waitUntil(5_000) { Fundo == TemaCor.OCEANO.escura.fundo }
        compose.onNodeWithText("Oceano").assertIsSelected()
        compose.onNodeWithText("Claro").performClick()
        compose.waitUntil(5_000) { Fundo == TemaCor.OCEANO.clara.fundo }
        assertEquals(TemaCor.OCEANO to ModoTema.CLARO, preferencias.ajustes.value.let { it.tema to it.modo })
    }

    @Test fun duasTrocasSeguidasFicamComAUltima() {
        abrirAjustes()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Oceano").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Coral").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { Fundo == TemaCor.CORAL.escura.fundo }
        compose.waitForIdle()
        assertEquals(TemaCor.CORAL, preferencias.ajustes.value.tema)
    }

    @Test fun desligarLembretesRetiraOsAlarmesEReligarRefaz() {
        runBlocking {
            val ana = repo.cadastrarCliente("Ana", "")
            repo.agendar(ana, "Escova", LocalDate.now().plusDays(1).toString(), "14:30", 60, 8000)
        }
        assertEquals(1, lembretesMarcados())
        abrirAjustes()
        compose.onNodeWithText("Lembrete de atendimento").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.waitUntil(5_000) { lembretesMarcados() == 0 }
        compose.onNodeWithText("1 hora antes").assertDoesNotExist()
        compose.onNodeWithText("Lembrete de atendimento").performClick()
        compose.waitUntil(5_000) { lembretesMarcados() == 1 }
        compose.onNodeWithText("1 hora antes").performScrollTo().performClick().assertIsSelected()
        assertEquals(60, preferencias.ajustes.value.antecedenciaMin)
    }

    @Test fun avisaQuandoAsNotificacoesEstaoDesligadasNoCelular() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        abrirAjustes()
        compose.onNodeWithText("Ligar notificações").performScrollTo().performClick()
        assertEquals("android.settings.APP_NOTIFICATION_SETTINGS", shadowOf(compose.activity).nextStartedActivity.action)
    }

    @Test fun editaMensagemComPreviaEVoltaAoOriginal() {
        abrirAjustes()
        compose.onNodeWithText("Confirmar horário").performScrollTo().performClick()
        val campo = compose.onNodeWithText("Mensagem")
        campo.performTextClearance()
        compose.onNodeWithText("Salvar").assertIsNotEnabled()
        campo.performTextInput("Oi {apelido}")
        compose.onNodeWithText("O app não sabe preencher {apelido}. Use os botões abaixo.").assertExists()
        compose.onNodeWithText("Salvar").assertIsNotEnabled()
        campo.performTextClearance()
        campo.performTextInput("Oi, ")
        compose.onNodeWithText("Nome").performScrollTo().performClick()
        compose.onNodeWithText("Oi, Ana").assertExists()
        compose.onNodeWithText("Salvar").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals("Oi, {nome}", preferencias.ajustes.value.modeloConfirmacao)

        compose.onNodeWithText("Confirmar horário").performScrollTo().performClick()
        compose.onNodeWithText("Voltar ao texto original").performScrollTo().performClick()
        compose.onNodeWithText("Salvar").performClick()
        compose.waitForIdle()
        assertEquals(WhatsApp.MODELO_CONFIRMACAO, preferencias.ajustes.value.modeloConfirmacao)
    }

    @Test fun abreOBackupEVoltaParaAsConfiguracoes() {
        abrirAjustes()
        compose.onNodeWithText("Backup na planilha Google").performScrollTo().performClick()
        compose.onNodeWithText("Restaurar backup existente").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Configurações").assertIsDisplayed()
    }
}
