package br.com.salao.agenda.data

import androidx.room.withTransaction
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.RegraNegocioException
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Único ponto de acesso aos dados. Todas as regras de negócio ficam aqui, não na tela. */
class SalaoRepository(
    private val db: SalaoDatabase,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val dao = db.dao()

    val clientes: Flow<List<Cliente>> = dao.clientes()
    val pedidos: Flow<List<PedidoResumo>> = dao.pedidos()

    private fun hoje(): String = LocalDate.now(clock).toString()

    suspend fun cadastrarCliente(nome: String, telefone: String): Long {
        val nomeLimpo = nome.trim().replace(Regex("\\s+"), " ")
        if (nomeLimpo.length < 2) throw RegraNegocioException("Informe o nome da cliente.")
        val digitos = telefone.filter(Char::isDigit)
        if (telefone.isNotBlank() && digitos.length !in 10..13) {
            throw RegraNegocioException("Telefone inválido. Use DDD + número, ex.: (11) 98765-4321.")
        }
        return dao.inserirCliente(Cliente(nome = nomeLimpo, telefone = telefone.trim(), cadastradoEm = hoje()))
    }

    suspend fun excluirCliente(id: Long) = db.withTransaction {
        if (dao.qtdPedidosDoCliente(id) > 0) {
            throw RegraNegocioException(
                "Esta cliente tem pedidos. Exclua antes os agendamentos sem pagamento; pedidos pagos ficam guardados."
            )
        }
        dao.apagarCliente(id)
    }

    suspend fun agendar(
        clienteId: Long,
        servico: String,
        data: String,
        hora: String,
        duracaoMin: Int,
        valorCentavos: Long,
    ): Long = db.withTransaction {
        if (dao.cliente(clienteId) == null) throw RegraNegocioException("Escolha a cliente.")
        if (servico.isBlank()) throw RegraNegocioException("Informe o serviço.")
        if (valorCentavos <= 0) throw RegraNegocioException("Informe um valor maior que zero.")
        if (duracaoMin !in 5..720) throw RegraNegocioException("Duração deve ficar entre 5 minutos e 12 horas.")
        try {
            LocalDate.parse(data)
        } catch (e: DateTimeParseException) {
            throw RegraNegocioException("Data inválida.")
        }
        val inicio = Horarios.minutosDoDia(hora)
        if (inicio + duracaoMin > 24 * 60) throw RegraNegocioException("O atendimento passaria da meia-noite.")

        val conflito = dao.agendamentosAtivosNoDia(data).firstOrNull {
            Horarios.sobrepoe(inicio, duracaoMin, Horarios.minutosDoDia(it.hora), it.duracaoMin)
        }
        if (conflito != null) {
            throw RegraNegocioException("Já existe um atendimento às ${conflito.hora} (${conflito.duracaoMin} min) nesse horário.")
        }
        dao.inserirAgendamento(
            Agendamento(
                clienteId = clienteId,
                servico = servico.trim(),
                data = data,
                hora = hora,
                duracaoMin = duracaoMin,
                valorCentavos = valorCentavos,
            )
        )
    }

    suspend fun registrarPagamento(pedidoId: Long, centavos: Long, modalidade: String): Long = db.withTransaction {
        if (centavos <= 0) throw RegraNegocioException("Informe um valor maior que zero.")
        val total = dao.valorDoPedido(pedidoId) ?: throw RegraNegocioException("Pedido não encontrado.")
        val saldo = total - dao.recebidoDoPedido(pedidoId)
        if (centavos > saldo) throw RegraNegocioException("O valor é maior que o saldo a receber.")
        dao.inserirPagamento(
            Pagamento(
                agendamentoId = pedidoId,
                valorCentavos = centavos,
                modalidade = modalidade,
                data = hoje(),
                chave = UUID.randomUUID().toString(),
            )
        )
    }

    suspend fun excluirPedido(id: Long) = db.withTransaction {
        if (dao.qtdPagamentos(id) > 0) {
            throw RegraNegocioException("Este pedido tem pagamentos registrados e não pode ser excluído.")
        }
        dao.apagarAgendamento(id)
    }
}
