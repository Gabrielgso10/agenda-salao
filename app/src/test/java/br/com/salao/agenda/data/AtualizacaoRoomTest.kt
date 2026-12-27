package br.com.salao.agenda.data

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import br.com.salao.agenda.backup.ModeloPlanilha
import br.com.salao.agenda.domain.RegraNegocioException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AtualizacaoRoomTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SalaoDatabase::class.java)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dia = "2035-07-01"

    // O banco descartável de cada teste usa o nome e a abertura de produção.
    private suspend fun <T> comBanco(acao: suspend (SalaoDatabase) -> T): T {
        val banco = SalaoDatabase.criar(context)
        return try {
            acao(banco)
        } finally {
            banco.close()
        }
    }

    private fun preparar(versao: Int) {
        helper.createDatabase("salao.db", versao).use { db ->
            db.execSQL("INSERT INTO clientes VALUES (17, 'Teste', '', '', '#DCD1F0', '2025-01-01')")
            db.execSQL("INSERT INTO servicos (id, nome, duracaoMin, valorCentavos) VALUES (21, 'Corte', 60, 8000)")
            for ((id, status) in listOf(41 to "ATIVO", 73 to "CANCELADO")) {
                db.execSQL(
                    "INSERT INTO agendamentos (id, clienteId, servico, data, hora, duracaoMin, valorCentavos, observacoes, status) " +
                        "VALUES ($id, 17, 'Corte', '$dia', '10:00:30', 60, 8000, '', '$status')"
                )
            }
            db.execSQL("INSERT INTO pagamentos VALUES (23, 41, 3000, 'Pix', '$dia', 'entrada')")
            db.execSQL("INSERT INTO pagamentos VALUES (29, 73, 1500, 'Pix', '$dia', 'historico')")
            if (versao >= 2) {
                db.execSQL("UPDATE agendamentos SET servicoId = 21")
                db.execSQL("UPDATE servicos SET ativo = 0")
            }
            if (versao >= 3) {
                db.execSQL("INSERT INTO parcelas VALUES (55, 41, 1, 2500, '2035-08-01', 3000)")
                db.execSQL("INSERT INTO parcelas VALUES (81, 41, 2, 2500, '2035-09-01', 3000)")
            }
        }
    }

    @Test fun atualizaV1EPermiteAgendarNoMesmoDia() = runBlocking {
        preparar(1)
        comBanco { db ->
            val repo = SalaoRepository(db)
            val dados = repo.exportar()
            assertEquals(listOf(41L, 73L), dados.agendamentos.map { it.id })
            assertTrue(dados.agendamentos.all { it.clienteId == 17L && it.hora == "10:00:30" && it.servicoId == null })
            assertTrue(dados.servicos.single().ativo)
            assertEquals(5000L, repo.pedidos.first().single { it.id == 41L }.saldo)
            val novo = repo.agendar(17, "Corte", dia, "11:00", 60, 8000)
            assertTrue(novo > 73)
            val erro = runCatching { repo.agendar(17, "Corte", dia, "10:30", 30, 8000) }.exceptionOrNull()
            assertTrue(erro is RegraNegocioException && erro.message!!.contains("Já existe"))
        }
    }

    @Test fun atualizaV2MantemVinculosAoParcelarEReabrir() = runBlocking {
        preparar(2)
        val antes = comBanco { db ->
            val repo = SalaoRepository(db)
            repo.parcelar(41, 2, "2099-01-01")
            repo.exportar()
        }
        comBanco { db ->
            val dados = SalaoRepository(db).exportar()
            assertEquals(antes, dados)
            assertTrue(dados.agendamentos.all { it.servicoId == 21L })
            assertTrue(!dados.servicos.single().ativo)
            assertEquals(listOf(2500L, 2500L), dados.parcelas.map { it.valorCentavos })
            assertTrue(dados.parcelas.all { it.agendamentoId == 41L && it.recebidoAntes == 3000L })
        }
    }

    @Test fun abreV3PreservaCanceladoEParcelasNoBackup() = runBlocking {
        preparar(3)
        comBanco { db ->
            val repo = SalaoRepository(db)
            val dados = repo.exportar()
            assertEquals(listOf(55L, 81L), dados.parcelas.map { it.id })
            assertEquals(73L, dados.pagamentos.single { it.id == 29L }.agendamentoId)
            assertEquals(1500L, dados.pagamentos.single { it.id == 29L }.valorCentavos)
            assertEquals("historico", dados.pagamentos.single { it.id == 29L }.chave)
            assertTrue(repo.pedidos.first().single { it.id == 73L }.cancelado)
            val copia = ModeloPlanilha.dasAbas(ModeloPlanilha.paraAbas(dados, "teste", "teste"))
            assertEquals(dados.copy(agendamentos = dados.agendamentos.map { it.copy(hora = "10:00") }), copia)
            assertEquals(dados, repo.exportar())
        }
    }
}
