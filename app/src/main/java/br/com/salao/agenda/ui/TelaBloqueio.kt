package br.com.salao.agenda.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.salao.agenda.ui.theme.Azul

@Composable
fun TelaBloqueio(mensagem: String?, aoDesbloquear: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = Azul, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("Agenda do Salão", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(mensagem ?: "Protegido pela digital ou senha do celular.", textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = aoDesbloquear) { Text("Desbloquear") }
    }
}

@Composable
fun AvisoSemBloqueio(aoContinuar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = Azul, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            "Este celular não tem senha, PIN ou digital configurados. Para proteger os dados das clientes e do " +
                "caixa, configure um bloqueio de tela nas Configurações do celular. O app passará a pedir a " +
                "digital ou a senha automaticamente.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = aoContinuar) { Text("Entendi, continuar") }
    }
}
