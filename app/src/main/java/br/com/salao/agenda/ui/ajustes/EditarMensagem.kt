package br.com.salao.agenda.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.preferencias.Ajustes
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.coresDoCampo
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.TintaSuave
import java.time.LocalDate

/** Limite folgado para uma mensagem, mas que ainda cabe com sobra num link do WhatsApp. */
private const val TAMANHO_MAXIMO = 600

internal enum class Mensagem(
    val titulo: String,
    val original: String,
    val campos: List<String>,
    val texto: (Ajustes) -> String,
    val guardar: (Ajustes, String) -> Ajustes,
) {
    CONFIRMACAO(
        "Confirmar horário", WhatsApp.MODELO_CONFIRMACAO, WhatsApp.CAMPOS_CONFIRMACAO,
        { it.modeloConfirmacao }, { a, t -> a.copy(modeloConfirmacao = t) },
    ),
    COBRANCA(
        "Cobrar parcela atrasada", WhatsApp.MODELO_COBRANCA, WhatsApp.CAMPOS_COBRANCA,
        { it.modeloCobranca }, { a, t -> a.copy(modeloCobranca = t) },
    );

    /** O texto como a cliente receberia, com dados inventados. */
    fun exemplo(modelo: String): String = when (this) {
        CONFIRMACAO -> WhatsApp.mensagemConfirmacao("Ana Souza", "Escova", LocalDate.now().plusDays(1).toString(), "14:30", modelo)
        COBRANCA -> WhatsApp.mensagemCobranca("Ana Souza", 8000, LocalDate.now().minusDays(3).toString(), modelo)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditarMensagem(
    mensagem: Mensagem,
    atual: String,
    origem: () -> Rect?,
    aoSalvar: (String) -> Unit,
    aoFechar: () -> Unit,
) {
    var texto by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(atual, TextRange(atual.length))) }
    val desconhecido = WhatsApp.campoDesconhecido(texto.text, mensagem.campos)
    Folha(
        titulo = mensagem.titulo,
        subtitulo = "Mensagem pronta do WhatsApp",
        origem = origem,
        aoFechar = aoFechar,
        rodape = { fechar ->
            Botao(
                "Salvar", onClick = { aoSalvar(texto.text.trim()); fechar() },
                enabled = texto.text.isNotBlank() && desconhecido == null, modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        OutlinedTextField(
            value = texto,
            onValueChange = { if (it.text.length <= TAMANHO_MAXIMO) texto = it },
            label = { Text("Mensagem") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            isError = desconhecido != null,
            supportingText = desconhecido?.let { { Text("O app não sabe preencher $it. Use os botões abaixo.") } },
            shape = RoundedCornerShape(18.dp),
            colors = coresDoCampo(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Text(
            "Toque para incluir um dado que o app preenche sozinho:",
            style = MaterialTheme.typography.bodyMedium, color = TintaSuave, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            mensagem.campos.forEach { campo ->
                Botao(
                    campo.replaceFirstChar { it.uppercase() }, estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.Add,
                    onClick = {
                        val novo = texto.text.replaceRange(texto.selection.min, texto.selection.max, "{$campo}")
                        if (novo.length <= TAMANHO_MAXIMO) {
                            texto = TextFieldValue(novo, TextRange(texto.selection.min + campo.length + 2))
                        }
                    },
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 16.dp).background(PainelAlto, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("A cliente recebe assim", style = MaterialTheme.typography.labelMedium, color = TintaSuave)
            Text(mensagem.exemplo(texto.text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
        }
        if (texto.text != mensagem.original) {
            Botao(
                "Voltar ao texto original", estilo = EstiloBotao.TEXTO, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                onClick = { texto = TextFieldValue(mensagem.original, TextRange(mensagem.original.length)) },
            )
        }
    }
}
