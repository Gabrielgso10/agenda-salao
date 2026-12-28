package br.com.salao.agenda.ui

import br.com.salao.agenda.backup.EstadoBackup
import br.com.salao.agenda.preferencias.Ajustes
import br.com.salao.agenda.ui.ajustes.Bateria
import br.com.salao.agenda.ui.ajustes.Conserto
import br.com.salao.agenda.ui.ajustes.Nivel
import br.com.salao.agenda.ui.ajustes.Permissoes
import br.com.salao.agenda.ui.ajustes.conferir
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TudoFuncionandoTest {
    private val agora = LocalDateTime.parse("2026-12-28T10:00")
    private val certo = Permissoes(notificacoes = true, canalLembretes = true, bateria = Bateria.LIVRE)
    private val emDia = EstadoBackup("abc", "2026-12-28T03:00", automatico = true)

    private fun pendentes(p: Permissoes = certo, a: Ajustes = Ajustes(), b: EstadoBackup = emDia, nivel: Nivel = Nivel.ATENCAO) =
        conferir(p, a, b, agora).filter { it.nivel == nivel }.map { it.titulo to it.conserto }

    @Test fun tudoCertoNaoTemPendencia() = assertTrue(pendentes().isEmpty())

    @Test fun apontaCadaProblemaComOCaminhoParaConsertar() {
        assertEquals(listOf("Notificações" to Conserto.NOTIFICACOES), pendentes(certo.copy(notificacoes = false)))
        assertEquals(listOf("Notificações" to Conserto.NOTIFICACOES), pendentes(certo.copy(canalLembretes = false)))
        assertEquals(listOf("Notificações" to null), pendentes(a = Ajustes(lembretes = false)))
        assertEquals(listOf("Bateria" to Conserto.BATERIA), pendentes(certo.copy(bateria = Bateria.RESTRITA)))
        for (b in listOf(
            EstadoBackup(), emDia.copy(ultimoErro = "falhou"), emDia.copy(ultimoErro = "falhou", automatico = false), emDia.copy(ultimoBackup = "2026-12-20T03:00"),
        )) assertEquals(listOf("Backup" to Conserto.BACKUP), pendentes(b = b))
    }

    @Test fun oPadraoDoAndroidEOBackupManualEmDiaSaoSoSugestoes() {
        val p = certo.copy(bateria = Bateria.OTIMIZADA)
        val b = emDia.copy(automatico = false)
        assertTrue(pendentes(p, b = b).isEmpty())
        assertEquals(listOf("Bateria" to Conserto.BATERIA, "Backup" to Conserto.BACKUP), pendentes(p, b = b, nivel = Nivel.SUGESTAO))
    }

    @Test fun desconectadaMostraHistoricoSemAfirmarQueEstaEmDia() {
        val estado = EstadoBackup(anterior = "abc", ultimoEnvio = "2026-12-28T03:00")
        val item = conferir(certo, Ajustes(), estado, agora).single { it.titulo == "Backup" }
        assertEquals(Nivel.ATENCAO, item.nivel)
        assertTrue(item.texto.contains("envio anterior"))
    }
}
