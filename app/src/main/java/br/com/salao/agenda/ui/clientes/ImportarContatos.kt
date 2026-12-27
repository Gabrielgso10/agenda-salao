package br.com.salao.agenda.ui.clientes

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import br.com.salao.agenda.contatos.AgendaDoCelular
import br.com.salao.agenda.contatos.Contato
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.NovaCliente
import br.com.salao.agenda.domain.Telefone
import br.com.salao.agenda.domain.semAcentos
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.components.Avatar
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.Desenho
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.Ficha
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.components.coresDoCampo
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.Painel
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.PainelTopo
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.encolhe
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.rememberCascata
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Com a permissão já dada, completa as fotos de quem foi cadastrado ou importado sem uma. Não pede nada. */
@Composable
fun FotosQueFaltam(vm: SalaoViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (podeLerContatos(context)) vm.conferirFotos { AgendaDoCelular.ler(context.contentResolver) }
    }
}

private fun podeLerContatos(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

/** Devolve a ação que começa a importação: pede a permissão, se faltar, e abre a escolha dos contatos. */
@Composable
fun importacaoDeContatos(vm: SalaoViewModel, clientes: List<Cliente>, origem: () -> Rect?): () -> Unit {
    val context = LocalContext.current
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    var negada by rememberSaveable { mutableStateOf(false) }
    val pedido = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedida ->
        if (concedida) escolhendo = true else negada = true
    }

    if (escolhendo) EscolherContatos(vm, clientes, origem, aoFechar = { escolhendo = false })
    if (negada) {
        // Depois de duas recusas o Android não mostra mais a pergunta; só as configurações resolvem.
        val podePedir = remember {
            (context as? Activity)?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CONTACTS) } == true
        }
        Confirmacao(
            titulo = "O app precisa ver seus contatos",
            texto = if (podePedir) {
                "Sem essa permissão não dá para listar os contatos. Só quem você escolher entra no cadastro."
            } else {
                "Nas configurações, toque em Permissões, depois em Contatos, e escolha Permitir. Só quem você escolher entra no cadastro."
            },
            acao = if (podePedir) "Permitir" else "Abrir configurações",
            aoConfirmar = { fechar ->
                fechar()
                if (podePedir) {
                    pedido.launch(Manifest.permission.READ_CONTACTS)
                } else {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }
            },
            aoFechar = { negada = false },
        )
    }

    return {
        if (podeLerContatos(context)) escolhendo = true else pedido.launch(Manifest.permission.READ_CONTACTS)
    }
}

private sealed interface Leitura {
    data object Lendo : Leitura
    data object Falhou : Leitura
    data class Pronta(val contatos: List<Contato>) : Leitura
}

