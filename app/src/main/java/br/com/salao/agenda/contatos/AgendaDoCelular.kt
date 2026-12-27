package br.com.salao.agenda.contatos

import android.content.ContentResolver
import android.provider.ContactsContract.CommonDataKinds.Phone
import br.com.salao.agenda.domain.Telefone
import br.com.salao.agenda.domain.semAcentos
import java.text.Collator
import java.util.Locale

/** Contato do celular com pelo menos um telefone que serve para o cadastro. O primeiro é o sugerido. */
data class Contato(val id: Long, val nome: String, val telefones: List<Telefone>, val foto: String? = null)

/** Uma linha da agenda do celular: cada telefone de um contato vem separado. */
data class LinhaContato(val contatoId: Long, val nome: String, val numero: String, val principal: Boolean = false, val foto: String? = null)

object AgendaDoCelular {
    /** Só lê; nada é alterado na agenda do celular. Precisa da permissão READ_CONTACTS. */
    fun ler(resolver: ContentResolver): List<Contato> {
        val colunas = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.IS_SUPER_PRIMARY, Phone.PHOTO_URI)
        val cursor = resolver.query(Phone.CONTENT_URI, colunas, null, null, null)
            ?: error("A agenda do celular não respondeu.")
        val linhas = cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(LinhaContato(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3) != 0, c.getString(4)))
                }
            }
        }
        return agrupar(linhas)
    }

    fun agrupar(linhas: List<LinhaContato>): List<Contato> {
        val ordem = Collator.getInstance(Locale.forLanguageTag("pt-BR"))
        return linhas.groupBy { it.contatoId }
            .mapNotNull { (id, doContato) ->
                val nome = doContato.first().nome.trim().replace(Regex("\\s+"), " ")
                // Sem nome salvo, o Android devolve o próprio número no lugar dele.
                if (nome.length < 2 || nome.none(Char::isLetter)) return@mapNotNull null
                telefonesDe(doContato).takeIf { it.isNotEmpty() }?.let { Contato(id, nome, it, doContato.firstNotNullOfOrNull { l -> l.foto }) }
            }
            .sortedByDescending { it.foto != null }
            // O mesmo contato salvo no chip e na conta Google aparece uma vez só.
            .distinctBy { c -> c.nome.semAcentos() to c.telefones.map { it.chave("") }.toSet() }
            .sortedWith { a, b -> ordem.compare(a.nome, b.nome) }
    }

    private fun telefonesDe(linhas: List<LinhaContato>): List<Telefone> {
        val lidos = linhas.sortedByDescending { it.principal }
            .mapNotNull { l -> Telefone.ler(l.numero)?.let { it to l.principal } }
        val completos = lidos.map { it.first }.filterIsInstance<Telefone.Completo>().map { it.numero.takeLast(8) }.toSet()
        return lidos
            .filterNot { (t, _) -> t is Telefone.SemDdd && t.numero.takeLast(8) in completos }
            .sortedBy { (t, principal) -> if (principal) 0 else if (celular(t)) 1 else 2 }
            .map { it.first }
            .distinctBy { it.chave("") }
    }

    private fun celular(t: Telefone) = when (t) {
        is Telefone.Completo -> t.celular
        is Telefone.SemDdd -> t.numero.length == 9
        is Telefone.DeFora -> true
    }

    /** O DDD que mais aparece, para sugerir aos números salvos sem ele. Vazio se nenhum número tiver DDD. */
    fun dddMaisComum(telefones: List<Telefone>): String =
        telefones.filterIsInstance<Telefone.Completo>().groupingBy { it.ddd }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
}
