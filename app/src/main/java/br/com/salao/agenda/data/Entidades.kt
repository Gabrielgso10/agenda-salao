package br.com.salao.agenda.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "clientes")
data class Cliente(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val telefone: String = "",
    val observacoes: String = "",
    val cor: String = "#DCD1F0",
    val cadastradoEm: String,
)

@Entity(tableName = "servicos")
data class Servico(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val duracaoMin: Int,
    val valorCentavos: Long,
)

@Entity(
    tableName = "agendamentos",
    foreignKeys = [ForeignKey(
        entity = Cliente::class,
        parentColumns = ["id"],
        childColumns = ["clienteId"],
        onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index("clienteId"), Index("data")],
)
data class Agendamento(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clienteId: Long,
    val servico: String,
    /** ISO-8601, ex.: 2026-12-18 */
    val data: String,
    /** HH:mm */
    val hora: String,
    val duracaoMin: Int = 60,
    val valorCentavos: Long,
    val observacoes: String = "",
    val status: String = StatusAgendamento.ATIVO,
)

object StatusAgendamento {
    const val ATIVO = "ATIVO"
    const val CANCELADO = "CANCELADO"
}

@Entity(
    tableName = "pagamentos",
    foreignKeys = [ForeignKey(
        entity = Agendamento::class,
        parentColumns = ["id"],
        childColumns = ["agendamentoId"],
        onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index("agendamentoId"), Index(value = ["chave"], unique = true)],
)
data class Pagamento(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agendamentoId: Long,
    val valorCentavos: Long,
    val modalidade: String,
    val data: String,
    /** Identificador único para evitar pagamento duplicado em sincronizações futuras. */
    val chave: String,
)

@Entity(
    tableName = "cobrancas",
    foreignKeys = [ForeignKey(
        entity = Agendamento::class,
        parentColumns = ["id"],
        childColumns = ["agendamentoId"],
        onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index(value = ["agendamentoId"], unique = true)],
)
data class Cobranca(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agendamentoId: Long,
    val saldoCentavos: Long,
    val previsao: String? = null,
    val status: String = "PENDENTE",
)

/** Visão de um agendamento com o total já recebido. */
data class PedidoResumo(
    val id: Long,
    val clienteId: Long,
    val nome: String,
    val servico: String,
    val data: String,
    val hora: String,
    val duracaoMin: Int,
    val valorCentavos: Long,
    val recebido: Long,
    val status: String,
) {
    val saldo: Long get() = (valorCentavos - recebido).coerceAtLeast(0)
    val quitado: Boolean get() = saldo == 0L
    val codigo: String get() = "PED-" + id.toString().padStart(3, '0')
}
