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
import br.fiap.clickbusacessivel.local.FiltrosDeBusca
import br.fiap.clickbusacessivel.local.OrdemDaBusca
import br.fiap.clickbusacessivel.local.TrechoDaViagem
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
    var filtros by mutableStateOf(FiltrosDeBusca()); private set
    var dataVolta by mutableStateOf<String?>(null); private set
    var resultadosVolta by mutableStateOf<List<ViagemOpcao>>(emptyList()); private set
    var trecho by mutableStateOf(TrechoDaViagem.IDA); private set
    var avisoDados by mutableStateOf(""); private set
    var jaBuscou by mutableStateOf(false); private set

    /** Ida e volta: a tela mostra um trecho por vez, com os MESMOS filtros. */
    val temVolta: Boolean get() = dataVolta != null
    val resultadosDoTrecho: List<ViagemOpcao>
        get() = if (trecho == TrechoDaViagem.VOLTA) resultadosVolta else resultados
    val resultadosFiltrados: List<ViagemOpcao> get() = filtros.aplicar(resultadosDoTrecho)
    val totalDoTrecho: Int get() = resultadosDoTrecho.size
    val filtrosAtivos: List<String> get() = filtros.ativos

    val dataVoltaFormatada: String
        get() = dataVolta?.let { valor ->
            runCatching { LocalDate.parse(valor).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(valor)
        } ?: ""

    /** Rotulo do trecho em exibicao, usado no seletor Ida/Volta. */
    val rotuloDoTrecho: String
        get() = if (trecho == TrechoDaViagem.VOLTA) "${nomeCidadeDestino} → ${nomeCidadeOrigem}" else "${nomeCidadeOrigem} → ${nomeCidadeDestino}"

    /** Compatibilidade com a primeira versao da tela de resultados. */
    val filtroPeriodo: Periodo?
        get() = filtros.periodo?.let { rotulo -> Periodo.entries.firstOrNull { it.rotulo == rotulo } }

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

    // ---- diagnostico da conversa: mostra exatamente o que o app ouviu e o que respondeu ----
    data class TurnoDeVoz(val ouviu: String, val acao: String, val resposta: String, val erro: Boolean = false)

    var historicoDeVoz by mutableStateOf<List<TurnoDeVoz>>(emptyList()); private set

    private fun registrarTurno(ouviu: String, acao: String, resposta: String, erro: Boolean = false) {
        historicoDeVoz = (historicoDeVoz + TurnoDeVoz(ouviu.take(160), acao, resposta.take(200), erro)).takeLast(12)
    }

    fun limparHistoricoDeVoz() { historicoDeVoz = emptyList() }

    // ---- entendimento da fala por modelo (chave gratuita, guardada no aparelho) ----
    var chaveDoModelo by mutableStateOf(""); private set
    var modeloConfigurado by mutableStateOf(false); private set
    var resultadoDoModelo by mutableStateOf<String?>(null); private set
    var mexendoNoModelo by mutableStateOf(false); private set

    val nomeDoModelo: String get() = if (ServiceLocator.modoLocal) ServiceLocator.modelo.modelo else "servidor"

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
                usarNomeDaConta()
                if (ServiceLocator.modoLocal) {
                    chaveDoModelo = ServiceLocator.modelo.chave
                    modeloConfigurado = ServiceLocator.modelo.emUso
                }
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
                usarNomeDaConta()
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

    /**
     * Prepara a voz: cria a sessao, descobre se o servidor tem transcricao gratuita (Whisper) e
     * liga o caminho de audio do aparelho para o servidor. Sem chave, tudo continua funcionando
     * com a voz do proprio aparelho.
     */
    private suspend fun prepararVoz() {
        if (!auth.temSessao()) return
        runCatching { voiceRepo.criarSessao() }.onSuccess { sessao ->
            val transcricaoNoServidor = runCatching { voiceRepo.status().transcricao }.getOrDefault(false)
            ServiceLocator.configurarVoz(sessao, transcricaoNoServidor)
            voz.aoTranscrever = { audio -> runCatching { voiceRepo.ouvir(audio) }.getOrNull() }
            if (sessao.simulada && sessao.aviso.isNotBlank()) avisoVoz = sessao.aviso
        }
    }

    var avisoVoz by mutableStateOf(""); private set

    /** Contexto do ultimo turno da conversa (memoria curta devolvida pelo servidor). */
    private var contextoVoz: String? = null

    /** Tela que a conversa pediu para abrir; a navegacao consome e limpa. */
    var rotaPedida by mutableStateOf<String?>(null)
        private set

    fun consumirRota() { rotaPedida = null }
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
    // ---- filtros e trecho (usados pela tela manual E pela voz) ----
    fun definirDataVolta(valor: String?) {
        dataVolta = valor?.takeIf { it.isNotBlank() }
        trecho = TrechoDaViagem.IDA
    }
    fun definirTrecho(valor: TrechoDaViagem) { trecho = valor }
    fun definirPeriodo(periodo: Periodo?) { filtros = filtros.copy(periodo = periodo?.rotulo) }
    fun definirFiltroPeriodo(periodo: Periodo?) = definirPeriodo(periodo)
    fun definirClasseDesejada(classe: String?) { filtros = filtros.copy(classe = classe) }
    fun definirOrdemDaBusca(ordem: OrdemDaBusca) { filtros = filtros.copy(ordem = ordem) }
    fun alternarSomenteDireto() { filtros = filtros.copy(somenteDireto = !filtros.somenteDireto) }
    fun limparFiltros() { filtros = FiltrosDeBusca() }
    fun aplicarFiltros(novos: FiltrosDeBusca) { filtros = novos }

    /** Pesquisa manual: usa exatamente a mesma busca e os mesmos resultados da voz. */
    fun pesquisarManual() {
        trecho = TrechoDaViagem.IDA
        buscar()
    }

    fun buscar() {
        viewModelScope.launch {
            buscando = true
            erroBusca = null
            jaBuscou = true
            try {
                val (opcoes, aviso) = trips.buscar(origemId, destinoId, dataBusca, passageiros)
                resultados = opcoes
                resultadosVolta = dataVolta?.let { volta ->
                    runCatching { trips.buscar(destinoId, origemId, volta, passageiros).first }.getOrDefault(emptyList())
                } ?: emptyList()
                avisoDados = aviso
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
    fun abrirViagem(viagemId: String, assentosDaConversa: List<Int>? = null) {
        viewModelScope.launch {
            carregandoDetalhe = true
            erroDetalhe = null
            // so limpa quando troca de viagem: reabrir a mesma viagem nao pode perder o assento escolhido
            if (detalhe?.id != viagemId) assentosEscolhidos = emptyList()
            reserva = null
            erroReserva = null
            try {
                detalhe = trips.detalhes(viagemId)
                if (assentosDaConversa != null) assentosEscolhidos = assentosDaConversa.distinct().sorted()
            } catch (erro: ApiException) {
                erroDetalhe = erro.message
            } finally {
                carregandoDetalhe = false
            }
        }
    }

    /**
     * Compra pedida por voz ("preparar a compra"): monta a reserva com os assentos da conversa e
     * abre a revisao. Tudo em sequencia (viagem -> assentos -> reserva -> tela) para a tela de
     * revisao nunca aparecer antes dos dados.
     */
    fun prepararCompraViaVoz(viagemId: String, assentos: List<Int>) {
        viewModelScope.launch {
            preparandoReserva = true
            erroReserva = null
            try {
                if (detalhe?.id != viagemId) detalhe = trips.detalhes(viagemId)
                val escolhidos = assentos.distinct().sorted().ifEmpty {
                    detalhe?.assentos?.filter { it.disponivel }?.map { it.numero }?.take(passageiros.coerceAtLeast(1)).orEmpty()
                }
                assentosEscolhidos = escolhidos
                reserva = bookings.prepararReserva(
                    viagemId = viagemId,
                    assentos = escolhidos,
                    passageiro = nomePassageiro.trim(),
                    chaveIdempotencia = "voz-$viagemId-${escolhidos.joinToString("-")}"
                )
                mensagemSucesso = null
                rotaPedida = "revisao"
            } catch (erro: ApiException) {
                erroReserva = erro.message
            } finally {
                preparandoReserva = false
            }
        }
    }

    fun alternarAssento(numero: Int) {
        assentosEscolhidos = when {
            assentosEscolhidos.contains(numero) -> assentosEscolhidos - numero
            // cota cheia: troca o mais antigo pelo novo (antes o toque nao fazia nada, parecia erro)
            assentosEscolhidos.size >= passageiros -> (assentosEscolhidos.drop(1) + numero).sorted()
            else -> (assentosEscolhidos + numero).sorted()
        }
    }

    fun definirNomePassageiro(valor: String) { nomePassageiro = valor }

    // ---------------- entendimento por modelo ----------------
    fun definirChaveDoModelo(valor: String) { chaveDoModelo = valor }

    fun alternarUsoDoModelo() {
        if (!ServiceLocator.modoLocal) return
        ServiceLocator.modelo.ligado = !ServiceLocator.modelo.ligado
        modeloConfigurado = ServiceLocator.modelo.emUso
        resultadoDoModelo = if (ServiceLocator.modelo.ligado) "Modelo ligado: entende fala livre."
        else "Modelo desligado: usando apenas as regras locais."
    }

    /** Salva a chave gratuita no aparelho e ja testa o entendimento com uma frase falada de verdade. */
    fun salvarChaveDoModelo() {
        if (!ServiceLocator.modoLocal) return
        ServiceLocator.modelo.chave = chaveDoModelo
        ServiceLocator.modelo.ligado = true
        modeloConfigurado = ServiceLocator.modelo.emUso
        resultadoDoModelo =
            if (modeloConfigurado) "Chave salva neste aparelho. O assistente agora entende fala livre."
            else "Sem chave: o assistente continua pelas regras locais."
    }

    fun removerChaveDoModelo() {
        if (!ServiceLocator.modoLocal) return
        ServiceLocator.modelo.limpar()
        chaveDoModelo = ""
        modeloConfigurado = false
        resultadoDoModelo = "Chave removida. Voltou para as regras locais."
    }

    /** Teste honesto: manda uma frase que as regras NAO entendem e mostra o que o assistente faria. */
    fun testarEntendimento() {
        viewModelScope.launch {
            mexendoNoModelo = true
            resultadoDoModelo = null
            try {
                val fala = "me vê um ônibus pro Rio saindo de SP amanhã cedo"
                val comoEntendeu = (voiceRepo as? br.fiap.clickbusacessivel.data.repository.VoiceLocal)
                    ?.reformularParaTeste(fala, contextoVoz)
                val resposta = voiceRepo.interpretar(fala, contextoVoz)
                contextoVoz = resposta.contexto
                resultadoDoModelo = buildString {
                    if (comoEntendeu != null) append("O modelo entendeu como: \"").append(comoEntendeu).append("\". ")
                    append("Resposta: ").append(resposta.fala.take(160))
                }
            } catch (erro: Exception) {
                resultadoDoModelo = (erro as? ApiException)?.message ?: "Não consegui falar com o modelo agora."
            } finally {
                mexendoNoModelo = false
            }
        }
    }

    /** Sem digitacao: o nome do bilhete vem da conta; se a pessoa quiser, pode alterar na tela. */
    private fun usarNomeDaConta() {
        if (nomePassageiro.isBlank()) nomePassageiro = usuario?.nome?.takeIf { it.isNotBlank() } ?: "Viajante"
    }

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
                mensagemSucesso = "Compra confirmada. Código ${confirmada.codigo ?: ""}."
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
        salvarPreferenciasNoServidor()
    }

    // Toda opcao vale na hora: muda na tela e ja vai para a conta, sem botao de salvar.
    fun alternarTextoGrande() { prefs = prefs.copy(largeText = !prefs.largeText); salvarPreferenciasNoServidor() }
    fun alternarReduzirMovimento() { prefs = prefs.copy(reduceMotion = !prefs.reduceMotion); salvarPreferenciasNoServidor() }
    fun alternarEntradaPorVoz() { prefs = prefs.copy(preferVoiceInput = !prefs.preferVoiceInput); salvarPreferenciasNoServidor() }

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
    /**
     * Um turno da conversa por voz. Quem entende o pedido e executa as ferramentas de verdade e o
     * SERVIDOR (POST /api/voice/interpretar): ele busca, mostra assentos livres, prepara a reserva,
     * pede a confirmacao exata, conclui a compra e devolve bilhete e embarque. Aqui apenas falamos a
     * resposta e aplicamos o que a tela precisa abrir. Funciona sem chave nenhuma.
     */
    fun processarComando(texto: String) {
        val limpo = texto.trim()
        if (limpo.isEmpty()) return
        voz.registrar(limpo, doUsuario = true)
        registrarTurno(limpo, "processando", "…")
        viewModelScope.launch {
            try {
                val resposta = voiceRepo.interpretar(limpo, contextoVoz)
                contextoVoz = resposta.contexto
                voz.registrar(resposta.fala, doUsuario = false)
                falar(resposta.fala)
                aplicarAcaoDaVoz(resposta)
                registrarTurno(limpo, resposta.acao, resposta.fala)
            } catch (erro: Exception) {
                val aviso = (erro as? ApiException)?.message ?: "Não consegui falar com o serviço agora."
                voz.registrar(aviso, doUsuario = false)
                voz.relatarErro(aviso)
                registrarTurno(limpo, "erro", aviso, erro = true)
            }
        }
    }

    /** Reflete na tela o que a conversa pediu: resultados, assentos, bilhete ou lista de viagens. */
    private fun aplicarAcaoDaVoz(resposta: br.fiap.clickbusacessivel.domain.model.RespostaInterpretada) {
        when (resposta.acao) {
            "resultados" -> {
                resposta.origemId?.let { origemId = it }
                resposta.destinoId?.let { destinoId = it }
                resposta.data?.let { dataBusca = it }
                resposta.passageiros?.let { definirPassageiros(it) }
                resposta.dataVolta?.let { definirDataVolta(it) }
                // filtros pedidos por voz: substituem o conjunto inteiro quando vierem marcados
                if (resposta.filtrosAtualizados) {
                    aplicarFiltros(
                        FiltrosDeBusca(
                            periodo = resposta.periodo,
                            classe = resposta.classe,
                            somenteDireto = resposta.somenteDireto == true,
                            ordem = OrdemDaBusca.porRotulo(resposta.ordem) ?: OrdemDaBusca.RECOMENDADA
                        )
                    )
                }
                buscar()
                rotaPedida = "resultados"
            }
            "assentos" -> {
                val viagem = resposta.viagemId ?: return
                abrirViagem(viagem, resposta.assentos)
                rotaPedida = "assentos"
            }
            "bilhete" -> {
                val viagem = resposta.viagemId
                val reserva = resposta.reservaId
                if (viagem != null && reserva != null) {
                    carregarBilhete(viagem, reserva)
                    rotaPedida = "bilhete"
                }
            }
            "revisao" -> {
                val viagem = resposta.viagemId ?: return
                prepararCompraViaVoz(viagem, resposta.assentos)
            }
            "viagens" -> {
                carregarMinhasViagens()
                rotaPedida = "viagens"
            }
        }
    }

    /** Assentos escolhidos falando: a tela de assentos passa a mostrar exatamente esses. */
    fun definirAssentosViaVoz(numeros: List<Int>) {
        assentosEscolhidos = numeros.distinct().sorted()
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
        // Se a escuta falhar (nada reconhecido, permissao, aparelho), isso aparece no diagnostico.
        viewModelScope.launch {
            ServiceLocator.voice.erro.collect { aviso ->
                if (!aviso.isNullOrBlank()) registrarTurno("(não foi possível ouvir)", "microfone", aviso, erro = true)
            }
        }
        // Sessao expirada (ex.: servidor reiniciado): o app entra de novo sozinho, sem incomodar.
        ServiceLocator.api.renovarSessao = {
            runCatching { auth.entrar("demo@exemplo.com", "demo12345"); true }.getOrDefault(false)
        }
        voz.aoTextoRecebido = { texto -> processarComando(texto) }
        iniciar()
    }

    override fun onCleared() {
        voz.encerrar()
        super.onCleared()
    }
}
