package br.com.salao.agenda.ui.servicos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.ui.FOLGA_DA_BARRA
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.SombraDaBarra
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.BotaoFlutuante
import br.com.salao.agenda.ui.components.CHAVE_BOTAO
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.Desenho
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.Origens
import br.com.salao.agenda.ui.components.Vazio
import br.com.salao.agenda.ui.components.origem
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Painel
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.esmalteDoServico
import br.com.salao.agenda.ui.theme.esmaltePorOrdem
import br.com.salao.agenda.ui.theme.rememberCascata

@Composable
fun ServicosScreen(vm: SalaoViewModel) {
    val servicos by vm.servicos.collectAsStateWithLifecycle()
    var novo by rememberSaveable { mutableStateOf(false) }
    var editandoId by rememberSaveable { mutableStateOf<Long?>(null) }
    val origens = remember { Origens() }
    val lista = rememberLazyListState()
    val cascata = rememberCascata(servicos.isNotEmpty())

    Box(Modifier.fillMaxSize()) {
        if (servicos.isEmpty()) {
            Vazio(
                "Monte o seu cardápio", "Cadastre os serviços do salão com duração e preço. Na hora de agendar, é só escolher.",
                Desenho.ESMALTES, Modifier.entrada(cascata, 4),
            )
        }
        LazyColumn(
            state = lista,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FOLGA_DA_BARRA),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(servicos, key = { _, s -> s.id }) { i, s ->
                Box(Modifier.animateItem(fadeInSpec = cascata.surgir).entrada(cascata, i)) {
                    Cartao(Modifier.origem(origens, s.id), aoTocar = { editandoId = s.id }, rotuloToque = "Editar serviço", margem = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Vidrinho(esmalteDoServico(s.nome))
                            Column(Modifier.weight(1f)) {
                                Text(s.nome, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${s.duracaoMin} min", style = MaterialTheme.typography.bodyMedium, color = TintaSuave)
                            }
                            Text(Dinheiro.formatar(s.valorCentavos), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
        SombraDaBarra()
        BotaoFlutuante(
            "Novo serviço", Icons.Rounded.Add, onClick = { novo = true }, origens = origens, lista = lista,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding(),
        )
    }

    val proximoId = (servicos.maxOfOrNull { it.id } ?: 0) + 1
    if (novo) ServicoDialog(vm, servico = null, proximoId, origem = { origens.de(CHAVE_BOTAO) }, aoFechar = { novo = false })
    // Ao remover, o serviço sai da lista antes de a folha terminar de fechar.
    val ultimo = remember { arrayOfNulls<Servico>(1) }
    servicos.firstOrNull { it.id == editandoId }?.let { ultimo[0] = it }
    ultimo[0]?.takeIf { it.id == editandoId }?.let { s ->
        ServicoDialog(vm, s, proximoId, origem = { origens.de(s.id) }, aoFechar = { editandoId = null })
    }
}

/** Vidro de esmalte na cor que identifica o serviço no app inteiro. */
@Composable
private fun Vidrinho(cor: Color) {
    Canvas(Modifier.size(38.dp, 46.dp)) {
        val l = size.width
        val a = size.height
        drawRoundRect(TintaSuave, Offset(l * 0.34f, 0f), Size(l * 0.32f, a * 0.42f), CornerRadius(l * 0.1f))
        drawRoundRect(cor, Offset(l * 0.1f, a * 0.36f), Size(l * 0.8f, a * 0.64f), CornerRadius(l * 0.24f))
        drawLine(Color.White.copy(alpha = 0.5f), Offset(l * 0.28f, a * 0.54f), Offset(l * 0.28f, a * 0.78f), l * 0.08f, StrokeCap.Round)
    }
}

@Composable
private fun ServicoDialog(vm: SalaoViewModel, servico: Servico?, proximoId: Long, origem: () -> Rect?, aoFechar: () -> Unit) {
    // Um serviço novo já mostra a cor que vai receber na lista.
    val cor = esmaltePorOrdem(servico?.id ?: proximoId)
    var nome by rememberSaveable { mutableStateOf(servico?.nome ?: "") }
    var duracao by rememberSaveable { mutableStateOf(servico?.duracaoMin?.toString() ?: "60") }
    var valor by rememberSaveable {
        mutableStateOf(servico?.let { Dinheiro.formatar(it.valorCentavos).removePrefix("R$").trim() } ?: "")
    }
    var remover by rememberSaveable { mutableStateOf(false) }
    val fecharFolha = remember { arrayOfNulls<() -> Unit>(1) }
    Folha(
        titulo = if (servico == null) "Novo serviço" else "Editar serviço",
        lateral = { Vidrinho(cor) },
        origem = origem,
        corOrigem = if (servico == null) Blush else Painel,
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao("Salvar", onClick = { vm.salvarServico(servico?.id, nome, duracao, valor, fechar) }, modifier = Modifier.fillMaxWidth())
            if (servico != null) {
                Botao("Remover serviço", onClick = { remover = true }, estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.fillMaxWidth())
            }
        },
    ) { fechar ->
        fecharFolha[0] = fechar
        Campo(nome, { nome = it }, "Nome (ex.: Escova)")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Campo(duracao, { duracao = it }, "Duração (min)", KeyboardType.Number, Modifier.weight(1f))
            Campo(valor, { valor = it }, "Preço (R$)", KeyboardType.Decimal, Modifier.weight(1f))
        }
    }
    if (remover && servico != null) {
        Confirmacao(
            titulo = "Remover ${servico.nome}?",
            texto = "O serviço sai da lista. Agendamentos já feitos com ele não mudam.",
            acao = "Remover",
            perigo = true,
            aoConfirmar = { fechar ->
                vm.removerServico(servico.id)
                fechar()
                fecharFolha[0]?.invoke()
            },
            aoFechar = { remover = false },
        )
    }
}
