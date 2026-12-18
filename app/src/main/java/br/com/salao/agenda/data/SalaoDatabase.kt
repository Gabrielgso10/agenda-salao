package br.com.salao.agenda.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Cliente::class, Servico::class, Agendamento::class, Pagamento::class, Cobranca::class, Parcela::class],
    version = 3,
    exportSchema = true,
)
abstract class SalaoDatabase : RoomDatabase() {
    abstract fun dao(): SalaoDao

    companion object {
        private const val NOME = "salao.db"

        /**
         * Toda mudança de esquema deve subir a versão e ganhar uma Migration explícita em [Migracoes].
         * Não usamos fallbackToDestructiveMigration: perder dados de clientes e pagamentos não é aceitável.
         */
        fun criar(context: Context): SalaoDatabase =
            Room.databaseBuilder(context.applicationContext, SalaoDatabase::class.java, NOME)
                .addMigrations(*Migracoes.TODAS)
                .build()
    }
}
