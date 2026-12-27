package br.com.salao.agenda.fotos

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import br.com.salao.agenda.data.GuardaFotos
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Uma cópia pequena de cada foto, na pasta privada do app. O original no celular não é alterado. */
class FotosNoCelular(context: Context) : GuardaFotos {
    private val resolver = context.applicationContext.contentResolver
    private val pasta = pasta(context)

    override suspend fun guardar(origem: String): String? = withContext(Dispatchers.IO) {
        val nome = "${UUID.randomUUID()}.jpg"
        val arquivo = File(pasta, nome)
        try {
            val imagem = Imagem.quadrada(resolver, Uri.parse(origem), LADO) ?: return@withContext null
            pasta.mkdirs()
            val gravou = arquivo.outputStream().use { imagem.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (!gravou) throw IOException()
            nome
        } catch (e: Exception) {
            arquivo.delete()
            // Só o tipo do erro: a mensagem pode trazer o endereço do contato.
            Log.w("Fotos", "Não foi possível guardar a foto: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun apagar(nome: String) {
        withContext(Dispatchers.IO) { File(pasta, nome).delete() }
    }

    override suspend fun limpar(emUso: Set<String>) = withContext(Dispatchers.IO) {
        // Uma foto recente pode ser de um cadastro ainda aberto na tela.
        val limite = System.currentTimeMillis() - UM_DIA_MS
        pasta.listFiles().orEmpty().filter { it.name !in emUso && it.lastModified() < limite }.forEach { it.delete() }
    }

    companion object {
        private const val LADO = 384
        private const val UM_DIA_MS = 24 * 60 * 60 * 1000L

        private fun pasta(context: Context) = File(context.filesDir, "fotos")

        fun endereco(context: Context, nome: String): String = Uri.fromFile(File(pasta(context), nome)).toString()
    }
}
