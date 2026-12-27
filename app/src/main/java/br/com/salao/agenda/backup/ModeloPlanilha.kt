package br.com.salao.agenda.backup

import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.DadosBackup
import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.Parcela
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.data.StatusAgendamento
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.RegraNegocioException
import java.time.LocalDate
import java.time.LocalTime

typealias Linha = List<Any?>

/**
 * Converte os dados do app em abas de planilha e de volta.
 * Cada aba tem um cabeçalho; colunas marcadas como "(R$)" são só para leitura humana e são ignoradas ao restaurar.
 */
object ModeloPlanilha {
    const val ABA_INFO = "Info"
    const val ABA_CLIENTES = "Clientes"
    const val ABA_SERVICOS = "Servicos"
    const val ABA_AGENDAMENTOS = "Agendamentos"
    const val ABA_PAGAMENTOS = "Pagamentos"
    const val ABA_PARCELAS = "Parcelas"
    val ABAS = listOf(ABA_INFO, ABA_CLIENTES, ABA_SERVICOS, ABA_AGENDAMENTOS, ABA_PAGAMENTOS, ABA_PARCELAS)

    /** Versão do formato da planilha. Sobe quando colunas mudarem. */
    const val VERSAO_FORMATO = 1

    private val CAB_CLIENTES = listOf("id", "nome", "telefone", "observacoes", "cor", "cadastradoEm")
    private val CAB_SERVICOS = listOf("id", "nome", "duracaoMin", "valorCentavos", "ativo", "valor (R$)")
    private val CAB_AGENDAMENTOS = listOf(
        "id", "clienteId", "servico", "data", "hora", "duracaoMin", "valorCentavos", "observacoes", "status", "servicoId", "valor (R$)",
    )
    private val CAB_PAGAMENTOS = listOf("id", "agendamentoId", "valorCentavos", "modalidade", "data", "chave", "valor (R$)")
    private val CAB_PARCELAS = listOf("id", "agendamentoId", "numero", "valorCentavos", "vencimento", "recebidoAntes", "valor (R$)")

    fun paraAbas(d: DadosBackup, geradoEm: String, versaoApp: String): Map<String, List<Linha>> = mapOf(
        ABA_INFO to listOf(
            listOf("chave", "valor"),
            listOf("formato", VERSAO_FORMATO),
            listOf("geradoEm", geradoEm),
            listOf("versaoApp", versaoApp),
            listOf("aviso", "Backup do app Agenda do Salão. Não edite à mão: a restauração confere cada coluna."),
        ),
        ABA_CLIENTES to listOf(CAB_CLIENTES) + d.clientes.map {
            listOf(it.id, it.nome, it.telefone, it.observacoes, it.cor, it.cadastradoEm)
        },
        ABA_SERVICOS to listOf(CAB_SERVICOS) + d.servicos.map {
            listOf(it.id, it.nome, it.duracaoMin, it.valorCentavos, if (it.ativo) 1 else 0, Dinheiro.formatar(it.valorCentavos))
        },
        ABA_AGENDAMENTOS to listOf(CAB_AGENDAMENTOS) + d.agendamentos.map {
            listOf(
                it.id, it.clienteId, it.servico, it.data, it.hora, it.duracaoMin, it.valorCentavos, it.observacoes, it.status,
                it.servicoId ?: "", Dinheiro.formatar(it.valorCentavos),
            )
        },
        ABA_PAGAMENTOS to listOf(CAB_PAGAMENTOS) + d.pagamentos.map {
            listOf(it.id, it.agendamentoId, it.valorCentavos, it.modalidade, it.data, it.chave, Dinheiro.formatar(it.valorCentavos))
        },
        ABA_PARCELAS to listOf(CAB_PARCELAS) + d.parcelas.map {
            listOf(it.id, it.agendamentoId, it.numero, it.valorCentavos, it.vencimento, it.recebidoAntes, Dinheiro.formatar(it.valorCentavos))
        },
    )

