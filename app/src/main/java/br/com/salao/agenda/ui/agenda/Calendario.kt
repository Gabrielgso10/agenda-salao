package br.com.salao.agenda.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.salao.agenda.data.PedidoResumo
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.format.TextStyle
import java.util.Locale

private const val ORIENTACAO = "Use DD/MM/AAAA ou DDMMAAAA, de 1900 a 2100."
private const val MAX_DATA = 10
private val brasil = Locale.forLanguageTag("pt-BR")
private val curta = DateTimeFormatter.ofPattern("dd/MM/uuuu", brasil).withResolverStyle(ResolverStyle.STRICT)
private val compacta = DateTimeFormatter.ofPattern("ddMMuuuu", brasil).withResolverStyle(ResolverStyle.STRICT)
private val completa = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", brasil)
private enum class Modo { DIAS, MES, ANO, TEXTO }

private fun dataDigitada(texto: String): LocalDate? {
    val formato = when (texto.length) {
        8 -> compacta
        10 -> curta
        else -> return null
    }
    return runCatching { LocalDate.parse(texto, formato) }.getOrNull()?.takeIf { it.year in 1900..2100 }
}

@Composable
internal fun Calendario(dia: LocalDate, porDia: Map<String, List<PedidoResumo>>, irPara: (LocalDate) -> Unit, fechar: () -> Unit) {
    var escolha by rememberSaveable { mutableStateOf(dia) }
    var mes by rememberSaveable { mutableStateOf(YearMonth.from(dia)) }
    var modo by rememberSaveable { mutableStateOf(Modo.DIAS) }
    var texto by rememberSaveable { mutableStateOf("") }
    val data = if (modo != Modo.TEXTO) escolha else dataDigitada(texto)

    fun voltar() {
        // A digitação só altera o rascunho. A Agenda muda exclusivamente pelo OK.
        if (modo == Modo.TEXTO && data != null) {
            escolha = data
            mes = YearMonth.from(data)
        }
        modo = Modo.DIAS
    }

    Dialog(
        onDismissRequest = { if (modo == Modo.DIAS) fechar() else voltar() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(8.dp), shape = MaterialTheme.shapes.extraLarge) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (modo == Modo.MES || modo == Modo.ANO) {
                    val anos = modo == Modo.ANO
                    val inicio = if (anos) 1900 else 1
                    val indice = (if (anos) mes.year else mes.monthValue) - inicio
                    LazyColumn(Modifier.heightIn(max = 340.dp), state = rememberLazyListState((indice - 2).coerceAtLeast(0))) {
                        items(if (anos) 201 else 12) { i ->
                            val valor = inicio + i
                            TextButton(onClick = {
                                mes = if (anos) mes.withYear(valor) else mes.withMonth(valor)
                                modo = Modo.DIAS
                            }, modifier = Modifier.fillMaxWidth().semantics { selected = i == indice }) {
                                Text(if (anos) valor.toString() else mes.withMonth(valor).month.getDisplayName(TextStyle.FULL, brasil))
                            }
                        }
                    }
                    TextButton(onClick = { modo = Modo.DIAS }) { Text("Voltar") }
                } else {
                    val rolagem = rememberScrollState()
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rolagem)) {
                        if (modo == Modo.TEXTO) {
                            val erro = when {
                                texto.length > MAX_DATA -> "Entrada longa demais. $ORIENTACAO"
                                data == null && texto.length >= (if ('/' in texto) MAX_DATA else 8) ->
                                    "Data inválida. $ORIENTACAO"
                                else -> null
                            }
                            OutlinedTextField(
                                value = texto,
                                // O caractere excedente impede validar só o prefixo de uma colagem longa.
                                onValueChange = { texto = it.take(MAX_DATA + 1) },
                                label = { Text("DD/MM/AAAA") },
                                supportingText = { Text(erro ?: data?.format(curta) ?: ORIENTACAO) },
                                isError = erro != null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { if (data != null) voltar() else defaultKeyboardAction(ImeAction.Done) }),
                                modifier = Modifier.padding(16.dp).semantics {
                                    if (erro != null) error(erro)
                                },
                            )
                            TextButton(onClick = ::voltar, modifier = Modifier.fillMaxWidth()) {
                                Text("Voltar")
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Seleção", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall)
                                    Text(escolha.format(curta), Modifier.fillMaxWidth().semantics {
                                        contentDescription = "Seleção atual: ${escolha.format(completa)}"
                                    }, style = MaterialTheme.typography.titleMedium)
                                }
                                IconButton(onClick = { texto = ""; modo = Modo.TEXTO }) {
                                    Icon(Icons.Rounded.Edit, "Usar o modo de entrada de texto")
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { mes = mes.minusMonths(1) }, enabled = mes > YearMonth.of(1900, 1)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Mudar para o mês anterior")
                                }
                                TextButton(onClick = { modo = Modo.MES }, modifier = Modifier.weight(1f).semantics {
                                    contentDescription = "Escolher mês, ${mes.month.getDisplayName(TextStyle.FULL, brasil)}"
                                }) {
                                    Text(mes.month.getDisplayName(TextStyle.SHORT, brasil))
                                }
                                TextButton(onClick = { modo = Modo.ANO }, modifier = Modifier.semantics {
                                    contentDescription = "${mes.year}, Usar a seleção de ano"
                                }) { Text(mes.year.toString()) }
                                IconButton(onClick = { mes = mes.plusMonths(1) }, enabled = mes < YearMonth.of(2100, 12)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Mudar para o próximo mês")
                                }
                            }
                            Grade(mes, escolha, porDia) { escolha = it }
                            Text("• Com atendimento", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (rolagem.canScrollForward) Text("↓ Role para ver mais", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = fechar) { Text("Cancelar") }
                        TextButton(onClick = { data?.let { irPara(it) }
                            fechar() }, enabled = data != null) { Text("OK") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Grade(mes: YearMonth, escolha: LocalDate, porDia: Map<String, List<PedidoResumo>>, selecionar: (LocalDate) -> Unit) {
    val hoje = LocalDate.now()
    val inicio = mes.atDay(1).dayOfWeek.value % 7
    val cores = MaterialTheme.colorScheme
    Row {
        for (letra in "DSTQQSS") {
            Box(Modifier.weight(1f).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text(letra.toString(), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    // Seis semanas fixas. Só consulta o índice de ativos já observado pela Agenda.
    repeat(6) { linha ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { coluna ->
                val numero = linha * 7 + coluna - inicio + 1
                val celula = Modifier.weight(1f).height(48.dp)
                if (numero !in 1..mes.lengthOfMonth()) {
                    Spacer(celula)
                } else {
                    val dia = mes.atDay(numero)
                    val total = porDia[dia.toString()]?.size ?: 0
                    val marcado = dia == escolha
                    val tinta = if (marcado) cores.onPrimary else cores.onSurface
                    val quantidade = if (total == 1) "1 atendimento" else "$total atendimentos"
                    val contorno = if (dia == hoje) {
                        Modifier.border(2.dp, tinta, CircleShape)
                    } else Modifier
                    Box(celula.background(if (marcado) cores.primary else Color.Transparent, CircleShape)
                        .then(contorno)
                        .clickable(role = Role.Button) { selecionar(dia) }
                        .semantics {
                            selected = marcado
                            contentDescription = (if (dia == hoje) "Hoje, " else "") + "${dia.format(completa)}, $quantidade"
                        }, contentAlignment = Alignment.Center) {
                        Text(numero.toString(), color = tinta, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clearAndSetSemantics {})
                        if (total > 0) Spacer(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                            .size(5.dp).background(tinta, CircleShape))
                    }
                }
            }
        }
    }
}
