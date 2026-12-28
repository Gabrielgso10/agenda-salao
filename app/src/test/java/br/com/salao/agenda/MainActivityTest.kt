package br.com.salao.agenda

import android.Manifest
import android.os.Looper
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import br.com.salao.agenda.ui.SalaoViewModel
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {
    // Fora do Robolectric o WorkManager se inicia sozinho, antes da tela.
    @get:Rule(order = 0) val trabalhos = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    // O relógio do Compose controla a animação infinita da tela de bloqueio no Robolectric.
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    /**
     * Regressão: com a fragment 1.2.5 (trazida pela biometria), pedir permissão por um launcher do Compose
     * derrubava o app com "Can only use lower 16 bits for requestCode" logo após o desbloqueio.
     */
    @Test
    fun pedirPermissaoPeloLauncherNaoDerrubaOApp() {
        compose.runOnUiThread {
            compose.activity.activityResultRegistry
                .register("teste", ActivityResultContracts.RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test
    fun toqueNoLembreteGuardaOAtendimentoAteODesbloqueio() {
        val app = compose.activity.application as SalaoApplication
        val dia = LocalDate.now().plusDays(1).toString()
        val id = runBlocking { app.repository.agendar(app.repository.cadastrarCliente("Ana", ""), "Corte", dia, "10:00", 60, 8000) }
        val vm = compose.activity.salao
        compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, MainActivity.abrirAtendimento(app, id))
        }
        // Com a tela parada, a resposta do banco só chega se a fila principal andar.
        compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); vm.destino.value != null }
        assertEquals(SalaoViewModel.Destino.Atendimento(id, dia), vm.destino.value)
        compose.onNodeWithText("Ana").assertDoesNotExist()
    }
}
