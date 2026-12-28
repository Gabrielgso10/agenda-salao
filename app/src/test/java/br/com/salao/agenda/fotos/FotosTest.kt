package br.com.salao.agenda.fotos

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.contatos.Contato
import br.com.salao.agenda.contatos.fotosParaClientes
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.GuardaFotos
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.domain.Telefone
import br.com.salao.agenda.ui.ContatosFalsos
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.clientes.ClientesScreen
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class FotosTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(app as Context, SalaoDatabase::class.java).allowMainThreadQueries().build()
    private val fotos = FotosNoCelular(app)
    private val repo = SalaoRepository(db, fotos = fotos)
    private val pasta = File(app.filesDir, "fotos")

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    /** Metade de cima vermelha, metade de baixo azul. */
    private fun imagem(largura: Int, altura: Int, orientacao: Int? = null): String {
        val b = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
        for (y in 0 until altura) for (x in 0 until largura) b.setPixel(x, y, if (y < altura / 2) Color.RED else Color.BLUE)
        val f = File.createTempFile("imagem", ".jpg", app.cacheDir)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (orientacao != null) ExifInterface(f.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "$orientacao"); saveAttributes() }
        return Uri.fromFile(f).toString()
    }

    private fun cliente(id: Long, nome: String, telefone: String, foto: String? = null) =
        Cliente(id, nome, telefone, cadastradoEm = "2026-12-27", foto = foto)

    private fun contato(id: Long, nome: String, telefone: String, foto: String? = "foto$id") =
        Contato(id, nome, listOf(Telefone.ler(telefone)!!), foto)

    private fun unica() = runBlocking { repo.clientes.first().single() }

    @Test fun guardaUmaCopiaQuadradaEPequena() = runBlocking {
        val nome = fotos.guardar(imagem(1200, 900))!!
        val b = BitmapFactory.decodeFile(File(pasta, nome).path)
        assertEquals(b.width, b.height)
        assertTrue("${b.width}", b.width in 380..388)
    }

    @Test fun respeitaOGiroDaCamera() = runBlocking {
        val nome = fotos.guardar(imagem(400, 400, ExifInterface.ORIENTATION_ROTATE_90))!!
        val b = BitmapFactory.decodeFile(File(pasta, nome).path)
        // Girando 90° para a direita, o que estava em cima vai para a direita.
        assertTrue(Color.red(b.getPixel(b.width - 20, b.height / 2)) > 200)
        assertTrue(Color.blue(b.getPixel(20, b.height / 2)) > 200)
    }

    @Test fun arquivoQueNaoEImagemEhRecusadoSemSobras() = runBlocking {
        val f = File(app.cacheDir, "texto.jpg").apply { writeText("isto não é uma imagem") }
        assertNull(fotos.guardar(Uri.fromFile(f).toString()))
        assertNull(fotos.guardar("file:///nao/existe.jpg"))
        assertTrue(pasta.listFiles().orEmpty().isEmpty())
    }

    @Test fun contatoCertoParaCadaCliente() {
        val achadas = fotosParaClientes(
            listOf(
                cliente(1, "Ana Souza", "(11) 98765-0001"), // único contato com esse número, nome diferente
                cliente(2, "Maria", "11 98765-0002"),
                cliente(3, "Filha", "11 98765-0002"), // usa o número da mãe
                cliente(4, "Bia", "11 98765-0004", foto = ""), // foto removida de propósito
                cliente(5, "Cris", "11 98765-0005"), // número dividido, e nenhum contato tem o nome dela
                cliente(6, "Sem telefone", ""),
            ),
            listOf(
                contato(1, "Ana cliente", "+55 11 98765-0001"), contato(2, "Maria", "98765-0002"), contato(4, "Bia", "11 98765-0004"),
                contato(5, "Casa", "11 98765-0005"), contato(6, "Trabalho", "11 98765-0005"),
            ),
        )
        assertEquals(mapOf(1L to "foto1", 2L to "foto2"), achadas)
    }

    @Test fun trocarRemoverEExcluirNaoDeixamArquivos() = runBlocking {
        val primeira = fotos.guardar(imagem(50, 50))!!
        val id = repo.cadastrarCliente("Ana", "", primeira)
        repo.editarCliente(id, "Ana Souza", "")
        assertEquals("Editar o nome mantém a foto", primeira, unica().foto)
        val segunda = fotos.guardar(imagem(50, 50))!!
        repo.editarCliente(id, "Ana", "", segunda)
        assertEquals(listOf(segunda), pasta.list()!!.toList())
        repo.excluirCliente(id)
        assertTrue(pasta.list()!!.isEmpty())
    }

    @Test fun fotoRemovidaNaoVoltaDosContatos() = runBlocking {
        val id = repo.cadastrarCliente("Ana", "11 98765-0001")
        val agenda = listOf(contato(1, "Ana", "11 98765-0001", imagem(50, 50)))
        repo.trazerFotos(agenda)
        assertTrue(!unica().foto.isNullOrEmpty())
        repo.editarCliente(id, "Ana", "11 98765-0001", "")
        repo.trazerFotos(agenda)
        assertEquals("", unica().foto)
        assertTrue(pasta.list()!!.isEmpty())
    }

    /** Prende a cópia da imagem até o teste mandar seguir, e faz [durante] nesse intervalo. */
    private fun trazendo(durante: suspend (SalaoRepository) -> Unit) = runBlocking {
        val copiando = CompletableDeferred<Unit>()
        val seguir = CompletableDeferred<Unit>()
        val lento = object : GuardaFotos by fotos {
            override suspend fun guardar(origem: String): String? {
                copiando.complete(Unit)
                seguir.await()
                return fotos.guardar(origem)
            }
        }
        val repo = SalaoRepository(db, fotos = lento)
        repo.cadastrarCliente("Ana", "11 98765-0001")
        val tarefa = launch { repo.trazerFotos(listOf(contato(1, "Ana", "11 98765-0001", imagem(50, 50)))) }
        copiando.await()
        durante(repo)
        seguir.complete(Unit)
        tarefa.join()
    }

    @Test fun restaurarDuranteACopiaNaoDaAFotoParaOutraPessoa() {
        trazendo { repo ->
            val dados = repo.exportar()
            repo.importar(dados.copy(clientes = dados.clientes.map { it.copy(nome = "Bia", telefone = "11 98765-0002") }))
        }
        assertEquals("Bia", unica().nome)
        assertNull(unica().foto)
        assertTrue(pasta.list().orEmpty().isEmpty())
    }

    @Test fun trocarOTelefoneDuranteACopiaDescartaAFoto() {
        trazendo { it.editarCliente(unica().id, "Ana", "11 98765-0009") }
        assertNull(unica().foto)
        assertTrue(pasta.list().orEmpty().isEmpty())
    }

    /** O formulário já estava aberto quando a foto chegou; salvar sem mexer na foto não pode apagá-la. */
    @Test fun salvarOFormularioMantemAFotoQueChegouNesseMeioTempo() = runBlocking {
        val id = repo.cadastrarCliente("Ana", "11 98765-0001")
        repo.trazerFotos(listOf(contato(1, "Ana", "11 98765-0001", imagem(50, 50))))
        val automatica = unica().foto!!
        repo.editarCliente(id, "Ana Souza", "11 98765-0001", null)
        assertEquals(automatica, unica().foto)
        assertTrue(File(pasta, automatica).exists())
    }

    @Test fun panoramicaExtremaNaoOcupaAMemoriaInteira() {
        val f = File(app.cacheDir, "panorama.jpg")
        f.outputStream().use { Bitmap.createBitmap(30_000, 400, Bitmap.Config.RGB_565).compress(Bitmap.CompressFormat.JPEG, 50, it) }
        val b = Imagem.quadrada(app.contentResolver, Uri.fromFile(f), 384)!!
        // 400 de altura caberia inteiro; a redução pela metade mostra que o limite de pixels agiu.
        assertEquals(200, b.width)
        assertEquals(200, b.height)
    }

    /** Depois de restaurar outra planilha, o mesmo id pode ser de outra pessoa. */
    @Test fun restaurarSoMantemAFotoDaMesmaCliente() = runBlocking {
        val foto = fotos.guardar(imagem(50, 50))
        repo.cadastrarCliente("Ana", "", foto)
        val copia = repo.exportar()
        repo.importar(copia.copy(clientes = copia.clientes.map { it.copy(foto = null) }))
        assertEquals(foto, unica().foto)
        repo.importar(copia.copy(clientes = copia.clientes.map { it.copy(nome = "Bia", foto = null) }))
        assertNull(unica().foto)
    }

    @Test fun limpaSoFotosAntigasSemUso() = runBlocking {
        val (usada, antiga, recente) = List(3) { fotos.guardar(imagem(50, 50))!! }
        listOf(usada, antiga).forEach { File(pasta, it).setLastModified(System.currentTimeMillis() - 48 * 3_600_000L) }
        fotos.limpar(setOf(usada))
        assertEquals(setOf(usada, recente), pasta.list()!!.toSet())
    }

    /** Quem foi importado antes da 0.7.3 ganha a foto só de abrir a aba, porque a permissão já foi dada. */
    @Test fun abrirClientesTrazAFotoDeQuemJaEstavaCadastrada() {
        runBlocking { repo.cadastrarCliente("Ana", "(11) 98765-0001") }
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(
            ContactsContract.AUTHORITY, ContatosFalsos(listOf(Triple(1L, "Ana", "11 98765-0001")), mapOf(1L to imagem(50, 50))),
        )
        compose.setContent { TemaSalao { ComPalco { ClientesScreen(vm) } } }
        esperarFoto()
    }

    @Test fun escolheFotoDaGaleriaAoCadastrar() {
        val escolhida = Uri.parse(imagem(50, 50))
        val galeria = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    dispatchResult(requestCode, escolhida)
                }
            }
        }
        runBlocking { repo.cadastrarCliente("Ana", "") }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides galeria) {
                TemaSalao { ComPalco { ClientesScreen(vm) } }
            }
        }
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        esperar("Editar")
        compose.onNodeWithText("Editar").performClick()
        esperar("Escolher foto")
        compose.onNodeWithText("Escolher foto").performClick()
        esperar("Trocar foto")
        assertNull("Só vale depois de salvar", unica().foto)
        compose.onNodeWithText("Salvar").performClick()
        esperarFoto()
        assertNotNull(BitmapFactory.decodeFile(File(pasta, unica().foto!!).path))
    }

    private fun esperarFoto() = compose.waitUntil(5_000) {
        compose.waitForIdle() // deixa andar o que está na fila da tela
        !unica().foto.isNullOrEmpty()
    }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
}
