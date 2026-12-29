package br.com.salao.agenda.backup

import android.content.Context
import androidx.core.content.edit
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EstadoBackup(
    val planilhaId: String? = null,
    val ultimoBackup: String? = null,
    val ultimoErro: String? = null,
    val automatico: Boolean = false,
    val anterior: String? = null,
    val ultimoEnvio: String? = ultimoBackup,
    internal val dono: String? = null,
    val pendente: String? = null,
    internal val donoPendente: String? = null,
    /** O envio deu certo, mas a cópia por data daquele dia não foi guardada. */
    val erroCopia: String? = null,
)

/** Vínculo local e histórico do envio. Não guarda token, nome ou e-mail. */
class PreferenciasBackup(context: Context) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(ler())
    val estado: StateFlow<EstadoBackup> = _estado.asStateFlow()

    /** Código aleatório, sem relação com a pessoa ou o aparelho. Marca as abas provisórias de um envio grande. */
    val instalacao: String by lazy {
        prefs.getString("instalacao", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("instalacao", it) } }
    }

    private fun ler() = EstadoBackup(
        planilhaId = prefs.getString("planilhaId", null),
        ultimoBackup = prefs.getString("ultimoBackup", null),
        ultimoErro = prefs.getString("ultimoErro", null),
        anterior = prefs.getString("anterior", null),
        dono = prefs.getString("dono", null),
        pendente = prefs.getString("pendente", null),
        donoPendente = prefs.getString("donoPendente", null),
        ultimoEnvio = prefs.getString("ultimoEnvio", prefs.getString("ultimoBackup", null)),
        automatico = prefs.getBoolean("automatico", false),
        erroCopia = prefs.getString("erroCopia", null),
    )

    @Synchronized fun registrarSucesso(planilhaId: String, quando: String, dono: String? = null) {
        prefs.edit {
            putString("planilhaId", planilhaId)
            putString("dono", dono)
            putString("ultimoBackup", quando)
            putString("ultimoEnvio", quando)
            remove("anterior")
            remove("pendente")
            remove("donoPendente")
            remove("ultimoErro")
        }
        _estado.value = ler()
    }

    /** Planilha recém-criada, ainda sem nenhum envio completo. */
    @Synchronized fun registrarPlanilhaCriada(id: String, conta: String) {
        prefs.edit {
            putString("ultimoEnvio", estado.value.ultimoEnvio)
            putString("planilhaId", id)
            // Até a primeira escrita, anterior/dono continuam identificando a cópia boa.
            putString("pendente", id)
            putString("donoPendente", conta)
            putBoolean("automatico", false)
            remove("ultimoBackup")
        }
        _estado.value = ler()
    }

    @Synchronized fun registrarRestauracao(id: String) {
        prefs.edit {
            putString("ultimoEnvio", estado.value.ultimoEnvio)
            if (id != estado.value.planilhaId) {
                remove("ultimoBackup")
                if (id != estado.value.anterior && id != estado.value.pendente) remove("dono")
                putBoolean("automatico", false)
            }
            if (id != estado.value.pendente) {
                remove("anterior")
                remove("pendente")
                remove("donoPendente")
            }
            putString("planilhaId", id)
            remove("ultimoErro")
        }
        _estado.value = ler()
    }

    /** [erro] null: a cópia por data foi guardada. */
    @Synchronized fun registrarCopia(erro: String?) {
        prefs.edit { putString("erroCopia", erro) }
        _estado.value = ler()
    }

    /**
     * Uma cópia por data nunca vira o destino dos envios. Num celular sem nenhum vínculo, a planilha de [origem]
     * fica como anterior, para a pessoa escolher entre retomá-la e criar outra.
     */
    @Synchronized fun registrarRestauracaoDeCopia(origem: String) {
        val atual = estado.value
        prefs.edit {
            if (atual.planilhaId == null && atual.anterior == null && atual.pendente == null) {
                putString("anterior", origem)
                remove("dono")
            }
            remove("ultimoErro")
        }
        _estado.value = ler()
    }

    /** Os dados voltaram de um arquivo que o Drive não confirmou: vínculo, dono, envio diário e pendência ficam como estão. */
    @Synchronized fun registrarRestauracaoSemOrigem() {
        prefs.edit { remove("ultimoErro") }
        _estado.value = ler()
    }

    @Synchronized fun registrarErroSeAtual(inicial: EstadoBackup, mensagem: String): Boolean {
        if (estado.value !== inicial) return false
        registrarErro(mensagem)
        return true
    }

    @Synchronized fun registrarErro(mensagem: String) {
        prefs.edit { putString("ultimoErro", mensagem) }
        _estado.value = ler()
    }

    @Synchronized fun definirAutomatico(ligado: Boolean) {
        if (ligado && (estado.value.planilhaId == null || estado.value.pendente != null)) return
        prefs.edit { putBoolean("automatico", ligado) }
        _estado.value = ler()
    }

    @Synchronized fun desconectar() {
        val atual = estado.value
        val id = atual.planilhaId ?: return
        prefs.edit {
            if (id != atual.pendente) putString("anterior", id)
            putString("ultimoEnvio", atual.ultimoEnvio)
            remove("planilhaId")
            remove("ultimoBackup")
            remove("ultimoErro")
            remove("erroCopia")
            putBoolean("automatico", false)
        }
        _estado.value = ler()
    }
}
