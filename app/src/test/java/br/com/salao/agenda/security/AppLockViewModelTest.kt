package br.com.salao.agenda.security

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockViewModelTest {
    private var agora = 0L
    private val vm = AppLockViewModel(relogio = { agora })

    @Test fun comecaBloqueado() {
        assertEquals(EstadoBloqueio.BLOQUEADO, vm.estado.value)
    }

    @Test fun voltaRapidoNaoBloqueia() {
        vm.liberar()
        vm.aoIrParaSegundoPlano()
        agora += 30_000
        vm.aoVoltar()
        assertEquals(EstadoBloqueio.LIBERADO, vm.estado.value)
    }

    @Test fun voltaDepoisDeUmMinutoBloqueia() {
        vm.liberar()
        vm.aoIrParaSegundoPlano()
        agora += AppLockViewModel.TEMPO_LIMITE_MS
        vm.aoVoltar()
        assertEquals(EstadoBloqueio.BLOQUEADO, vm.estado.value)
    }

    @Test fun respeitaOTempoEscolhido() {
        val cincoMinutos = AppLockViewModel({ 300_000L }, { agora })
        cincoMinutos.liberar()
        cincoMinutos.aoIrParaSegundoPlano()
        agora += 299_000
        cincoMinutos.aoVoltar()
        assertEquals(EstadoBloqueio.LIBERADO, cincoMinutos.estado.value)
        cincoMinutos.aoIrParaSegundoPlano()
        agora += 300_000
        cincoMinutos.aoVoltar()
        assertEquals(EstadoBloqueio.BLOQUEADO, cincoMinutos.estado.value)
    }
}
