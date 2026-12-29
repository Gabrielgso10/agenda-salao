package br.com.salao.agenda.ui.ajustes

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.salao.agenda.BuildConfig
import br.com.salao.agenda.lembretes.AvisoAtrasos
import br.com.salao.agenda.lembretes.LembretesAndroid
import br.com.salao.agenda.preferencias.ModoTema
import br.com.salao.agenda.preferencias.Preferencias
import br.com.salao.agenda.ui.FOLGA_DA_BARRA
import br.com.salao.agenda.ui.SalaoViewModel
import br.com.salao.agenda.ui.SombraDaBarra
import br.com.salao.agenda.ui.components.Botao
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.components.EstiloBotao
import br.com.salao.agenda.ui.components.Ficha
import br.com.salao.agenda.ui.components.Origens
import br.com.salao.agenda.ui.components.TituloSecao
import br.com.salao.agenda.ui.components.TrocaDeTema
import br.com.salao.agenda.ui.components.origem
import br.com.salao.agenda.ui.components.visto
import br.com.salao.agenda.ui.theme.Ambar
import br.com.salao.agenda.ui.theme.Blush
import br.com.salao.agenda.ui.theme.Movimento
import br.com.salao.agenda.ui.theme.Paleta
import br.com.salao.agenda.ui.theme.TemaCor
import br.com.salao.agenda.ui.theme.Tinta
import br.com.salao.agenda.ui.theme.TintaSuave
import br.com.salao.agenda.ui.theme.Traco
import br.com.salao.agenda.ui.theme.encolhe
import br.com.salao.agenda.ui.theme.entrada
import br.com.salao.agenda.ui.theme.rememberCascata

private const val CHAVE_CONFERIR = "conferir"
private val MODOS = listOf(
    Triple(ModoTema.ESCURO, "Escuro", Icons.Rounded.DarkMode),
    Triple(ModoTema.CLARO, "Claro", Icons.Rounded.LightMode),
    Triple(ModoTema.CELULAR, "Igual ao celular", Icons.Rounded.Smartphone),
)

