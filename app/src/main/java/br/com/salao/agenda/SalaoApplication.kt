package br.com.salao.agenda

import android.app.Application
import br.com.salao.agenda.backup.AvisoBackup
import br.com.salao.agenda.backup.BackupService
import br.com.salao.agenda.backup.PreferenciasBackup
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.fotos.FotosNoCelular
import br.com.salao.agenda.lembretes.AvisoAtrasos
import br.com.salao.agenda.lembretes.LembretesAndroid
import br.com.salao.agenda.preferencias.Preferencias

class SalaoApplication : Application() {
    val repository: SalaoRepository by lazy {
        SalaoRepository(SalaoDatabase.criar(this), lembretes = LembretesAndroid(this) { preferencias.ajustes.value }, fotos = FotosNoCelular(this))
    }

    val preferencias: Preferencias by lazy { Preferencias(this) }
    val preferenciasBackup: PreferenciasBackup by lazy { PreferenciasBackup(this) }
    val backupService: BackupService by lazy { BackupService(repository, BuildConfig.VERSION_NAME) { preferencias.ajustes.value } }

    override fun onCreate() {
        super.onCreate()
        LembretesAndroid.criarCanal(this)
        AvisoBackup.criarCanal(this)
        AvisoAtrasos.agendar(this)
    }
}
