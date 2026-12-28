package br.com.salao.agenda.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Garante que o esquema exportado de cada versão existe e que as migrações levam até a versão atual
 * sem perder dados. A cada nova versão do banco, adicione aqui um teste "migraDeNParaN+1".
 */
@RunWith(RobolectricTestRunner::class)
class MigracoesTest {
    private val nomeBanco = "teste-migracao.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SalaoDatabase::class.java)

    @Test
    fun versao1CriaEGuardaDados() {
        helper.createDatabase(nomeBanco, 1).use { db ->
            db.execSQL("INSERT INTO clientes (nome, telefone, observacoes, cor, cadastradoEm) VALUES ('Ana', '', '', '#DCD1F0', '2026-12-18')")
            db.query("SELECT COUNT(*) FROM clientes").use { c ->
                c.moveToFirst()
                assertEquals(1, c.getInt(0))
            }
        }
        // Valida o banco contra o esquema atual, aplicando todas as migrações registradas.
        helper.runMigrationsAndValidate(nomeBanco, 1, true).close()
    }

    @Test
    fun migraDe1Para2SemPerderDados() {
        helper.createDatabase(nomeBanco, 1).use { db ->
            db.execSQL("INSERT INTO clientes (id, nome, telefone, observacoes, cor, cadastradoEm) VALUES (1, 'Ana', '', '', '#DCD1F0', '2026-12-18')")
            db.execSQL("INSERT INTO servicos (id, nome, duracaoMin, valorCentavos) VALUES (1, 'Escova', 60, 8000)")
            db.execSQL(
                "INSERT INTO agendamentos (id, clienteId, servico, data, hora, duracaoMin, valorCentavos, observacoes, status) " +
                    "VALUES (1, 1, 'Escova', '2026-12-18', '10:00', 60, 8000, '', 'ATIVO')"
            )
            db.execSQL("INSERT INTO pagamentos (agendamentoId, valorCentavos, modalidade, data, chave) VALUES (1, 3000, 'Pix', '2026-12-18', 'k1')")
        }
        val db = helper.runMigrationsAndValidate(nomeBanco, 2, true, Migracoes.DE_1_PARA_2)
        db.query("SELECT ativo FROM servicos WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        db.query("SELECT servicoId, valorCentavos FROM agendamentos WHERE id = 1").use { c ->
            c.moveToFirst()
            assertTrue(c.isNull(0))
            assertEquals(8000, c.getInt(1))
        }
        db.query("SELECT SUM(valorCentavos) FROM pagamentos").use { c ->
            c.moveToFirst()
            assertEquals(3000, c.getInt(0))
        }
        db.close()
    }

    @Test
    fun migraDe2Para3CriandoParcelas() {
        helper.createDatabase(nomeBanco, 2).use { db ->
            db.execSQL("INSERT INTO clientes (id, nome, telefone, observacoes, cor, cadastradoEm) VALUES (1, 'Ana', '', '', '#DCD1F0', '2026-12-18')")
            db.execSQL(
                "INSERT INTO agendamentos (id, clienteId, servico, data, hora, duracaoMin, valorCentavos, observacoes, status, servicoId) " +
                    "VALUES (1, 1, 'Escova', '2026-12-18', '10:00', 60, 8000, '', 'ATIVO', NULL)"
            )
        }
        val db = helper.runMigrationsAndValidate(nomeBanco, 3, true, Migracoes.DE_2_PARA_3)
        db.execSQL("INSERT INTO parcelas (agendamentoId, numero, valorCentavos, vencimento, recebidoAntes) VALUES (1, 1, 8000, '2027-01-10', 0)")
        db.query("SELECT COUNT(*) FROM agendamentos").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        db.close()
    }

    @Test
    fun migraDe3Para4SemFotoParaQuemJaExistia() {
        helper.createDatabase(nomeBanco, 3).use { db ->
            db.execSQL("INSERT INTO clientes (id, nome, telefone, observacoes, cor, cadastradoEm) VALUES (1, 'Ana', '11 98765-0001', 'alergia', '#DCD1F0', '2026-12-18')")
        }
        val db = helper.runMigrationsAndValidate(nomeBanco, 4, true, Migracoes.DE_3_PARA_4)
        db.query("SELECT nome, telefone, observacoes, foto FROM clientes").use { c ->
            c.moveToFirst()
            assertEquals(listOf("Ana", "11 98765-0001", "alergia"), (0..2).map(c::getString))
            assertTrue(c.isNull(3))
        }
        db.close()
    }

    @Test
    fun migraDe1AteAVersaoAtual() {
        helper.createDatabase(nomeBanco, 1).close()
        helper.runMigrationsAndValidate(nomeBanco, 4, true, *Migracoes.TODAS).close()
    }
}
