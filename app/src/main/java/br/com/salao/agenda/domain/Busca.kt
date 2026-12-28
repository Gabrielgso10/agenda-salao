package br.com.salao.agenda.domain

private val ESPACOS = Regex("\\s+")

/**
 * A cliente combina com o que foi digitado? O nome ignora acentos, maiúsculas e espaços repetidos.
 * O telefone ignora parênteses, traços e o +55. Busca vazia combina com todas.
 */
fun combinaComBusca(nome: String, telefone: String, busca: String): Boolean {
    val procurado = busca.semAcentos().replace(ESPACOS, " ")
    if (procurado.isEmpty() || nome.semAcentos().contains(procurado)) return true
    if (!pareceTelefone(busca)) return false
    if (telefone.filter(Char::isDigit).contains(busca.filter(Char::isDigit))) return true
    val chave = Telefone.ler(busca)?.chave("") ?: return false
    return chave == Telefone.ler(telefone)?.chave("")
}

/** Nomes escritos de formas diferentes, como "José  Silva" e "jose silva", são o mesmo. */
fun mesmoNome(a: String, b: String): Boolean {
    fun chave(nome: String) = nome.semAcentos().replace(ESPACOS, " ")
    return a.isNotBlank() && chave(a) == chave(b)
}

/** O mesmo número, com ou sem pontuação, +55 e nono dígito. Números incompletos não contam. */
fun mesmoTelefone(a: String, b: String): Boolean {
    val chave = Telefone.ler(a)?.chave("") ?: return false
    return chave == Telefone.ler(b)?.chave("")
}

/** Só números e sinais, como em "(11) 98765". */
fun pareceTelefone(texto: String): Boolean = texto.any(Char::isDigit) && texto.none(Char::isLetter)
