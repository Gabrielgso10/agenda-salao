package br.com.salao.agenda.data

/** Agenda e cancela os lembretes de atendimento. A implementação real usa o AlarmManager do Android. */
interface Lembretes {
    fun agendar(agendamento: Agendamento, nomeCliente: String)
    fun cancelar(agendamentoId: Long)

    /** Invalida todos os avisos ainda não entregues, seja qual for a data. */
    fun cancelarTodos()

    object Nenhum : Lembretes {
        override fun agendar(agendamento: Agendamento, nomeCliente: String) = Unit
        override fun cancelar(agendamentoId: Long) = Unit
        override fun cancelarTodos() = Unit
    }
}
