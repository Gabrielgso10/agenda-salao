package br.com.salao.agenda.data

import androidx.room.withTransaction
import br.com.salao.agenda.contatos.Contato
import br.com.salao.agenda.contatos.fotosParaClientes
import br.com.salao.agenda.domain.Financeiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.SituacaoParcela
import br.com.salao.agenda.domain.RegraNegocioException
import br.com.salao.agenda.domain.Telefone
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Contato escolhido para virar cliente. */
data class NovaCliente(val nome: String, val telefone: String)

data class ResultadoImportacao(val cadastradas: Int, val repetidas: Int)

/** Único ponto de acesso aos dados. Todas as regras de negócio ficam aqui, não na tela. */
class SalaoRepository(
    private val db: SalaoDatabase,
    private val clock: Clock? = null,
    private val lembretes: Lembretes = Lembretes.Nenhum,
    private val fotos: GuardaFotos = GuardaFotos.Nenhum,
) {
    private val dao = db.dao()

    /** Banco e alarmes mudam juntos: sem isto, a renovação diária poderia remarcar um horário cancelado naquele instante. */
    private val alarmes = Mutex()

    val clientes: Flow<List<Cliente>> = dao.clientes()
    val servicos: Flow<List<Servico>> = dao.servicos()
    val pedidos: Flow<List<PedidoResumo>> = dao.pedidos()
    val pagamentos: Flow<List<Pagamento>> = dao.pagamentos()
    val parcelas: Flow<List<Parcela>> = dao.parcelas()

    // Um Clock.systemDefaultZone() guardado na abertura manteria o fuso antigo.
    private fun dataAtual() = LocalDate.now(clock ?: Clock.systemDefaultZone())
    private fun hoje(): String = dataAtual().toString()

    // ---------- Clientes ----------

    private fun validarCliente(nome: String, telefone: String): Pair<String, String> {
        val nomeLimpo = nome.trim().replace(Regex("\\s+"), " ")
        if (nomeLimpo.length < 2) throw RegraNegocioException("Informe o nome da cliente.")
        val digitos = telefone.filter(Char::isDigit)
        if (telefone.isNotBlank() && digitos.length !in 10..13) {
            throw RegraNegocioException("Telefone inválido. Use DDD + número, ex.: (11) 98765-4321.")
        }
        return nomeLimpo to telefone.trim()
    }

    private fun validarObservacoes(texto: String): String = texto.trim().also {
        if (it.length > MAX_OBSERVACOES) throw RegraNegocioException("Observação longa demais. Use até $MAX_OBSERVACOES letras.")
    }

    /** Data de cadastro da primeira cliente, ou null se ainda não há nenhuma. */
    suspend fun cadastroMaisAntigo(): String? = dao.cadastroMaisAntigo()

    /** [foto] é o nome devolvido por [guardarFoto]. */
    suspend fun cadastrarCliente(nome: String, telefone: String, foto: String? = null, observacoes: String = ""): Long {
        val (n, t) = validarCliente(nome, telefone)
        val obs = validarObservacoes(observacoes)
        return dao.inserirCliente(Cliente(nome = n, telefone = t, observacoes = obs, cadastradoEm = hoje(), foto = foto))
    }

    /**
     * Cadastra os contatos escolhidos, todos ou nenhum. Quem já tem o telefone no cadastro é pulada.
     * Duas pessoas escolhidas com o mesmo número, como mãe e filha, entram as duas.
     */
    suspend fun importarClientes(novas: List<NovaCliente>): ResultadoImportacao = db.withTransaction {
        // Um número antigo sem DDD só é igual a outro também sem DDD.
        val telefones = dao.todosClientes().mapNotNull { Telefone.ler(it.telefone)?.chave("") }.toSet()
        val lista = novas.filterNot { Telefone.ler(it.telefone)?.chave("") in telefones }.map {
            val (n, t) = validarCliente(it.nome, it.telefone)
            Cliente(nome = n, telefone = t, cadastradoEm = hoje())
        }
        dao.inserirClientes(lista)
        ResultadoImportacao(cadastradas = lista.size, repetidas = novas.size - lista.size)
    }

    /** [foto] null mantém a atual; vazio remove. [observacoes] null mantém as atuais. */
    suspend fun editarCliente(id: Long, nome: String, telefone: String, foto: String? = null, observacoes: String? = null) {
        val (n, t) = validarCliente(nome, telefone)
        val obs = observacoes?.let(::validarObservacoes)
        // Ler e gravar juntos: a foto automática pode chegar no meio da edição e não pode ser perdida.
        val antiga = db.withTransaction {
            val atual = dao.cliente(id) ?: throw RegraNegocioException("Cliente não encontrada.")
            dao.atualizarCliente(atual.copy(nome = n, telefone = t, observacoes = obs ?: atual.observacoes, foto = foto ?: atual.foto))
            atual.foto
        }
        if (foto != null && foto != antiga) apagarFoto(antiga)
    }

    suspend fun guardarFoto(origem: String): String? = fotos.guardar(origem)

    private suspend fun apagarFoto(nome: String?) {
        if (!nome.isNullOrEmpty()) fotos.apagar(nome)
    }

    /** Copia dos contatos a foto de quem ainda não tem, inclusive quem foi importado antes de o app ter fotos. */
    suspend fun trazerFotos(contatos: List<Contato>) {
        val clientes = dao.todosClientes()
        fotos.limpar(clientes.mapNotNull { it.foto }.toSet())
        val achadas = fotosParaClientes(clientes, contatos)
        clientes.forEach { c ->
            val arquivo = achadas[c.id]?.let { fotos.guardar(it) } ?: return@forEach
            if (dao.completarFoto(c.id, c.nome, c.telefone, arquivo) == 0) fotos.apagar(arquivo)
        }
    }

    suspend fun excluirCliente(id: Long) {
        val foto = db.withTransaction {
            if (dao.qtdPedidosDoCliente(id) > 0) {
                throw RegraNegocioException(
                    "Esta cliente tem pedidos. Exclua antes os agendamentos sem pagamento; pedidos pagos ficam guardados."
                )
            }
            dao.cliente(id)?.foto.also { dao.apagarCliente(id) }
        }
        apagarFoto(foto)
    }

    // ---------- Serviços ----------

    suspend fun salvarServico(id: Long?, nome: String, duracaoMin: Int, valorCentavos: Long): Long = db.withTransaction {
        val nomeLimpo = nome.trim().replace(Regex("\\s+"), " ")
        if (nomeLimpo.length < 2) throw RegraNegocioException("Informe o nome do serviço.")
        validarDuracao(duracaoMin)
        if (valorCentavos <= 0) throw RegraNegocioException("Informe um preço maior que zero.")
        if (dao.qtdServicosComNome(nomeLimpo, id ?: 0) > 0) throw RegraNegocioException("Já existe um serviço com esse nome.")
        if (id == null) {
            dao.inserirServico(Servico(nome = nomeLimpo, duracaoMin = duracaoMin, valorCentavos = valorCentavos))
        } else {
            val atual = dao.servico(id) ?: throw RegraNegocioException("Serviço não encontrado.")
            dao.atualizarServico(atual.copy(nome = nomeLimpo, duracaoMin = duracaoMin, valorCentavos = valorCentavos))
            id
        }
    }

    /** Tira o serviço da lista. Agendamentos antigos guardam nome e valor próprios, então nada se perde. */
    suspend fun removerServico(id: Long) {
        val atual = dao.servico(id) ?: return
        dao.atualizarServico(atual.copy(ativo = false))
    }

    // ---------- Agendamentos ----------

    private fun validarDuracao(duracaoMin: Int) {
        if (duracaoMin !in 5..720) throw RegraNegocioException("Duração deve ficar entre 5 minutos e 12 horas.")
    }

    private suspend fun validarHorario(data: String, hora: String, duracaoMin: Int, ignorarId: Long?) {
        validarDuracao(duracaoMin)
        try {
            LocalDate.parse(data)
        } catch (e: DateTimeParseException) {
            throw RegraNegocioException("Data inválida.")
        }
        val inicio = Horarios.minutosDoDia(hora)
        if (inicio + duracaoMin > 24 * 60) throw RegraNegocioException("O atendimento passaria da meia-noite.")
        val conflito = dao.agendamentosAtivosNoDia(data).firstOrNull {
            it.id != ignorarId && Horarios.sobrepoe(inicio, duracaoMin, Horarios.minutosDoDia(it.hora), it.duracaoMin)
        }
        if (conflito != null) {
            throw RegraNegocioException("Já existe um atendimento às ${conflito.hora} (${conflito.duracaoMin} min) nesse horário.")
        }
    }

    suspend fun agendar(
        clienteId: Long,
        servico: String,
        data: String,
        hora: String,
        duracaoMin: Int,
        valorCentavos: Long,
        servicoId: Long? = null,
        observacoes: String = "",
    ): Long = alarmes.withLock {
        val (novo, cliente) = db.withTransaction {
            val cliente = dao.cliente(clienteId) ?: throw RegraNegocioException("Escolha a cliente.")
            if (servico.isBlank()) throw RegraNegocioException("Informe o serviço.")
            if (valorCentavos <= 0) throw RegraNegocioException("Informe um valor maior que zero.")
            val obs = validarObservacoes(observacoes)
            validarHorario(data, hora, duracaoMin, ignorarId = null)
            val ag = Agendamento(
                clienteId = clienteId,
                servico = servico.trim(),
                data = data,
                hora = hora,
                duracaoMin = duracaoMin,
                valorCentavos = valorCentavos,
                observacoes = obs,
                servicoId = servicoId,
            )
            ag.copy(id = dao.inserirAgendamento(ag)) to cliente
        }
        lembretes.agendar(novo)
        novo.id
    }

    /** [observacoes] null mantém as atuais. */
    suspend fun editarAgendamento(
        id: Long,
        servico: String,
        data: String,
        hora: String,
        duracaoMin: Int,
        valorCentavos: Long,
        servicoId: Long?,
        observacoes: String? = null,
    ) = alarmes.withLock {
        val editado = db.withTransaction {
            val atual = dao.agendamento(id) ?: throw RegraNegocioException("Agendamento não encontrado.")
            if (atual.status != StatusAgendamento.ATIVO) throw RegraNegocioException("Agendamento cancelado não pode ser editado.")
            if (servico.isBlank()) throw RegraNegocioException("Informe o serviço.")
            if (valorCentavos <= 0) throw RegraNegocioException("Informe um valor maior que zero.")
            val recebido = dao.recebidoDoPedido(id)
            if (valorCentavos < recebido) {
                throw RegraNegocioException("O valor não pode ficar menor do que já foi recebido.")
            }
            val obs = observacoes?.let(::validarObservacoes)
            validarHorario(data, hora, duracaoMin, ignorarId = id)
            val novo = atual.copy(
                servico = servico.trim(),
                data = data,
                hora = hora,
                duracaoMin = duracaoMin,
                valorCentavos = valorCentavos,
                observacoes = obs ?: atual.observacoes,
                servicoId = servicoId,
            )
            dao.atualizarAgendamento(novo)
            // Parcelas foram calculadas sobre o valor antigo; com valor novo, precisam ser refeitas.
            if (valorCentavos != atual.valorCentavos) dao.apagarParcelas(id)
            novo
        }
        // A notificação antiga pode já estar na bandeja, com horário ou serviço desatualizado.
        lembretes.cancelar(id)
        lembretes.agendar(editado)
    }

    /** Cancela mantendo o histórico. Pagamentos já feitos continuam registrados. */
    suspend fun cancelarAgendamento(id: Long) = alarmes.withLock {
        val atual = dao.agendamento(id) ?: throw RegraNegocioException("Agendamento não encontrado.")
        db.withTransaction {
            dao.atualizarAgendamento(atual.copy(status = StatusAgendamento.CANCELADO))
            dao.apagarParcelas(id)
        }
        lembretes.cancelar(id)
    }

    suspend fun excluirPedido(id: Long) = alarmes.withLock {
        db.withTransaction {
            if (dao.qtdPagamentos(id) > 0) {
                throw RegraNegocioException("Este pedido tem pagamentos registrados e não pode ser excluído. Use Cancelar.")
            }
            dao.apagarParcelas(id)
            dao.apagarAgendamento(id)
        }
        lembretes.cancelar(id)
    }

    suspend fun agendamento(id: Long): Agendamento? = dao.agendamento(id)

    /** Recria alarmes após reinício, atualização ou mudança no relógio, e uma vez por dia para os horários que entram na janela. */
    suspend fun reagendarLembretesFuturos() = alarmes.withLock { reagendar() }

    /** Entrega um lembrete só se o atendimento continua ativo. A trava impede que uma restauração troque a base no meio. */
    suspend fun conferirLembrete(id: Long, entregar: (Agendamento, String) -> Unit) = alarmes.withLock {
        val atendimento = dao.agendamento(id)?.takeIf { it.status == StatusAgendamento.ATIVO } ?: return@withLock
        entregar(atendimento, dao.cliente(atendimento.clienteId)?.nome ?: "")
    }

    /** De UTC−12 a UTC+14 o calendário pode avançar duas datas, e o alarme antigo ainda pode estar ativo. */
    private suspend fun comAlarmePossivel() = dao.agendamentosAtivosDesde(dataAtual().minusDays(2).toString())

    private suspend fun reagendar() {
        val hoje = hoje()
        val (passados, ativos) = comAlarmePossivel().partition { it.data < hoje }
        val passos = Passos()
        // Também elimina o que sobrou de uma restauração em que a limpeza falhou ou o app foi encerrado no meio.
        passos.tentar { lembretes.cancelarExceto(ativos.map { it.id }.toSet()) }
        for (ag in passados) passos.tentar { lembretes.cancelar(ag.id) }
        for (ag in ativos) passos.tentar { lembretes.agendar(ag) }
        passos.concluir()
    }

    // ---------- Pagamentos ----------

    /** [data] é o dia em que o dinheiro entrou; null é hoje. */
    suspend fun registrarPagamento(pedidoId: Long, centavos: Long, modalidade: String, data: String? = null): Long = db.withTransaction {
        val dia = try {
            data?.let(LocalDate::parse) ?: dataAtual()
        } catch (e: DateTimeParseException) {
            throw RegraNegocioException("Data do pagamento inválida.")
        }
        if (dia.isAfter(dataAtual())) throw RegraNegocioException("A data do pagamento não pode ser no futuro.")
        if (centavos <= 0) throw RegraNegocioException("Informe um valor maior que zero.")
        val pedido = dao.agendamento(pedidoId) ?: throw RegraNegocioException("Pedido não encontrado.")
        if (pedido.status != StatusAgendamento.ATIVO) throw RegraNegocioException("Pedido cancelado não recebe pagamento.")
        val saldo = pedido.valorCentavos - dao.recebidoDoPedido(pedidoId)
        if (centavos > saldo) throw RegraNegocioException("O valor é maior que o saldo a receber.")
        dao.inserirPagamento(
            Pagamento(
                agendamentoId = pedidoId,
                valorCentavos = centavos,
                modalidade = modalidade,
                data = dia.toString(),
                chave = UUID.randomUUID().toString(),
            )
        )
    }

    /**
     * Apaga um pagamento lançado errado. Se ele foi feito antes do parcelamento, as parcelas deixam de somar
     * o saldo e são removidas, para a pessoa parcelar de novo.
     */
    suspend fun desfazerPagamento(id: Long) = db.withTransaction {
        val pagamento = dao.pagamento(id) ?: throw RegraNegocioException("Pagamento não encontrado.")
        val pedidoId = pagamento.agendamentoId
        val refazerParcelas = Financeiro.anteriorAoParcelamento(
            pagamento, dao.pagamentosDoPedido(pedidoId), dao.parcelasDoPedido(pedidoId),
        )
        dao.apagarPagamento(id)
        if (refazerParcelas) dao.apagarParcelas(pedidoId)
    }

    // ---------- Parcelas ----------

    /**
     * Divide o saldo atual do pedido em [quantidade] parcelas mensais a partir de [primeiroVencimento].
     * Substitui um parcelamento anterior, se houver.
     */
    suspend fun parcelar(pedidoId: Long, quantidade: Int, primeiroVencimento: String) = db.withTransaction {
        val pedido = dao.agendamento(pedidoId) ?: throw RegraNegocioException("Pedido não encontrado.")
        if (pedido.status != StatusAgendamento.ATIVO) throw RegraNegocioException("Pedido cancelado não pode ser parcelado.")
        if (quantidade !in 1..24) throw RegraNegocioException("Escolha de 1 a 24 parcelas.")
        val primeiro = try {
            LocalDate.parse(primeiroVencimento)
        } catch (e: DateTimeParseException) {
            throw RegraNegocioException("Data de vencimento inválida.")
        }
        if (primeiro.isBefore(dataAtual())) throw RegraNegocioException("O primeiro vencimento não pode ser no passado.")
        val recebido = dao.recebidoDoPedido(pedidoId)
        val saldo = pedido.valorCentavos - recebido
        if (saldo <= 0) throw RegraNegocioException("Este pedido já está pago.")
        if (saldo < quantidade) throw RegraNegocioException("Saldo pequeno demais para tantas parcelas.")
        dao.apagarParcelas(pedidoId)
        dao.inserirParcelas(
            Financeiro.dividir(saldo, quantidade).mapIndexed { i, valor ->
                Parcela(
                    agendamentoId = pedidoId,
                    numero = i + 1,
                    valorCentavos = valor,
                    vencimento = primeiro.plusMonths(i.toLong()).toString(),
                    recebidoAntes = recebido,
                )
            }
        )
    }

    suspend fun removerParcelamento(pedidoId: Long) = dao.apagarParcelas(pedidoId)

    /** Para o aviso diário de cobranças atrasadas. */
    suspend fun parcelasAtrasadas(): List<Pair<PedidoResumo, SituacaoParcela>> =
        Financeiro.atrasadas(dao.todosPedidos(), dao.todasParcelas(), dataAtual())

    // ---------- Backup ----------

    suspend fun exportar(): DadosBackup = db.withTransaction {
        DadosBackup(
            clientes = dao.todosClientes(),
            servicos = dao.todosServicos(),
            agendamentos = dao.todosAgendamentos(),
            pagamentos = dao.todosPagamentos(),
            parcelas = dao.todasParcelas(),
        )
    }

    /**
     * Substitui TODOS os dados pelos do backup, numa única transação: se qualquer registro estiver
     * inconsistente (ex.: pagamento de um pedido que não existe), nada é alterado.
     * Com [semPerda], só aceita uma cópia que traga, iguais, todos os registros que já estão aqui.
     * Devolve false se os dados entraram, mas algum lembrete não pôde ser limpo ou refeito.
     */
    suspend fun importar(dados: DadosBackup, semPerda: Boolean = false): Boolean = alarmes.withLock {
        val antigos = comAlarmePossivel().map { it.id }
        db.withTransaction {
            // Conferido aqui dentro para valer também o que mudou depois da prévia.
            if (semPerda && !dados.contem(exportar())) throw RegraNegocioException(RESTAURACAO_COM_PERDA)
            // A planilha não guarda fotos. Fica a de quem volta igual; para os outros, o mesmo id pode ser de outra pessoa.
            val comFoto = dao.todosClientes().filter { it.foto != null }.associateBy { Triple(it.id, it.nome, it.telefone) }
            dao.apagarTodasParcelas()
            dao.apagarTodasCobrancas()
            dao.apagarTodosPagamentos()
            dao.apagarTodosAgendamentos()
            dao.apagarTodosServicos()
            dao.apagarTodosClientes()
            dao.inserirClientes(dados.clientes.map { it.copy(foto = comFoto[Triple(it.id, it.nome, it.telefone)]?.foto) })
            dao.inserirServicos(dados.servicos)
            dao.inserirAgendamentos(dados.agendamentos)
            dao.inserirPagamentos(dados.pagamentos)
            dao.inserirParcelas(dados.parcelas)
        }
        // Os dados já foram trocados: daqui em diante nada é falha da restauração, e a manutenção diária corrige o que faltar.
        val passos = Passos()
        for (id in antigos) passos.tentar { lembretes.cancelar(id) }
        // Um salto maior do relógio deixa o alarme fora dessa margem, e os ids agora são de outra base.
        passos.tentar { lembretes.cancelarTodos() }
        passos.tentar { reagendar() }
        passos.falha == null
    }

    companion object {
        const val MAX_OBSERVACOES = 1000
        const val RESTAURACAO_COM_PERDA = "Nada mudou no celular. O Google Drive não confirmou a origem deste link, e a restauração " +
            "apagaria ou mudaria dados que estão aqui. Confira a internet, conecte a conta Google de novo e repita a restauração."
    }
}

data class DadosBackup(
    val clientes: List<Cliente>,
    val servicos: List<Servico>,
    val agendamentos: List<Agendamento>,
    val pagamentos: List<Pagamento>,
    val parcelas: List<Parcela>,
) {
    /** As fotos não contam, porque não vão para a planilha. */
    internal fun contem(outro: DadosBackup): Boolean =
        clientes.map { it.copy(foto = null) }.toSet().containsAll(outro.clientes.map { it.copy(foto = null) }) &&
            servicos.toSet().containsAll(outro.servicos) && agendamentos.toSet().containsAll(outro.agendamentos) &&
            pagamentos.toSet().containsAll(outro.pagamentos) && parcelas.toSet().containsAll(outro.parcelas)
}
