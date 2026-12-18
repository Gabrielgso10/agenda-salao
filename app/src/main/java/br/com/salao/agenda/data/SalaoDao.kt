package br.com.salao.agenda.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SalaoDao {
    @Query("SELECT * FROM clientes ORDER BY nome COLLATE NOCASE")
    fun clientes(): Flow<List<Cliente>>

    @Query("SELECT * FROM clientes WHERE id = :id")
    suspend fun cliente(id: Long): Cliente?

    @Insert
    suspend fun inserirCliente(cliente: Cliente): Long

    @Query("DELETE FROM clientes WHERE id = :id")
    suspend fun apagarCliente(id: Long)

    @Query("SELECT COUNT(*) FROM agendamentos WHERE clienteId = :clienteId")
    suspend fun qtdPedidosDoCliente(clienteId: Long): Int

    @Insert
    suspend fun inserirAgendamento(agendamento: Agendamento): Long

    @Query("SELECT * FROM agendamentos WHERE data = :data AND status = 'ATIVO'")
    suspend fun agendamentosAtivosNoDia(data: String): List<Agendamento>

    @Query("SELECT valorCentavos FROM agendamentos WHERE id = :id")
    suspend fun valorDoPedido(id: Long): Long?

    @Query("DELETE FROM agendamentos WHERE id = :id")
    suspend fun apagarAgendamento(id: Long)

    @Insert
    suspend fun inserirPagamento(pagamento: Pagamento): Long

    @Query("SELECT COALESCE(SUM(valorCentavos), 0) FROM pagamentos WHERE agendamentoId = :id")
    suspend fun recebidoDoPedido(id: Long): Long

    @Query("SELECT COUNT(*) FROM pagamentos WHERE agendamentoId = :id")
    suspend fun qtdPagamentos(id: Long): Int

    @Query(
        """
        SELECT a.id, a.clienteId, c.nome, a.servico, a.data, a.hora, a.duracaoMin, a.valorCentavos,
               COALESCE(SUM(p.valorCentavos), 0) AS recebido, a.status
        FROM agendamentos a
        JOIN clientes c ON c.id = a.clienteId
        LEFT JOIN pagamentos p ON p.agendamentoId = a.id
        GROUP BY a.id
        ORDER BY a.data DESC, a.hora
        """
    )
    fun pedidos(): Flow<List<PedidoResumo>>
}