/** Cada escolha vale na hora e fica guardada; não há botão de salvar, a não ser nos textos das mensagens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AjustesScreen(vm: SalaoViewModel, preferencias: Preferencias, troca: TrocaDeTema, aoAbrirBackup: () -> Unit) {
    val context = LocalContext.current
    val vibrar = LocalHapticFeedback.current
    val ajustes by preferencias.ajustes.collectAsStateWithLifecycle()
    val origens = remember { Origens() }
    val cascata = rememberCascata()
    var conferindo by rememberSaveable { mutableStateOf(false) }
    var editando by rememberSaveable { mutableStateOf<Mensagem?>(null) }
    var podeNotificar by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // A permissão pode ter mudado nas configurações do Android enquanto o app estava atrás.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { podeNotificar = NotificationManagerCompat.from(context).areNotificationsEnabled() }

    fun lembretes(ligado: Boolean = ajustes.lembretes, minutos: Int = ajustes.antecedenciaMin) {
        preferencias.mudar { it.copy(lembretes = ligado, antecedenciaMin = minutos) }
        vm.remarcarLembretes()
    }

    fun atrasos(ligado: Boolean = ajustes.avisoAtrasos, hora: Int = ajustes.horaAvisoAtrasos) {
        preferencias.mudar { it.copy(avisoAtrasos = ligado, horaAvisoAtrasos = hora) }
        AvisoAtrasos.agendar(context, recriar = true)
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = FOLGA_DA_BARRA - 60.dp),
        ) {
            Column(Modifier.entrada(cascata, 0)) {
                Secao("Cores do app")
                Cartao(margem = 14.dp) {
                    val claro = MaterialTheme.colorScheme.background == ajustes.tema.clara.fundo
                    TemaCor.entries.chunked(4).forEach { linha ->
                        Row(Modifier.fillMaxWidth().selectableGroup()) {
                            linha.forEach { tema ->
                                Amostra(
                                    tema.rotulo, tema.paleta(claro), tema == ajustes.tema,
                                    aoEscolher = {
                                        if (tema != ajustes.tema) {
                                            vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            troca.trocar(origens.de(tema)?.center) { preferencias.mudar { it.copy(tema = tema) } }
                                        }
                                    },
                                    Modifier.weight(1f).origem(origens, tema),
                                )
                            }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MODOS.forEach { (modo, rotulo, icone) ->
                            Ficha(
                                rotulo, modo == ajustes.modo, icone = icone, modifier = Modifier.origem(origens, modo),
                                onClick = {
                                    if (modo != ajustes.modo) {
                                        troca.trocar(origens.de(modo)?.center) { preferencias.mudar { it.copy(modo = modo) } }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Column(Modifier.entrada(cascata, 1)) {
                Secao("Avisos")
                AnimatedVisibility(!podeNotificar && (ajustes.lembretes || ajustes.avisoAtrasos)) {
                    Cartao(Modifier.padding(bottom = 10.dp), margem = 16.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = Ambar)
                            Text(
                                "As notificações do app estão desligadas no celular, e nenhum aviso vai aparecer.",
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            )
                        }
                        Botao(
                            "Ligar notificações", onClick = { abrirNotificacoes(context, vm) }, estilo = EstiloBotao.SUAVE,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                    }
                }
                Cartao {
                    Interruptor("Lembrete de atendimento", "Avisa antes de cada cliente chegar.", ajustes.lembretes) { lembretes(ligado = it) }
                    Opcoes(ajustes.lembretes) {
                        Preferencias.ANTECEDENCIAS.forEach { min ->
                            val texto = LembretesAndroid.porExtenso(min).replace("minutos", "min")
                            Ficha("$texto antes", min == ajustes.antecedenciaMin, onClick = { lembretes(minutos = min) })
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Traco)
                    Interruptor("Parcelas atrasadas", "Avisa uma vez por dia, só quando houver alguma.", ajustes.avisoAtrasos) { atrasos(ligado = it) }
                    Opcoes(ajustes.avisoAtrasos) {
                        Preferencias.HORAS_DO_AVISO.forEach { hora ->
                            Ficha("Às ${hora}h", hora == ajustes.horaAvisoAtrasos, onClick = { atrasos(hora = hora) })
                        }
                    }
                }
            }

            Column(Modifier.entrada(cascata, 2), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Secao("Mensagens do WhatsApp", Modifier.padding(bottom = 0.dp))
                Mensagem.entries.forEach { m ->
                    Linha(m.titulo, m.exemplo(m.texto(ajustes)), "Editar mensagem", Modifier.origem(origens, m)) { editando = m }
                }
            }

            Column(Modifier.entrada(cascata, 3)) {
                Secao("Segurança")
                Cartao {
                    Text("Bloquear o app", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Ao voltar para o app, ele pede a digital ou a senha se você ficou fora por mais de:",
                        style = MaterialTheme.typography.bodyMedium, color = TintaSuave, modifier = Modifier.padding(top = 2.dp),
                    )
                    Opcoes(true) {
                        Preferencias.BLOQUEIOS.forEach { min ->
                            Ficha(
                                if (min == 1) "1 minuto" else "$min minutos", min == ajustes.bloquearAposMin,
                                onClick = { preferencias.mudar { it.copy(bloquearAposMin = min) } },
                            )
                        }
                    }
                }
            }

            Column(Modifier.entrada(cascata, 4), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Secao("Dados", Modifier.padding(bottom = 0.dp))
                Linha(
                    "Está tudo funcionando?", "Confere notificações, bateria e backup.", "Conferir",
                    Modifier.origem(origens, CHAVE_CONFERIR),
                ) { conferindo = true }
                Linha("Backup na planilha Google", "Fazer uma cópia, restaurar ou ligar o envio diário.", "Abrir backup", aoTocar = aoAbrirBackup)
                Text(
                    "Agenda do Salão ${BuildConfig.VERSION_NAME}\nAs configurações vão junto no backup da planilha.",
                    style = MaterialTheme.typography.bodySmall, color = TintaSuave, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            }
        }
        SombraDaBarra()
    }

    // Fecha antes de sair daqui: guardada como aberta, a folha voltaria sozinha na volta do Backup.
    if (conferindo) TudoFuncionando(vm, ajustes, { conferindo = false; aoAbrirBackup() }, origem = { origens.de(CHAVE_CONFERIR) }) { conferindo = false }

    editando?.let { m ->
        EditarMensagem(
            m, m.texto(ajustes), origem = { origens.de(m) },
            aoSalvar = { texto -> preferencias.mudar { m.guardar(it, texto) }; vm.avisar("Mensagem salva.") },
            aoFechar = { editando = null },
        )
    }
}

internal fun abrirNotificacoes(context: Context, vm: SalaoViewModel) {
    try {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    } catch (e: ActivityNotFoundException) {
        vm.avisar("Abra as Configurações do celular e procure por Notificações.")
    }
}

@Composable
private fun Secao(texto: String, modifier: Modifier = Modifier) = TituloSecao(texto, modifier.semantics { heading() })

/** Uma cor de tema: o fundo do app por dentro e a cor de destaque em volta, como um esmalte visto de cima. */
@Composable
private fun Amostra(nome: String, paleta: Paleta, escolhida: Boolean, aoEscolher: () -> Unit, modifier: Modifier) {
    val interacao = remember { MutableInteractionSource() }
    val anel by animateFloatAsState(if (escolhida) 1f else 0f, Movimento.elastico(), label = "anel")
    Column(
        modifier
            .encolhe(interacao, 0.9f)
            .selectable(escolhida, interacao, indication = null, role = Role.RadioButton, onClick = aoEscolher)
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val contorno = Blush
        val borda = Traco
        Canvas(Modifier.size(58.dp)) {
            val meio = size.minDimension / 2
            val raio = meio - 6.dp.toPx()
            if (anel > 0.01f) drawCircle(contorno, meio - 1.5.dp.toPx(), style = Stroke(2.5.dp.toPx()), alpha = anel.coerceIn(0f, 1f))
            drawCircle(paleta.fundo, raio)
            drawArc(paleta.destaque, 135f, 180f, true, Offset(meio - raio, meio - raio), Size(raio * 2, raio * 2))
            drawCircle(borda, raio, style = Stroke(1.dp.toPx()))
            if (anel > 0.01f) {
                drawCircle(paleta.destaque, 12.dp.toPx() * anel)
                inset(meio - 11.dp.toPx()) { visto(anel.coerceIn(0f, 1f), paleta.sobreDestaque) }
            }
        }
        Text(
            nome, style = MaterialTheme.typography.labelMedium, color = if (escolhida) Tinta else TintaSuave,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A linha inteira liga e desliga, e o leitor de tela lê tudo como um único controle. */
@Composable
private fun Interruptor(titulo: String, texto: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(ligado, role = Role.Switch, onValueChange = aoMudar),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = TintaSuave)
        }
        Switch(checked = ligado, onCheckedChange = null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Opcoes(visiveis: Boolean, fichas: @Composable () -> Unit) {
    AnimatedVisibility(
        visiveis,
        enter = expandVertically(Movimento.amplo()) + fadeIn(),
        exit = shrinkVertically(Movimento.amplo()) + fadeOut(),
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { fichas() }
    }
}

@Composable
private fun Linha(titulo: String, texto: String, rotuloToque: String, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    Cartao(modifier, aoTocar = aoTocar, rotuloToque = rotuloToque) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                Text(texto, style = MaterialTheme.typography.bodyMedium, color = TintaSuave, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TintaSuave)
        }
    }
}
