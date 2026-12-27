package br.com.salao.agenda.backup

import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.ui.backup.BackupViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupViewModelTest {
    @Test fun restaurarCom401DescartaTokenSemAlterarAgenda() = verificarFalha(401, true)

    @Test fun enviarCom403PreservaVinculoSemCriarOutraPlanilha() = verificarFalha(403, false)

    private fun verificarFalha(codigo: Int, restaurar: Boolean) = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        app.repository.cadastrarCliente("Teste local", "")
        val antes = app.repository.exportar()
        app.preferenciasBackup.registrarSucesso("original", "2026-12-19T09:00")
        val anterior = app.preferenciasBackup.estado.value
        val descartados = mutableListOf<String>()
        MockWebServer().use { servidor ->
            servidor.start()
            servidor.enqueue(MockResponse().setResponseCode(codigo))
            servidor.enqueue(MockResponse().setResponseCode(500))
            Dispatchers.setMain(Dispatchers.Unconfined)
            try {
                val vm = BackupViewModel(
                    app,
                    autorizar = { ContaGoogle.Resultado.Token("ficticio") },
                    criarApi = { token -> PlanilhasHttp(servidor.url("/sheets").toString()) { token } },
                    descartarToken = { descartados.add(it) },
                )
                if (restaurar) vm.restaurar("outra") else vm.fazerBackup()
                val mensagem = withTimeout(10000) {
                    val aviso = vm.mensagens.first()
                    vm.ocupado.first { !it }
                    aviso
                }
                assertEquals(antes, app.repository.exportar())
                assertEquals(anterior.copy(ultimoErro = mensagem), vm.estado.value)
                assertEquals(1, servidor.requestCount)
                assertEquals("GET", servidor.takeRequest().method)
                assertEquals(if (codigo == 401) listOf("ficticio") else emptyList<String>(), descartados)
                assertTrue(mensagem.contains(if (codigo == 401) "reconectada" else "403"))
            } finally {
                Dispatchers.resetMain()
            }
        }
    }
}
