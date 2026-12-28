package br.com.salao.agenda.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import br.com.salao.agenda.domain.Dinheiro

@Entity(tableName = "clientes")
data class Cliente(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val telefone: String = "",
    val observacoes: String = "",
    val cor: String = "#DCD1F0",
    val cadastradoEm: String,
    /** Arquivo da foto. Null: nunca teve, pode vir dos contatos. Vazio: foi removida e não deve voltar sozinha. */
    val foto: String? = null,
)

@Entity(tableName = "servicos")
data class Servico(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val duracaoMin: Int,
    val valorCentavos: Long,
    /** Serviço removido do catálogo continua existindo para o histórico, só não aparece mais na lista. */
    @ColumnInfo(defaultValue = "1") val ativo: Boolean = true,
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
    /** Serviço do catálogo usado como base (opcional; o nome e o valor ficam gravados no próprio agendamento). */
    val servicoId: Long? = null,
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

/**
 * Parcela de um pedido. As parcelas dividem o saldo que existia quando o parcelamento foi feito
 * ([recebidoAntes] guarda quanto já tinha sido pago). Pagamentos posteriores quitam as parcelas em ordem.
 */
@Entity(
    tableName = "parcelas",
    foreignKeys = [ForeignKey(
        entity = Agendamento::class,
        parentColumns = ["id"],
        childColumns = ["agendamentoId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["agendamentoId", "numero"], unique = true), Index("vencimento")],
)
data class Parcela(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agendamentoId: Long,
    val numero: Int,
    val valorCentavos: Long,
    /** ISO-8601 */
    val vencimento: String,
    val recebidoAntes: Long,
)

/** Visão de um agendamento com o total já recebido. */
data class PedidoResumo(
    val id: Long,
    val clienteId: Long,
    val nome: String,
    val telefone: String,
    val servicoId: Long?,
    val servico: String,
    val data: String,
    val hora: String,
    val duracaoMin: Int,
    val valorCentavos: Long,
    val recebido: Long,
    val status: String,
    /** Anotação deste atendimento. */
    val observacoes: String = "",
    /** Anotação da ficha da cliente, válida para todos os atendimentos. */
    val observacoesCliente: String = "",
) {
    val cancelado: Boolean get() = status == StatusAgendamento.CANCELADO
    /** Agendamento cancelado não tem mais nada a receber. */
    val saldo: Long get() = if (cancelado) 0 else (valorCentavos - recebido).coerceAtLeast(0)
    val quitado: Boolean get() = saldo == 0L
    val situacao: String get() = when {
        cancelado -> "CANCELADO"
        quitado -> "PAGO"
        else -> "A RECEBER ${Dinheiro.formatar(saldo)}"
    }
    val codigo: String get() = "PED-" + id.toString().padStart(3, '0')
}
