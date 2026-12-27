package br.com.salao.agenda.backup

import br.com.salao.agenda.data.DadosBackup
import br.com.salao.agenda.data.StatusAgendamento
import br.com.salao.agenda.domain.RegraNegocioException

/** Confere vínculos e saldos antes de entrar na transação que substitui a agenda. */
internal fun DadosBackup.validarIntegridade() {
    val idsClientes = clientes.map { it.id }.toSet()
    val idsServicos = servicos.map { it.id }.toSet()
    val pedidos = agendamentos.associateBy { it.id }
    if (idsClientes.size != clientes.size || idsServicos.size != servicos.size ||
        pedidos.size != agendamentos.size || pagamentos.distinctBy { it.id }.size != pagamentos.size ||
        parcelas.distinctBy { it.id }.size != parcelas.size || pagamentos.distinctBy { it.chave }.size != pagamentos.size
    ) throw RegraNegocioException("O backup contém identificadores repetidos.")

    var total = 0L
    for (pedido in agendamentos) {
        // O relatório acumula valores em centavos em Long.
        if (pedido.valorCentavos > Long.MAX_VALUE - total) {
            throw RegraNegocioException("Agendamentos: total acima do limite em centavos.")
        }
        total += pedido.valorCentavos
        if (pedido.clienteId !in idsClientes || (pedido.servicoId != null && pedido.servicoId !in idsServicos)) {
            throw RegraNegocioException("Agendamentos: cliente ou serviço ausente no pedido ${pedido.id}.")
        }
    }

    // Cancelar mantém pagamentos históricos. Só as parcelas devem ser removidas.
    val recebidos = mutableMapOf<Long, Long>()
    for (pagamento in pagamentos) {
        val id = pagamento.agendamentoId
        val pedido = pedidos[id] ?: throw RegraNegocioException("Pagamentos: pedido $id ausente.")
        val recebido = recebidos[id] ?: 0L
        if (pagamento.valorCentavos > pedido.valorCentavos - recebido) {
            throw RegraNegocioException("Pagamentos: total acima do valor do pedido $id.")
        }
        recebidos[id] = recebido + pagamento.valorCentavos
    }

    val pagamentosPorPedido = pagamentos.groupBy { it.agendamentoId }
    for ((id, plano) in parcelas.groupBy { it.agendamentoId }) {
        val pedido = pedidos[id] ?: throw RegraNegocioException("Parcelas: pedido $id ausente.")
        val entrada = plano.first().recebidoAntes
        fun invalido(): Nothing = throw RegraNegocioException("Parcelas: confira o plano do pedido $id.")
        if (pedido.status == StatusAgendamento.CANCELADO || entrada > (recebidos[id] ?: 0L)) invalido()
        // O estorno depende de a entrada corresponder a pagamentos inteiros em ordem de lançamento.
        var acumulado = 0L
        for (pagamento in pagamentosPorPedido[id].orEmpty().sortedBy { it.id }) {
            if (acumulado >= entrada) break
            acumulado += pagamento.valorCentavos
        }
        if (acumulado != entrada) invalido()
        var saldo = pedido.valorCentavos - entrada
        plano.sortedBy { it.numero }.forEachIndexed { indice, parcela ->
            if (parcela.numero != indice + 1 || parcela.recebidoAntes != entrada || parcela.valorCentavos > saldo) invalido()
            saldo -= parcela.valorCentavos
        }
        if (saldo != 0L) invalido()
    }
}
