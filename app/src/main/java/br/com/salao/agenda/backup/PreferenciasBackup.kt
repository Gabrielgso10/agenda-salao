package br.com.salao.agenda.backup

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EstadoBackup(
    val planilhaId: String? = null,
    val ultimoBackup: String? = null,
    val ultimoErro: String? = null,
    val automatico: Boolean = false,
)

/** Guarda só o id da planilha e datas; nenhum token ou senha. */
class PreferenciasBackup(context: Context) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(ler())
    val estado: StateFlow<EstadoBackup> = _estado.asStateFlow()

    private fun ler() = EstadoBackup(
        planilhaId = prefs.getString("planilhaId", null),
        ultimoBackup = prefs.getString("ultimoBackup", null),
        ultimoErro = prefs.getString("ultimoErro", null),
        automatico = prefs.getBoolean("automatico", false),
    )

    fun registrarSucesso(planilhaId: String, quando: String) {
        prefs.edit { putString("planilhaId", planilhaId); putString("ultimoBackup", quando); remove("ultimoErro") }
        _estado.value = ler()
    }

    /** Planilha recém-criada, ainda sem nenhum envio completo. */
    fun registrarPlanilhaCriada(id: String) {
        prefs.edit { putString("planilhaId", id); remove("ultimoBackup") }
        _estado.value = ler()
    }

    fun registrarRestauracao(id: String) {
        prefs.edit {
            if (id != estado.value.planilhaId) remove("ultimoBackup")
            putString("planilhaId", id)
            remove("ultimoErro")
        }
        _estado.value = ler()
    }

    fun registrarErro(mensagem: String) {
        prefs.edit { putString("ultimoErro", mensagem) }
        _estado.value = ler()
    }

    fun definirAutomatico(ligado: Boolean) {
        prefs.edit { putBoolean("automatico", ligado) }
        _estado.value = ler()
    }

    fun desconectar() {
        prefs.edit { clear() }
        _estado.value = ler()
    }
}
