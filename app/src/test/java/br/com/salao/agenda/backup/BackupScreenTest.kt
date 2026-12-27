package br.com.salao.agenda.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.SalaoApplication
import br.com.salao.agenda.ui.backup.BackupScreen
import br.com.salao.agenda.ui.components.ComPalco
import br.com.salao.agenda.ui.theme.TemaSalao
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun celularNovoPermiteEscolherBackupSemGravar() {
        val app = ApplicationProvider.getApplicationContext<SalaoApplication>()
        val snackbar = SnackbarHostState()
        compose.setContent { TemaSalao { ComPalco { BackupScreen(snackbar) } } }
        compose.onNodeWithText("Restaurar backup existente").performClick()
        val confirmar = compose.onNodeWithText("Restaurar")
        confirmar.assertIsNotEnabled()
        val campo = compose.onNode(hasSetTextAction())
        campo.performTextReplacement("https://outro.example/abc")
        confirmar.assertIsNotEnabled()
        campo.performTextReplacement("https://docs.google.com/spreadsheets/d/abc/edit")
        confirmar.assertIsEnabled()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitForIdle()
        assertNull(app.preferenciasBackup.estado.value.planilhaId)
    }
}
