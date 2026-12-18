package br.com.salao.agenda.security

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockViewModelTest {
    private var agora = 0L
    private val vm = AppLockViewModel { agora }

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
}