@Composable
private fun EscolherContatos(vm: SalaoViewModel, clientes: List<Cliente>, origem: () -> Rect?, aoFechar: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val leitura by produceState<Leitura>(Leitura.Lendo) {
        value = try {
            val lidos = withContext(Dispatchers.IO) { AgendaDoCelular.ler(resolver) }
            // Quem já é cliente ganha a foto mesmo que nada seja importado agora.
            vm.trazerFotos { lidos }
            Leitura.Pronta(lidos)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Só o tipo do erro: a mensagem vem do provedor e poderia trazer dados de um contato.
            Log.e("ImportarContatos", "Falha ao ler os contatos: ${e.javaClass.simpleName}")
            Leitura.Falhou
        }
    }
    val contatos = (leitura as? Leitura.Pronta)?.contatos.orEmpty()
    val comTelefone = remember(clientes) { clientes.mapNotNull { c -> Telefone.ler(c.telefone)?.let { c.nome to it } } }
    val telefonesClientes = remember(comTelefone) { comTelefone.map { it.second } }
    val nomesClientes = remember(clientes) { clientes.map { it.nome.semAcentos() }.toSet() }
    val dddSugerido = remember(contatos, telefonesClientes) {
        AgendaDoCelular.dddMaisComum(telefonesClientes + contatos.flatMap { it.telefones })
    }
    var dddDigitado by rememberSaveable { mutableStateOf<String?>(null) }
    val ddd = dddDigitado ?: dddSugerido
    /** Contato cujo telefone já está no cadastro e o nome da cliente que o usa; o mesmo nome tem preferência. */
    val cadastradas = remember(contatos, comTelefone, ddd) {
        val donas = comTelefone.groupBy({ it.second.chave(ddd) }, { it.first })
        buildMap {
            contatos.forEach { c ->
                val nomes = c.telefones.flatMap { donas[it.chave(ddd)].orEmpty() }
                if (nomes.isNotEmpty()) put(c.id, nomes.firstOrNull { it.semAcentos() == c.nome.semAcentos() } ?: nomes.first())
            }
        }
    }

    var busca by rememberSaveable { mutableStateOf("") }
    /** Contato escolhido e a posição do telefone que vai para o cadastro. */
    var marcados by rememberSaveable { mutableStateOf(emptyMap<Long, Int>()) }
    var enviando by remember { mutableStateOf(false) }

    var confirmarTodos by rememberSaveable { mutableStateOf(false) }

    val visiveis = remember(contatos, busca) { filtrar(contatos, busca) }
    val livres = remember(visiveis, cadastradas) { visiveis.filter { it.id !in cadastradas } }
    val escolhidos = remember(contatos, marcados, cadastradas) {
        contatos.filter { it.id in marcados && it.id !in cadastradas }
            .map { it to (it.telefones.getOrNull(marcados.getValue(it.id)) ?: it.telefones.first()) }
    }
    val faltaDdd = escolhidos.any { it.second is Telefone.SemDdd }

    Folha(
        titulo = "Importar dos contatos",
        subtitulo = "Marque quem é cliente ou importe todos",
        origem = origem,
        corOrigem = PainelTopo,
        aoFechar = aoFechar,
        rolavel = false,
        rodape = if (contatos.isEmpty()) null else { fechar ->
            fun importar(lista: List<Pair<Contato, Telefone>>) {
                if (enviando) return
                enviando = true
                vm.importarClientes(lista.map { (c, t) -> NovaCliente(c.nome, t.texto(ddd)) }) { deuCerto ->
                    if (deuCerto) {
                        vm.trazerFotos { contatos }
                        fechar()
                    } else {
                        enviando = false
                    }
                }
            }
            AnimatedVisibility(faltaDdd, enter = expandVertically(Movimento.amplo()) + fadeIn(), exit = shrinkVertically(Movimento.amplo()) + fadeOut()) {
                CampoDdd(ddd) { dddDigitado = it }
            }
            if (escolhidos.isEmpty()) {
                // Nada marcado: o botão oferece todos os que estão na lista, ou só os encontrados pela busca.
                Botao(
                    when {
                        livres.isEmpty() && visiveis.isEmpty() -> "Nenhum contato para importar"
                        livres.isEmpty() -> "Nenhum contato novo"
                        livres.size == 1 -> "Importar 1 contato"
                        busca.isBlank() -> "Importar todos os ${livres.size} contatos"
                        else -> "Importar os ${livres.size} encontrados"
                    },
                    onClick = { confirmarTodos = true },
                    estilo = EstiloBotao.SUAVE,
                    icone = Icons.Rounded.GroupAdd,
                    enabled = livres.isNotEmpty() && !enviando,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Botao(
                    if (escolhidos.size == 1) "Importar 1 cliente" else "Importar ${escolhidos.size} clientes",
                    onClick = {
                        if (faltaDdd && !Telefone.dddValido(ddd)) vm.avisar("Informe o DDD com dois números, ex.: 11.") else importar(escolhidos)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (confirmarTodos) {
                val todos = livres.map { it to it.telefones.first() }
                val algumSemDdd = todos.any { it.second is Telefone.SemDdd }
                Confirmacao(
                    titulo = if (todos.size == 1) "Importar 1 contato?" else "Importar ${todos.size} contatos?",
                    texto = "Todos entram como clientes, inclusive família, empresas e serviços, e passam a fazer parte do backup no Google, se você usar. " +
                        "Para tirar alguém depois, é preciso excluir um por um.",
                    acao = "Importar",
                    acaoLiberada = todos.isNotEmpty() && (!algumSemDdd || Telefone.dddValido(ddd)),
                    aoConfirmar = { fecharPergunta ->
                        fecharPergunta()
                        importar(todos)
                    },
                    aoFechar = { confirmarTodos = false },
                    extra = if (algumSemDdd) ({ CampoDdd(ddd) { dddDigitado = it } }) else null,
                )
            }
        },
    ) {
        when {
            leitura is Leitura.Lendo -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.semantics { contentDescription = "Lendo os contatos" })
            }
            leitura is Leitura.Falhou ->
                Vazio("Não foi possível ler os contatos", "Confira nas configurações do celular se o app tem permissão e tente de novo.", Desenho.CLIENTES)
            contatos.isEmpty() ->
                Vazio("Nenhum contato com telefone", "Só aparecem aqui os contatos salvos com nome e número.", Desenho.CLIENTES)
            else -> {
                CampoBusca(busca) { busca = it }
                Resumo(
                    quantidade = visiveis.size,
                    todosMarcados = livres.isNotEmpty() && livres.all { it.id in marcados },
                    podeMarcar = livres.isNotEmpty(),
                    aoMarcar = { marcados = livres.associate { it.id to 0 } + marcados },
                    aoDesmarcar = { marcados = marcados - livres.map { it.id }.toSet() },
                )
                val cascata = rememberCascata()
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(visiveis, key = { _, c -> c.id }) { i, c ->
                        LinhaDeContato(
                            c,
                            ddd = ddd,
                            telefoneEscolhido = marcados[c.id],
                            cadastradaComo = cadastradas[c.id],
                            nomeRepetido = c.nome.semAcentos() in nomesClientes,
                            aoAlternar = { marcados = if (c.id in marcados) marcados - c.id else marcados + (c.id to 0) },
                            aoEscolherTelefone = { marcados = marcados + (c.id to it) },
                            modifier = Modifier.animateItem(fadeInSpec = cascata.surgir).entrada(cascata, i),
                        )
                    }
                }
            }
        }
    }
}

private fun filtrar(contatos: List<Contato>, busca: String): List<Contato> {
    val nome = busca.semAcentos()
    val digitos = busca.filter(Char::isDigit)
    if (nome.isEmpty()) return contatos
    return contatos.filter { c ->
        c.nome.semAcentos().contains(nome) ||
            (digitos.isNotEmpty() && c.telefones.any { t -> t.texto("").filter(Char::isDigit).contains(digitos) })
    }
}

@Composable
private fun CampoDdd(ddd: String, aoMudar: (String) -> Unit) {
    Campo(
        ddd, { aoMudar(it.filter(Char::isDigit).take(2)) }, "DDD dos números sem DDD",
        KeyboardType.Number, icone = Icons.Rounded.Phone, erro = !Telefone.dddValido(ddd),
    )
}

@Composable
private fun CampoBusca(busca: String, aoMudar: (String) -> Unit) {
    OutlinedTextField(
        value = busca,
        onValueChange = aoMudar,
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            AnimatedVisibility(busca.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                IconButton(onClick = { aoMudar("") }) { Icon(Icons.Rounded.Close, contentDescription = "Limpar busca") }
            }
        },
        placeholder = { Text("Buscar nos contatos") },
        singleLine = true,
        shape = CircleShape,
        colors = coresDoCampo(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Resumo(quantidade: Int, todosMarcados: Boolean, podeMarcar: Boolean, aoMarcar: () -> Unit, aoDesmarcar: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when (quantidade) {
                0 -> "Nenhum contato encontrado"
                1 -> "1 contato"
                else -> "$quantidade contatos"
            },
            style = MaterialTheme.typography.bodyMedium, color = TintaSuave, modifier = Modifier.weight(1f),
        )
        if (podeMarcar) {
            Botao(
                if (todosMarcados) "Desmarcar todos" else "Marcar todos",
                onClick = if (todosMarcados) aoDesmarcar else aoMarcar,
                estilo = EstiloBotao.TEXTO,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinhaDeContato(
    c: Contato,
    ddd: String,
    telefoneEscolhido: Int?,
    cadastradaComo: String?,
    nomeRepetido: Boolean,
    aoAlternar: () -> Unit,
    aoEscolherTelefone: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cadastrada = cadastradaComo != null
    val marcado = telefoneEscolhido != null && !cadastrada
    val interacao = remember { MutableInteractionSource() }
    val fundo by animateColorAsState(if (marcado) PainelTopo else if (cadastrada) Painel else PainelAlto, label = "contato")
    val telefone = c.telefones.getOrNull(telefoneEscolhido ?: 0) ?: c.telefones.first()
    Column(
        modifier.fillMaxWidth().encolhe(interacao).clip(RoundedCornerShape(20.dp)).background(fundo)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(marcado, interacao, ripple(), enabled = !cadastrada, role = Role.Checkbox, onValueChange = { aoAlternar() })
                .heightIn(min = 68.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Avatar(c.nome, Modifier.graphicsLayer { alpha = if (cadastrada) 0.5f else 1f }, foto = c.foto)
            Column(Modifier.weight(1f)) {
                Text(
                    c.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (cadastrada) TintaSuave else Color.Unspecified,
                )
                Text(
                    when {
                        telefone is Telefone.SemDdd && !Telefone.dddValido(ddd) -> "${telefone.numero.dropLast(4)}-${telefone.numero.takeLast(4)}, sem DDD"
                        else -> telefone.texto(ddd)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = TintaSuave,
                )
                if (nomeRepetido && !cadastrada) {
                    Text("Já existe uma cliente com esse nome", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
                }
                if (cadastradaComo != null) {
                    val mesmaPessoa = cadastradaComo.semAcentos() == c.nome.semAcentos()
                    Etiqueta(
                        if (mesmaPessoa) "Já cadastrada" else "Telefone já cadastrado para $cadastradaComo",
                        Verde, Modifier.padding(top = 4.dp),
                    )
                    if (!mesmaPessoa) {
                        Text(
                            "Se for outra pessoa, cadastre em Nova cliente",
                            style = MaterialTheme.typography.bodySmall, color = TintaSuave, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            if (!cadastrada) Marca(marcado)
        }
        AnimatedVisibility(
            marcado && c.telefones.size > 1,
            enter = expandVertically(Movimento.amplo()) + fadeIn(),
            exit = shrinkVertically(Movimento.amplo()) + fadeOut(),
        ) {
            FlowRow(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                c.telefones.forEachIndexed { i, t ->
                    Ficha(t.texto(ddd), selecionada = i == telefoneEscolhido, onClick = { aoEscolherTelefone(i) })
                }
            }
        }
    }
}

/** Círculo que se enche quando o contato é escolhido. */
@Composable
private fun Marca(marcado: Boolean) {
    val cheio by animateFloatAsState(if (marcado) 1f else 0f, Movimento.elastico(), label = "marca")
    Box(Modifier.size(28.dp).border(2.dp, if (marcado) Blush else TintaSuave, CircleShape), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(28.dp)
                .graphicsLayer { scaleX = cheio; scaleY = cheio; alpha = cheio.coerceIn(0f, 1f) }
                .background(Blush, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = SobreBlush, modifier = Modifier.size(18.dp))
        }
    }
}
