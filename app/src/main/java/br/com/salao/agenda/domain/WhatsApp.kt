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

    fun mensagemConfirmacao(nomeCliente: String, servico: String, data: String, hora: String): String {
        val primeiroNome = nomeCliente.trim().substringBefore(' ')
        val dataDia = LocalDate.parse(data)
        val artigo = if (dataDia.dayOfWeek == DayOfWeek.SATURDAY || dataDia.dayOfWeek == DayOfWeek.SUNDAY) "no" else "na"
        val dia = dataDia.format(formatoData)
        return "Olá, $primeiroNome! Passando para confirmar seu horário de $servico $artigo $dia, às $hora. " +
            "Podemos confirmar? 😊"
    }

    fun mensagemCobranca(nomeCliente: String, valorCentavos: Long, vencimento: String): String {
        val primeiroNome = nomeCliente.trim().substringBefore(' ')
        val data = LocalDate.parse(vencimento).format(DateTimeFormatter.ofPattern("dd/MM"))
        return "Olá, $primeiroNome! Tudo bem? Passando para lembrar da parcela de ${Dinheiro.formatar(valorCentavos)} " +
            "que venceu em $data. Se já pagou, desconsidere. Obrigada! 😊"
    }

    fun link(telefone: String, mensagem: String): String? {
        val numero = numeroInternacional(telefone) ?: return null
        val texto = URLEncoder.encode(mensagem, "UTF-8").replace("+", "%20")
        return "https://wa.me/$numero?text=$texto"
    }
}
