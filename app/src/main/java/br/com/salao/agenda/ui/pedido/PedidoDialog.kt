package br.com.salao.agenda.ui.pedido

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.data.PedidoResumo
import br.com.salao.agenda.domain.Dinheiro
import br.com.salao.agenda.domain.Financeiro
import br.com.salao.agenda.domain.Horarios
import br.com.salao.agenda.domain.SituacaoParcela
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.LocalModelosWhatsApp
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.agenda.FORMATO_DIA
import br.com.salao.agenda.ui.agenda.MODALIDADES
import br.com.salao.agenda.ui.components.Avatar
import br.com.salao.agenda.ui.components.BarraProgresso
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Celebracao
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.EscolherData
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.Ficha
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.NumeroRolante
import br.com.salao.agenda.ui.components.Observacao
import br.com.salao.agenda.ui.components.TituloSecao
import br.com.salao.agenda.ui.components.visto
import br.com.salao.agenda.ui.components.fotoDaCliente
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.SobreVerde
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.encolhe
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DD_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

fun abrirWhatsApp(context: Context, vm: SalaoViewModel, link: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    } catch (e: ActivityNotFoundException) {
        vm.avisar("Não encontrei o WhatsApp neste celular.")
    }
}

/** O pedido [id], ou a última versão vista dele: ao excluir, a folha ainda precisa do conteúdo para se fechar. */
@Composable
fun lembrarPedido(pedidos: List<PedidoResumo>, id: Long?): PedidoResumo? {
    val ultimo = remember { arrayOfNulls<PedidoResumo>(1) }
    pedidos.firstOrNull { it.id == id }?.let { ultimo[0] = it }
    return ultimo[0]?.takeIf { it.id == id }
}

fun corDaSituacao(p: PedidoResumo): Color = when {
    p.cancelado -> TintaSuave
    p.quitado -> Verde
    else -> Ambar
}

