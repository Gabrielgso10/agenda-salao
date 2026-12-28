package br.com.salao.agenda.ui.agenda

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.data.Cliente
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.data.Servico
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.combinaComBusca
import br.com.salao.agenda.domain.pareceTelefone
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.clientes.AJUDA_OBSERVACOES
import br.com.salao.agenda.ui.clientes.ClienteDialog
import br.com.salao.agenda.ui.components.Avatar
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.EscolherData
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Ficha
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.Observacao
import br.com.salao.agenda.ui.components.fotoDaCliente
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.esmalteDoServico
import java.time.LocalDate

private const val SUGESTOES = 4

/**
 * Formulário de agendamento. Com [pedido] nulo cria um novo; senão edita o existente.
 * [horaInicial] e [duracaoInicial] vêm do espaço livre tocado na Agenda.
 */
@Composable
fun AgendamentoDialog(
    vm: SalaoViewModel,
    clientes: List<Cliente>,
    servicos: List<Servico>,
    diaInicial: String,
    pedido: PedidoResumo?,
    origem: () -> Rect? = { null },
    horaInicial: String = "",
    duracaoInicial: Int = 60,
    aoFechar: () -> Unit,
) {
    var clienteId by rememberSaveable { mutableStateOf(pedido?.clienteId) }
    var servicoId by rememberSaveable { mutableStateOf(pedido?.servicoId) }
    var servico by rememberSaveable { mutableStateOf(pedido?.servico ?: "") }
    var data by rememberSaveable { mutableStateOf(pedido?.data ?: diaInicial) }
    var hora by rememberSaveable { mutableStateOf(pedido?.hora?.let(Horarios::horaParaEdicao) ?: horaInicial) }
    var duracao by rememberSaveable { mutableStateOf(pedido?.duracaoMin?.toString() ?: "$duracaoInicial") }
    var valor by rememberSaveable {
        mutableStateOf(pedido?.let { Dinheiro.formatar(it.valorCentavos).removePrefix("R$").trim() } ?: "")
    }
    var observacoes by rememberSaveable { mutableStateOf(pedido?.observacoes ?: "") }
    /** O que estava na busca ao tocar em cadastrar; null com a ficha fechada. */
    var cadastrando by rememberSaveable { mutableStateOf<String?>(null) }
    var escolhendoData by remember { mutableStateOf(false) }

    Folha(
        titulo = if (pedido == null) "Novo agendamento" else "Editar agendamento",
        subtitulo = pedido?.let { "${it.nome} · ${it.codigo}" },
        origem = origem,
        corOrigem = Blush,
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao(
                "Salvar",
                onClick = { vm.salvarAgendamento(pedido?.id, clienteId, servicoId, servico, data, hora, duracao, valor, observacoes, fechar) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (pedido == null) EscolhaCliente(clientes, clienteId, aoCadastrar = { cadastrando = it }) { clienteId = it }

        Rotulo("Serviço")
        // Escolher do catálogo preenche duração e preço; também dá para digitar um avulso.
        if (servicos.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                servicos.forEach { s ->
                    Ficha(
                        s.nome,
                        selecionada = servicoId == s.id,
                        ponto = esmalteDoServico(s.nome),
                        onClick = {
                            servicoId = s.id
                            servico = s.nome
                            duracao = s.duracaoMin.toString()
                            valor = Dinheiro.formatar(s.valorCentavos).removePrefix("R$").trim()
                        },
                    )
                }
            }
        }
        Campo(servico, { servico = it; servicoId = null }, "Nome do serviço")

        Rotulo("Quando")
        Botao(
            LocalDate.parse(data).format(FORMATO_DIA).replaceFirstChar { it.uppercase() },
            onClick = { escolhendoData = true },
            estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.CalendarMonth, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
        Campo(hora, { hora = it }, "Horário (ex.: 1430 ou 14:30)", KeyboardType.Number, icone = Icons.Rounded.Schedule)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Campo(duracao, { duracao = it }, "Duração (min)", KeyboardType.Number, Modifier.weight(1f))
            Campo(valor, { valor = it }, "Valor (R$)", KeyboardType.Decimal, Modifier.weight(1f))
        }
        Campo(
            observacoes, { observacoes = it }, "Observações deste atendimento",
            icone = Icons.Rounded.EditNote, linhas = 2, ajuda = AJUDA_OBSERVACOES,
        )
    }

    cadastrando?.let { digitado ->
        val telefone = pareceTelefone(digitado)
        ClienteDialog(
            vm, cliente = null,
            nomeInicial = if (telefone) "" else digitado,
            telefoneInicial = if (telefone) digitado else "",
            aoCadastrar = { clienteId = it },
            aoUsarExistente = { clienteId = it },
            aoFechar = { cadastrando = null },
        )
    }

    if (escolhendoData) {
        EscolherData(LocalDate.parse(data), aoEscolher = { data = it.toString() }, aoFechar = { escolhendoData = false })
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleSmall, color = TintaSuave, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
}

/** Busca com sugestões; ao escolher, a lista se transforma na cliente escolhida. */
@Composable
private fun EscolhaCliente(clientes: List<Cliente>, escolhidaId: Long?, aoCadastrar: (String) -> Unit, aoEscolher: (Long?) -> Unit) {
    var busca by rememberSaveable { mutableStateOf("") }
    // Também vale para a cliente recém-cadastrada, que não passa pela lista.
    LaunchedEffect(escolhidaId) { if (escolhidaId != null) busca = "" }
    Rotulo("Cliente")
    AnimatedContent(
        clientes.firstOrNull { it.id == escolhidaId },
        contentKey = { it?.id },
        transitionSpec = {
            (fadeIn() + scaleIn(Movimento.elastico(), 0.9f)) togetherWith fadeOut() using SizeTransform(clip = false) { _, _ -> Movimento.amplo() }
        },
        label = "cliente",
    ) { escolhida ->
        if (escolhida != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().background(PainelAlto, RoundedCornerShape(20.dp)).padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(escolhida.nome, tamanho = 40.dp, foto = fotoDaCliente(escolhida.id))
                    Text(escolhida.nome, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Botao("Trocar", onClick = { aoEscolher(null) }, estilo = EstiloBotao.TEXTO)
                }
                if (escolhida.observacoes.isNotBlank()) Observacao("Sobre a cliente", escolhida.observacoes)
            }
        } else {
            val achadas = clientes.filter { combinaComBusca(it.nome, it.telefone, busca) }
            Column {
                Campo(busca, { busca = it }, "Buscar cliente", icone = Icons.Rounded.Search)
                achadas.take(SUGESTOES).forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { aoEscolher(c.id) }
                            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(c.nome, tamanho = 40.dp, foto = fotoDaCliente(c.id))
                        Text(c.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if ((achadas.isEmpty() && busca.isNotBlank()) || achadas.size > SUGESTOES) {
                    Text(
                        if (achadas.isEmpty()) "Nenhuma cliente encontrada." else "Mais ${achadas.size - SUGESTOES}. Digite o nome ou o telefone.",
                        style = MaterialTheme.typography.bodySmall, color = TintaSuave, modifier = Modifier.padding(12.dp),
                    )
                }
                val digitado = busca.trim()
                Botao(
                    if (digitado.isEmpty()) "Cadastrar cliente nova" else "Cadastrar “$digitado”",
                    onClick = { aoCadastrar(digitado) },
                    estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.PersonAdd, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }
}
