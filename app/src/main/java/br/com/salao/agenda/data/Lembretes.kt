package br.com.salao.agenda.data

/** Agenda e cancela os lembretes de atendimento. A implementação real usa o AlarmManager do Android. */
interface Lembretes {
    fun agendar(agendamento: Agendamento, nomeCliente: String)
    fun cancelar(agendamentoId: Long)

    /** Tenta todos, mesmo que um falhe, e só então lança a primeira falha. Invalida todos os avisos ainda não entregues, seja qual for a data. */
    fun cancelarTodos()

    /** Invalida os avisos de atendimentos que não estão em [ativos], como os que sobraram de outra base. */
    fun cancelarExceto(ativos: Set<Long>)

    object Nenhum : Lembretes {
        override fun agendar(agendamento: Agendamento, nomeCliente: String) = Unit
        override fun cancelar(agendamentoId: Long) = Unit
        override fun cancelarTodos() = Unit
        override fun cancelarExceto(ativos: Set<Long>) = Unit
    }
}
