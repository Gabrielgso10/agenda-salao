package br.com.salao.agenda

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "clientes")
data class Cliente(@PrimaryKey(autoGenerate = true) val id: Long = 0, val nome: String, val telefone: String = "", val observacoes: String = "", val cor: String = "#DCD1F0", val cadastradoEm: String = java.time.LocalDate.now().toString())
@Entity(tableName = "servicos")
data class Servico(@PrimaryKey(autoGenerate = true) val id: Long = 0, val nome: String, val duracaoMin: Int, val valorCentavos: Long)
@Entity(tableName = "agendamentos", foreignKeys = [ForeignKey(entity = Cliente::class, parentColumns = ["id"], childColumns = ["clienteId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("clienteId"),Index("data")])
data class Agendamento(@PrimaryKey(autoGenerate = true) val id: Long = 0, val clienteId: Long, val servico: String, val data: String, val hora: String, val duracaoMin: Int = 60, val valorCentavos: Long, val observacoes: String = "", val status: String = "ATIVO")
@Entity(tableName = "pagamentos", foreignKeys = [ForeignKey(entity = Agendamento::class, parentColumns = ["id"], childColumns = ["agendamentoId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("agendamentoId"),Index(value = ["chave"], unique = true)])
data class Pagamento(@PrimaryKey(autoGenerate = true) val id: Long = 0, val agendamentoId: Long, val valorCentavos: Long, val modalidade: String, val data: String, val chave: String)
@Entity(tableName = "cobrancas", foreignKeys = [ForeignKey(entity = Agendamento::class, parentColumns = ["id"], childColumns = ["agendamentoId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value = ["agendamentoId"], unique = true)])
data class Cobranca(@PrimaryKey(autoGenerate = true) val id: Long = 0, val agendamentoId: Long, val saldoCentavos: Long, val previsao: String? = null, val status: String = "PENDENTE")

data class PedidoResumo(val id: Long, val clienteId: Long, val nome: String, val servico: String, val data: String, val hora: String, val valorCentavos: Long, val recebido: Long, val status: String) { val saldo get() = (valorCentavos - recebido).coerceAtLeast(0) }
@Dao interface SalaoDao {
    @Query("SELECT * FROM clientes ORDER BY nome COLLATE NOCASE") fun clientes(): Flow<List<Cliente>>
    @Query("SELECT COUNT(*) FROM agendamentos WHERE clienteId=:id") suspend fun pedidosDoCliente(id: Long): Int
    @Query("DELETE FROM clientes WHERE id=:id") suspend fun apagarCliente(id: Long)
    @Transaction suspend fun excluirClienteSemPedidos(id: Long) { require(pedidosDoCliente(id)==0) { "Cliente possui pedidos. Exclua os agendamentos sem pagamentos primeiro; pedidos pagos devem ser preservados." }; apagarCliente(id) }
    @Insert suspend fun inserirCliente(c: Cliente): Long
    @Insert suspend fun inserirAgendamento(a: Agendamento): Long
    @Insert suspend fun inserirPagamento(p: Pagamento): Long
    @Query("SELECT a.id,a.clienteId,c.nome,a.servico,a.data,a.hora,a.valorCentavos,COALESCE(SUM(p.valorCentavos),0) AS recebido,a.status FROM agendamentos a JOIN clientes c ON c.id=a.clienteId LEFT JOIN pagamentos p ON p.agendamentoId=a.id GROUP BY a.id ORDER BY a.data DESC,a.hora") fun pedidos(): Flow<List<PedidoResumo>>
    @Query("SELECT COALESCE(SUM(valorCentavos),0) FROM pagamentos WHERE agendamentoId=:id") suspend fun recebido(id: Long): Long
    @Query("SELECT valorCentavos FROM agendamentos WHERE id=:id") suspend fun valor(id: Long): Long?
    @Query("SELECT COUNT(*) FROM pagamentos WHERE agendamentoId=:id") suspend fun qtdPagamentos(id: Long): Int
    @Query("DELETE FROM agendamentos WHERE id=:id") suspend fun apagar(id: Long)
    @Query("SELECT COUNT(*) FROM agendamentos WHERE data=:data AND hora=:hora AND status='ATIVO'") suspend fun ocupado(data: String,hora: String): Int
    @Transaction suspend fun pagar(id: Long, centavos: Long, metodo: String, data: String) {
        require(centavos > 0)
        val total = valor(id) ?: error("Pedido inexistente")
        require(recebido(id) + centavos <= total) { "Valor maior que o saldo" }
        inserirPagamento(Pagamento(agendamentoId=id, valorCentavos=centavos, modalidade=metodo, data=data, chave=java.util.UUID.randomUUID().toString()))
    }
    @Transaction suspend fun excluirSemPagamento(id: Long) { require(qtdPagamentos(id)==0) { "Há pagamentos vinculados" }; apagar(id) }
}
@Database(entities = [Cliente::class,Servico::class,Agendamento::class,Pagamento::class,Cobranca::class], version = 1, exportSchema = true)
abstract class SalaoDatabase: RoomDatabase() {
    abstract fun dao(): SalaoDao
    companion object { @Volatile private var instance: SalaoDatabase? = null
        fun get(context: Context): SalaoDatabase = instance ?: synchronized(this) { instance ?: Room.databaseBuilder(context.applicationContext,SalaoDatabase::class.java,"salao.db").build().also { instance=it } }
    }
}
