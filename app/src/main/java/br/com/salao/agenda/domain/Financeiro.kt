package br.com.salao.agenda.domain

import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.Parcela
import br.com.salao.agenda.data.PedidoResumo
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

/** Situação de uma parcela, calculada a partir dos pagamentos (nunca gravada, para não haver divergência). */
data class SituacaoParcela(
    val parcela: Parcela,
    val pagoCentavos: Long,
    val vencimento: LocalDate,
    val hoje: LocalDate,
) {
    val quitada: Boolean get() = pagoCentavos >= parcela.valorCentavos
    val faltando: Long get() = (parcela.valorCentavos - pagoCentavos).coerceAtLeast(0)
    val atrasada: Boolean get() = !quitada && vencimento.isBefore(hoje)
    val diasAtraso: Long get() = if (atrasada) java.time.temporal.ChronoUnit.DAYS.between(vencimento, hoje) else 0
}

data class ResumoMes(
    val mes: YearMonth,
    /** Soma dos pagamentos recebidos no mês (regime de caixa). */
    val recebido: Long,
    val porModalidade: List<Pair<String, Long>>,
    /** Recebido por dia do mês (índice 0 = dia 1). */
    val porDia: List<Long>,
    /** Atendimentos não cancelados com data no mês. */
    val atendimentos: Int,
    /** Valor dos atendimentos do mês (regime de competência). */
    val faturado: Long,
    /** Quanto dos atendimentos do mês ainda falta receber. */
    val emAbertoDoMes: Long,
) {
    val ticketMedio: Long get() = if (atendimentos == 0) 0 else faturado / atendimentos
}

object Financeiro {
    /** Divide [total] em [quantidade] parcelas; os centavos que sobram vão para a primeira. */
    fun dividir(total: Long, quantidade: Int): List<Long> {
        require(quantidade > 0)
        val base = total / quantidade
        val resto = total - base * quantidade
        return List(quantidade) { i -> if (i == 0) base + resto else base }
    }

    /**
     * Distribui o que foi pago depois do parcelamento entre as parcelas, em ordem.
     * [recebidoPedido] é o total já recebido no pedido.
     */
    fun situacoes(parcelas: List<Parcela>, recebidoPedido: Long, hoje: LocalDate): List<SituacaoParcela> {
        if (parcelas.isEmpty()) return emptyList()
        var disponivel = (recebidoPedido - parcelas.first().recebidoAntes).coerceAtLeast(0)
        return parcelas.sortedBy { it.numero }.map { p ->
            val pago = minOf(disponivel, p.valorCentavos)
            disponivel -= pago
            SituacaoParcela(p, pago, LocalDate.parse(p.vencimento), hoje)
        }
    }

    /**
     * O parcelamento foi calculado com este pagamento? Soma os pagamentos na ordem em que foram lançados (id):
     * os que cabem em recebidoAntes são os anteriores ao parcelamento. Também vale quando, sem ele, o recebido
     * ficaria menor que a entrada do plano, o que a 0.5.2 podia deixar acontecer.
     */
    fun anteriorAoParcelamento(pagamento: Pagamento, pagamentosDoPedido: List<Pagamento>, parcelasDoPedido: List<Parcela>): Boolean {
        val recebidoAntes = parcelasDoPedido.firstOrNull()?.recebidoAntes ?: return false
        val ateEste = pagamentosDoPedido.filter { it.id <= pagamento.id }.sumOf { it.valorCentavos }
        val semEste = pagamentosDoPedido.sumOf { it.valorCentavos } - pagamento.valorCentavos
        return ateEste <= recebidoAntes || semEste < recebidoAntes
    }

    /** Parcelas vencidas e não pagas de todos os pedidos ativos, as mais antigas primeiro. */
    fun atrasadas(
        pedidos: List<PedidoResumo>,
        parcelas: List<Parcela>,
        hoje: LocalDate,
    ): List<Pair<PedidoResumo, SituacaoParcela>> {
        val porPedido = parcelas.groupBy { it.agendamentoId }
        return pedidos.filter { !it.cancelado }.flatMap { pedido ->
            situacoes(porPedido[pedido.id].orEmpty(), pedido.recebido, hoje)
                .filter { it.atrasada }
                .map { pedido to it }
        }.sortedBy { it.second.vencimento }
    }

    fun resumoDoMes(mes: YearMonth, pedidos: List<PedidoResumo>, pagamentos: List<Pagamento>): ResumoMes {
        val doMes = pagamentos.filter { YearMonth.from(LocalDate.parse(it.data)) == mes }
        val porDia = LongArray(mes.lengthOfMonth())
        doMes.forEach { porDia[LocalDate.parse(it.data).dayOfMonth - 1] += it.valorCentavos }
        val atendimentos = pedidos.filter { !it.cancelado && YearMonth.from(LocalDate.parse(it.data)) == mes }
        return ResumoMes(
            mes = mes,
            recebido = doMes.sumOf { it.valorCentavos },
            porModalidade = doMes.groupBy { it.modalidade }
                .map { (m, lista) -> m to lista.sumOf { it.valorCentavos } }
                .sortedByDescending { it.second },
            porDia = porDia.toList(),
            atendimentos = atendimentos.size,
            faturado = atendimentos.sumOf { it.valorCentavos },
            emAbertoDoMes = atendimentos.sumOf { it.saldo },
        )
    }

    /** Porcentagens inteiras que somam 100: os pontos perdidos no corte vão para as maiores sobras. */
    fun porcentagens(valores: List<Long>): List<Int> {
        // A soma e o produto por 100 podem ultrapassar Long mesmo com entradas válidas.
        val pesos = valores.map { it.toBigInteger() }
        val total = pesos.fold(BigInteger.ZERO, BigInteger::add)
        if (total.signum() <= 0) return valores.map { 0 }
        val partes = pesos.map { (it * 100.toBigInteger()).divideAndRemainder(total) }
        val cortadas = partes.map { it[0].toInt() }.toMutableList()
        partes.indices.sortedByDescending { partes[it][1] }
            .take(100 - cortadas.sum()).forEach { cortadas[it]++ }
        return cortadas
    }

    /** Recebido em cada um dos últimos [meses] meses, terminando em [ate]. */
    fun recebidoPorMes(pagamentos: List<Pagamento>, ate: YearMonth, meses: Int = 6): List<Pair<YearMonth, Long>> {
        val somas = pagamentos.groupBy { YearMonth.from(LocalDate.parse(it.data)) }
            .mapValues { (_, l) -> l.sumOf { it.valorCentavos } }
        return (meses - 1 downTo 0).map { ate.minusMonths(it.toLong()) }.map { it to (somas[it] ?: 0L) }
    }
}
