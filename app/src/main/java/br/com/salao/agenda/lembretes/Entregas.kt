package br.com.salao.agenda.lembretes

import android.content.Context
import android.content.Intent
import java.util.UUID

/**
 * Cancelar um PendingIntent não recolhe o broadcast que o Android já despachou.
 * Guardamos só a geração pendente por id, sem nomes, serviços ou valores.
 */
internal object Entregas {
    private const val EXTRA = "geracao"
    private fun registro(context: Context) = context.getSharedPreferences("alarmes", Context.MODE_PRIVATE)

    @Synchronized fun marcar(context: Context, id: Long, intent: Intent): Intent {
        val geracao = UUID.randomUUID().toString()
        registro(context).edit().putString(id.toString(), geracao).apply()
        return intent.putExtra(EXTRA, geracao)
    }

    @Synchronized fun cancelar(context: Context, id: Long) {
        registro(context).edit().remove(id.toString()).apply()
    }

    @Synchronized fun consumir(context: Context, id: Long, intent: Intent): Boolean {
        val geracao = intent.getStringExtra(EXTRA) ?: return false
        if (registro(context).getString(id.toString(), null) != geracao) return false
        cancelar(context, id)
        return true
    }
}
