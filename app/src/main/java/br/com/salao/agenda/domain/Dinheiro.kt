package br.com.salao.agenda.domain

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Conversões de valores em reais. Internamente tudo é guardado em centavos (Long), nunca em Double. */
object Dinheiro {
    private val locale: Locale = Locale.forLanguageTag("pt-BR")

    fun formatar(centavos: Long): String =
        NumberFormat.getCurrencyInstance(locale).format(BigDecimal.valueOf(centavos, 2))

    /**
     * Lê o que a pessoa digitou ("50", "50,5", "1.234,56", "R$ 80,00", "80.00") e devolve centavos,
     * ou null se não for um valor válido. Aceita no máximo 2 casas decimais.
     */
    fun paraCentavos(texto: String): Long? {
        var t = texto.trim().removePrefix("R$").replace(" ", "").replace("\u00A0", "")
        if (t.isEmpty() || t.startsWith("-")) return null
        val temVirgula = t.contains(',')
        t = if (temVirgula) {
            // Formato brasileiro: ponto é separador de milhar, vírgula é decimal.
            if (t.count { it == ',' } > 1) return null
            t.replace(".", "").replace(',', '.')
        } else {
            val pontos = t.count { it == '.' }
            when {
                pontos == 0 -> t
                // "80.00" ou "80.5": um ponto com até 2 casas depois é decimal.
                pontos == 1 && t.substringAfter('.').length <= 2 -> t
                // "1.234" ou "1.234.567": pontos de milhar.
                t.split('.').drop(1).all { it.length == 3 } -> t.replace(".", "")
                else -> return null
            }
        }
        if (!t.matches(Regex("""\d+(\.\d{1,2})?"""))) return null
        return try {
            BigDecimal(t).movePointRight(2).longValueExact()
        } catch (e: ArithmeticException) {
            null
        }
    }
}
