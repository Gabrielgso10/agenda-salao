package br.com.salao.agenda.ui

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.ui.clientes.ClientesScreen
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ImportarContatosTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(app as Context, SalaoDatabase::class.java).allowMainThreadQueries().build()
    private val repo = SalaoRepository(db)

    private val vm by lazy { SalaoViewModel(repo) }

    // Só encerra as consultas: fechar o banco com uma em andamento faria o teste seguinte falhar.
    @After fun encerrar() = vm.viewModelScope.cancel()

    private fun abrir(vararg contatos: Triple<Long, String, String>) {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, ContatosFalsos(contatos.toList()))
        compose.setContent { TemaSalao { ComPalco { ClientesScreen(vm) } } }
        esperar("Importar dos contatos")
        compose.onNodeWithText("Importar dos contatos").performClick()
    }

    private fun clientes() = runBlocking { repo.clientes.first() }.map { it.nome to it.telefone }

    @Test fun importaSoQuemFoiEscolhido() {
        abrir(Triple(1, "Ana", "+55 11 98765-0001"), Triple(2, "Bia", "11 98765-0002"), Triple(3, "Encanador", "11 98765-0003"))
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        compose.onNodeWithText("Bia").performClick()
        compose.onNodeWithText("Importar 2 clientes").performClick()
        compose.waitUntil(5_000) { clientes().size == 2 }
        assertEquals(listOf("Ana" to "(11) 98765-0001", "Bia" to "(11) 98765-0002"), clientes())
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Encanador").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun importaTodosDeUmaVezDepoisDeConfirmar() {
        runBlocking { repo.cadastrarCliente("Ana do salão", "11 98765-0001") }
        abrir(Triple(1, "Ana", "11 98765-0001"), Triple(2, "Bia", "11 98765-0002"), Triple(3, "Cris", "98765-0003"))
        esperar("Importar todos os 2 contatos")
        compose.onNodeWithText("Importar todos os 2 contatos").performClick()
        esperar("Importar 2 contatos?")
        assertEquals("Nada entra antes de confirmar", 1, clientes().size)
        compose.onNodeWithText("DDD dos números sem DDD").performTextReplacement("2")
        compose.onNodeWithText("Importar").assertIsNotEnabled()
        compose.onNodeWithText("DDD dos números sem DDD").performTextReplacement("21")
        compose.onNodeWithText("Importar").performClick()
        compose.waitUntil(5_000) { clientes().size == 3 }
        assertEquals(listOf("Ana do salão" to "11 98765-0001", "Bia" to "(11) 98765-0002", "Cris" to "(21) 98765-0003"), clientes())
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Importar 2 contatos?").fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Buscar nos contatos").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun comBuscaImportarTodosValeSoParaOsEncontrados() {
        abrir(Triple(1, "Ana cliente", "11 98765-0001"), Triple(2, "Bia cliente", "11 98765-0002"), Triple(3, "Encanador", "11 98765-0003"))
        esperar("Encanador")
        compose.onNodeWithText("Buscar nos contatos").performTextInput("cliente")
        esperar("Importar os 2 encontrados")
        compose.onNodeWithText("Importar os 2 encontrados").performClick()
        esperar("Importar 2 contatos?")
        compose.onNodeWithText("Importar").performClick()
        compose.waitUntil(5_000) { clientes().size == 2 }
        assertEquals(listOf("Ana cliente", "Bia cliente"), clientes().map { it.first })
    }

    @Test fun quemJaEstaCadastradaNaoPodeSerEscolhida() {
        runBlocking { repo.cadastrarCliente("aninha", "11 98765-0001") }
        abrir(Triple(1, "Aninha", "+55 11 98765-0001"), Triple(2, "Bia", "11 98765-0002"))
        esperar("Já cadastrada")
        compose.onNodeWithText("Aninha").assertIsNotEnabled()
        compose.onNodeWithText("Marcar todos").performClick()
        compose.onNodeWithText("Importar 1 cliente").assertIsEnabled()
    }

    @Test fun filhaComOTelefoneDaMaeMostraDeQuemEONumero() {
        runBlocking { repo.cadastrarCliente("Maria", "11 98765-0001") }
        abrir(Triple(1, "Maria", "11 98765-0001"), Triple(2, "Filha", "11 98765-0001"))
        esperar("Telefone já cadastrado para Maria")
        compose.onNodeWithText("Já cadastrada").assertExists()
        compose.onNodeWithText("Se for outra pessoa, cadastre em Nova cliente", substring = true).assertExists()
        compose.onNodeWithText("Filha").assertIsNotEnabled()
        compose.onNodeWithText("Nenhum contato novo").assertIsNotEnabled()
    }

    @Test fun numeroSemDddUsaODddDigitado() {
        abrir(Triple(1, "Ana", "98765-0001"))
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        compose.onNodeWithText("DDD dos números sem DDD").performTextReplacement("1")
        compose.onNodeWithText("Importar 1 cliente").performClick()
        compose.waitForIdle()
        assertEquals("Sem o DDD completo nada é gravado", emptyList<Any>(), clientes())
        compose.onNodeWithText("DDD dos números sem DDD").performTextReplacement("21")
        compose.onNodeWithText("Importar 1 cliente").performClick()
        compose.waitUntil(5_000) { clientes().isNotEmpty() }
        assertEquals(listOf("Ana" to "(21) 98765-0001"), clientes())
    }

    @Test fun permiteTrocarOTelefoneDoContato() {
        abrir(Triple(1, "Ana", "11 98765-0001"), Triple(1, "Ana", "11 98765-0009"))
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        esperar("(11) 98765-0009")
        compose.onNodeWithText("(11) 98765-0009").performClick()
        compose.onNodeWithText("Importar 1 cliente").performClick()
        compose.waitUntil(5_000) { clientes().isNotEmpty() }
        assertEquals(listOf("Ana" to "(11) 98765-0009"), clientes())
    }

    /** A busca muda o que aparece, não o que já foi escolhido. */
    @Test fun buscaSemAcentoMantemAEscolha() {
        abrir(Triple(1, "Ana", "11 98765-0001"), Triple(2, "Érica", "11 98765-0002"))
        esperar("Ana")
        compose.onNodeWithText("Ana").performClick()
        compose.onNodeWithText("Buscar nos contatos").performTextInput("eri")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ana").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Marcar todos").performClick()
        compose.onNodeWithText("Importar 2 clientes").assertIsEnabled()
    }

    @Test fun avisaQuandoNaoHaContatos() {
        abrir()
        esperar("Nenhum contato com telefone")
    }

    @Test fun falhaDaAgendaNaoFechaOApp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, ContatosFalsos(null))
        compose.setContent { TemaSalao { ComPalco { ClientesScreen(vm) } } }
        esperar("Importar dos contatos")
        compose.onNodeWithText("Importar dos contatos").performClick()
        esperar("Não foi possível ler os contatos")
        val registro = ShadowLog.getLogsForTag("ImportarContatos").single()
        assertEquals("Falha ao ler os contatos: SecurityException", registro.msg)
        assertNull("O texto do provedor não pode ir para o registro do celular", registro.throwable)
    }

    @Test fun recusarAPermissaoExplicaEOfereceOCaminho() {
        val recusa = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    assertEquals(Manifest.permission.READ_CONTACTS, input)
                    dispatchResult(requestCode, false)
                }
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides recusa) {
                TemaSalao { ComPalco { ClientesScreen(vm) } }
            }
        }
        esperar("Importar dos contatos")
        compose.onNodeWithText("Importar dos contatos").performClick()
        esperar("O app precisa ver seus contatos")
        compose.onNodeWithText("Abrir configurações").performClick()
        compose.waitForIdle()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
}

/** Responde como a agenda do Android; com a lista nula, recusa como se a permissão tivesse sido retirada. */
class ContatosFalsos(private val contatos: List<Triple<Long, String, String>>?, private val fotos: Map<Long, String> = emptyMap()) : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
        val lista = contatos ?: throw SecurityException("Contato Sigiloso 11 98765-0001")
        return MatrixCursor(p!!).apply {
            lista.forEach { (id, nome, numero) ->
                addRow(p.map { when (it) { Phone.CONTACT_ID -> id; Phone.DISPLAY_NAME_PRIMARY -> nome; Phone.NUMBER -> numero; Phone.PHOTO_URI -> fotos[id]; else -> 0 } })
            }
        }
    }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
