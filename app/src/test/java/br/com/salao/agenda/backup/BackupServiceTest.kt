package br.com.salao.agenda.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.com.salao.agenda.data.Agendamento
import br.com.salao.agenda.data.Pagamento
import br.com.salao.agenda.data.SalaoDatabase
import br.com.salao.agenda.data.SalaoRepository
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupServiceTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val relogio = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("America/Sao_Paulo"))
    private val bancos = mutableListOf<SalaoDatabase>()

    private fun novoRepo(): Pair<SalaoDatabase, SalaoRepository> {
        val db = Room.inMemoryDatabaseBuilder(ctx, SalaoDatabase::class.java).allowMainThreadQueries().build()
        bancos += db
        return db to SalaoRepository(db, relogio)
    }

    @After fun fechar() = bancos.forEach { it.close() }

    /** Planilha em memória que imita a API (inclusive números voltando como Double). */
    private class PlanilhaFalsa : PlanilhasApi {
        override suspend fun contaAtual() = "dono-teste"
        val guardadas = mutableListOf<CopiaPorData>()
        var falharAoCopiar = false
        var erroDaCopia: Exception = PlanilhasHttp.ErroHttp(403, "storageQuotaExceeded")
        var falharAoDescartar = false
        override suspend fun origem(id: String): OrigemDaPlanilha = OrigemDaPlanilha.Principal
        override suspend fun copias() = guardadas.toList()
        override suspend fun guardarCopia(origem: String, quando: java.time.LocalDateTime, conteudo: Map<String, List<Linha>>): CopiaPorData {
            if (falharAoCopiar) throw erroDaCopia
            val copia = CopiaPorData("copia-$origem-$quando", origem, quando, nomeDaCopia(quando))
            planilhas[copia.id] = conteudo.toMutableMap()
            guardadas += copia
            return copia
        }
        override suspend fun descartarCopia(copia: CopiaPorData) {
            if (falharAoDescartar) throw IOException()
            guardadas.remove(copia)
            planilhas.remove(copia.id)
        }
        override suspend fun proprietario(id: String) = "dono-teste"
        val planilhas = mutableMapOf<String, MutableMap<String, List<Linha>>>()
        var criadas = 0
        var leituras = 0
        var falharAoGravar = false
        override suspend fun criar(titulo: String, abas: List<String>): String {
            val id = "planilha-${++criadas}"
            planilhas[id] = abas.associateWith { emptyList<Linha>() }.toMutableMap()
            return id
        }
        override suspend fun garantirAbas(id: String, abas: List<String>) {
            val p = planilhas[id] ?: throw PlanilhaInacessivelException("não existe")
            abas.forEach { p.putIfAbsent(it, emptyList()) }
        }
        override suspend fun substituir(id: String, conteudo: Map<String, List<Linha>>) {
            if (falharAoGravar) throw IOException("sem internet")
            conteudo.forEach { (aba, linhas) -> planilhas.getValue(id)[aba] = linhas }
        }
        override suspend fun ler(id: String, abas: List<String>): Map<String, List<Linha>> {
            leituras++
            return abas.associateWith { aba -> planilhas.getValue(id)[aba].orEmpty().map { l -> l.map { if (it is Number) it.toDouble() else it } } }
        }
    }

    private val prefs = PreferenciasBackup(ctx)

    private suspend fun BackupService.enviar(api: PlanilhasApi, id: String?, agora: String): String {
        assertEquals(id, prefs.estado.value.planilhaId)
        enviarVinculado(api, prefs, prefs.estado.value, agora, nova = id == null)
        return requireNotNull(prefs.estado.value.planilhaId)
    }

    private suspend fun BackupService.restaurar(api: PlanilhasApi, planilhaId: String) =
        confirmar(preparar(api, planilhaId))

    private suspend fun popular(repo: SalaoRepository) {
        val ana = repo.cadastrarCliente("Ana", "11987654321")
        repo.salvarServico(null, "Escova", 60, 8000)
        val a = repo.agendar(ana, "Escova", "2026-12-18", "10:00", 60, 8000)
        repo.registrarPagamento(a, 3000, "Pix")
        repo.parcelar(a, 2, "2027-01-18")
    }

    @Test fun previaAplicaUmaUnicaLeituraValidada() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        val api = PlanilhaFalsa()
        val id = BackupService(origem, "t").enviar(api, null, "2026-12-18T12:00")
        val (_, destino) = novoRepo()
        destino.cadastrarCliente("Local", "")
        val antes = destino.exportar()
        val servico = BackupService(destino, "t")
        val previa = servico.preparar(api, id)
        assertTrue(previa.resumo.contains("Parcelas: 2"))
        assertEquals(antes, destino.exportar())
        api.planilhas.clear()
        servico.confirmar(previa)
        assertEquals(origem.exportar(), destino.exportar())
        assertEquals(1, api.leituras)
        assertTrue(runCatching { servico.confirmar(previa) }.isFailure)
    }

    @Test fun copiaDeOntemSobreviveAoErroDeHojeEVoltaSemMudarODestino() = runTest {
        val (_, repo) = novoRepo()
        popular(repo)
        val api = PlanilhaFalsa()
        val servico = BackupService(repo, "t")
        val id = servico.enviar(api, null, "2026-12-17T22:00")
        val ontem = repo.exportar()
        repo.importar(ontem.copy(agendamentos = emptyList(), pagamentos = emptyList(), parcelas = emptyList()))
        servico.enviar(api, id, "2026-12-18T09:00")
        servico.enviar(api, id, "2026-12-18T22:00")
        assertEquals(listOf("2026-12-17T22:00", "2026-12-18T22:00"), api.guardadas.map { it.quando.toString() })
        val previa = servico.preparar(api, api.guardadas.first().id) { OrigemDaPlanilha.Copia(api.guardadas.first().origem) }
        servico.confirmar(previa) { prefs.registrarRestauracaoDeCopia((it.origem as OrigemDaPlanilha.Copia).de) }
        assertEquals(ontem, repo.exportar())
        assertEquals(id, prefs.estado.value.planilhaId)
        assertEquals("2026-12-18T22:00", prefs.estado.value.ultimoBackup)
    }

    @Test fun limpezaNaoAlcancaCopiasDeOutraPlanilha() = runTest {
        val (_, repo) = novoRepo()
        val api = PlanilhaFalsa()
        repeat(9) { api.guardadas += java.time.LocalDateTime.parse("2026-11-01T10:00").plusDays(it.toLong()).let { q -> CopiaPorData("o$it", "outra", q, nomeDaCopia(q)) } }
        BackupService(repo, "t").enviar(api, null, "2026-12-18T22:00")
        assertEquals(10, api.guardadas.size)
    }

    @Test fun falhaNaCopiaPorDataNaoDesfazOEnvio() = runTest {
        val (_, repo) = novoRepo()
        val api = PlanilhaFalsa().apply { falharAoCopiar = true }
        val servico = BackupService(repo, "t")
        val id = servico.enviar(api, null, "2026-12-17T22:00")
        assertEquals("2026-12-17T22:00", prefs.estado.value.ultimoBackup)
        assertEquals(null, prefs.estado.value.ultimoErro)
        assertTrue(PreferenciasBackup(ctx).estado.value.erroCopia!!.contains("sem espaço"))
        api.erroDaCopia = IOException()
        servico.enviar(api, id, "2026-12-17T23:00")
        assertTrue("próximo backup" in prefs.estado.value.erroCopia!! && "espaço" !in prefs.estado.value.erroCopia!!)
        api.falharAoCopiar = false
        api.falharAoDescartar = true
        servico.enviar(api, id, "2026-12-18T09:00")
        servico.enviar(api, id, "2026-12-18T10:00")
        assertEquals(null, prefs.estado.value.erroCopia)
        assertEquals(2, api.guardadas.size)
        api.falharAoDescartar = false
        servico.enviar(api, id, "2026-12-18T11:00")
        assertEquals(1, api.guardadas.size)
    }

    @Test fun falhaNosLembretesNaoViraFalhaDaRestauracao() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        val api = PlanilhaFalsa()
        val id = BackupService(origem, "t").enviar(api, null, "2026-12-17T22:00")
        val db = Room.inMemoryDatabaseBuilder(ctx, SalaoDatabase::class.java).allowMainThreadQueries().build().also { bancos += it }
        val quebrados = java.lang.reflect.Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(br.com.salao.agenda.data.Lembretes::class.java),
        ) { _, _, _ -> throw SecurityException("alarme recusado") } as br.com.salao.agenda.data.Lembretes
        val destino = SalaoRepository(db, relogio, lembretes = quebrados)
        val servico = BackupService(destino, "t")
        var conectada = false
        assertEquals(false, servico.confirmar(servico.preparar(api, id)) { conectada = true })
        assertTrue(conectada)
        assertEquals(origem.exportar(), destino.exportar())
    }

    @Test fun celularNovoComCopiaPorDataFicaComAPlanilhaDeOrigemParaRetomar() {
        prefs.registrarRestauracaoDeCopia("abc")
        val estado = PreferenciasBackup(ctx).estado.value
        assertEquals(null, estado.planilhaId)
        assertEquals("abc", estado.anterior)
        prefs.registrarRestauracaoDeCopia("outra")
        assertEquals("abc", prefs.estado.value.anterior)
    }

    @Test fun configuracoesVaoEVoltamEUmaCopiaAntigaNaoTemNenhuma() = runTest {
        val (_, repo) = novoRepo()
        val meus = br.com.salao.agenda.preferencias.Ajustes(
            tema = br.com.salao.agenda.ui.theme.TemaCor.entries.last(), modo = br.com.salao.agenda.preferencias.ModoTema.CLARO,
            lembretes = false, antecedenciaMin = 120, avisoAtrasos = false, horaAvisoAtrasos = 18,
            modeloConfirmacao = "=Oi, {cliente}!", modeloCobranca = "123", bloquearAposMin = 15,
        )
        val api = PlanilhaFalsa()
        val com = BackupService(repo, "t") { meus }
        val id = com.enviar(api, null, "2026-12-18T22:00")
        com.preparar(api, id).let { assertEquals(meus, it.ajustes); com.cancelar(it) }
        val sem = BackupService(repo, "t")
        sem.enviar(api, id, "2026-12-18T23:00")
        sem.preparar(api, id).let { assertEquals(null, it.ajustes); sem.cancelar(it) }
        val estranhos = listOf(listOf("config.tema", "NAO_EXISTE"), listOf("config.lembretes", "talvez"), listOf("config.antecedenciaMin"), listOf("config.horaAvisoAtrasos", "99"), listOf("config.bloquearAposMin", "-1"))
        assertEquals(br.com.salao.agenda.preferencias.Ajustes(), ajustesDaAba(estranhos))
    }

    @Test fun cancelarPreservaBaseEInvalidaConfirmacaoAntiga() = runTest {
        val (_, repo) = novoRepo()
        val api = PlanilhaFalsa()
        val servico = BackupService(repo, "t")
        val id = servico.enviar(api, null, "2026-12-18T12:00")
        repo.cadastrarCliente("Local", "")
        val antes = repo.exportar()
        val previa = servico.preparar(api, id)
        servico.cancelar(previa)
        val outra = servico.preparar(api, id)
        assertTrue(runCatching { servico.confirmar(previa) }.isFailure)
        servico.cancelar(outra)
        assertEquals(antes, repo.exportar())
        assertEquals(id, servico.enviar(api, id, "2026-12-18T12:10"))
    }

    @Test fun backupERestauracaoEmOutroCelular() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        val api = PlanilhaFalsa()
        val id = BackupService(origem, "0.5.0").enviar(api, null, "2026-12-18T12:00")

        val (_, destino) = novoRepo()
        destino.cadastrarCliente("Dado que será substituído", "")
        BackupService(destino, "0.5.0").restaurar(api, id)

        assertEquals(origem.exportar(), destino.exportar())
        assertEquals(5000L, destino.pedidos.first().single().saldo)
    }

    @Test fun planilhaApagadaNaoGeraNovaNoProximoBackup() = runTest {
        val (_, repo) = novoRepo()
        popular(repo)
        val api = PlanilhaFalsa()
        val servico = BackupService(repo, "0.5.0")
        val primeiro = servico.enviar(api, null, "t1")
        assertEquals(primeiro, servico.enviar(api, primeiro, "t2"))
        api.planilhas.remove(primeiro)
        assertTrue(runCatching { servico.enviar(api, primeiro, "t3") }.exceptionOrNull() is PlanilhaInacessivelException)
        assertEquals(1, api.criadas)
    }

    @Test fun falhaDepoisDeCriarReaproveitaAMesmaPlanilha() = runTest {
        val (_, repo) = novoRepo()
        popular(repo)
        val api = PlanilhaFalsa()
        val servico = BackupService(repo, "0.5.0")
        api.falharAoGravar = true
        assertTrue(runCatching { servico.enviar(api, null, "t1") }.exceptionOrNull() is IOException)
        api.falharAoGravar = false
        assertEquals("planilha-1", servico.enviar(api, prefs.estado.value.planilhaId, "t2"))
        assertEquals(1, api.criadas)
    }

    @Test fun restauracaoInconsistenteNaoAlteraNada() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        // Pagamento apontando para um pedido que não existe.
        val dados = origem.exportar().let { it.copy(pagamentos = it.pagamentos + Pagamento(99, 999, 100, "Pix", "2026-12-18", "x")) }
        val api = PlanilhaFalsa()
        val id = api.criar("t", ModeloPlanilha.ABAS)
        api.substituir(id, ModeloPlanilha.paraAbas(dados, "t", "t"))

        val (_, destino) = novoRepo()
        destino.cadastrarCliente("Beatriz", "")
        val antes = destino.exportar()
        val erro = runCatching { BackupService(destino, "0.5.0").restaurar(api, id) }.exceptionOrNull()
        assertTrue(erro != null)
        assertEquals(antes, destino.exportar())
    }

    /** A 0.5.2 mantinha o plano ao desfazer a entrada. O backup dessa agenda precisa continuar restaurável. */
    @Test fun restauraPlanoCujaEntradaFoiDesfeitaNaVersao052() = runTest {
        val (db, origem) = novoRepo()
        val ana = origem.cadastrarCliente("Ana", "")
        val pedido = origem.agendar(ana, "Escova", "2026-12-18", "10:00", 60, 8000)
        val entrada = origem.registrarPagamento(pedido, 2000, "Pix")
        origem.parcelar(pedido, 2, "2027-01-18")
        origem.registrarPagamento(pedido, 3000, "Pix")
        db.dao().apagarPagamento(entrada)
        restauraIgual(origem)
    }

    /** A 0.1 só recusava o mesmo horário exato: sobreposição e atendimento depois da meia-noite são dados reais. */
    @Test fun restauraConflitosQueAVersao01Permitia() = runTest {
        val (db, origem) = novoRepo()
        val ana = origem.cadastrarCliente("Ana", "")
        for ((hora, status) in listOf("10:00" to "ATIVO", "10:30" to "ATIVO", "10:30" to "CANCELADO", "23:50" to "ATIVO")) {
            db.dao().inserirAgendamento(
                Agendamento(clienteId = ana, servico = "Corte", data = "2026-12-18", hora = hora, valorCentavos = 5000, status = status)
            )
        }
        restauraIgual(origem)
    }

    private suspend fun restauraIgual(origem: SalaoRepository) {
        val api = PlanilhaFalsa()
        val id = BackupService(origem, "t").enviar(api, null, "t")
        val (_, destino) = novoRepo()
        BackupService(destino, "t").restaurar(api, id)
        assertEquals(origem.exportar(), destino.exportar())
    }

    /** Com o maior número possível gravado, o SQLite não consegue mais criar registros. */
    @Test fun recusaIdQueImpediriaNovosCadastros() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        val dados = origem.exportar()
        val api = PlanilhaFalsa()
        val id = api.criar("t", ModeloPlanilha.ABAS)
        val (_, destino) = novoRepo()
        destino.cadastrarCliente("Beatriz", "")
        val antes = destino.exportar()
        api.substituir(id, ModeloPlanilha.paraAbas(dados.copy(servicos = dados.servicos.map { it.copy(id = Long.MAX_VALUE) }), "t", "t"))
        val erro = runCatching { BackupService(destino, "t").restaurar(api, id) }.exceptionOrNull()
        assertTrue("$erro", erro is br.com.salao.agenda.domain.RegraNegocioException)
        assertEquals(antes, destino.exportar())
        destino.salvarServico(null, "Corte", 30, 5000)
    }

    @Test fun rejeitaInconsistenciasAntesDeSubstituirBancoEPermiteRecuperacao() = runTest {
        val (_, origem) = novoRepo()
        popular(origem)
        val dados = origem.exportar()
        val (_, destino) = novoRepo()
        destino.cadastrarCliente("Cliente de teste", "")
        val antes = destino.exportar()
        val api = PlanilhaFalsa()
        val id = api.criar("teste", ModeloPlanilha.ABAS)
        val servico = BackupService(destino, "0.5.4")
        val pagamento = dados.pagamentos.single()
        val pedido = dados.agendamentos.single()
        for (invalido in listOf(
            dados.copy(pagamentos = listOf(pagamento.copy(valorCentavos = -1))),
            dados.copy(pagamentos = listOf(pagamento.copy(valorCentavos = pedido.valorCentavos + 1))),
            dados.copy(parcelas = dados.parcelas.dropLast(1)),
            dados.copy(parcelas = dados.parcelas.map { it.copy(recebidoAntes = 0) }),
            dados.copy(agendamentos = listOf(pedido.copy(status = "CANCELADO"))),
            dados.copy(agendamentos = listOf(pedido.copy(servicoId = 999))),
        )) {
            api.substituir(id, ModeloPlanilha.paraAbas(invalido, "t", "v"))
            val erro = runCatching { servico.restaurar(api, id) }.exceptionOrNull()
            assertEquals(antes, destino.exportar())
            assertTrue(erro is br.com.salao.agenda.domain.RegraNegocioException)
        }
        api.substituir(id, ModeloPlanilha.paraAbas(dados, "t", "v"))
        servico.restaurar(api, id)
        assertEquals(dados, destino.exportar())
    }
}
