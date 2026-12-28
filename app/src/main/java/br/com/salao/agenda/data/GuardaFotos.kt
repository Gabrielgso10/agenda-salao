package br.com.salao.agenda.data

/** Guarda as fotos das clientes no celular. A implementação real grava arquivos na pasta privada do app. */
interface GuardaFotos {
    /** Copia a imagem de [origem] (endereço content:// ou file://) e devolve o nome do arquivo, ou null se ela não puder ser lida. */
    suspend fun guardar(origem: String): String?
    suspend fun apagar(nome: String)

    /** Apaga fotos que ninguém usa, como a escolhida num cadastro que não foi salvo. */
    suspend fun limpar(emUso: Set<String>)

    object Nenhum : GuardaFotos {
        override suspend fun guardar(origem: String): String? = null
        override suspend fun apagar(nome: String) = Unit
        override suspend fun limpar(emUso: Set<String>) = Unit
    }
}