/** Detalhe de um pedido. [aoEditar] nulo esconde o botão Editar (ex.: quando aberto pelo Financeiro). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PedidoDialog(
    vm: SalaoViewModel,
    p: PedidoResumo,
    aoEditar: (() -> Unit)?,
    aoFechar: () -> Unit,
    origem: () -> Rect? = { null },
) {
    val context = LocalContext.current
    val todasParcelas by vm.parcelas.collectAsStateWithLifecycle()
    val parcelas = todasParcelas.filter { it.agendamentoId == p.id }
    val todosPagamentos by vm.pagamentos.collectAsStateWithLifecycle()
    val pagamentos = todosPagamentos.filter { it.agendamentoId == p.id }
    val situacoes = Financeiro.situacoes(parcelas, p.recebido, LocalDate.now())
    var desfazerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pagar by rememberSaveable { mutableStateOf(false) }
    var excluir by rememberSaveable { mutableStateOf(false) }
    var cancelar by rememberSaveable { mutableStateOf(false) }
    var parcelar by rememberSaveable { mutableStateOf(false) }
    // Centavos do pagamento que acabou de entrar, enquanto a comemoração está na tela.
    var celebrar by remember { mutableStateOf<Long?>(null) }
    // O fechar animado da folha, para as confirmações abertas por cima dela.
    val fecharFolha = remember { arrayOfNulls<() -> Unit>(1) }
    val modelos = LocalModelosWhatsApp.current
    val linkConfirmacao = WhatsApp.link(p.telefone, WhatsApp.mensagemConfirmacao(p.nome, p.servico, p.data, p.hora, modelos.confirmacao))
    val atrasadas = situacoes.filter { it.atrasada }
    val linkCobranca = atrasadas.firstOrNull()?.let {
        WhatsApp.link(p.telefone, WhatsApp.mensagemCobranca(p.nome, atrasadas.sumOf { a -> a.faltando }, it.parcela.vencimento, modelos.cobranca))
    }

    Folha(
        titulo = p.nome,
        subtitulo = p.servico,
        lateral = { Avatar(p.nome, tamanho = 52.dp, foto = fotoDaCliente(p.clienteId)) },
        origem = origem,
        aoFechar = aoFechar,
    ) { fechar ->
        fecharFolha[0] = fechar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    LocalDate.parse(p.data).format(FORMATO_DIA).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Etiqueta(situacaoPorExtenso(p), corDaSituacao(p))
            }
            Text(
                "${Horarios.horaParaEdicao(p.hora)} · ${p.duracaoMin} min · ${p.codigo}",
                style = MaterialTheme.typography.bodyMedium, color = TintaSuave,
            )
        }

        if (p.observacoesCliente.isNotBlank()) Observacao("Sobre a cliente", p.observacoesCliente, Modifier.padding(top = 14.dp))
        if (p.observacoes.isNotBlank()) Observacao("Deste atendimento", p.observacoes, Modifier.padding(top = 10.dp))

        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp).background(PainelAlto, RoundedCornerShape(24.dp)).padding(18.dp),
        ) {
            Text(if (p.quitado) "Total" else "A receber", style = MaterialTheme.typography.labelMedium, color = TintaSuave)
            NumeroRolante(Dinheiro.formatar(if (p.quitado) p.valorCentavos else p.saldo), style = MaterialTheme.typography.displayMedium)
            BarraProgresso(
                if (p.valorCentavos == 0L) 1f else (p.recebido.toDouble() / p.valorCentavos).toFloat(),
                Verde, Modifier.padding(top = 12.dp, bottom = 10.dp), altura = 10.dp,
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Recebido: ${Dinheiro.formatar(p.recebido)}", style = MaterialTheme.typography.labelMedium, color = Verde)
                Text("Total: ${Dinheiro.formatar(p.valorCentavos)}", style = MaterialTheme.typography.labelMedium, color = TintaSuave)
            }
        }

        AnimatedVisibility(!p.quitado) {
            Botao("Receber pagamento", onClick = { pagar = true }, icone = Icons.Rounded.Payments, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
        }

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (linkCobranca != null) {
                Acao("Cobrar", Icons.AutoMirrored.Rounded.Chat, Modifier.weight(1f)) { abrirWhatsApp(context, vm, linkCobranca) }
            }
            if (linkConfirmacao != null && !p.cancelado && !LocalDate.parse(p.data).isBefore(LocalDate.now())) {
                Acao("Confirmar", Icons.AutoMirrored.Rounded.Chat, Modifier.weight(1f)) { abrirWhatsApp(context, vm, linkConfirmacao) }
            }
            if (!p.quitado && !p.cancelado) {
                Acao(if (situacoes.isEmpty()) "Parcelar" else "Refazer parcelas", Icons.Rounded.CreditCard, Modifier.weight(1f)) { parcelar = true }
            }
            if (aoEditar != null && !p.cancelado) Acao("Editar", Icons.Rounded.Edit, Modifier.weight(1f), aoEditar)
        }

        Column(Modifier.fillMaxWidth().animateContentSize()) {
            if (pagamentos.isNotEmpty()) {
                TituloSecao("Pagamentos")
                pagamentos.forEach { pg ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Dinheiro.formatar(pg.valorCentavos), style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${pg.modalidade} · ${LocalDate.parse(pg.data).format(DD_MM_AAAA)}",
                                style = MaterialTheme.typography.bodyMedium, color = TintaSuave,
                            )
                        }
                        Botao("Desfazer", onClick = { desfazerId = pg.id }, estilo = EstiloBotao.TEXTO)
                    }
                }
            }
            if (situacoes.isNotEmpty()) {
                TituloSecao("Parcelas")
                situacoes.forEach { LinhaParcela(it) }
                if (!p.quitado) {
                    Botao("Remover parcelamento", onClick = { vm.removerParcelamento(p.id) }, estilo = EstiloBotao.TEXTO)
                }
            }
        }

        if (!p.cancelado || p.recebido == 0L) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!p.cancelado) {
                    Botao("Cancelar horário", onClick = { cancelar = true }, estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.weight(1f))
                }
                if (p.recebido == 0L) {
                    Botao("Excluir", onClick = { excluir = true }, estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (pagar) {
        PagamentoDialog(vm, p, aoReceber = { celebrar = it }, aoFechar = { pagar = false })
    }
    if (parcelar) ParcelarDialog(vm, p, aoFechar = { parcelar = false })
    celebrar?.let { centavos ->
        Celebracao(
            Dinheiro.formatar(centavos),
            if (p.quitado) "Recebido. ${p.nome} está em dia." else "Recebido de ${p.nome}.",
            aoTerminar = { celebrar = null },
        )
    }

    pagamentos.firstOrNull { it.id == desfazerId }?.let { pg ->
        Confirmacao(
            titulo = "Desfazer pagamento?",
            texto = "O pagamento de ${Dinheiro.formatar(pg.valorCentavos)} (${pg.modalidade}) será apagado e o valor sai do caixa. " +
                "Use só para corrigir um lançamento errado." +
                if (Financeiro.anteriorAoParcelamento(pg, pagamentos, parcelas)) {
                    "\n\nO parcelamento deste pedido também será removido, porque foi calculado com este pagamento. " +
                        "Depois, parcele o saldo de novo."
                } else "",
            acao = "Desfazer pagamento",
            perigo = true,
            aoConfirmar = { fechar -> vm.desfazerPagamento(pg.id, fechar) },
            aoFechar = { desfazerId = null },
        )
    }

    if (cancelar) {
        Confirmacao(
            titulo = "Cancelar agendamento?",
            texto = "O horário de ${p.nome} às ${Horarios.horaParaEdicao(p.hora)} fica livre. O pedido continua no histórico" +
                if (p.recebido > 0) " e o valor já recebido (${Dinheiro.formatar(p.recebido)}) continua registrado." else ".",
            acao = "Cancelar agendamento",
            perigo = true,
            aoConfirmar = { fechar -> vm.cancelarAgendamento(p.id) { fechar(); fecharFolha[0]?.invoke() } },
            aoFechar = { cancelar = false },
        )
    }

    if (excluir) {
        Confirmacao(
            titulo = "Excluir agendamento?",
            texto = "O agendamento de ${p.nome} às ${Horarios.horaParaEdicao(p.hora)} será apagado de vez, sem ficar no histórico.",
            acao = "Excluir",
            perigo = true,
            aoConfirmar = { fechar -> vm.excluirPedido(p.id) { fechar(); fecharFolha[0]?.invoke() } },
            aoFechar = { excluir = false },
        )
    }
}

fun situacaoPorExtenso(p: PedidoResumo) = when {
    p.cancelado -> "Cancelado"
    p.quitado -> "Pago"
    else -> "Falta ${Dinheiro.formatar(p.saldo)}"
}

/** Atalho com ícone em cima do nome. */
@Composable
private fun Acao(texto: String, icone: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val interacao = remember { MutableInteractionSource() }
    Column(
        modifier
            .encolhe(interacao, 0.92f)
            .clip(RoundedCornerShape(20.dp))
            .background(PainelAlto)
            .clickable(interacao, ripple(), role = Role.Button, onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icone, contentDescription = null, tint = Blush, modifier = Modifier.size(22.dp))
        Text(texto, style = MaterialTheme.typography.labelMedium, color = Tinta, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LinhaParcela(s: SituacaoParcela) {
    val cor = when {
        s.quitada -> Verde
        s.atrasada -> Vermelho
        else -> TintaSuave
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.size(26.dp)) {
            if (s.quitada) {
                drawCircle(Verde)
                visto(1f, SobreVerde)
            } else {
                drawCircle(cor, radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
        }
        Column(Modifier.weight(1f)) {
            Text("${s.parcela.numero}ª · ${Dinheiro.formatar(s.parcela.valorCentavos)}", style = MaterialTheme.typography.titleSmall)
            Text("Vence ${s.vencimento.format(DD_MM_AAAA)}", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
        }
        Text(
            when {
                s.quitada -> "Paga"
                s.atrasada -> "Atrasada ${s.diasAtraso} dia(s)"
                s.pagoCentavos > 0 -> "Falta ${Dinheiro.formatar(s.faltando)}"
                else -> "A vencer"
            },
            style = MaterialTheme.typography.labelMedium, color = cor,
        )
    }
}

private val ICONES_MODALIDADE = mapOf(
    "Pix" to Icons.Rounded.Bolt,
    "Dinheiro" to Icons.Rounded.Payments,
    "Débito" to Icons.Rounded.CreditCard,
    "Crédito" to Icons.Rounded.CreditCard,
    "Outros" to Icons.Rounded.MoreHoriz,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PagamentoDialog(vm: SalaoViewModel, p: PedidoResumo, aoReceber: (Long) -> Unit, aoFechar: () -> Unit) {
    var valor by rememberSaveable { mutableStateOf(Dinheiro.formatar(p.saldo).removePrefix("R$").trim()) }
    var modalidade by rememberSaveable { mutableStateOf(MODALIDADES.first()) }
    /** Null enquanto vale hoje, para não errar o dia se a folha ficar aberta na virada da meia-noite. */
    var data by rememberSaveable { mutableStateOf<String?>(null) }
    var escolhendoData by remember { mutableStateOf(false) }
    val vibrar = LocalHapticFeedback.current
    Folha(
        titulo = "Registrar pagamento",
        subtitulo = "Saldo de ${Dinheiro.formatar(p.saldo)}",
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao(
                "Registrar",
                onClick = {
                    vm.receber(p.id, valor, modalidade, data) {
                        vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                        Dinheiro.paraCentavos(valor)?.let(aoReceber)
                        fechar()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Campo(valor, { valor = it }, "Valor recebido (R$)", KeyboardType.Decimal)
        Text("Forma de pagamento", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MODALIDADES.forEach { m -> Ficha(m, modalidade == m, onClick = { modalidade = m }, icone = ICONES_MODALIDADE[m]) }
        }
        Text("Recebido em", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Botao(
            data?.let { LocalDate.parse(it).format(DD_MM_AAAA) } ?: "Hoje",
            onClick = { escolhendoData = true },
            estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.CalendarMonth, modifier = Modifier.fillMaxWidth(),
        )
    }
    if (escolhendoData) {
        val hoje = LocalDate.now()
        EscolherData(
            data?.let(LocalDate::parse) ?: hoje, ultimo = hoje,
            aoEscolher = { dia -> data = dia.toString().takeIf { dia != hoje } },
            aoFechar = { escolhendoData = false },
        )
    }
}

@Composable
private fun ParcelarDialog(vm: SalaoViewModel, p: PedidoResumo, aoFechar: () -> Unit) {
    var quantidade by rememberSaveable { mutableStateOf("2") }
    var primeiro by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var escolhendoData by remember { mutableStateOf(false) }
    val n = quantidade.trim().toIntOrNull()
    Folha(
        titulo = "Parcelar saldo",
        subtitulo = "Saldo de ${Dinheiro.formatar(p.saldo)}",
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao("Salvar", onClick = { vm.parcelar(p.id, quantidade, primeiro, fechar) }, modifier = Modifier.fillMaxWidth())
        },
    ) {
        Campo(quantidade, { quantidade = it }, "Número de parcelas (1 a 24)", KeyboardType.Number)
        Text("Primeiro vencimento", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
        Text("As demais vencem a cada mês.", style = MaterialTheme.typography.bodySmall, color = TintaSuave, modifier = Modifier.padding(bottom = 8.dp))
        Botao(
            LocalDate.parse(primeiro).format(DD_MM_AAAA), onClick = { escolhendoData = true },
            estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.CalendarMonth, modifier = Modifier.fillMaxWidth(),
        )
        AnimatedVisibility(n != null && n in 1..24 && p.saldo >= n) {
            val valores = Financeiro.dividir(p.saldo, n?.coerceIn(1, 24) ?: 1)
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                NumeroRolante(
                    if (valores.distinct().size == 1) "${valores.size} x ${Dinheiro.formatar(valores[0])}"
                    else "1ª de ${Dinheiro.formatar(valores[0])} e ${valores.size - 1} x ${Dinheiro.formatar(valores[1])}",
                    style = MaterialTheme.typography.titleMedium, cor = Blush,
                )
            }
        }
    }
    if (escolhendoData) {
        EscolherData(LocalDate.parse(primeiro), aoEscolher = { primeiro = it.toString() }, aoFechar = { escolhendoData = false })
    }
}
