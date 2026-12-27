package br.com.salao.agenda.domain

import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Monta o link oficial do WhatsApp (wa.me) com a mensagem pronta. Nada é enviado sem a dona do salão tocar em Enviar. */
object WhatsApp {
    private val formatoData = DateTimeFormatter.ofPattern("EEEE, dd/MM", Locale.forLanguageTag("pt-BR"))

    /** Converte o telefone digitado para o formato internacional (55 + DDD + número), ou null se não der. */
    fun numeroInternacional(telefone: String): String? {
        val d = telefone.filter(Char::isDigit).trimStart('0')
        // Número de outro país já vem com o código dele.
        if (telefone.trimStart().startsWith("+") && !d.startsWith("55")) return d.takeIf { it.length in 10..13 }
        return when {
            d.length in 10..11 -> "55$d"
            d.length in 12..13 && d.startsWith("55") -> d
            else -> null
        }
    }

    const val MODELO_CONFIRMACAO =
        "Olá, {nome}! Passando para confirmar seu horário de {serviço} {dia}, às {hora}. Podemos confirmar? 😊"
    const val MODELO_COBRANCA =
        "Olá, {nome}! Tudo bem? Passando para lembrar da parcela de {valor} que venceu em {vencimento}. " +
            "Se já pagou, desconsidere. Obrigada! 😊"

    val CAMPOS_CONFIRMACAO = listOf("nome", "serviço", "dia", "hora")
    val CAMPOS_COBRANCA = listOf("nome", "valor", "vencimento")

    private val campo = Regex("""\{([^{}]*)\}""")

    private fun chave(nome: String) = nome.trim().lowercase().replace("serviço", "servico")

    /** Troca tudo de uma vez, para um nome de cliente com chaves não ser lido como campo. */
    private fun preencher(modelo: String, valores: Map<String, String>) =
        campo.replace(modelo) { valores[chave(it.groupValues[1])] ?: it.value }

    /** O primeiro campo entre chaves que o app não saberia preencher, ou null se estão todos certos. */
    fun campoDesconhecido(modelo: String, aceitos: List<String>): String? =
        campo.findAll(modelo).firstOrNull { m -> aceitos.none { chave(it) == chave(m.groupValues[1]) } }?.value

    fun mensagemConfirmacao(
        nomeCliente: String, servico: String, data: String, hora: String, modelo: String = MODELO_CONFIRMACAO,
    ): String {
        val dataDia = LocalDate.parse(data)
        val artigo = if (dataDia.dayOfWeek == DayOfWeek.SATURDAY || dataDia.dayOfWeek == DayOfWeek.SUNDAY) "no" else "na"
        return preencher(
            modelo,
            mapOf(
                "nome" to nomeCliente.trim().substringBefore(' '),
                "servico" to servico,
                "dia" to "$artigo ${dataDia.format(formatoData)}",
                "hora" to hora,
            ),
        )
    }

    fun mensagemCobranca(nomeCliente: String, valorCentavos: Long, vencimento: String, modelo: String = MODELO_COBRANCA): String =
        preencher(
            modelo,
            mapOf(
                "nome" to nomeCliente.trim().substringBefore(' '),
                "valor" to Dinheiro.formatar(valorCentavos),
                "vencimento" to LocalDate.parse(vencimento).format(DateTimeFormatter.ofPattern("dd/MM")),
            ),
        )

    fun link(telefone: String, mensagem: String): String? {
        val numero = numeroInternacional(telefone) ?: return null
        val texto = URLEncoder.encode(mensagem, "UTF-8").replace("+", "%20")
        return "https://wa.me/$numero?text=$texto"
    }
}
