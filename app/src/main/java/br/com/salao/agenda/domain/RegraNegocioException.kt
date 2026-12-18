package br.com.salao.agenda.domain

/** Erro de regra de negócio, com mensagem pronta para mostrar a quem usa o app. */
class RegraNegocioException(mensagem: String) : Exception(mensagem)
