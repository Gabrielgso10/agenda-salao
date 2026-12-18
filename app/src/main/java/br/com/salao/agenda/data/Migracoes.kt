package br.com.salao.agenda.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Lista de migrações do banco, em ordem. Nunca apagar uma migração já publicada. */
object Migracoes {
    /** v0.3.0: catálogo de serviços com exclusão lógica e vínculo opcional do agendamento ao serviço. */
    val DE_1_PARA_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE servicos ADD COLUMN ativo INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE agendamentos ADD COLUMN servicoId INTEGER DEFAULT NULL")
        }
    }

    val TODAS: Array<Migration> = arrayOf(DE_1_PARA_2)
}
