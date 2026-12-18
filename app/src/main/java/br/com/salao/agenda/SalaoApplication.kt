package br.com.salao.agenda

import android.app.Application
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository

class SalaoApplication : Application() {
    val repository: SalaoRepository by lazy { SalaoRepository(SalaoDatabase.criar(this)) }
}