    fun dasAbas(abas: Map<String, List<Linha>>): DadosBackup {
        val info = abas[ABA_INFO].orEmpty().drop(1).associate { texto(it, 0) to it.getOrNull(1) }
        val formato = info["formato"]?.let(::numero)
            ?: throw RegraNegocioException("A planilha não parece ser um backup do app.")
        if (!formato.isFinite() || formato < 1 || formato % 1.0 != 0.0) {
            throw RegraNegocioException("Versão de backup inválida.")
        }
        if (formato > VERSAO_FORMATO) throw RegraNegocioException("Este backup é de uma versão mais nova do app. Atualize o app primeiro.")

        return DadosBackup(
            clientes = linhas(abas, ABA_CLIENTES, CAB_CLIENTES) { l ->
                Cliente(longo(l, 0), texto(l, 1), texto(l, 2), texto(l, 3), texto(l, 4), texto(l, 5))
            },
            servicos = linhas(abas, ABA_SERVICOS, CAB_SERVICOS) { l ->
                Servico(longo(l, 0), texto(l, 1), longo(l, 2).toInt(), longo(l, 3), longo(l, 4) != 0L)
            },
            agendamentos = linhas(abas, ABA_AGENDAMENTOS, CAB_AGENDAMENTOS) { l ->
                Agendamento(
                    id = longo(l, 0), clienteId = longo(l, 1), servico = texto(l, 2), data = data(l, 3), hora = hora(l, 4),
                    duracaoMin = longo(l, 5).toInt(), valorCentavos = longo(l, 6), observacoes = texto(l, 7), status = status(l, 8),
                    servicoId = longoOuNulo(l, 9),
                )
            },
            pagamentos = linhas(abas, ABA_PAGAMENTOS, CAB_PAGAMENTOS) { l ->
                Pagamento(longo(l, 0), longo(l, 1), longo(l, 2), texto(l, 3), data(l, 4), texto(l, 5))
            },
            parcelas = linhas(abas, ABA_PARCELAS, CAB_PARCELAS) { l ->
                Parcela(longo(l, 0), longo(l, 1), longo(l, 2).toInt(), longo(l, 3), data(l, 4), longo(l, 5))
            },
        )
    }

    private fun <T> linhas(abas: Map<String, List<Linha>>, aba: String, cabecalho: List<String>, ler: (Linha) -> T): List<T> {
        val todas = abas[aba] ?: throw RegraNegocioException("A aba $aba não foi encontrada no backup.")
        val cab = todas.firstOrNull()?.map { it?.toString() }
        if (cab == null || cab.take(cabecalho.size) != cabecalho) {
            throw RegraNegocioException("As colunas da aba $aba foram alteradas. Restauração cancelada para não corromper os dados.")
        }
        return todas.drop(1).filter { linha -> linha.any { it != null && it.toString().isNotBlank() } }.mapIndexed { i, l ->
            try {
                ler(l)
            } catch (e: RegraNegocioException) {
                throw RegraNegocioException("Aba $aba, linha ${i + 2}: ${e.message}")
            }
        }
    }

    private fun texto(l: Linha, i: Int): String = l.getOrNull(i)?.let { v ->
        if (v is Number) numero(v)?.let { n -> if (n == Math.floor(n)) n.toLong().toString() else v.toString() } ?: v.toString()
        else v.toString()
    } ?: ""

    private fun numero(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    private fun longo(l: Linha, i: Int): Long {
        val n = numero(l.getOrNull(i)) ?: throw RegraNegocioException("valor numérico inválido na coluna ${i + 1}.")
        if (n != Math.floor(n)) throw RegraNegocioException("valor com casas decimais na coluna ${i + 1}.")
        return n.toLong()
    }

    /** As telas fazem LocalDate.parse direto; uma data fora do padrão fecharia o app depois da restauração. */
    private fun data(l: Linha, i: Int): String = texto(l, i).also {
        if (runCatching { LocalDate.parse(it) }.isFailure) throw RegraNegocioException("data inválida na coluna ${i + 1}.")
    }

    private fun hora(l: Linha, i: Int): String = texto(l, i).also {
        if (runCatching { LocalTime.parse(it) }.isFailure) throw RegraNegocioException("horário inválido na coluna ${i + 1}.")
    }

    private fun status(l: Linha, i: Int): String = texto(l, i).also {
        if (it != StatusAgendamento.ATIVO && it != StatusAgendamento.CANCELADO) {
            throw RegraNegocioException("situação inválida na coluna ${i + 1}.")
        }
    }

    private fun longoOuNulo(l: Linha, i: Int): Long? {
        val v = l.getOrNull(i)
        return if (v == null || v.toString().isBlank()) null else longo(l, i)
    }
}
