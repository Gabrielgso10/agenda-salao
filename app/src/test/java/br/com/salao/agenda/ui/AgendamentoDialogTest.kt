package br.com.salao.agenda.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.agenda.AgendamentoDialog
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgendamentoDialogTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SalaoDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    @Test fun rejeitaSeparadorDuplicadoEAceitaTecladoNumerico() {
        val dia = LocalDate.now().plusDays(1).toString()
        val pedido = runBlocking {
            val cliente = repo.cadastrarCliente("Teste", "")
            repo.agendar(cliente, "Corte", dia, "10:00", 60, 8000)
            repo.pedidos.first().single()
        }
        var fechou = false
        compose.setContent {
            TemaSalao { ComPalco { AgendamentoDialog(vm, emptyList(), emptyList(), dia, pedido) { fechou = true } } }
        }
        val campo = compose.onNodeWithText("Horário (ex.: 1430 ou 14:30)")
        campo.performScrollTo().performTextReplacement("9::")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitForIdle()
        val aviso = runBlocking { withTimeout(3000) { vm.mensagens.first() } }
        assertEquals("Horário inválido. Use, por exemplo, 14:30.", aviso)
        assertEquals("10:00", runBlocking { repo.pedidos.first().single().hora })

        campo.performTextReplacement("1430")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5000) { runBlocking { repo.pedidos.first().single().hora == "14:30" } }
        compose.waitForIdle()
        compose.waitUntil(5000) { compose.runOnIdle { fechou } }
        assertEquals("14:30", runBlocking { repo.pedidos.first().single().hora })
    }

    @Test fun editaServicoDeHorarioLegadoSemRedigitarOHorario() {
        val dia = LocalDate.now().plusDays(1).toString()
        val pedido = runBlocking {
            val cliente = repo.cadastrarCliente("Teste", "")
            db.dao().inserirAgendamento(
                Agendamento(
                    clienteId = cliente, servico = "Corte", data = dia, hora = "10:00:30", valorCentavos = 8000,
                )
            )
            repo.pedidos.first().single()
        }
        compose.setContent { TemaSalao { ComPalco { AgendamentoDialog(vm, emptyList(), emptyList(), dia, pedido) {} } } }
        compose.onNodeWithText("10:00").assertExists()
        assertEquals("10:00:30", runBlocking { repo.pedidos.first().single().hora })
        compose.onNodeWithText("Corte").performTextReplacement("Escova")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5000) { runBlocking { repo.pedidos.first().single().servico == "Escova" } }
        val atualizado = runBlocking { repo.pedidos.first().single() }
        assertEquals(pedido.id, atualizado.id)
        assertEquals("10:00", atualizado.hora)
    }
}
