package br.com.salao.agenda.ui.clientes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.combinaComBusca
import br.com.salao.agenda.domain.mesmoNome
import br.com.salao.agenda.domain.mesmoTelefone
import br.com.salao.agenda.ui.FOLGA_DA_BARRA
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.SombraDaBarra
import br.com.salao.agenda.ui.components.Avatar
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.BotaoFlutuante
import br.com.salao.agenda.ui.components.CHAVE_BOTAO
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.Desenho
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.Observacao
import br.com.salao.agenda.ui.components.Origens
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.components.coresDoCampo
import br.com.salao.agenda.ui.components.enderecoDaFoto
import br.com.salao.agenda.ui.components.origem
import br.com.salao.agenda.ui.pedido.PedidoDialog
import br.com.salao.agenda.ui.pedido.corDaSituacao
import br.com.salao.agenda.ui.pedido.lembrarPedido
import br.com.salao.agenda.ui.pedido.situacaoPorExtenso
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.rememberCascata
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val PEDIDOS_RECENTES = 3
private const val CHAVE_IMPORTAR = "importar"
private val DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
fun ClientesScreen(vm: SalaoViewModel) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val pedidos by vm.pedidos.collectAsStateWithLifecycle()
    var busca by rememberSaveable { mutableStateOf("") }
    var novo by rememberSaveable { mutableStateOf(false) }
    var excluir by remember { mutableStateOf<Cliente?>(null) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var abertoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var expandidaId by rememberSaveable { mutableStateOf<Long?>(null) }
    val origens = remember { Origens() }
    FotosQueFaltam(vm)
    val importar = importacaoDeContatos(vm, clientes) { origens.de(CHAVE_IMPORTAR) }

    val porCliente = remember(pedidos) { pedidos.groupBy { it.clienteId } }
    val filtradas = remember(clientes, busca) {
        clientes.filter { combinaComBusca(it.nome, it.telefone, busca) }
    }
    val lista = rememberLazyListState()
    val cascata = rememberCascata(clientes.isNotEmpty())

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = busca,
                onValueChange = { busca = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    AnimatedVisibility(busca.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                        IconButton(onClick = { busca = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Limpar busca") }
                    }
                },
                placeholder = { Text("Buscar por nome ou telefone") },
                singleLine = true,
                shape = CircleShape,
                colors = coresDoCampo(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (filtradas.isEmpty()) {
                if (clientes.isEmpty()) {
                    Vazio("Suas clientes ficam aqui", "Cadastre a primeira ou traga dos contatos do celular.", Desenho.CLIENTES, Modifier.entrada(cascata, 4))
                } else {
                    Vazio("Nenhuma cliente encontrada", "Confira o nome ou o telefone digitado.", Desenho.CLIENTES)
                }
            }
            LazyColumn(
                state = lista,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FOLGA_DA_BARRA),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = CHAVE_IMPORTAR) {
                    Botao(
                        "Importar dos contatos", onClick = importar, estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.Contacts,
                        modifier = Modifier.origem(origens, CHAVE_IMPORTAR).fillMaxWidth(),
                    )
                }
                itemsIndexed(filtradas, key = { _, c -> c.id }) { i, c ->
                    Box(Modifier.animateItem(fadeInSpec = cascata.surgir).entrada(cascata, i)) {
                        CartaoCliente(
                            c,
                            porCliente[c.id].orEmpty(),
                            expandida = expandidaId == c.id,
                            origens = origens,
                            aoAlternar = { expandidaId = if (expandidaId == c.id) null else c.id },
                            aoAbrir = { abertoId = it },
                            aoEditar = { editandoId = c.id },
                            aoExcluir = { excluir = c },
                        )
                    }
                }
            }
        }
        SombraDaBarra()
        BotaoFlutuante(
            "Nova cliente", Icons.Rounded.PersonAdd, onClick = { novo = true }, origens = origens, lista = lista,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding(),
        )
    }

    if (novo) ClienteDialog(vm, cliente = null, origem = { origens.de(CHAVE_BOTAO) }, aoFechar = { novo = false })
    clientes.firstOrNull { it.id == editandoId }?.let { c ->
        ClienteDialog(vm, c, origem = { origens.de("cliente-${c.id}") }, aoFechar = { editandoId = null })
    }

    lembrarPedido(pedidos, abertoId)?.let { p ->
        PedidoDialog(vm, p, aoEditar = null, origem = { origens.de(p.id) }, aoFechar = { abertoId = null })
    }

    excluir?.let { c ->
        Confirmacao(
            titulo = "Excluir cliente?",
            texto = "${c.nome} só pode ser excluída se não tiver pedidos. Pagamentos e histórico ficam protegidos.",
            acao = "Excluir",
            perigo = true,
            aoConfirmar = { fechar -> vm.excluirCliente(c.id); fechar() },
            aoFechar = { excluir = null },
        )
    }
}

