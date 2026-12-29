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
import br.com.salao.agenda.preferencias.Ajustes
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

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

    fun paraAbas(d: DadosBackup, geradoEm: String, versaoApp: String, ajustes: Ajustes? = null): Map<String, List<Linha>> = mapOf(
        ABA_INFO to listOf(
            listOf("chave", "valor"),
            listOf("formato", VERSAO_FORMATO),
            listOf("geradoEm", geradoEm),
            listOf("versaoApp", versaoApp),
            listOf("aviso", "Backup do app Agenda do Salão. Não edite à mão: a restauração confere cada coluna."),
        ) + ajustes?.paraLinhas().orEmpty(),
        ABA_CLIENTES to listOf(CAB_CLIENTES) + d.clientes.map {
            linha(it.id, it.nome, it.telefone, it.observacoes, it.cor, it.cadastradoEm)
        },
        ABA_SERVICOS to listOf(CAB_SERVICOS) + d.servicos.map {
            linha(it.id, it.nome, it.duracaoMin, it.valorCentavos, if (it.ativo) 1 else 0, Dinheiro.formatar(it.valorCentavos))
        },
        ABA_AGENDAMENTOS to listOf(CAB_AGENDAMENTOS) + d.agendamentos.map {
            linha(
                it.id, it.clienteId, it.servico, it.data, it.hora, it.duracaoMin, it.valorCentavos, it.observacoes, it.status,
                it.servicoId ?: "", Dinheiro.formatar(it.valorCentavos),
            )
        },
        ABA_PAGAMENTOS to listOf(CAB_PAGAMENTOS) + d.pagamentos.map {
            linha(it.id, it.agendamentoId, it.valorCentavos, it.modalidade, it.data, it.chave, Dinheiro.formatar(it.valorCentavos))
        },
        ABA_PARCELAS to listOf(CAB_PARCELAS) + d.parcelas.map {
            linha(it.id, it.agendamentoId, it.numero, it.valorCentavos, it.vencimento, it.recebidoAntes, Dinheiro.formatar(it.valorCentavos))
        },
    )

    // O Sheets usa ponto flutuante. Guarde inteiros grandes como texto literal.
    private fun linha(vararg valores: Any?): Linha =
        valores.map { if (it is Long && it > MAX_EXATO) it.toString() else it }

    private const val MAX_ID = 1_000_000_000L
    private const val MAX_EXATO = 9_007_199_254_740_991L

    fun dasAbas(abas: Map<String, List<Linha>>): DadosBackup {
        val info = abas[ABA_INFO].orEmpty().drop(1).associate { texto(it, 0) to it.getOrNull(1) }
        val formato = inteiro(info["formato"])
            ?: throw RegraNegocioException("A planilha não parece ser um backup do app.")
        if (formato < 1) {
            throw RegraNegocioException("Versão de backup inválida.")
        }
        if (formato > VERSAO_FORMATO) throw RegraNegocioException("Este backup é de uma versão mais nova do app. Atualize o app primeiro.")

        return DadosBackup(
            clientes = linhas(abas, ABA_CLIENTES, CAB_CLIENTES) { l ->
                Cliente(id(l, 0), texto(l, 1), texto(l, 2), texto(l, 3), texto(l, 4), texto(l, 5))
            },
            servicos = linhas(abas, ABA_SERVICOS, CAB_SERVICOS) { l ->
                Servico(id(l, 0), texto(l, 1), duracao(l, 2), longo(l, 3), longo(l, 4, 0L..1L) == 1L)
            },
            agendamentos = linhas(abas, ABA_AGENDAMENTOS, CAB_AGENDAMENTOS) { l ->
                Agendamento(
                    id = id(l, 0), clienteId = id(l, 1), servico = texto(l, 2), data = data(l, 3), hora = hora(l, 4),
                    duracaoMin = duracao(l, 5), valorCentavos = longo(l, 6), observacoes = texto(l, 7), status = status(l, 8),
                    servicoId = longoOuNulo(l, 9),
                )
            },
            pagamentos = linhas(abas, ABA_PAGAMENTOS, CAB_PAGAMENTOS) { l ->
                Pagamento(id(l, 0), id(l, 1), longo(l, 2), texto(l, 3), data(l, 4), texto(l, 5))
            },
            parcelas = linhas(abas, ABA_PARCELAS, CAB_PARCELAS) { l ->
                Parcela(id(l, 0), id(l, 1), longo(l, 2, 1L..24L).toInt(), longo(l, 3), data(l, 4), longo(l, 5, 0L..Long.MAX_VALUE))
            },
        ).also { it.validarIntegridade() }
    }

    private fun <T> linhas(abas: Map<String, List<Linha>>, aba: String, cabecalho: List<String>, ler: (Linha) -> T): List<T> {
        val todas = abas[aba] ?: throw RegraNegocioException("A aba $aba não foi encontrada no backup.")
        val cab = todas.firstOrNull()?.map { it?.toString() }
        if (cab == null || cab.take(cabecalho.size) != cabecalho) {
            throw RegraNegocioException("As colunas da aba $aba foram alteradas. Restauração cancelada para não corromper os dados.")
        }
        return todas.drop(1).mapIndexedNotNull { i, l ->
            if (l.all { it == null || it.toString().isBlank() }) return@mapIndexedNotNull null
            try {
                ler(l)
            } catch (e: RegraNegocioException) {
                throw RegraNegocioException("Aba $aba, linha ${i + 2}: ${e.message}")
            }
        }
    }

    private fun texto(l: Linha, i: Int): String = l.getOrNull(i)?.let { v ->
        if (v is Number) inteiro(v)?.toString() ?: v.toString() else v.toString()
    } ?: ""

    private fun inteiro(v: Any?): Long? {
        if (v == null || v is Boolean) return null
        if (v is Double && (!v.isFinite() || kotlin.math.abs(v) > MAX_EXATO)) return null
        return try {
            v.toString().trim().toBigDecimalOrNull()?.longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun longo(l: Linha, i: Int, faixa: LongRange = 1L..Long.MAX_VALUE): Long =
        inteiro(l.getOrNull(i))?.takeIf { it in faixa }
            ?: throw RegraNegocioException("inteiro inválido ou fora dos limites na coluna ${i + 1}.")

    /** Perto de Long.MAX_VALUE o SQLite não cria mais registros, e os lembretes usam o id como Int. */
    private fun id(l: Linha, i: Int) = longo(l, i, 1L..MAX_ID)

    private fun duracao(l: Linha, i: Int) = longo(l, i, 5L..720L).toInt()

    /** As telas fazem LocalDate.parse direto; uma data fora do padrão fecharia o app depois da restauração. */
    private fun data(l: Linha, i: Int): String = texto(l, i).also {
        if (runCatching { LocalDate.parse(it) }.isFailure) throw RegraNegocioException("data inválida na coluna ${i + 1}.")
    }

    // A versão 0.1 aceitava segundos. A agenda atual trabalha com minutos, sem arredondar.
    private fun hora(l: Linha, i: Int): String = try {
        LocalTime.parse(texto(l, i)).withSecond(0).withNano(0).toString()
    } catch (_: DateTimeParseException) {
        throw RegraNegocioException("horário inválido na coluna ${i + 1}.")
    }

    private fun status(l: Linha, i: Int): String = texto(l, i).also {
        if (it != StatusAgendamento.ATIVO && it != StatusAgendamento.CANCELADO) {
            throw RegraNegocioException("situação inválida na coluna ${i + 1}.")
        }
    }

    private fun longoOuNulo(l: Linha, i: Int): Long? {
        val v = l.getOrNull(i)
        return if (v == null || v.toString().isBlank()) null else id(l, i)
    }
}
