package br.com.salao.agenda.backup

import br.com.salao.agenda.preferencias.Ajustes
import br.com.salao.agenda.preferencias.ModoTema
import br.com.salao.agenda.preferencias.Preferencias
import br.com.salao.agenda.ui.theme.TemaCor

private const val PREFIXO = "config."

/** As configurações vão como linhas da aba Info, que as versões antigas do app ignoram. */
internal fun Ajustes.paraLinhas(): List<Linha> = listOf(
    "tema" to tema.name,
    "modo" to modo.name,
    "lembretes" to lembretes,
    "antecedenciaMin" to antecedenciaMin,
    "avisoAtrasos" to avisoAtrasos,
    "horaAvisoAtrasos" to horaAvisoAtrasos,
    "modeloConfirmacao" to modeloConfirmacao,
    "modeloCobranca" to modeloCobranca,
    "bloquearAposMin" to bloquearAposMin,
).map { (chave, valor) -> listOf(PREFIXO + chave, valor.toString()) }

/** Null quando a cópia é de antes da 0.10.1. Um valor desconhecido volta ao padrão, como em Preferencias. */
internal fun ajustesDaAba(info: List<Linha>): Ajustes? {
    val valores = info.mapNotNull { linha ->
        val chave = linha.getOrNull(0)?.toString()?.takeIf { it.startsWith(PREFIXO) } ?: return@mapNotNull null
        chave.removePrefix(PREFIXO) to linha.getOrNull(1)?.toString().orEmpty()
    }.toMap()
    if (valores.isEmpty()) return null
    val padrao = Ajustes()
    fun ligado(chave: String, padrao: Boolean) = valores[chave]?.lowercase()?.toBooleanStrictOrNull() ?: padrao
    fun numero(chave: String, padrao: Int, aceitos: List<Int>) = valores[chave]?.toIntOrNull()?.takeIf { it in aceitos } ?: padrao
    fun texto(chave: String, padrao: String) = valores[chave]?.takeIf { it.isNotBlank() } ?: padrao
    return Ajustes(
        tema = TemaCor.entries.firstOrNull { it.name == valores["tema"] } ?: padrao.tema,
        modo = ModoTema.entries.firstOrNull { it.name == valores["modo"] } ?: padrao.modo,
        lembretes = ligado("lembretes", padrao.lembretes),
        antecedenciaMin = numero("antecedenciaMin", padrao.antecedenciaMin, Preferencias.ANTECEDENCIAS),
        avisoAtrasos = ligado("avisoAtrasos", padrao.avisoAtrasos),
        horaAvisoAtrasos = numero("horaAvisoAtrasos", padrao.horaAvisoAtrasos, Preferencias.HORAS_DO_AVISO),
        modeloConfirmacao = texto("modeloConfirmacao", padrao.modeloConfirmacao),
        modeloCobranca = texto("modeloCobranca", padrao.modeloCobranca),
        bloquearAposMin = numero("bloquearAposMin", padrao.bloquearAposMin, Preferencias.BLOQUEIOS),
    )
}
