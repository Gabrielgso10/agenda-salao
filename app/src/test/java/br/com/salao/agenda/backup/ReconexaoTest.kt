package br.com.salao.agenda.backup

import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.domain.RegraNegocioException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReconexaoTest {
    private val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
    private val prefs = app.preferenciasBackup
    private val servico = app.backupService
    private val antes = "2026-01-02T10:00"
    private val agora = "2026-01-03T10:00"
    private var dono = "A"
    private var criadas = 0
    private var falhar = false
    private val escritas = mutableListOf<String>()
    private val api = object : PlanilhasApi {
        override suspend fun contaAtual() = dono
        override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
        override suspend fun copias() = emptyList<CopiaPorData>()
        override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>) = CopiaPorData("copia", origem, quando, nomeDaCopia(quando))
        override suspend fun descartarCopia(copia: CopiaPorData) = Unit
        override suspend fun proprietario(id: String) = dono
        override suspend fun criar(titulo: String, abas: List<String>) = "nova-${++criadas}"
        override suspend fun garantirAbas(id: String, abas: List<String>) { escritas += "abas-$id" }
        override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) {
            if (falhar) throw IOException()
            escritas += id
        }
        override suspend fun ler(id: String, abas: List<String>) = error("Leitura inesperada")
    }
    private fun desligar(): EstadoBackup {
        prefs.registrarSucesso("antiga", antes, "A")
        prefs.definirAutomatico(true)
        prefs.desconectar()
        return prefs.estado.value
    }

    @Test fun retomaSoComProprietarioOriginalSemReativarAutomatico() = runBlocking {
        val escolha = desligar()
        assertEquals(escolha, PreferenciasBackup(app).estado.value)
        assertNull(escolha.planilhaId)
        assertNull(escolha.ultimoBackup)
        assertEquals(antes, escolha.ultimoEnvio)
        dono = "B"
        assertTrue(runCatching { servico.enviarVinculado(api, prefs, escolha, agora, retomar = true) }
            .exceptionOrNull() is RegraNegocioException)
        assertTrue(escritas.isEmpty())
        dono = "A"
        servico.enviarVinculado(api, prefs, escolha, agora, retomar = true)
        assertEquals("antiga", prefs.estado.value.planilhaId)
        assertEquals(listOf("abas-antiga", "antiga"), escritas)
        assertFalse(prefs.estado.value.automatico)
        assertTrue(runCatching { servico.enviarVinculado(api, prefs, escolha, agora, nova = true) }
            .exceptionOrNull() is BackupOcupado)
        assertEquals(0, criadas)
    }

    @Test fun falhaAoGravarNovaMantemDestinoSemDeclararSucesso() = runBlocking {
        val escolha = desligar()
        dono = "B"
        falhar = true
        assertTrue(runCatching { servico.enviarVinculado(api, prefs, escolha, agora, nova = true) }
            .exceptionOrNull() is IOException)
        val parcial = prefs.estado.value
        assertEquals("nova-1", parcial.planilhaId)
        assertEquals("antiga", PreferenciasBackup(app).estado.value.anterior)
        assertNull(parcial.ultimoBackup)
        assertEquals(antes, parcial.ultimoEnvio)
        falhar = false
        servico.enviarVinculado(api, prefs, parcial, agora)
        assertEquals(1, criadas)
        assertEquals(listOf("abas-nova-1", "nova-1"), escritas)
        assertEquals("B", prefs.estado.value.dono)
        assertFalse(prefs.estado.value.automatico)
    }

    @Test fun duranteEnvioNaoDesconectaNemCriaSegundaPlanilha() = runBlocking {
        val escolha = desligar()
        val iniciou = CompletableDeferred<Unit>()
        val continuar = CompletableDeferred<Unit>()
        val lenta = object : PlanilhasApi by api {
            override suspend fun proprietario(id: String): String {
                iniciou.complete(Unit)
                continuar.await()
                return "A"
            }
        }
        val envio = async { servico.enviarVinculado(lenta, prefs, escolha, agora, retomar = true) }
        iniciou.await()
        assertFalse(servico.alterarVinculo(prefs::desconectar))
        assertTrue(runCatching { servico.enviarVinculado(api, prefs, escolha, agora, nova = true) }
            .exceptionOrNull() is BackupOcupado)
        continuar.complete(Unit)
        envio.await()
        assertEquals(0, criadas)
        assertEquals("antiga", prefs.estado.value.planilhaId)
    }

    @Test fun semDriveOuRespostaDaCriacaoMantemAnterior() = runBlocking {
        val inicial = desligar()
        for (codigo in listOf(403, 404)) {
            val bloqueada = object : PlanilhasApi by api {
                override suspend fun contaAtual(): String = throw PlanilhasHttp.ErroHttp(codigo, "")
            }
            assertTrue(runCatching { servico.enviarVinculado(bloqueada, prefs, inicial, agora, nova = true) }
                .exceptionOrNull() is PlanilhasHttp.ErroHttp)
            assertEquals(0, criadas)
        }
        val semResposta = object : PlanilhasApi by api {
            override suspend fun criar(titulo: String, abas: List<String>): String = throw IOException()
        }
        val erro = runCatching { servico.enviarVinculado(semResposta, prefs, inicial, agora, nova = true) }.exceptionOrNull()
        assertTrue(erro is RegraNegocioException && erro.message!!.contains("Confira o Drive"))
        assertEquals(inicial, PreferenciasBackup(app).estado.value)
        assertTrue(escritas.isEmpty())
    }

    @Test fun falhaDePropriedadePermiteRetomarAnteriorOuRepetirPendente() = runBlocking {
        val inicial = desligar()
        dono = "B"
        val bloqueada = object : PlanilhasApi by api {
            override suspend fun proprietario(id: String): String = throw PlanilhasHttp.ErroHttp(403, "")
        }
        assertTrue(runCatching { servico.enviarVinculado(bloqueada, prefs, inicial, agora, nova = true) }
            .exceptionOrNull() is PlanilhasHttp.ErroHttp)
        val reaberta = PreferenciasBackup(app)
        assertEquals("nova-1", reaberta.estado.value.planilhaId)
        reaberta.desconectar()
        val escolha = PreferenciasBackup(app)
        val estado = escolha.estado.value
        assertNull(estado.planilhaId)
        assertEquals("antiga", estado.anterior)
        assertEquals("A", estado.dono)
        assertEquals("B", estado.donoPendente)
        assertEquals(antes, estado.ultimoEnvio)
        assertTrue(runCatching { servico.enviarVinculado(api, escolha, estado, agora, retomar = true) }
            .exceptionOrNull() is RegraNegocioException)
        dono = "A"
        assertTrue(runCatching { servico.enviarVinculado(api, escolha, estado, agora) }
            .exceptionOrNull() is RegraNegocioException)
        assertTrue(escritas.isEmpty())
        dono = "B"
        servico.enviarVinculado(api, escolha, estado, agora)
        assertEquals(1, criadas)
        assertEquals("nova-1", escolha.estado.value.planilhaId)
        assertNull(escolha.estado.value.anterior)
        assertNull(escolha.estado.value.pendente)
        assertEquals(agora, escolha.estado.value.ultimoEnvio)
        assertFalse(escolha.estado.value.automatico)
    }

    @Test fun restaurarPendenteDesconectadaPreservaOsDoisProprietarios() {
        desligar()
        prefs.registrarPlanilhaCriada("nova", "B")
        prefs.desconectar()
        prefs.registrarRestauracao("nova")
        prefs.desconectar()
        val estado = PreferenciasBackup(app).estado.value
        assertEquals("antiga", estado.anterior)
        assertEquals("A", estado.dono)
        assertEquals("B", estado.donoPendente)
        assertEquals(antes, estado.ultimoEnvio)
    }
}
