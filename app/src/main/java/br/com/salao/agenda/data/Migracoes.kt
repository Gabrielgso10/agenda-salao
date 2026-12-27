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

    /** v0.4.0: parcelas com vencimento. */
    val DE_2_PARA_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `parcelas` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`agendamentoId` INTEGER NOT NULL, `numero` INTEGER NOT NULL, `valorCentavos` INTEGER NOT NULL, " +
                    "`vencimento` TEXT NOT NULL, `recebidoAntes` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`agendamentoId`) REFERENCES `agendamentos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_parcelas_agendamentoId_numero` ON `parcelas` (`agendamentoId`, `numero`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_parcelas_vencimento` ON `parcelas` (`vencimento`)")
        }
    }

    /** v0.7.3: foto da cliente. */
    val DE_3_PARA_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE clientes ADD COLUMN foto TEXT DEFAULT NULL")
        }
    }

    val TODAS: Array<Migration> = arrayOf(DE_1_PARA_2, DE_2_PARA_3, DE_3_PARA_4)
}
