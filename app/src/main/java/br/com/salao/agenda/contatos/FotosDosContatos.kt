package br.com.salao.agenda.contatos

import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.domain.Telefone
import br.com.salao.agenda.domain.semAcentos

/**
 * Descobre qual foto da agenda do celular é de cada cliente sem foto, pelo telefone. Quando mais de uma pessoa
 * usa o mesmo número, só vale o contato com o mesmo nome: é melhor ficar sem foto do que mostrar o rosto errado.
 */
fun fotosParaClientes(clientes: List<Cliente>, contatos: List<Contato>): Map<Long, String> {
    val lidos = clientes.mapNotNull { c -> Telefone.ler(c.telefone)?.let { c to it } }
    val ddd = AgendaDoCelular.dddMaisComum(lidos.map { it.second } + contatos.flatMap { it.telefones })
    val contatosPorNumero = contatos.flatMap { c -> c.telefones.map { it.chave(ddd) to c } }.groupBy({ it.first }, { it.second })
    val clientesPorNumero = lidos.groupingBy { it.second.chave(ddd) }.eachCount()
    return buildMap {
        lidos.filter { it.first.foto == null }.forEach { (cliente, telefone) ->
            val chave = telefone.chave(ddd)
            val candidatos = contatosPorNumero[chave].orEmpty().distinctBy { it.id }
            val mesmoNome = candidatos.filter { it.nome.semAcentos() == cliente.nome.semAcentos() }
            val foto = when {
                mesmoNome.isNotEmpty() -> mesmoNome.firstNotNullOfOrNull { it.foto }
                candidatos.size == 1 && clientesPorNumero[chave] == 1 -> candidatos.single().foto
                else -> null
            }
            if (foto != null) put(cliente.id, foto)
        }
    }
}
