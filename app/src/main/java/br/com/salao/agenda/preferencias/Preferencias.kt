package br.com.salao.agenda.preferencias

import android.content.Context
import androidx.core.content.edit
import br.com.salao.agenda.domain.WhatsApp
import br.com.salao.agenda.ui.theme.TemaCor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Os nomes ficam salvos no celular: não renomeie. */
enum class ModoTema { ESCURO, CLARO, CELULAR }

data class Ajustes(
    val tema: TemaCor = TemaCor.EUCALIPTO,
    val modo: ModoTema = ModoTema.ESCURO,
    val lembretes: Boolean = true,
    val antecedenciaMin: Int = 30,
    val avisoAtrasos: Boolean = true,
    val horaAvisoAtrasos: Int = 9,
    val modeloConfirmacao: String = WhatsApp.MODELO_CONFIRMACAO,
    val modeloCobranca: String = WhatsApp.MODELO_COBRANCA,
    val bloquearAposMin: Int = 1,
) {
    fun claro(celularEscuro: Boolean) = when (modo) {
        ModoTema.ESCURO -> false
        ModoTema.CLARO -> true
        ModoTema.CELULAR -> !celularEscuro
    }
}

/**
 * Preferências deste celular. Ficam fora do banco; o backup leva uma cópia na aba Info. Sem nada salvo, valem os padrões de [Ajustes],
 * que são o comportamento de antes de existir esta tela.
 */
class Preferencias(context: Context) {
    private val prefs = context.getSharedPreferences("preferencias", Context.MODE_PRIVATE)
    private val _ajustes = MutableStateFlow(ler())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    /** Um valor que esta versão não conhece, ou fora das opções da tela, volta ao padrão. */
    private fun ler(): Ajustes {
        val padrao = Ajustes()
        fun numero(chave: String, opcoes: List<Int>, padrao: Int) = prefs.getInt(chave, padrao).takeIf { it in opcoes } ?: padrao
        return Ajustes(
            tema = TemaCor.entries.firstOrNull { it.name == prefs.getString("tema", null) } ?: padrao.tema,
            modo = ModoTema.entries.firstOrNull { it.name == prefs.getString("modo", null) } ?: padrao.modo,
            lembretes = prefs.getBoolean("lembretes", padrao.lembretes),
            antecedenciaMin = numero("antecedenciaMin", ANTECEDENCIAS, padrao.antecedenciaMin),
            avisoAtrasos = prefs.getBoolean("avisoAtrasos", padrao.avisoAtrasos),
            horaAvisoAtrasos = numero("horaAvisoAtrasos", HORAS_DO_AVISO, padrao.horaAvisoAtrasos),
            modeloConfirmacao = prefs.getString("modeloConfirmacao", null) ?: padrao.modeloConfirmacao,
            modeloCobranca = prefs.getString("modeloCobranca", null) ?: padrao.modeloCobranca,
            bloquearAposMin = numero("bloquearAposMin", BLOQUEIOS, padrao.bloquearAposMin),
        )
    }

    fun mudar(mudanca: (Ajustes) -> Ajustes) {
        val novo = mudanca(_ajustes.value)
        prefs.edit {
            putString("tema", novo.tema.name)
            putString("modo", novo.modo.name)
            putBoolean("lembretes", novo.lembretes)
            putInt("antecedenciaMin", novo.antecedenciaMin)
            putBoolean("avisoAtrasos", novo.avisoAtrasos)
            putInt("horaAvisoAtrasos", novo.horaAvisoAtrasos)
            // O texto original não é gravado: se ele melhorar numa versão nova, quem não mexeu recebe a melhora.
            guardarModelo("modeloConfirmacao", novo.modeloConfirmacao, WhatsApp.MODELO_CONFIRMACAO)
            guardarModelo("modeloCobranca", novo.modeloCobranca, WhatsApp.MODELO_COBRANCA)
            putInt("bloquearAposMin", novo.bloquearAposMin)
        }
        _ajustes.value = ler()
    }

    private fun android.content.SharedPreferences.Editor.guardarModelo(chave: String, texto: String, original: String) {
        if (texto.isBlank() || texto == original) remove(chave) else putString(chave, texto)
    }

    companion object {
        val ANTECEDENCIAS = listOf(15, 30, 60, 120)
        val HORAS_DO_AVISO = listOf(8, 9, 12, 18)
        val BLOQUEIOS = listOf(1, 5, 15)
    }
}
