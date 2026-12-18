package br.com.salao.agenda.ui.backup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.salao.agenda.ui.components.Cartao
import br.com.salao.agenda.ui.theme.Verde
import br.com.salao.agenda.ui.theme.Vermelho
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")

@Composable
fun BackupScreen(snackbar: SnackbarHostState, vm: BackupViewModel = viewModel()) {
    val context = LocalContext.current
    val estado by vm.estado.collectAsStateWithLifecycle()
    val ocupado by vm.ocupado.collectAsStateWithLifecycle()
    var confirmarRestauracao by rememberSaveable { mutableStateOf(false) }
    var confirmarDesconexao by rememberSaveable { mutableStateOf(false) }

    val consentimento = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.aoConsentir(r.data, r.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        vm.consentimento.collect { consentimento.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }
    LaunchedEffect(Unit) { vm.mensagens.collect { snackbar.showSnackbar(it) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text("Backup na planilha Google", style = MaterialTheme.typography.titleLarge)
        Text(
            "Os dados ficam no celular e uma cópia vai para uma planilha no seu Google Drive. " +
                "O app só consegue ver a planilha que ele mesmo criou.",
            modifier = Modifier.padding(vertical = 8.dp),
        )
        if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))

        Cartao {
            if (estado.planilhaId == null) {
                Text("Nenhuma planilha conectada ainda.")
            } else {
                Text("Planilha conectada", fontWeight = FontWeight.Bold)
                Text(
                    estado.ultimoBackup?.let { "Último backup: " + LocalDateTime.parse(it).format(FORMATO) } ?: "Ainda sem backup.",
                    color = Verde,
                )
            }
            estado.ultimoErro?.let { Text(it, color = Vermelho, modifier = Modifier.padding(top = 4.dp)) }
        }

        Button(onClick = vm::fazerBackup, enabled = !ocupado, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (estado.planilhaId == null) "Conectar conta Google e fazer backup" else "Fazer backup agora")
        }

        if (estado.planilhaId != null) {
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://docs.google.com/spreadsheets/d/${estado.planilhaId}"))
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text("Abrir a planilha") }

            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Backup automático diário", fontWeight = FontWeight.Bold)
                    Text("Roda uma vez por dia quando houver internet.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = estado.automatico, onCheckedChange = vm::definirAutomatico)
            }

            OutlinedButton(
                onClick = { confirmarRestauracao = true },
                enabled = !ocupado,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            ) { Text("Restaurar dados da planilha", color = Vermelho) }
            TextButton(onClick = { confirmarDesconexao = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Desconectar planilha")
            }
        }
    }

    if (confirmarRestauracao) {
        AlertDialog(
            onDismissRequest = { confirmarRestauracao = false },
            title = { Text("Restaurar da planilha?") },
            text = {
                Text(
                    "Todos os dados deste celular serão trocados pelos da planilha" +
                        (estado.ultimoBackup?.let { " (backup de " + LocalDateTime.parse(it).format(FORMATO) + ")" } ?: "") +
                        ". O que foi lançado depois desse backup será perdido. Se a planilha tiver qualquer problema, nada é alterado."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmarRestauracao = false; vm.restaurar() }) { Text("RESTAURAR", color = Vermelho) }
            },
            dismissButton = { TextButton(onClick = { confirmarRestauracao = false }) { Text("CANCELAR") } },
        )
    }
    if (confirmarDesconexao) {
        AlertDialog(
            onDismissRequest = { confirmarDesconexao = false },
            title = { Text("Desconectar planilha?") },
            text = { Text("O app para de enviar backups. A planilha continua no seu Google Drive e os dados do celular não mudam.") },
            confirmButton = { TextButton(onClick = { confirmarDesconexao = false; vm.desconectar() }) { Text("DESCONECTAR") } },
            dismissButton = { TextButton(onClick = { confirmarDesconexao = false }) { Text("CANCELAR") } },
        )
    }
}
