package br.fiap.clickbusacessivel.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.fiap.clickbusacessivel.core.design.AccessibilityPrefs
import br.fiap.clickbusacessivel.data.ServiceLocator
import br.fiap.clickbusacessivel.data.mapper.paraModelo
import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.domain.model.Bilhete
import br.fiap.clickbusacessivel.domain.model.Cidade
import br.fiap.clickbusacessivel.domain.model.CotacaoCancelamento
import br.fiap.clickbusacessivel.domain.model.DetalheViagem
import br.fiap.clickbusacessivel.domain.model.Embarque
import br.fiap.clickbusacessivel.domain.model.Periodo
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.domain.model.Usuario
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import br.fiap.clickbusacessivel.voice.EstadoVoz
import br.fiap.clickbusacessivel.voice.ModoVoz
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Estado unico da aplicacao (fonte da verdade para todas as telas).
 *
 * Justificativa: a jornada de compra atravessa varias telas com o MESMO dado sendo construido
 * (busca -> escolha -> assento -> revisao -> compra -> bilhete). Manter esse estado em um unico
 * ViewModel evita sincronizacao entre telas e impede estados inconsistentes. Regras de negocio
 * continuam no backend: aqui so existe orquestracao e apresentacao.
 */
class AppViewModel : ViewModel() {

    private val trips = ServiceLocator.trips
    private val auth = ServiceLocator.auth
    private val bookings = ServiceLocator.bookings
    private val voiceRepo = ServiceLocator.voiceRepo
    val voz = ServiceLocator.voice

