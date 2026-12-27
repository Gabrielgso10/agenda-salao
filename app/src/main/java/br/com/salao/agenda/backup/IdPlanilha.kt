package br.com.salao.agenda.backup

private val id = Regex("[a-zA-Z0-9_-]+")
private val link = Regex("""https://docs\.google\.com/spreadsheets/(?:u/\d+/)?d/($id)(?:[/?#].*)?""")

internal fun idPlanilha(entrada: String): String? {
    val texto = entrada.trim()
    return texto.takeIf(id::matches) ?: link.matchEntire(texto)?.groupValues?.get(1)
}
