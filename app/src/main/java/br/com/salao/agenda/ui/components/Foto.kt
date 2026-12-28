package br.com.salao.agenda.ui.components

import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.fotos.FotosNoCelular
import br.com.salao.agenda.fotos.Imagem
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Nome do arquivo da foto de cada cliente que tem uma. */
val LocalFotos = staticCompositionLocalOf<Map<Long, String>> { emptyMap() }

fun fotosDe(clientes: List<Cliente>): Map<Long, String> =
    clientes.filter { !it.foto.isNullOrEmpty() }.associate { it.id to it.foto!! }

/** Endereço da foto guardada, ou null se a cliente não tiver. */
@Composable
fun fotoDaCliente(clienteId: Long): String? = LocalFotos.current[clienteId]?.let { enderecoDaFoto(it) }

@Composable
fun enderecoDaFoto(arquivo: String?): String? =
    arquivo?.takeIf { it.isNotEmpty() }?.let { FotosNoCelular.endereco(LocalContext.current, it) }

private const val LADO = 256
private val prontas = LruCache<String, ImageBitmap>(60)

/** Lê a foto fora da tela. As já vistas aparecem na hora, sem piscar as iniciais ao rolar a lista. */
@Composable
internal fun lembrarFoto(endereco: String?): ImageBitmap? {
    val resolver = LocalContext.current.contentResolver
    var foto by remember(endereco) { mutableStateOf(endereco?.let(prontas::get)) }
    LaunchedEffect(endereco) {
        if (endereco == null || foto != null) return@LaunchedEffect
        try {
            foto = withContext(Dispatchers.IO) { Imagem.quadrada(resolver, Uri.parse(endereco), LADO)?.asImageBitmap() }
                ?.also { prontas.put(endereco, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Fotos", "Não foi possível mostrar a foto: ${e.javaClass.simpleName}")
        }
    }
    return foto
}
