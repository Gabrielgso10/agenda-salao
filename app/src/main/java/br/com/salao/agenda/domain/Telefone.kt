package br.com.salao.agenda.domain

import java.text.Normalizer

/** Telefone como costuma estar salvo na agenda do celular, já entendido pelo app. */
sealed interface Telefone {
    /** Igual para o mesmo número escrito de formas diferentes, inclusive com ou sem o nono dígito. */
    fun chave(dddPadrao: String): String

    /** Texto gravado no cadastro da cliente. */
    fun texto(dddPadrao: String): String

    data class Completo(val ddd: String, val numero: String) : Telefone {
        val celular get() = numero.length == 9
        override fun chave(dddPadrao: String) = ddd + numero.takeLast(8)
        override fun texto(dddPadrao: String) = "($ddd) ${numero.dropLast(4)}-${numero.takeLast(4)}"
    }

    /** Salvo só com o número, para ligar dentro da cidade. O WhatsApp e o cadastro precisam do DDD. */
    data class SemDdd(val numero: String) : Telefone {
        override fun chave(dddPadrao: String) = Completo(dddPadrao, numero).chave(dddPadrao)
        override fun texto(dddPadrao: String) = Completo(dddPadrao, numero).texto(dddPadrao)
    }

    data class DeFora(val digitos: String) : Telefone {
        override fun chave(dddPadrao: String) = "+$digitos"
        override fun texto(dddPadrao: String) = "+$digitos"
    }

    companion object {
        private val DDD = Regex("[1-9]{2}")

        fun dddValido(ddd: String) = DDD.matches(ddd)

        /** Devolve null para o que não serve de contato de cliente: 190, *144, 0800 e números incompletos. */
        fun ler(texto: String): Telefone? {
            val digitos = semRamal(texto).filter(Char::isDigit)
            val comMais = texto.trimStart().startsWith("+")
            // 00 pode vir seguido da operadora (00 15 1 202...) ou direto do país; só o Brasil dá para reconhecer sem dúvida.
            if (!comMais && digitos.startsWith("00") && !digitos.startsWith("0055")) return null
            val internacional = comMais || digitos.startsWith("00")
            var n = digitos.removePrefix("00")
            if (internacional && !n.startsWith("55")) return n.takeIf { it.length in 10..13 }?.let(::DeFora)
            // Com 10 ou 11 dígitos, 55 é o DDD de Santa Maria, não o código do Brasil.
            if (internacional || (n.length in 12..14 && n.startsWith("55"))) n = n.drop(2)
            if (n.startsWith("0")) {
                n = n.drop(1)
                // 0 + operadora + DDD + número, ex.: 0 15 11 98765-4321.
                if (n.length in 12..13) n = n.drop(2)
            }
            return when {
                assinante(n) -> SemDdd(n)
                n.length > 2 && dddValido(n.take(2)) && assinante(n.drop(2)) -> Completo(n.take(2), n.drop(2))
                else -> null
            }
        }

        /** "3265-4321 ramal 12" e "3265-4321/22" valem só até o fim do primeiro número. */
        private fun semRamal(texto: String): String {
            val inicio = texto.indexOfFirst(Char::isDigit).coerceAtLeast(0)
            val fim = (inicio until texto.length).firstOrNull { texto[it].isLetter() || texto[it] in ",;/#*" } ?: texto.length
            return texto.substring(0, fim)
        }

        private fun assinante(n: String) = (n.length == 9 && n[0] == '9') || (n.length == 8 && n[0] in '2'..'9')
    }
}

private val ACENTOS = Regex("\\p{Mn}+")

/** Para comparar e buscar nomes: "José" e "jose" são iguais. */
fun String.semAcentos(): String = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(ACENTOS, "")
