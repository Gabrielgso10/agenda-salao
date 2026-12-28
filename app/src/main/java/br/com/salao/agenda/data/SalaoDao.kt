package br.com.salao.agenda.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SalaoDao {
    // Clientes
    @Query("SELECT * FROM clientes ORDER BY nome COLLATE NOCASE")
    fun clientes(): Flow<List<Cliente>>

    @Query("SELECT MIN(cadastradoEm) FROM clientes")
    suspend fun cadastroMaisAntigo(): String?

    @Query("SELECT * FROM clientes WHERE id = :id")
    suspend fun cliente(id: Long): Cliente?

    @Insert
    suspend fun inserirCliente(cliente: Cliente): Long

    @Update
    suspend fun atualizarCliente(cliente: Cliente)

    /**
     * Só preenche se a cliente ainda for a mesma e estiver sem foto; senão devolve 0. Copiar a imagem demora, e nesse
     * tempo uma restauração pode dar o mesmo id a outra pessoa.
     */
    @Query("UPDATE clientes SET foto = :foto WHERE id = :id AND nome = :nome AND telefone = :telefone AND foto IS NULL")
    suspend fun completarFoto(id: Long, nome: String, telefone: String, foto: String): Int

    @Query("DELETE FROM clientes WHERE id = :id")
    suspend fun apagarCliente(id: Long)

    @Query("SELECT COUNT(*) FROM agendamentos WHERE clienteId = :clienteId")
    suspend fun qtdPedidosDoCliente(clienteId: Long): Int

    // Serviços
    @Query("SELECT * FROM servicos WHERE ativo = 1 ORDER BY nome COLLATE NOCASE")
    fun servicos(): Flow<List<Servico>>

    @Query("SELECT * FROM servicos WHERE id = :id")
    suspend fun servico(id: Long): Servico?

    @Query("SELECT COUNT(*) FROM servicos WHERE ativo = 1 AND nome = :nome COLLATE NOCASE AND id != :ignorarId")
    suspend fun qtdServicosComNome(nome: String, ignorarId: Long): Int

    @Insert
    suspend fun inserirServico(servico: Servico): Long

    @Update
    suspend fun atualizarServico(servico: Servico)

    // Agendamentos
    @Insert
    suspend fun inserirAgendamento(agendamento: Agendamento): Long

    @Update
    suspend fun atualizarAgendamento(agendamento: Agendamento)

    @Query("SELECT * FROM agendamentos WHERE id = :id")
    suspend fun agendamento(id: Long): Agendamento?

    @Query("SELECT * FROM agendamentos WHERE data = :data AND status = 'ATIVO'")
    suspend fun agendamentosAtivosNoDia(data: String): List<Agendamento>

    @Query("SELECT * FROM agendamentos WHERE data >= :data AND status = 'ATIVO'")
    suspend fun agendamentosAtivosDesde(data: String): List<Agendamento>

    @Query("DELETE FROM agendamentos WHERE id = :id")
    suspend fun apagarAgendamento(id: Long)

    // Pagamentos
    @Insert
    suspend fun inserirPagamento(pagamento: Pagamento): Long

    @Query("SELECT * FROM pagamentos WHERE id = :id")
    suspend fun pagamento(id: Long): Pagamento?

    @Query("DELETE FROM pagamentos WHERE id = :id")
    suspend fun apagarPagamento(id: Long)

    @Query("SELECT * FROM pagamentos WHERE agendamentoId = :agendamentoId ORDER BY id")
    suspend fun pagamentosDoPedido(agendamentoId: Long): List<Pagamento>

    @Query("SELECT * FROM parcelas WHERE agendamentoId = :agendamentoId ORDER BY numero")
    suspend fun parcelasDoPedido(agendamentoId: Long): List<Parcela>

    @Query("SELECT COALESCE(SUM(valorCentavos), 0) FROM pagamentos WHERE agendamentoId = :id")
    suspend fun recebidoDoPedido(id: Long): Long

    @Query("SELECT COUNT(*) FROM pagamentos WHERE agendamentoId = :id")
    suspend fun qtdPagamentos(id: Long): Int

    @Query(
        """
        SELECT a.id, a.clienteId, c.nome, c.telefone, a.servicoId, a.servico, a.data, a.hora, a.duracaoMin,
               a.valorCentavos, COALESCE(SUM(p.valorCentavos), 0) AS recebido, a.status,
               a.observacoes, c.observacoes AS observacoesCliente
        FROM agendamentos a
        JOIN clientes c ON c.id = a.clienteId
        LEFT JOIN pagamentos p ON p.agendamentoId = a.id
        GROUP BY a.id
        ORDER BY a.data DESC, a.hora
        """
    )
    fun pedidos(): Flow<List<PedidoResumo>>

    @Query("SELECT * FROM pagamentos ORDER BY data DESC, id DESC")
    fun pagamentos(): Flow<List<Pagamento>>

    // Parcelas
    @Query("SELECT * FROM parcelas ORDER BY agendamentoId, numero")
    fun parcelas(): Flow<List<Parcela>>

    @Query("SELECT * FROM parcelas ORDER BY agendamentoId, numero")
    suspend fun todasParcelas(): List<Parcela>

    @Insert
    suspend fun inserirParcelas(parcelas: List<Parcela>)

    @Query("DELETE FROM parcelas WHERE agendamentoId = :agendamentoId")
    suspend fun apagarParcelas(agendamentoId: Long)

    @Query("SELECT COUNT(*) FROM parcelas WHERE agendamentoId = :agendamentoId")
    suspend fun qtdParcelas(agendamentoId: Long): Int

    @Query(
        """
        SELECT a.id, a.clienteId, c.nome, c.telefone, a.servicoId, a.servico, a.data, a.hora, a.duracaoMin,
               a.valorCentavos, COALESCE(SUM(p.valorCentavos), 0) AS recebido, a.status,
               a.observacoes, c.observacoes AS observacoesCliente
        FROM agendamentos a
        JOIN clientes c ON c.id = a.clienteId
        LEFT JOIN pagamentos p ON p.agendamentoId = a.id
        GROUP BY a.id
        """
    )
    suspend fun todosPedidos(): List<PedidoResumo>

    // Backup: leitura completa e substituição de tudo
    @Query("SELECT * FROM clientes ORDER BY id") suspend fun todosClientes(): List<Cliente>
    @Query("SELECT * FROM servicos ORDER BY id") suspend fun todosServicos(): List<Servico>
    @Query("SELECT * FROM agendamentos ORDER BY id") suspend fun todosAgendamentos(): List<Agendamento>
    @Query("SELECT * FROM pagamentos ORDER BY id") suspend fun todosPagamentos(): List<Pagamento>

    @Query("DELETE FROM parcelas") suspend fun apagarTodasParcelas()
    @Query("DELETE FROM cobrancas") suspend fun apagarTodasCobrancas()
    @Query("DELETE FROM pagamentos") suspend fun apagarTodosPagamentos()
    @Query("DELETE FROM agendamentos") suspend fun apagarTodosAgendamentos()
    @Query("DELETE FROM servicos") suspend fun apagarTodosServicos()
    @Query("DELETE FROM clientes") suspend fun apagarTodosClientes()

    @Insert suspend fun inserirClientes(lista: List<Cliente>)
    @Insert suspend fun inserirServicos(lista: List<Servico>)
    @Insert suspend fun inserirAgendamentos(lista: List<Agendamento>)
    @Insert suspend fun inserirPagamentos(lista: List<Pagamento>)
}
