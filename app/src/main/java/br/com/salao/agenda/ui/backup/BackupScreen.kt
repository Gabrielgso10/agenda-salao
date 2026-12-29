package br.com.salao.agenda.ui.backup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.salao.agenda.backup.CopiaPorData
import br.com.salao.agenda.backup.OrigemDaPlanilha
import br.com.salao.agenda.backup.idPlanilha
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Campo
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.Confirmacao
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Etiqueta
import br.com.salao.agenda.ui.components.Folha
import br.com.salao.agenda.ui.components.rememberVolta
import br.com.salao.agenda.ui.components.visto
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Esmaltes
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.PainelAlto
import br.com.salao.agenda.ui.theme.PainelTopo
import br.com.salao.agenda.ui.theme.SobreBlush
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.rememberCascata
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

private val FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")

private val PT_BR = Locale.forLanguageTag("pt-BR")
private val DIA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR)
private val SEMANA_E_HORA = DateTimeFormatter.ofPattern("EEEE, 'às' HH:mm", PT_BR)

private fun dataEnvio(valor: String) = runCatching { LocalDateTime.parse(valor).format(FORMATO) }.getOrDefault("data indisponível")

@Composable
fun BackupScreen(snackbar: SnackbarHostState, vm: BackupViewModel = viewModel()) {
    val context = LocalContext.current
    val estado by vm.estado.collectAsStateWithLifecycle()
    val ocupado by vm.ocupado.collectAsStateWithLifecycle()
    val previa by vm.previa.collectAsStateWithLifecycle()
    val copias by vm.copias.collectAsStateWithLifecycle()
    val sugerirAutomatico by vm.sugerirAutomatico.collectAsStateWithLifecycle()
    var entrada by rememberSaveable { mutableStateOf("") }
    var confirmarRestauracao by rememberSaveable { mutableStateOf(false) }
    var retomar by remember(estado) { mutableStateOf<Boolean?>(null) }
    var confirmarDesconexao by rememberSaveable { mutableStateOf(false) }

    val consentimento = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.aoConsentir(r.data, r.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        vm.consentimento.collect { consentimento.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }
    LaunchedEffect(Unit) { vm.mensagens.collectLatest { snackbar.showSnackbar(it) } }

    val conectada = estado.planilhaId != null
    val cascata = rememberCascata()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Nuvem(ocupado, salvo = conectada && estado.ultimoBackup != null && estado.ultimoErro == null, Modifier.entrada(cascata, 0).size(220.dp, 168.dp))
        AnimatedContent(
            when {
                ocupado -> "Conversando com o Google"
                conectada && estado.pendente != null -> "Primeiro envio pendente"
                conectada -> "Planilha conectada"
                else -> "Guarde uma cópia da agenda"
            },
            transitionSpec = {
                (slideInVertically(Movimento.amplo()) { it / 2 } + fadeIn()) togetherWith
                    (slideOutVertically(Movimento.amplo()) { -it / 2 } + fadeOut()) using SizeTransform(clip = false)
            },
            label = "situacao",
        ) {
            Text(it, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Column(
            Modifier.padding(top = 8.dp, bottom = 18.dp).fillMaxWidth().animateContentSize(Movimento.amplo()).entrada(cascata, 1),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Os dados ficam no celular e uma cópia vai para uma planilha no seu Google Drive. O app só vê a planilha que ele mesmo criou.",
                style = MaterialTheme.typography.bodyMedium, color = TintaSuave, textAlign = TextAlign.Center,
            )
            if (conectada) {
                Etiqueta(
                    estado.ultimoBackup?.let { "Último backup: " + dataEnvio(it) } ?: "Sem data de envio neste celular",
                    if (estado.ultimoBackup != null) Verde else TintaSuave,
                )
            }
            if (estado.ultimoBackup == null) estado.ultimoEnvio?.let {
                Text(
                    "Último envio anterior neste celular: " + dataEnvio(it),
                    style = MaterialTheme.typography.bodyMedium, color = TintaSuave, textAlign = TextAlign.Center,
                )
            }
            if (conectada) estado.erroCopia?.let { Alerta("Cópia do dia não guardada", it) }
            estado.ultimoErro?.let {
                Cartao(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, cor = lerp(PainelTopo, Vermelho, 0.12f), margem = 16.dp) {
                    Text("Não foi possível concluir a operação", style = MaterialTheme.typography.titleSmall, color = Vermelho)
                    Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Column(Modifier.fillMaxWidth().entrada(cascata, 2), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (estado.pendente != null) {
                Alerta(
                    "Envio não confirmado",
                    "A nova planilha ainda não recebeu uma cópia completa. Tente de novo com a mesma conta." +
                        if (conectada && estado.anterior != null) " Para retomar a anterior, desconecte a pendente." else "",
                )
                Botao("Tentar envio pendente", onClick = vm::fazerBackup, enabled = !ocupado, modifier = Modifier.fillMaxWidth())
            }
            if (!conectada && (estado.anterior != null || estado.pendente != null)) {
                if (estado.anterior != null) Botao("Retomar planilha anterior", onClick = { retomar = true }, enabled = !ocupado, modifier = Modifier.fillMaxWidth())
                Botao("Criar nova planilha", onClick = { retomar = false }, enabled = !ocupado,
                    estilo = EstiloBotao.SUAVE, modifier = Modifier.fillMaxWidth())
            } else if (estado.pendente == null) Botao(
                if (conectada) "Fazer backup agora" else "Conectar e criar planilha de backup",
                onClick = vm::fazerBackup, enabled = !ocupado, icone = Icons.Rounded.CloudUpload, modifier = Modifier.fillMaxWidth(),
            )
            if (!conectada) {
                Botao(
                    "Restaurar backup existente", onClick = { confirmarRestauracao = true }, enabled = !ocupado,
                    estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.Restore, modifier = Modifier.fillMaxWidth(),
                )
                Botao(
                    "Procurar cópias por data", onClick = vm::procurarCopias, enabled = !ocupado,
                    estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.History, modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Botao(
                    "Abrir a planilha",
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://docs.google.com/spreadsheets/d/${estado.planilhaId}"))
                        )
                    },
                    estilo = EstiloBotao.SUAVE, icone = Icons.AutoMirrored.Rounded.OpenInNew, modifier = Modifier.fillMaxWidth(),
                )
                Botao(
                    "Ver cópias por data", onClick = vm::procurarCopias, enabled = !ocupado,
                    estilo = EstiloBotao.SUAVE, icone = Icons.Rounded.History, modifier = Modifier.fillMaxWidth(),
                )
                if (estado.pendente == null) Cartao(aoTocar = { vm.definirAutomatico(!estado.automatico) }, rotuloToque = "Ligar ou desligar") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Backup automático diário", style = MaterialTheme.typography.titleMedium)
                            Text("Roda uma vez por dia quando houver internet.", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
                        }
                        Switch(checked = estado.automatico, onCheckedChange = vm::definirAutomatico)
                    }
                }
                Botao(
                    "Restaurar dados da planilha", onClick = { confirmarRestauracao = true }, enabled = !ocupado,
                    estilo = EstiloBotao.TEXTO, corTexto = Vermelho, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Botao(
                    "Desconectar planilha", onClick = { confirmarDesconexao = true }, enabled = !ocupado,
                    estilo = EstiloBotao.TEXTO, corTexto = TintaSuave, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    copias?.let { achadas ->
        CopiasPorDataFolha(achadas, estado.planilhaId ?: estado.anterior, aoEscolher = vm::restaurar, aoFechar = vm::fecharCopias)
    }
    retomar?.let { anterior ->
        val abandono = if (estado.pendente == null) "" else
            " A planilha do envio pendente continua no Drive, sem cópia confirmada, e este celular deixa de usá-la."
        Confirmacao(
            titulo = if (anterior) "Atualizar a planilha anterior?" else "Criar outra planilha?",
            texto = if (anterior) "Use a conta proprietária. O envio substituirá a cópia anterior pelos dados deste celular. Para recuperar os dados da planilha, cancele e escolha Restaurar backup existente." + abandono
                else "Será criada outra planilha na conta autorizada. A anterior continuará no Drive. O backup diário ficará desligado." + abandono,
            acao = if (anterior) "Substituir cópia" else "Criar e enviar",
            perigo = anterior,
            voltar = "Cancelar",
            aoConfirmar = { fechar -> vm.reconectar(estado, nova = !anterior); fechar() },
            aoFechar = { retomar = null },
        )
    }
    if (confirmarRestauracao) {
        val destino = estado.planilhaId ?: idPlanilha(entrada)
        Confirmacao(
            titulo = "Conferir a planilha",
            texto = "Você verá um resumo antes de substituir os dados deste celular.",
            acao = "Ver prévia",
            voltar = "Cancelar",
            acaoLiberada = destino != null && !ocupado,
            aoConfirmar = { fechar ->
                if (destino != null) {
                    confirmarRestauracao = false
                    vm.restaurar(destino)
                    entrada = ""
                    fechar()
                }
            },
            aoFechar = { confirmarRestauracao = false },
            extra = if (conectada) null else {
                {
                    Text("No Drive da mesma conta Google, copie o link da planilha criada pelo app.", style = MaterialTheme.typography.bodyMedium)
                    Campo(entrada, { entrada = it }, "Link ou ID da planilha", erro = entrada.isNotBlank() && destino == null)
                }
            },
        )
    }
    previa?.let { exibida ->
        DisposableEffect(exibida) {
            onDispose { if (vm.previa.value === exibida) vm.cancelarPrevia() }
        }
        val temAjustes = exibida.ajustes != null
        var comAjustes by remember(exibida) { mutableStateOf(temAjustes && vm.ajustesOriginais) }
        val origem = exibida.origem
        val vinculada = estado.planilhaId ?: estado.anterior
        val sobreOrigem = when {
            origem == OrigemDaPlanilha.Desconhecida ->
                "\n\nO Google Drive não confirmou se este link é da planilha de backup ou de uma cópia por data. " +
                    "Por segurança, a restauração só acontece se a cópia tiver tudo o que já está neste celular, e " +
                    if (estado.planilhaId != null) "a planilha conectada não muda." else "nenhuma planilha será conectada."
            origem is OrigemDaPlanilha.Copia && vinculada != null && origem.de != vinculada ->
                "\n\nEsta cópia é de outra planilha, que não será conectada. " +
                    if (estado.planilhaId != null) "O próximo envio continua indo para a planilha atual, com os dados restaurados."
                    else "A planilha anterior deste celular continua disponível em Retomar planilha anterior."
            else -> ""
        }
        Confirmacao(
            titulo = "Restaurar esta cópia?",
            texto = exibida.resumo +
                sobreOrigem +
                "\n\nOs dados da agenda neste celular serão substituídos. " +
                "Alterações posteriores ao backup serão perdidas.\n\n" +
                "Fotos não estão na planilha e não voltam numa instalação nova. " +
                "Fotos locais só são preservadas para clientes com o mesmo ID, nome e telefone." +
                if (temAjustes) "" else "\n\nEsta cópia não traz as configurações do app. As deste celular ficam como estão.",
            acao = "Restaurar",
            perigo = true,
            voltar = "Cancelar",
            acaoLiberada = !ocupado,
            aoConfirmar = { vm.confirmarRestauracao(exibida, comAjustes) },
            aoFechar = vm::cancelarPrevia,
            extra = if (!temAjustes) null else {
                {
                    Row(
                        Modifier.fillMaxWidth().toggleable(comAjustes, role = Role.Switch) { comAjustes = it }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Trazer as configurações", style = MaterialTheme.typography.titleMedium)
                            Text("Tema, avisos, textos do WhatsApp e tempo de bloqueio.", style = MaterialTheme.typography.bodySmall, color = TintaSuave)
                        }
                        Switch(checked = comAjustes, onCheckedChange = null)
                    }
                }
            },
        )
    }
    if (sugerirAutomatico) {
        Confirmacao(
            titulo = "Fazer backup todo dia?",
            texto = "A cópia foi salva. O app pode enviar uma nova por dia sozinho, quando houver internet.",
            acao = "Ligar backup diário",
            voltar = "Agora não",
            aoConfirmar = { fechar -> vm.definirAutomatico(true); fechar() },
            aoFechar = vm::sugestaoVista,
        )
    }
    if (confirmarDesconexao) {
        Confirmacao(
            titulo = "Desconectar planilha?",
            texto = if (estado.pendente != null) "O backup automático fica desligado. Você poderá tentar o envio pendente depois. Nenhuma planilha será apagada."
                else "O backup automático será desligado. Você poderá retomar esta planilha ou criar outra. A planilha continua no seu Google Drive e os dados do celular não mudam.",
            acao = "Desconectar",
            voltar = "Cancelar",
            aoConfirmar = { fechar -> vm.desconectar(); fechar() },
            aoFechar = { confirmarDesconexao = false },
        )
    }
}

@Composable
private fun Alerta(titulo: String, texto: String) {
    Cartao(cor = lerp(PainelAlto, Ambar, 0.10f), margem = 16.dp) {
        Text(titulo, style = MaterialTheme.typography.titleSmall, color = Ambar)
        Text(texto, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

/** [vinculada] é a planilha deste celular: uma cópia de outra origem é identificada na lista. */
@Composable
private fun CopiasPorDataFolha(copias: List<CopiaPorData>, vinculada: String?, aoEscolher: (CopiaPorData) -> Unit, aoFechar: () -> Unit) {
    Folha(
        titulo = "Cópias por data",
        subtitulo = if (copias.isEmpty()) null else "Escolha um dia. Você verá um resumo antes de substituir os dados deste celular.",
        aoFechar = aoFechar,
    ) { fechar ->
        if (copias.isEmpty()) {
            Text(
                "Nenhuma cópia por data foi encontrada nesta conta. O app guarda uma por dia, junto com o backup.",
                style = MaterialTheme.typography.bodyLarge, color = TintaSuave,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            copias.forEach { copia ->
                Cartao(aoTocar = { fechar(); aoEscolher(copia) }, rotuloToque = "Ver resumo", cor = PainelAlto, margem = 16.dp) {
                    Text(copia.quando.format(DIA), style = MaterialTheme.typography.titleMedium)
                    Text(
                        copia.quando.format(SEMANA_E_HORA).replaceFirstChar { it.uppercase() } +
                            if (vinculada != null && copia.origem != vinculada) " · de outra planilha" else "",
                        style = MaterialTheme.typography.bodyMedium, color = TintaSuave,
                    )
                }
            }
        }
    }
}

/**
 * Nuvem que flutua. Trabalhando, recebe os cartões da agenda; com a cópia em dia, mostra o visto.
 */
@Composable
private fun Nuvem(ocupado: Boolean, salvo: Boolean, modifier: Modifier) {
    val volta by rememberVolta(4200)
    val envio by rememberVolta(1500)
    val fluxo by animateFloatAsState(if (ocupado) 1f else 0f, Movimento.calmo(), label = "fluxo")
    val visto = remember { Animatable(0f) }
    LaunchedEffect(salvo, ocupado) { visto.animateTo(if (salvo && !ocupado) 1f else 0f, Movimento.calmo()) }
    Canvas(modifier) {
        val u = size.height / 100f
        val cx = size.width / 2
        val dy = sin(volta * 2 * PI).toFloat() * 3f * u
        val f = fluxo.coerceIn(0f, 1f)
        if (f > 0.01f) {
            repeat(6) { i ->
                val t = (envio + i / 6f) % 1f
                val x = cx + (i - 2.5f) * 9f * u * (1f - 0.75f * t)
                val y = (100 - 46 * t) * u
                val lado = (7f - 3f * t) * u
                drawRoundRect(
                    Esmaltes[i], Offset(x - lado / 2, y - lado / 2), Size(lado, lado * 1.2f), CornerRadius(1.6f * u),
                    alpha = f * sin(t * PI).toFloat(),
                )
            }
        }
        val pulo = 1f + 0.04f * f * sin(envio * 2 * PI).toFloat()
        fun bolha(x: Float, y: Float, r: Float, cor: Color) = drawCircle(cor, r * u * pulo, Offset(cx + x * u, y * u + dy))
        fun nuvem(cor: Color, x: Float, y: Float) {
            bolha(-24f + x, 44f + y, 17f, cor)
            bolha(-3f + x, 33f + y, 24f, cor)
            bolha(22f + x, 42f + y, 18f, cor)
            drawRoundRect(cor, Offset(cx + (-41 + x) * u, (38 + y) * u + dy), Size(81 * u, 24 * u), CornerRadius(12 * u))
        }
        nuvem(lerp(Blush, Color.Black, 0.45f), 5f, 5f)
        nuvem(Blush, 0f, 0f)
        if (visto.value > 0.01f) {
            val v = visto.value.coerceIn(0f, 1f)
            val lado = 40 * u
            inset(cx - lado / 2, 22 * u + dy, cx - lado / 2, size.height - 22 * u - dy - lado) { visto(v, SobreBlush) }
        }
    }
}