    private val moeda = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))

    // ---- sessao ----
    var usuario by mutableStateOf<Usuario?>(null); private set
    var entrando by mutableStateOf(false); private set
    var erroSessao by mutableStateOf<String?>(null); private set

    // ---- busca ----
    var cidades by mutableStateOf<List<Cidade>>(emptyList()); private set
    var origemId by mutableStateOf("cidade-sao-paulo"); private set
    var destinoId by mutableStateOf("cidade-rio-de-janeiro"); private set
    var dataBusca by mutableStateOf(LocalDate.now().toString()); private set
    var passageiros by mutableStateOf(1); private set
    var buscando by mutableStateOf(false); private set
    var erroBusca by mutableStateOf<String?>(null); private set
    var resultados by mutableStateOf<List<ViagemOpcao>>(emptyList()); private set
    var filtroPeriodo by mutableStateOf<Periodo?>(null); private set
    var avisoDados by mutableStateOf(""); private set
    var jaBuscou by mutableStateOf(false); private set

    val resultadosFiltrados: List<ViagemOpcao>
        get() = filtroPeriodo?.let { periodo -> resultados.filter { it.periodo == periodo } } ?: resultados

    // ---- viagem escolhida / reserva ----
    var detalhe by mutableStateOf<DetalheViagem?>(null); private set
    var assentosEscolhidos by mutableStateOf<List<Int>>(emptyList()); private set
    var nomePassageiro by mutableStateOf(""); private set
    var carregandoDetalhe by mutableStateOf(false); private set
    var erroDetalhe by mutableStateOf<String?>(null); private set
    var preparandoReserva by mutableStateOf(false); private set
    var erroReserva by mutableStateOf<String?>(null); private set
    var reserva by mutableStateOf<Reserva?>(null); private set
    var confirmando by mutableStateOf(false); private set
    var erroConfirmacao by mutableStateOf<String?>(null); private set
    var bilhete by mutableStateOf<Bilhete?>(null); private set
    var embarque by mutableStateOf<Embarque?>(null); private set

    // ---- gestao ----
    var minhasViagens by mutableStateOf<List<Reserva>>(emptyList()); private set
    var carregandoViagens by mutableStateOf(false); private set
    var erroViagens by mutableStateOf<String?>(null); private set
    var cotacao by mutableStateOf<CotacaoCancelamento?>(null); private set
    var processandoGestao by mutableStateOf(false); private set
    var mensagemSucesso by mutableStateOf<String?>(null); private set

    // ---- acessibilidade ----
    var prefs by mutableStateOf(AccessibilityPrefs()); private set
    val nomeCidadeOrigem: String get() = cidades.firstOrNull { it.id == origemId }?.rotulo ?: ""
    val nomeCidadeDestino: String get() = cidades.firstOrNull { it.id == destinoId }?.rotulo ?: ""
    val dataFormatada: String
        get() = runCatching {
            LocalDate.parse(dataBusca).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        }.getOrDefault(dataBusca)

    /** Primeira carga: cidades, sessao e voz. Falha de rede e MOSTRADA, nunca silenciada. */
    private fun iniciar() {
        viewModelScope.launch {
            carregandoInicial = true
            erroConexao = null
            try {
                cidades = trips.cidades()
                if (cidades.isNotEmpty() && cidades.none { it.id == origemId }) origemId = cidades.first().id
                if (cidades.size > 1 && cidades.none { it.id == destinoId }) destinoId = cidades[1].id
                usuario = auth.entrar("demo@exemplo.com", "demo12345")
                prepararVoz()
            } catch (erro: ApiException) {
                erroConexao = erro.message
            } finally {
                carregandoInicial = false
            }
        }
    }

    fun tentarNovamente() = iniciar()

    // ---------------- conta ----------------
    fun entrarComo(email: String, senha: String, silencioso: Boolean = false) {
        viewModelScope.launch {
            entrando = true
            erroSessao = null
            try {
                usuario = auth.entrar(email, senha)
            } catch (erro: ApiException) {
                if (!silencioso) erroSessao = erro.message
            } finally {
                entrando = false
            }
        }
    }

    fun sair() {
        auth.sair()
        usuario = null
        minhasViagens = emptyList()
        mensagemSucesso = "Sessão encerrada neste aparelho."
    }

    private suspend fun prepararVoz() {
        if (!auth.temSessao()) return
        runCatching { voiceRepo.criarSessao() }.onSuccess { sessao ->
            ServiceLocator.configurarVoz(sessao)
            if (sessao.simulada && sessao.aviso.isNotBlank()) avisoVoz = sessao.aviso
        }
    }

    var avisoVoz by mutableStateOf(""); private set
    var erroConexao by mutableStateOf<String?>(null); private set
    var carregandoInicial by mutableStateOf(true); private set

    // ---------------- busca ----------------
    private suspend fun carregarCidades() {
        try {
            val lista = trips.cidades()
            cidades = lista
            if (lista.isNotEmpty() && lista.none { it.id == origemId }) origemId = lista.first().id
            if (lista.size > 1 && lista.none { it.id == destinoId }) destinoId = lista[1].id
            erroConexao = null
        } catch (erro: ApiException) {
            erroConexao = erro.message
        }
    }

    fun definirOrigem(id: String) { origemId = id }
    fun definirDestino(id: String) { destinoId = id }
    fun definirData(valor: String) { dataBusca = valor }
    fun definirPassageiros(quantidade: Int) { passageiros = quantidade.coerceIn(1, 10) }
    fun definirFiltroPeriodo(periodo: Periodo?) { filtroPeriodo = periodo }

    fun buscar() {
        viewModelScope.launch {
            buscando = true
            erroBusca = null
            jaBuscou = true
            try {
                val (opcoes, aviso) = trips.buscar(origemId, destinoId, dataBusca, passageiros)
                resultados = opcoes
                avisoDados = aviso
                filtroPeriodo = null
            } catch (erro: ApiException) {
                erroBusca = erro.message
                if (erro.semConexao) erroConexao = erro.message
                resultados = emptyList()
            } finally {
                buscando = false
            }
        }
    }

    // ---------------- viagem e assentos ----------------
    fun abrirViagem(viagemId: String) {
        viewModelScope.launch {
            carregandoDetalhe = true
            erroDetalhe = null
            assentosEscolhidos = emptyList()
            reserva = null
            erroReserva = null
            try {
                detalhe = trips.detalhes(viagemId)
            } catch (erro: ApiException) {
                erroDetalhe = erro.message
            } finally {
                carregandoDetalhe = false
            }
        }
    }

    fun alternarAssento(numero: Int) {
        assentosEscolhidos = if (assentosEscolhidos.contains(numero)) {
            assentosEscolhidos - numero
        } else if (assentosEscolhidos.size >= passageiros) {
            assentosEscolhidos
        } else {
            assentosEscolhidos + numero
        }
    }

    fun definirNomePassageiro(valor: String) { nomePassageiro = valor }

    fun prepararReserva() {
        val viagem = detalhe ?: return
        viewModelScope.launch {
            preparandoReserva = true
            erroReserva = null
            try {
                reserva = bookings.prepararReserva(
                    viagemId = viagem.id,
                    assentos = assentosEscolhidos.sorted(),
                    passageiro = nomePassageiro.trim(),
                    chaveIdempotencia = "android-${viagem.id}-${assentosEscolhidos.sorted().joinToString("-")}"
                )
                mensagemSucesso = null
            } catch (erro: ApiException) {
                erroReserva = erro.message
            } finally {
                preparandoReserva = false
            }
        }
    }

    // ---------------- confirmacao e bilhete ----------------
    fun confirmarCompra(confirmacao: String) {
        val atual = reserva ?: return
        viewModelScope.launch {
            confirmando = true
            erroConfirmacao = null
            try {
                val confirmada = bookings.confirmar(atual.id, confirmacao)
                reserva = confirmada
                carregarBilhete(confirmada.viagemId, confirmada.id)
                mensagemSucesso = "Compra confirmada (simulada). Código ${confirmada.codigo ?: ""}."
            } catch (erro: ApiException) {
                erroConfirmacao = erro.message
                if (erro.exigeConfirmacao) voz.falarResposta(erro.message)
            } finally {
                confirmando = false
            }
        }
    }

    fun carregarBilhete(viagemId: String, reservaId: String) {
        viewModelScope.launch {
            runCatching {
                bilhete = bookings.bilhete(reservaId)
                embarque = trips.embarque(viagemId)
            }.onFailure { erro ->
                erroConfirmacao = (erro as? ApiException)?.message ?: "Não consegui carregar o bilhete."
            }
        }
    }

    fun carregarEmbarque(viagemId: String) {
        viewModelScope.launch {
            runCatching { embarque = trips.embarque(viagemId) }
                .onFailure { erro -> erroViagens = (erro as? ApiException)?.message }
        }
    }

    // ---------------- gestao ----------------
    fun carregarMinhasViagens() {
        viewModelScope.launch {
            carregandoViagens = true
            erroViagens = null
            try {
                minhasViagens = bookings.minhasViagens()
            } catch (erro: ApiException) {
                erroViagens = erro.message
            } finally {
                carregandoViagens = false
            }
        }
    }

    fun carregarCotacao(reservaId: String) {
        viewModelScope.launch {
            processandoGestao = true
            erroViagens = null
            try {
                cotacao = bookings.cotacaoCancelamento(reservaId).paraModelo { moeda.format(it) }
            } catch (erro: ApiException) {
                erroViagens = erro.message
            } finally {
                processandoGestao = false
            }
        }
    }

    fun cancelarViagem(reservaId: String, confirmacao: String) {
        viewModelScope.launch {
            processandoGestao = true
            erroViagens = null
            try {
                val cancelada = bookings.cancelar(reservaId, confirmacao)
                mensagemSucesso = "${cancelada.statusLabel}. ${cancelada.reembolsoLabel ?: ""}"
                cotacao = null
                carregarMinhasViagens()
            } catch (erro: ApiException) {
                erroViagens = erro.message
            } finally {
                processandoGestao = false
            }
        }
    }

    fun remarcarViagem(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String) {
        viewModelScope.launch {
            processandoGestao = true
            erroViagens = null
            try {
                val remarcada = bookings.remarcar(reservaId, novaViagemId, assentos, confirmacao)
                mensagemSucesso = "Viagem remarcada para ${remarcada.partidaLabel}."
                carregarMinhasViagens()
            } catch (erro: ApiException) {
                erroViagens = erro.message
            } finally {
                processandoGestao = false
            }
        }
    }

    fun limparMensagem() { mensagemSucesso = null }

    // ---------------- preferencias ----------------
    fun atualizarPrefs(novas: AccessibilityPrefs) {
        prefs = novas
        if (!novas.speakResponses) voz.parar()
    }

    fun alternarFalarEmVozAlta() {
        val novo = !prefs.speakResponses
        prefs = prefs.copy(speakResponses = novo)
        if (!novo) voz.parar()
    }

    fun alternarTextoGrande() { prefs = prefs.copy(largeText = !prefs.largeText) }
    fun alternarReduzirMovimento() { prefs = prefs.copy(reduceMotion = !prefs.reduceMotion) }
    fun alternarEntradaPorVoz() { prefs = prefs.copy(preferVoiceInput = !prefs.preferVoiceInput) }

    fun salvarPreferenciasNoServidor() {
        viewModelScope.launch {
            runCatching {
                auth.atualizarPreferencias(
                    respostasCurtas = prefs.largeText.not(),
                    falarEmVozAlta = prefs.speakResponses,
                    canal = if (prefs.preferVoiceInput) "voz" else "texto"
                )
            }.onSuccess { mensagemSucesso = "Preferências salvas na sua conta." }
                .onFailure { erro -> erroSessao = (erro as? ApiException)?.message }
        }
    }

    // ---------------- voz ----------------
    fun alternarMicrofone() = voz.alternarEscuta()

    fun modoDeVoz(): ModoVoz? = voz.modo.value

    fun estadoDeVoz(): EstadoVoz = voz.estado.value

    fun falar(texto: String) {
        if (prefs.speakResponses) voz.falarResposta(texto)
    }

    /**
     * Interpreta comandos de texto/fala e dispara as MESMAS acoes dos botoes.
     * No modo local (sem chave) este interpretador substitui a compreensao do modelo; com a chave
     * configurada, o proprio modelo conduz a conversa e chama as ferramentas no servidor.
     */
    fun processarComando(texto: String) {
        val t = normalizar(texto)
        if (t.isBlank()) return
        voz.registrar(texto, doUsuario = true)
        val resposta: String = when {
            t.matches(Regex("^(sim confirmo|confirmo|pode confirmar)$")) -> {
                confirmarCompra("sim, confirmo"); "Confirmando a compra agora."
            }
            t.contains("minhas viagens") || t.contains("meus bilhetes") -> {
                carregarMinhasViagens(); "Buscando suas viagens."
            }
            t.contains("onde eu embarco") || t.contains("qual plataforma") || t.contains("plataforma") -> {
                val id = reserva?.viagemId ?: detalhe?.id
                if (id != null) { carregarEmbarque(id); "Vou verificar o embarque." }
                else "Escolha uma viagem primeiro para eu informar o embarque."
            }
            t.contains("cancelar") || t.contains("cancela") -> {
                val confirmada = minhasViagens.firstOrNull { it.status == "Confirmed" }
                if (confirmada != null) { carregarCotacao(confirmada.id); "Vou mostrar as condições do cancelamento." }
                else "Não encontrei viagem confirmada para cancelar."
            }
            t.contains("ajuda") -> "Posso buscar viagens, escolher assento, comprar, mostrar seu bilhete, dizer onde você embarca e cancelar."
            else -> {
                val trajeto = Regex("de ([a-z ]+?) para ([a-z ]+?)( amanha| hoje|$)")
                    .find(t)
                if (trajeto != null) {
                    val origem = acharCidade(trajeto.groupValues[1])
                    val destino = acharCidade(trajeto.groupValues[2])
                    if (origem != null && destino != null) {
                        origemId = origem.id
                        destinoId = destino.id
                        if (t.contains("amanha")) dataBusca = LocalDate.now().plusDays(1).toString()
                        buscar()
                        "Procurando viagens de ${origem.nome} para ${destino.nome}."
                    } else "Não reconheci as cidades. Diga, por exemplo: de São Paulo para o Rio."
                } else "Não entendi o pedido. Você pode dizer: quero ir de São Paulo para o Rio amanhã."
            }
        }
        voz.registrar(resposta, doUsuario = false)
        falar(resposta)
    }

    private fun acharCidade(nome: String): Cidade? {
        val alvo = normalizar(nome)
        return cidades.firstOrNull {
            normalizar(it.nome) == alvo || normalizar(it.rotulo) == alvo || alvo.contains(normalizar(it.nome))
        }
    }

    private fun normalizar(texto: String): String = java.text.Normalizer
        .normalize(texto.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    init {
        voz.aoTextoRecebido = { texto -> processarComando(texto) }
        iniciar()
    }

    override fun onCleared() {
        voz.encerrar()
        super.onCleared()
    }
}