@Composable
private fun CartaoCliente(
    c: Cliente,
    pedidos: List<PedidoResumo>,
    expandida: Boolean,
    origens: Origens,
    aoAlternar: () -> Unit,
    aoAbrir: (Long) -> Unit,
    aoEditar: () -> Unit,
    aoExcluir: () -> Unit,
) {
    val giro by animateFloatAsState(if (expandida) 180f else 0f, Movimento.agil(), label = "seta")
    val devendo = pedidos.sumOf { it.saldo }
    Cartao(
        Modifier.origem(origens, "cliente-${c.id}").semantics { stateDescription = if (expandida) "Aberta" else "Fechada" },
        aoTocar = aoAlternar,
        rotuloToque = if (expandida) "Fechar ficha" else "Abrir ficha",
        margem = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(c.nome, foto = enderecoDaFoto(c.foto))
            Column(Modifier.weight(1f)) {
                Text(c.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(
                        c.telefone,
                        when (pedidos.size) {
                            0 -> "Nenhum pedido"
                            1 -> "1 pedido"
                            else -> "${pedidos.size} pedidos"
                        },
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = TintaSuave, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = TintaSuave, modifier = Modifier.graphicsLayer { rotationZ = giro })
        }
        if (devendo > 0) Etiqueta("Falta receber ${Dinheiro.formatar(devendo)}", Ambar, Modifier.padding(start = 60.dp, top = 8.dp))
        AnimatedVisibility(
            expandida,
            enter = expandVertically(Movimento.amplo()) + fadeIn(),
            exit = shrinkVertically(Movimento.amplo()) + fadeOut(),
        ) {
            FichaCliente(c.observacoes, pedidos, origens, aoAbrir, aoEditar, aoExcluir)
        }
    }
}

@Composable
private fun FichaCliente(
    observacoes: String,
    pedidos: List<PedidoResumo>,
    origens: Origens,
    aoAbrir: (Long) -> Unit,
    aoEditar: () -> Unit,
    aoExcluir: () -> Unit,
) {
    var todos by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (observacoes.isNotBlank()) Observacao("Observações", observacoes)
        pedidos.forEachIndexed { i, p ->
            AnimatedVisibility(todos || i < PEDIDOS_RECENTES) { LinhaPedido(p, origens) { aoAbrir(p.id) } }
        }
        if (!todos && pedidos.size > PEDIDOS_RECENTES) {
            Botao("Ver todos os ${pedidos.size} pedidos", onClick = { todos = true }, estilo = EstiloBotao.TEXTO, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao("Editar", onClick = aoEditar, estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.Edit, modifier = Modifier.weight(1f))
            Botao("Excluir", onClick = aoExcluir, estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LinhaPedido(p: PedidoResumo, origens: Origens, aoAbrir: () -> Unit) {
    Row(
        Modifier.origem(origens, p.id).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(PainelAlto)
            .clickable(onClickLabel = "Abrir pedido", onClick = aoAbrir)
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.servico, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${LocalDate.parse(p.data).format(DATA)} · ${p.codigo}", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
        }
        Etiqueta(situacaoPorExtenso(p), corDaSituacao(p))
    }
}

internal const val AJUDA_OBSERVACOES = "Opcional. No backup, vai junto para a sua planilha Google."

/**
 * Ficha de cadastro. [nomeInicial] e [telefoneInicial] trazem o que já foi digitado na busca do agendamento.
 * Com [aoUsarExistente], o aviso de cadastro repetido oferece ficar com a cliente que já existe.
 */
@Composable
fun ClienteDialog(
    vm: SalaoViewModel,
    cliente: Cliente?,
    origem: () -> Rect? = { null },
    nomeInicial: String = "",
    telefoneInicial: String = "",
    aoCadastrar: (Long) -> Unit = {},
    aoUsarExistente: ((Long) -> Unit)? = null,
    aoFechar: () -> Unit,
) {
    var nome by rememberSaveable { mutableStateOf(cliente?.nome ?: nomeInicial) }
    var telefone by rememberSaveable { mutableStateOf(cliente?.telefone ?: telefoneInicial) }
    var observacoes by rememberSaveable { mutableStateOf(cliente?.observacoes ?: "") }
    /** Null enquanto a pessoa não mexe na foto; vazio quando remove. */
    var fotoNova by rememberSaveable { mutableStateOf<String?>(null) }
    val foto = fotoNova ?: cliente?.foto
    // Só recalcula quando a pessoa digita: ao salvar, a própria cliente nova entra na lista enquanto a folha se fecha.
    val repetida = remember(nome, telefone) {
        if (cliente != null) null
        else vm.clientes.value.let { l -> l.firstOrNull { mesmoTelefone(it.telefone, telefone) } ?: l.firstOrNull { mesmoNome(it.nome, nome) } }
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { escolhida ->
        if (escolhida != null) vm.guardarFoto(escolhida.toString()) { fotoNova = it }
    }
    Folha(
        titulo = if (cliente == null) "Nova cliente" else "Editar cliente",
        // A inicial aparece e muda enquanto o nome é digitado.
        lateral = { Avatar(nome, tamanho = 64.dp, foto = enderecoDaFoto(foto)) },
        origem = origem,
        corOrigem = if (cliente == null) Blush else PainelAlto,
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao(
                "Salvar",
                onClick = {
                    if (cliente == null) {
                        vm.cadastrarCliente(nome, telefone, fotoNova, observacoes) { id -> aoCadastrar(id); fechar() }
                    } else {
                        vm.editarCliente(cliente.id, nome, telefone, fotoNova, observacoes, fechar)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) { fechar ->
        Campo(nome, { nome = it }, "Nome completo", icone = Icons.Rounded.Person)
        Campo(telefone, { telefone = it }, "WhatsApp com DDD (opcional)", KeyboardType.Phone, icone = Icons.Rounded.Phone)
        repetida?.let { r ->
            CadastroRepetido(r, peloTelefone = mesmoTelefone(r.telefone, telefone), aoUsar = aoUsarExistente?.let { usar -> { usar(r.id); fechar() } })
        }
        Campo(
            observacoes, { observacoes = it }, "Observações (alergia, tinta, preferência)",
            icone = Icons.Rounded.EditNote, linhas = 2, ajuda = AJUDA_OBSERVACOES,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao(
                if (foto.isNullOrEmpty()) "Escolher foto" else "Trocar foto",
                onClick = { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.PhotoLibrary, modifier = Modifier.weight(1f),
            )
            if (!foto.isNullOrEmpty()) {
                Botao("Remover foto", onClick = { fotoNova = "" }, estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Avisa sem impedir: duas clientes podem ter o mesmo nome, e mãe e filha podem dividir o telefone. */
@Composable
private fun CadastroRepetido(existente: Cliente, peloTelefone: Boolean, aoUsar: (() -> Unit)?) {
    Column(Modifier.padding(vertical = 5.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Observacao(
            "Já existe no cadastro",
            when {
                peloTelefone -> "${existente.nome} já usa este telefone."
                existente.telefone.isBlank() -> "${existente.nome}, sem telefone."
                else -> "${existente.nome}, ${existente.telefone}."
            },
        )
        if (aoUsar != null) Botao("Usar cliente já cadastrada", onClick = aoUsar, estilo = EstiloBotao.SUAVE, modifier = Modifier.fillMaxWidth())
    }
}
