package br.com.salao.agenda.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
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
        helper.runMigrationsAndValidate(nomeBanco, 1, true, *Migracoes.TODAS).close()
    }
}
