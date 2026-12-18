package br.com.salao.agenda

import android.app.Application
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import br.com.salao.agenda.lembretes.AvisoAtrasos
import br.com.salao.agenda.lembretes.LembretesAndroid
import java.time.Clock

class SalaoApplication : Application() {
    val repository: SalaoRepository by lazy {
        SalaoRepository(SalaoDatabase.criar(this), Clock.systemDefaultZone(), LembretesAndroid(this))
    }

    override fun onCreate() {
        super.onCreate()
        LembretesAndroid.criarCanal(this)
        AvisoAtrasos.agendar(this)
    }
}
