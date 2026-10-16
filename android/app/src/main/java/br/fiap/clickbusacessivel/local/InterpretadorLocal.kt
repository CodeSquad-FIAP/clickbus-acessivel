package br.fiap.clickbusacessivel.local

import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.domain.model.RespostaInterpretada
import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.abs

/**
 * Entende a fala em portugues do Brasil por regras e EXECUTA de verdade sobre o motor local:
 * busca, assento, compra, bilhete, embarque, remarcacao e cancelamento. E o que faz a conversa
 * funcionar no aparelho sem servidor, sem chave e sem internet.
 *
 * Fala natural e aceita: "quero fazer a compra de uma passagem de Sao Paulo para o Rio amanha",
 * "quero ir pro Rio saindo de Sao Paulo", "tem onibus de Curitiba pra Floripa?", apelidos (rio, sp,
 * bh, floripa), numero de passageiros ("2 passagens") e datas faladas (hoje, amanha, dia 20, 20/10).
 */
class InterpretadorLocal(private val motor: MotorLocal) {

    private data class Achado(val id: String, val rotulo: String, val nome: String, val posicao: Int)

    private val apelidos = mapOf(
        "rio" to "Rio de Janeiro", "sp" to "São Paulo", "bh" to "Belo Horizonte",
        "floripa" to "Florianópolis", "brasilia" to "Brasília", "poa" to "Porto Alegre"
    )

    private val numerosPorExtenso = mapOf(
        "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3, "quatro" to 4,
        "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10
    )

    fun interpretar(fala: String, contexto: ContextoLocal): RespostaInterpretada {
        val texto = normalizar(fala)
        if (texto.isBlank()) return resposta("Não ouvi nada. Pode repetir?", "nenhuma", contexto, ok = false)

        // 0) resposta curta ("sim", "quero", "pode", "isso") a pergunta "quer que eu prepare a compra?".
        //    Apenas PREPARA: concluir a compra continua exigindo a revisao e a frase exata.
        if (contexto.etapa == "assentos" && contexto.assentos.isNotEmpty() && contexto.viagemId != null &&
            (PoliticaDeConfirmacao.eAmbiguo(texto) ||
                contem(texto, "quero", "pode", "isso", "claro", "por favor", "vamos", "beleza", "manda", "bora"))) {
            return prepararCompra(contexto)
        }

        // resposta curta numa etapa sensivel: explica a frase exata em vez de dizer "nao entendi"
        val etapaSensivel = contexto.reservaId != null && (contexto.etapa == "cancelamento" || contexto.etapa == "remarcacao")
        if (etapaSensivel && !PoliticaDeConfirmacao.eConfirmacaoExplicita(texto) &&
            (PoliticaDeConfirmacao.eAmbiguo(texto) ||
                contem(texto, "pode", "quero", "isso", "claro", "por favor", "manda", "beleza", "blz", "ok"))) {
            val operacao = if (contexto.etapa == "cancelamento") "cancelar a viagem" else "concluir a remarcação"
            return resposta(
                "Entendi, mas para $operacao eu preciso que você diga: sim, confirmo.",
                "nenhuma", contexto, ok = false
            )
        }

        // resposta curta com NUMERO na etapa de assento ("Eu quero 22.") — o assistente acabou de perguntar
        if (contexto.etapa == "assentos" && contexto.viagemId != null &&
            !contem(texto, "passageiro", "passagem", "passagens", "pessoas")) {
            val numeroSolto = Regex("(?:^|\\s)(\\d{1,2})(?:\\s|$)").find(texto)?.groupValues?.get(1)?.toIntOrNull()
            if (numeroSolto != null && numeroSolto in 1..44 &&
                (texto.trim().matches(Regex("\\d{1,2}")) ||
                    contem(texto, "quero", "pode", "assento", "no ", "numero", "coloca", "bota"))) {
                return escolherAssentos(contexto, listOf(numeroSolto))
            }
        }

        // 1) confirmacao (compra, cancelamento ou remarcacao) — sempre pela frase exata
        if (PoliticaDeConfirmacao.eConfirmacaoExplicita(texto) && contexto.reservaId != null) {
            return when (contexto.etapa) {
                "cancelamento" -> cancelarConfirmado(contexto)
                "remarcacao" -> remarcarConfirmado(contexto)
                // compra so conclui DEPOIS de mostrar o resumo (etapa "confirmacao"): a revisao e obrigatoria
                "confirmacao" -> confirmarCompra(contexto)
                else -> pedirRevisaoAntesDeComprar(contexto)
            }
        }

        // 2) assuntos independentes
        if (contem(texto, "minhas viagens", "meus bilhetes", "minhas passagens", "meus pedidos", "minhas compras"))
            return minhasViagens(contexto)
        if (contem(texto, "onde eu embarco", "qual plataforma", "qual portao", "informacao de embarque", "que horas o embarque"))
            return embarque(contexto)
        if (contem(texto, "meu bilhete", "mostra o bilhete", "mostrar bilhete", "codigo do bilhete", "quero meu codigo",
                "ver bilhete", "bilhete e embarque", "abrir o bilhete"))
            return bilhete(contexto)
        // coisas que a pessoa lê na tela e fala em voz alta
        if (contem(texto, "escolher esta viagem", "escolher essa viagem", "quero essa viagem") && contexto.origemId != null)
            return escolherViagem(texto, contexto, listar = true)
                ?: resposta("Não encontrei opções para esse dia.", "nenhuma", contexto, ok = false)
        if (contem(texto, "pesquisar passagens", "pesquisar viagens", "buscar passagens", "fazer a busca")) {
            val origem = cidadesPorId[contexto.origemId]?.nome
            val destino = cidadesPorId[contexto.destinoId]?.nome
            if (origem != null && destino != null)
                return buscar("de $origem para $destino", contexto)
                    ?: resposta("Não encontrei opções para esse dia.", "nenhuma", contexto, ok = false)
        }
        // cancelar e remarcar por RADICAL: cobre cancelar/cancela/cancele/cancelamento, desistir/desisti,
        // remarcar/remarca/remarquei, mudar/muda/mude, trocar/troca/troque, adiar, antecipar...
        if (contem(texto, "cancel", "desist", "desmarc", "arrependi", "estorno", "devolve o dinheiro",
                "quero meu dinheiro", "nao quero mais essa viagem", "nao vou mais"))
            return iniciarCancelamento(contexto)
        val temCompra = motor.minhas().any { it.status == "Confirmed" }
        if (contem(texto, "remarc", "mudar", "muda ", "mude ", "trocar", "troca ", "troque", "adiar", "adia ",
                "antecipar", "antecipa", "passar", "dia seguinte", "proximo dia") ||
            (temCompra && contem(texto, "outro horario", "outra data", "outro dia", "mais tarde", "mais cedo")))
            return iniciarRemarcacao(texto, contexto)
        if (contem(texto, "ajuda", "o que voce faz", "como funciona"))
            return resposta(
                "Posso buscar viagens, mostrar horários, preços e assentos livres, reservar, comprar, mostrar seu bilhete, " +
                    "dizer onde você embarca, remarcar e cancelar. Por exemplo: de São Paulo para o Rio amanhã.",
                "nenhuma", contexto
            )

        // 3) refinamentos da busca aberta: filtros, ordenacao e data de volta
        refinar(texto, contexto)?.let { return it }

        // 4) comprar a viagem JA escolhida (se ainda nao ha viagem, "quero comprar ... de X para Y"
        //    e uma busca: a frase abaixo continua para o passo de busca)
        // Radicais em vez de conjugacoes: "prepara" cobre preparar / prepara / prepare / preparo.
        // Isso e o que faz entender o jeito de falar de cada pessoa.
        if (contexto.viagemId != null && contem(texto,
                "prepar", "compra", "comprar", "fech", "bora", "reserv", "iniciar a compra",
                "seguir para a compra", "ir para a compra", "quero essa", "quero esse", "essa mesmo",
                "vamos nessa", "revisar e continuar", "revisar compra", "continuar a compra",
                "pode continuar", "finaliz"))
            return prepararCompra(contexto)

        // 4) assento: numero junto da palavra "assento" NUNCA e horario nem escolha de viagem
        val numeros = numerosDeAssento(texto)
        if (falaDeAssento(texto)) {
            val validos = numeros.filter { it in 1..44 }
            val impossiveis = numeros.filter { it > 44 }
            if (impossiveis.isNotEmpty()) {
                val provavel = impossiveis.first() % 100
                return resposta(
                    "Não existe assento ${impossiveis.first()} — este ônibus vai até 44. " +
                        if (provavel in 1..44) "Você quis dizer o assento $provavel?" else "Qual assento você quer?",
                    if (contexto.viagemId == null) "resultados" else "assentos",
                    contexto, ok = false
                )
            }
            val guardados = if (validos.isNotEmpty()) validos else contexto.assentos
            if (contexto.viagemId == null) {
                // ainda nao escolheu a viagem: guarda o assento e pede a escolha
                val listadas = escolherViagem(texto, contexto, listar = true)
                val opcoes = listadas?.fala?.substringAfter("tela: ")?.substringBefore(" Qual delas") ?: ""
                return resposta(
                    buildString {
                        if (guardados.isNotEmpty()) append("Anotei o assento ${guardados.joinToString(", ")}. ")
                        append("Antes eu preciso que você escolha a viagem. ")
                        if (opcoes.isNotBlank()) append("Estão na tela: $opcoes. ")
                        append("Diga qual delas — por exemplo: quero a primeira.")
                    },
                    "resultados", contexto.copy(assentos = guardados)
                )
            }
            return if (validos.isNotEmpty()) escolherAssentos(contexto, validos) else mostrarAssentos(contexto)
        }

        // 5) escolha entre as opcoes ja encontradas
        if (contexto.origemId != null && contexto.destinoId != null &&
            (pareceEscolha(texto) || falaDeEmpresa(texto, contexto))) {
            val escolhida = escolherViagem(texto, contexto, listar = false)
            if (escolhida != null) return escolhida
            // pediu para escolher mas nao disse qual: le as opcoes que estao na tela
            escolherViagem(texto, contexto, listar = true)?.let { return it }
        }

        // 6) busca
        val busca = buscar(texto, contexto)
        if (busca != null) return busca

        // 7) mais opcoes
        if (contem(texto, "mais opcoes", "mais horarios", "outros horarios", "tem outro") && contexto.origemId != null) {
            val lista = escolherViagem(texto, contexto, listar = true)
            if (lista != null) return lista
        }

        return resposta("Não entendi o pedido. Você pode dizer: quero ir de São Paulo para o Rio amanhã.", "nenhuma", contexto, ok = false)
    }

    // ---------------------------------------------------------------- intencoes

    private fun buscar(texto: String, contexto: ContextoLocal): RespostaInterpretada? {
        val (origem, destino) = acharTrajeto(texto, contexto) ?: return null
        val data = acharData(texto) ?: LocalDate.now()
        val passageiros = acharPassageiros(texto) ?: contexto.passageiros.coerceAtLeast(1)
        val novo = contexto.copy(
            origemId = origem.id, destinoId = destino.id,
            data = data.toString(), passageiros = passageiros, viagemId = null, etapa = "busca"
        )

        val opcoes = motor.buscar(origem.id, destino.id, data, passageiros)
        if (opcoes.isEmpty())
            return resposta(
                "Para ${rotulo(origem)} a ${if (passageiros > 1) "$passageiros passageiros" else "1 passageiro"} em ${diaFalado(data)} eu não encontrei horários. Quer tentar outra data?",
                "nenhuma", novo, ok = false
            )

        val primeira = opcoes.minByOrNull { it.partida }!!
        val maisBarata = opcoes.minByOrNull { it.preco }!!
        val maisConfortavel = opcoes.maxByOrNull { conforto(it.classe) }!!
        val fala = buildString {
            append("Achei ${opcoes.size} opções de ${rotulo(origem)} para ${rotulo(destino)} ${diaFalado(data)}. ")
            append("A primeira sai ${primeira.partida}, ${primeira.viaacao}, classe ${primeira.classe}, ${primeira.precoLabel}, com ${primeira.assentosLivres} assentos livres. ")
            if (maisConfortavel.id != maisBarata.id)
                append("A mais barata é ${maisBarata.partida}, ${maisBarata.precoLabel}; a mais confortável é ${maisConfortavel.partida}, classe ${maisConfortavel.classe}, ${maisConfortavel.precoLabel}. ")
            append("Qual você quer?")
        }
        return resposta(fala, "resultados", novo)
    }

    /**
     * Filtros pedidos por voz: "a mais barata", "só direto", "pela manhã", "só leito", "limpar filtros"
     * e "volta no dia 20". O refinamento entra na MESMA busca da tela manual e os resultados exibidos
     * passam a ser estes — sem recomeçar nada.
     */
    private fun refinar(texto: String, contexto: ContextoLocal): RespostaInterpretada? {
        val atuais = lerFiltros(contexto.filtros)

        val limpar = contem(texto, "limpar filtro", "limpar os filtros", "sem filtro", "sem filtros",
            "mostrar tudo", "mostra tudo", "todas as opcoes", "todas as viagens", "tira os filtros")
        val ordem = when {
            contem(texto, "mais barata", "mais barato", "menor preco", "menor valor") -> "Mais barata"
            contem(texto, "mais cedo", "primeira saida", "primeiro horario", "mais rapida", "mais rapido") -> "Mais cedo"
            else -> null
        }
        val periodo = when {
            contem(texto, "pela manha", "de manha", "na parte da manha", "so de manha") -> "Manhã"
            contem(texto, "a tarde", "de tarde", "na parte da tarde", "so a tarde") -> "Tarde"
            contem(texto, "a noite", "de noite", "na parte da noite", "so a noite") -> "Noite"
            else -> null
        }
        val direto = if (contem(texto, "direto", "diretas", "sem parada", "sem paradas", "sem escala",
                "sem escalas", "sem baldeacao", "que va direto")) true else null
        val classe = listOf("Cama", "Leito", "Semi-leito", "Executivo", "Convencional").firstOrNull { c ->
            val n = normalizar(c)
            contem(texto, "so $n", "somente $n", "apenas $n", "filtra $n", "so o $n", "so a $n", "so os $n", "so as $n")
        }
        val volta = dataDaVolta(texto)
        val pedeIdaEVolta = texto.contains("volta")
        // "escolhe a mais barata" / "pega a segunda" e uma ESCOLHA, nao um filtro
        if (contem(texto, "escolh", "selecion", "peg", "fica com", "quero a viagem", "quero a opcao"))
            return null

        if (!limpar && ordem == null && periodo == null && direto == null && classe == null && volta == null && !pedeIdaEVolta)
            return null

        val origemId = contexto.origemId ?: return null
        val destinoId = contexto.destinoId ?: return null
        val data = runCatching { LocalDate.parse(contexto.data) }.getOrElse { LocalDate.now() }
        val passageiros = contexto.passageiros.coerceAtLeast(1)
        val base = motor.buscar(origemId, destinoId, data, passageiros)

        val novos = when {
            limpar -> FiltrosDeBusca()
            else -> atuais.com(ordem = ordem, periodo = periodo, classe = classe, somenteDireto = direto)
        }
        val lista = novos.aplicar(base)

        val novoContexto = contexto.copy(
            filtros = novos.serializar(),
            dataVolta = volta?.toString() ?: contexto.dataVolta,
            etapa = "busca"
        )

        // ida e volta sem data de volta: pergunta o dia
        if (pedeIdaEVolta && volta == null && contexto.dataVolta == null) {
            return resposta(
                "Certo, ida e volta. Qual dia você quer para a volta?",
                "resultados", novoContexto
            )
        }

        val comoEsta = if (novos.vazio) "sem filtros" else "com ${novos.ativos.joinToString(", ").lowercase()}"
        if (lista.isEmpty()) {
            return resposta(
                "Com esses filtros não sobrou nenhuma opção nesse dia. Posso limpar os filtros ou trocar a data — qual você prefere?",
                "resultados", novoContexto, ok = false, filtrosMudaram = true
            )
        }

        val melhor = when (novos.ordem) {
            OrdemDaBusca.MAIS_BARATA -> lista.first()
            OrdemDaBusca.MAIS_CEDO -> lista.first()
            OrdemDaBusca.RECOMENDADA -> lista.minByOrNull { it.preco } ?: lista.first()
        }
        val fala = buildString {
            when {
                limpar -> append("Filtros limpos. ")
                direto == true && ordem == null && periodo == null && classe == null -> append("Mostrando só as viagens diretas. ")
                ordem != null -> append("Ordenado por ${novos.ordem.rotulo.lowercase()}. ")
                periodo != null -> append("Mostrando as partidas da ${periodo.lowercase()}. ")
                classe != null -> append("Mostrando só ${classe.lowercase()}. ")
                else -> append("Atualizei os filtros. ")
            }
            if (volta != null) append("Anotei a volta para ${diaFalado(volta)}. Você alterna entre Ida e Volta na tela. ")
            append("São ${lista.size} ${if (lista.size > 1) "opções" else "opção"} $comoEsta nesse dia. ")
            append("A melhor agora sai ${melhor.partida}, ${melhor.viaacao}, ${melhor.classe}, ${melhor.paradasLabel}, ${melhor.precoLabel}. ")
            append("Já está na tela.")
        }
        return resposta(fala, "resultados", novoContexto, filtrosMudaram = true)
    }

    /**
     * Data da volta: qualquer mencao a "volta" liga a ida e volta, e o dia e a data falada na frase
     * ("e a volta no dia 25/10", "volta amanha"). Sem data, a conversa pergunta o dia.
     */
    private fun dataDaVolta(texto: String): LocalDate? {
        if (!texto.contains("volta")) return null
        // "ida e volta" sem dia nenhum: o dia vem no proximo turno
        val semDia = contem(texto, "ida e volta", "ida e a volta") &&
            !contem(texto, "volta no", "volta dia", "volta em", "volta para", "volta amanha", "volta hoje") &&
            !Regex("volta\\s+\\d").containsMatchIn(texto) &&
            !Regex("\\d{1,2}\\s*/\\s*\\d{1,2}").containsMatchIn(texto)
        if (semDia) return null
        return acharData(texto)
    }

    private fun escolherViagem(texto: String, contexto: ContextoLocal, listar: Boolean): RespostaInterpretada? {
        val origemId = contexto.origemId ?: return null
        val destinoId = contexto.destinoId ?: return null
        val data = LocalDate.parse(contexto.data ?: LocalDate.now().toString())
        // a MESMA lista que esta na tela: mesmos filtros e mesma ordenacao
        val opcoes = lerFiltros(contexto.filtros).aplicar(
            motor.buscar(origemId, destinoId, data, contexto.passageiros.coerceAtLeast(1))
        )
        if (opcoes.isEmpty()) return resposta("Não encontrei opções para esse dia.", "nenhuma", contexto, ok = false)

        if (listar) {
            val lista = opcoes.take(6).joinToString("; ") { "${it.partida} ${it.viaacao} ${it.classe} ${it.precoLabel}" }
            return resposta("Essas são as ${opcoes.size} opções na tela: $lista. Qual delas você quer?", "resultados", contexto)
        }

        val escolhida = acharOpcao(texto, opcoes) ?: return null
        val novo = contexto.copy(viagemId = escolhida.id, etapa = "assentos")
        val detalhes = motor.detalhes(escolhida.id)

        // ja havia um assento pedido antes de escolher a viagem? aplica agora
        if (contexto.assentos.isNotEmpty()) {
            return escolherAssentos(novo, contexto.assentos)
        }
        val livres = detalhes?.assentos?.filter { it.disponivel }?.map { it.numero }.orEmpty()
        val ocupados = detalhes?.assentos?.count { !it.disponivel } ?: 0
        return resposta(
            "Viagem das ${escolhida.partida}, ${escolhida.viaacao}, classe ${escolhida.classe}, ${escolhida.paradasLabel}, ${escolhida.precoLabel}. " +
                "Tem ${livres.size} assentos livres: ${listar(livres)}. " +
                "Ocupados são $ocupados. Qual assento você quer?",
            "assentos", novo
        )
    }

    private fun mostrarAssentos(contexto: ContextoLocal): RespostaInterpretada {
        val viagemId = contexto.viagemId
            ?: return resposta("Primeiro me diga o trajeto e escolha uma viagem, que eu mostro os assentos livres.", "nenhuma", contexto, ok = false)
        val detalhes = motor.detalhes(viagemId)
            ?: return resposta("Não encontrei essa viagem.", "nenhuma", contexto, ok = false)
        val livres = detalhes.assentos.filter { it.disponivel }.map { it.numero }
        val ocupados = detalhes.assentos.count { !it.disponivel }
        return resposta(
            "Tem ${livres.size} assentos livres nesta viagem: ${listar(livres)}. " +
                "Ocupados são $ocupados. Qual assento você quer?",
            "assentos", contexto
        )
    }

    private fun escolherAssentos(contexto: ContextoLocal, numeros: List<Int>): RespostaInterpretada {
        val viagemId = contexto.viagemId!!
        val detalhes = motor.detalhes(viagemId) ?: return resposta("Não encontrei essa viagem.", "nenhuma", contexto, ok = false)
        val livres = detalhes.assentos.filter { it.disponivel }.map { it.numero }

        val aceitos = numeros.filter { it in livres }
        val recusados = numeros.filterNot { it in livres }
        val novo = contexto.copy(assentos = if (aceitos.isNotEmpty()) aceitos.sorted() else contexto.assentos, etapa = "assentos")

        if (aceitos.isEmpty()) {
            val sugestao = livres.filter { n -> recusados.any { r -> abs(n - r) <= 2 } }.take(4).ifEmpty { livres.take(4) }
            val quais = recusados.joinToString(" e ") { "%02d".format(it) }
            return resposta(
                "O assento $quais já está ocupado. Perto dali estão livres ${sugestao.joinToString(", ")}. Qual você prefere?",
                "assentos", novo, ok = false
            )
        }

        val total = detalhes.preco * aceitos.size
        return resposta(
            "Assento ${aceitos.joinToString(", ")} guardado para você. Total ${FormatoLocal.dinheiro(total)}. Quer que eu prepare a compra?",
            "assentos", novo
        )
    }

    private fun prepararCompra(contexto: ContextoLocal): RespostaInterpretada {
        val viagemId = contexto.viagemId
            ?: return resposta("Ainda não escolhemos a viagem. Diga o trajeto e a data, que eu busco as opções.", "nenhuma", contexto, ok = false)
        val detalhes = motor.detalhes(viagemId)
            ?: return resposta("Não encontrei essa viagem.", "nenhuma", contexto, ok = false)

        val assentos = contexto.assentos.toMutableList()
        if (assentos.size < contexto.passageiros.coerceAtLeast(1)) {
            assentos += detalhes.assentos.filter { it.disponivel }.map { it.numero }
                .filterNot { it in assentos }
                .take(contexto.passageiros.coerceAtLeast(1) - assentos.size)
        }

        // essa viagem ja foi comprada (mesmo assento)? entao nao ha nada para revisar: e o bilhete
        val jaComprada = motor.minhas().firstOrNull { reserva ->
            reserva.viagemId == viagemId && reserva.status == "Confirmed" &&
                (assentos.isEmpty() || reserva.assentos.any { it in assentos })
        }
        if (jaComprada != null) {
            return resposta(
                "Essa viagem já está comprada: ${jaComprada.origem} para ${jaComprada.destino}, assento " +
                    "${jaComprada.assentos.joinToString(", ")}, código ${jaComprada.codigo}. Aqui está o bilhete.",
                "bilhete", contexto.copy(reservaId = jaComprada.id, viagemId = viagemId, etapa = "comprado")
            )
        }

        return try {
            val rascunho = motor.criarRascunho(viagemId, assentos, "Viajante")
            val novo = contexto.copy(reservaId = rascunho.id, assentos = assentos.sorted(), etapa = "confirmacao")
            resposta(
                "Resumo: ${rascunho.origem} para ${rascunho.destino}, ${rascunho.partidaLabel}, assento " +
                    "${assentos.joinToString(", ")}, total ${rascunho.precoLabel}. Para concluir, diga: sim, confirmo.",
                "revisao", novo
            )
        } catch (erro: ApiException) {
            resposta(erro.message ?: "Não consegui preparar a compra.", "nenhuma", contexto, ok = false)
        }
    }

    /** A pessoa tentou confirmar sem ver o resumo: mostra o resumo e pede a confirmacao de novo. */
    private fun pedirRevisaoAntesDeComprar(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId ?: return resposta("Não tenho uma compra aberta para confirmar.", "nenhuma", contexto, ok = false)
        val resumo = motor.minhas().firstOrNull { it.id == reservaId }
            ?: return resposta("Não encontrei essa reserva.", "nenhuma", contexto, ok = false)
        return resposta(
            "Antes de comprar, revise: ${resumo.origem} para ${resumo.destino}, ${resumo.partidaLabel}, " +
                "assento ${resumo.assentos.joinToString(", ")}, total ${resumo.precoLabel}. " +
                "Se estiver certo, diga: sim, confirmo.",
            "revisao", contexto.copy(etapa = "confirmacao"), ok = false
        )
    }

    private fun confirmarCompra(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId ?: return resposta("Não tenho uma compra aberta para confirmar.", "nenhuma", contexto, ok = false)
        return try {
            val confirmada = motor.confirmar(reservaId, "sim, confirmo")
            val bilhete = motor.bilhete(reservaId)
            val embarque = motor.embarque(confirmada.viagemId)
            val fala = buildString {
                append("Compra confirmada. ")
                bilhete?.let { append("Seu código é ${soletrar(it.codigo)}. ") }
                embarque?.let { append("O embarque é na ${it.plataforma}, ${it.portao}, começando às ${it.inicioEmbarque.substringAfter("às ")}. ") }
                append("Leve um documento com foto.")
            }
            resposta(fala, "bilhete", contexto.copy(etapa = "comprado", viagemId = confirmada.viagemId))
        } catch (erro: ApiException) {
            resposta(erro.message ?: "Não consegui confirmar agora.", "nenhuma", contexto, ok = false)
        }
    }

    private fun iniciarCancelamento(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId ?: motor.minhas().firstOrNull { it.status == "Confirmed" }?.id
            ?: return resposta("Não encontrei nenhuma viagem confirmada para cancelar.", "nenhuma", contexto, ok = false)
        val cotacao = runCatching { motor.cotacao(reservaId) }.getOrNull()
            ?: return resposta("Não encontrei essa reserva.", "nenhuma", contexto, ok = false)
        return resposta(
            "Certo. Para cancelar a viagem (taxa de ${cotacao.taxaLabel}, reembolso de ${cotacao.reembolsoLabel}) " +
                "eu preciso de um \"sim, confirmo\". Pode confirmar?",
            "nenhuma", contexto.copy(reservaId = reservaId, etapa = "cancelamento"), ok = false
        )
    }

    private fun cancelarConfirmado(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId!!
        return try {
            val cancelada = motor.cancelar(reservaId, "sim, confirmo")
            resposta(
                "Cancelamento feito." + (cancelada.reembolsoLabel?.let { " $it." } ?: "") +
                    " O valor volta pelo mesmo meio de pagamento.",
                "viagens", contexto.copy(etapa = "cancelado", viagemId = null, assentos = emptyList(), reservaId = null)
            )
        } catch (erro: ApiException) {
            resposta(erro.message ?: "Não consegui cancelar agora.", "nenhuma", contexto, ok = false)
        }
    }

    private fun iniciarRemarcacao(texto: String, contexto: ContextoLocal): RespostaInterpretada {
        val viagemId = contexto.viagemId
            ?: return resposta("Me diga antes qual viagem você quer mudar.", "nenhuma", contexto, ok = false)
        val dados = motor.dadosDaViagem(viagemId)
            ?: return resposta("Não encontrei essa viagem.", "nenhuma", contexto, ok = false)
        val reserva = contexto.reservaId ?: motor.minhas().firstOrNull { it.viagemId == viagemId && it.status == "Confirmed" }?.id

        // outro dia falado ("remarcar para amanhã", "mudar para dia 20") ou o mesmo dia
        val novoDia = if (contem(texto, "dia seguinte", "dia depois", "proximo dia", "outro dia"))
            dados.data.plusDays(1) else acharData(texto)
        val opcoes = motor.buscar(dados.origemId, dados.destinoId, novoDia ?: dados.data, 1)
        val horario = acharHora(texto)
        val nova = when {
            horario != null -> opcoes.firstOrNull { it.partida == "%02d:%02d".format(horario.first, horario.second) }
                ?: opcoes.firstOrNull { it.partida.startsWith("%02d:".format(horario.first)) }
            contem(texto, "mais tarde", "depois") -> opcoes.firstOrNull { it.partida > dados.partida }
            contem(texto, "mais cedo", "antes") -> opcoes.lastOrNull { it.partida < dados.partida }
            novoDia != null -> opcoes.firstOrNull()
            else -> null
        }
        if (nova == null)
            return resposta(
                "Para remarcar, me diga o novo horário ou o novo dia. " +
                    (if (novoDia != null) "Em ${diaFalado(novoDia)} eu tenho: " else "Hoje eu tenho: ") +
                    opcoes.take(6).joinToString("; ") { "${it.partida} ${it.viaacao} ${it.precoLabel}" },
                "resultados", contexto
            )

        val detalhesNova = motor.detalhes(nova.id) ?: return resposta("Não encontrei essa viagem.", "nenhuma", contexto, ok = false)
        val livre = detalhesNova.assentos.firstOrNull { it.disponivel }?.numero
            ?: return resposta("A nova viagem está sem assento livre.", "nenhuma", contexto, ok = false)
        val reservaId = reserva ?: return resposta("Não encontrei a reserva dessa viagem para remarcar.", "nenhuma", contexto, ok = false)

        val diferenca = nova.preco - dados.preco
        val dinheiro = when {
            diferenca > 0 -> "custo adicional de ${FormatoLocal.dinheiro(diferenca)}"
            diferenca < 0 -> "crédito de ${FormatoLocal.dinheiro(abs(diferenca))}"
            else -> "sem diferença de preço"
        }
        return resposta(
            "Trocar para ${nova.partida}, ${nova.viaacao}, classe ${nova.classe}, assento $livre: $dinheiro. " +
                "Diga \"sim, confirmo\" para eu concluir.",
            "assentos", contexto.copy(reservaId = reservaId, viagemId = nova.id, assentos = listOf(livre), etapa = "remarcacao"), ok = false
        )
    }

    private fun remarcarConfirmado(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId ?: return resposta("Não tenho uma remarcação aberta.", "nenhuma", contexto, ok = false)
        val viagemId = contexto.viagemId ?: return resposta("Não tenho a nova viagem definida.", "nenhuma", contexto, ok = false)
        return try {
            val remarcada = motor.remarcar(reservaId, viagemId, contexto.assentos, "sim, confirmo")
            resposta("Remarcado. ${remarcada.partidaLabel}, assento ${remarcada.assentos.joinToString(", ")}. ${remarcada.proximoPasso}",
                "bilhete", contexto.copy(etapa = "comprado", viagemId = remarcada.viagemId))
        } catch (erro: ApiException) {
            resposta(erro.message ?: "Não consegui remarcar agora.", "nenhuma", contexto, ok = false)
        }
    }

    private fun minhasViagens(contexto: ContextoLocal): RespostaInterpretada {
        val minhas = motor.minhas()
        if (minhas.isEmpty()) return resposta("Você ainda não tem viagens compradas. Quer que eu busque uma?", "viagens", contexto)
        val primeira = minhas.first()
        return resposta(
            "Você tem ${minhas.size} viagem${if (minhas.size > 1) "s" else ""}. A primeira é ${primeira.origem} para ${primeira.destino}, " +
                "${primeira.partidaLabel}, ${primeira.statusLabel}. Quer o bilhete ou o embarque?",
            "viagens", contexto.copy(reservaId = primeira.id, viagemId = primeira.viagemId)
        )
    }

    private fun bilhete(contexto: ContextoLocal): RespostaInterpretada {
        val reservaId = contexto.reservaId ?: motor.minhas().firstOrNull()?.id
            ?: return resposta("Você ainda não tem bilhete. Quer que eu busque uma viagem?", "nenhuma", contexto, ok = false)
        val bilhete = motor.bilhete(reservaId)
            ?: return resposta("Esse bilhete ainda não existe (a compra não foi concluída).", "nenhuma", contexto, ok = false)
        return resposta(
            "Seu bilhete é ${bilhete.trajeto}, assento ${bilhete.assentos.joinToString(", ")}. O código é ${soletrar(bilhete.codigo)}. ${bilhete.dicaEmbarque}",
            "bilhete", contexto.copy(reservaId = reservaId)
        )
    }

    private fun embarque(contexto: ContextoLocal): RespostaInterpretada {
        val viagemId = contexto.viagemId ?: motor.minhas().firstOrNull()?.viagemId
            ?: return resposta("Ainda não tenho uma viagem sua para informar o embarque.", "nenhuma", contexto, ok = false)
        val embarque = motor.embarque(viagemId)
            ?: return resposta("Não encontrei informação de embarque para essa viagem.", "nenhuma", contexto, ok = false)
        return resposta(
            "${embarque.situacao}. ${embarque.plataforma}, ${embarque.portao}, a partir das ${embarque.inicioEmbarque.substringAfter("às ")}.",
            "bilhete", contexto.copy(viagemId = viagemId)
        )
    }

    // ---------------------------------------------------------------- leitura do texto

    private fun acharTrajeto(texto: String, contexto: ContextoLocal): Pair<Achado, Achado>? {
        val achados = acharCidades(texto)
        var origemMarcada: Achado? = null
        var destinoMarcado: Achado? = null
        for (achado in achados) {
            val antes = texto.substring(maxOf(0, achado.posicao - 24), achado.posicao).trimEnd()
            if (origemMarcada == null && Regex("(saindo de|partindo de|sair de|de)(\\s+(o|a|os|as))?$").containsMatchIn(antes))
                origemMarcada = achado
            if (destinoMarcado == null && Regex("(para|ate|pra|pro)(\\s+(o|a|os|as))?$").containsMatchIn(antes))
                destinoMarcado = achado
        }
        if (origemMarcada != null && destinoMarcado != null && origemMarcada.id != destinoMarcado.id)
            return origemMarcada to destinoMarcado

        if (achados.size >= 2) return achados[0] to achados[1]
        if (achados.size == 1) {
            val unica = achados[0]
            val origemAnterior = contexto.origemId?.let { id -> cidadesPorId[id] }?.let { comoAchado(it) }
            val destinoAnterior = contexto.destinoId?.let { id -> cidadesPorId[id] }?.let { comoAchado(it) }
            if (origemAnterior != null && origemAnterior.id != unica.id && contem(texto, "para", "ate", "pra", "pro", "destino"))
                return origemAnterior to unica
            if (contem(texto, "saindo de", "partindo de", "sair de", "de ") && destinoAnterior != null)
                return unica to destinoAnterior
            if (origemAnterior != null && origemAnterior.id != unica.id) return origemAnterior to unica
        }
        return null
    }

    private fun acharCidades(texto: String): List<Achado> {
        val achados = ArrayList<Achado>()
        for (cidade in cidadesPorId.values) {
            val nome = normalizar(cidade.rotulo.substringBefore("/"))
            val posicao = texto.indexOf(nome).takeIf { it >= 0 } ?: posicaoDaPalavra(texto, nome) ?: continue
            achados.add(Achado(cidade.id, cidade.rotulo, cidade.nome, posicao))
        }
        for ((apelido, nomeCompleto) in apelidos) {
            val posicao = posicaoDaPalavra(texto, apelido) ?: continue
            val cidade = cidadesPorId[apelidos.getValue(apelido)]
                ?: cidadesPorId.values.firstOrNull { it.nome == nomeCompleto }
            if (cidade != null) achados.add(Achado(cidade.id, cidade.rotulo, cidade.nome, posicao))
        }
        return achados.distinctBy { it.id }
            .sortedWith(compareBy({ it.posicao }, { -popularidade(it.nome) }))
    }

    private fun posicaoDaPalavra(texto: String, termo: String): Int? {
        if (termo.isBlank()) return null
        val palavras = texto.split(" ").filter { it.isNotBlank() }
        var inicio = 0
        for (palavra in palavras) {
            if (palavra == termo) return inicio
            inicio += palavra.length + 1
        }
        if (termo.length >= 3) {
            for (palavra in palavras) if (palavra.startsWith(termo)) return texto.indexOf(palavra)
            val indice = texto.indexOf("$termo ")
            if (indice >= 0) return indice
        }
        return null
    }

    private fun popularidade(nome: String): Int = when (nome) {
        "São Paulo" -> 100; "Rio de Janeiro" -> 95; "Belo Horizonte" -> 90; "Brasília" -> 85
        "Salvador" -> 80; "Curitiba" -> 78; "Recife" -> 76; "Fortaleza" -> 74; "Porto Alegre" -> 72
        "Florianópolis" -> 70; "Campinas" -> 68; "Goiânia" -> 60; "Vitória" -> 58
        else -> 20
    }

    private val cidadesPorId: Map<String, CatalogoLocal.CidadeLocal> by lazy {
        CatalogoLocal.cidades.values.distinctBy { it.id }.associateBy { it.id }
    }

    private fun comoAchado(cidade: CatalogoLocal.CidadeLocal) = Achado(cidade.id, cidade.rotulo, cidade.nome, 0)

    private val diasDaSemana = linkedMapOf(
        "domingo" to 0, "segunda" to 1, "terca" to 2, "quarta" to 3,
        "quinta" to 4, "sexta" to 5, "sabado" to 6
    )

    private fun acharData(texto: String): LocalDate? {
        if (contem(texto, "depois de amanha")) return LocalDate.now().plusDays(2)
        if (contem(texto, "amanha")) return LocalDate.now().plusDays(1)
        if (contem(texto, "hoje", "hoje mesmo", "daqui a pouco")) return LocalDate.now()

        // dia da semana falado: "sábado", "no próximo sábado", "sexta que vem"
        diasDaSemana.entries.firstOrNull { (nome, _) -> contem(texto, nome) }?.let { (_, alvo) ->
            var dia = LocalDate.now()
            var passos = 0
            while (dia.dayOfWeek.value % 7 != alvo && passos < 7) {
                dia = dia.plusDays(1)
                passos++
            }
            if (contem(texto, "proximo", "proxima", "que vem", "semana que vem")) dia = dia.plusWeeks(1)
            return dia
        }

        Regex("(\\d{1,2})\\s*(/|de|\\s)\\s*(\\d{1,2})(\\s*(/|de|\\s)\\s*(\\d{4}))?").find(texto)?.let { m ->
            val dia = m.groupValues[1].toIntOrNull()
            val mes = m.groupValues[3].toIntOrNull()
            val ano = m.groupValues[6].toIntOrNull() ?: LocalDate.now().year
            if (dia != null && mes != null && dia in 1..31 && mes in 1..12) {
                var candidata = LocalDate.of(ano, mes, minOf(dia, java.time.YearMonth.of(ano, mes).lengthOfMonth()))
                if (candidata.isBefore(LocalDate.now())) candidata = candidata.plusYears(1)
                return candidata
            }
        }
        Regex("\\bdia\\s+(\\d{1,2})\\b").find(texto)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { dia ->
                var candidata = LocalDate.of(LocalDate.now().year, LocalDate.now().monthValue,
                    minOf(dia, java.time.YearMonth.of(LocalDate.now().year, LocalDate.now().monthValue).lengthOfMonth()))
                if (candidata.isBefore(LocalDate.now())) candidata = candidata.plusMonths(1)
                return candidata
            }
        }
        return null
    }

    private fun acharPassageiros(texto: String): Int? {
        val m = Regex("(\\d{1,2}|${numerosPorExtenso.keys.joinToString("|")})\\s*(pessoas|passageiros|passagens|assentos|bilhetes)").find(texto) ?: return null
        val valor = m.groupValues[1]
        return valor.toIntOrNull()?.coerceIn(1, 10) ?: numerosPorExtenso[valor]
    }

    /** A pessoa esta falando de assento? ("assento 17", "me bota no 17", "quero sentar no 20"). */
    private fun falaDeAssento(texto: String): Boolean {
        if (contem(texto, "assento", "assentos", "poltrona", "cadeira", "janela", "corredor")) return true
        return contem(texto, "sentar", "senta", "bota", "bote", "coloca", "coloque", "me poe", "me ponha",
            "lugar", "lugares") && numerosDeAssento(texto).isNotEmpty()
    }

    private fun numerosDeAssento(texto: String): List<Int> {
        val numeros = ArrayList<Int>()
        Regex("(assento|assentos|poltrona|cadeira)\\s+(\\d{1,3})").findAll(texto).forEach { m ->
            m.groupValues[2].toIntOrNull()?.let { numeros.add(it) }
        }
        // "me bota no 17", "quero sentar no 20", "coloca no 3"
        Regex("(sentar|senta|bota|bote|coloca|coloque|me poe|me ponha|quero o|quero a)\\s+(no|na|o|a)?\\s*(\\d{1,3})\\b")
            .findAll(texto).forEach { m ->
                m.groupValues[3].toIntOrNull()?.let { numeros.add(it) }
            }
        return numeros.distinct()
    }

    private fun acharHora(texto: String): Pair<Int, Int>? {
        // "assento 17" e assento, nunca 17 horas
        if (contem(texto, "assento", "assentos", "poltrona", "cadeira")) return null
        Regex("\\b([01]?\\d|2[0-3])\\s*(:|h|hora)?\\s*([0-5]\\d)\\b").find(texto)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { hora -> m.groupValues[3].toIntOrNull()?.let { return hora to it } }
        }
        Regex("\\b([01]?\\d|2[0-3])\\s*(?:horas?|h)?\\s*e\\s*([0-5]?\\d)\\s*(?:minutos?)?\\b").find(texto)?.let { m ->
            val hora = m.groupValues[1].toIntOrNull()
            val minuto = m.groupValues[2].toIntOrNull()
            if (hora != null && minuto != null && hora <= 23 && minuto <= 59) return hora to minuto
        }
        Regex("\\b(?:as|a|das)\\s+([01]?\\d|2[0-3])\\b").find(texto)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { return it to 0 }
        }
        return null
    }

    private fun acharOpcao(texto: String, opcoes: List<br.fiap.clickbusacessivel.domain.model.ViagemOpcao>): br.fiap.clickbusacessivel.domain.model.ViagemOpcao? {
        if (contem(texto, "mais barata", "mais barato")) return opcoes.minByOrNull { it.preco }
        if (contem(texto, "mais confortavel", "melhor")) return opcoes.maxByOrNull { conforto(it.classe) }
        if (contem(texto, "primeira", "primeiro")) return opcoes.firstOrNull()
        if (contem(texto, "ultima", "ultimo")) return opcoes.lastOrNull()
        val ordinais = listOf(
            listOf("segunda", "segundo") to 1, listOf("terceira", "terceiro") to 2,
            listOf("quarta", "quarto") to 3, listOf("quinta", "quinto") to 4, listOf("sexta", "sexto") to 5
        )
        ordinais.forEach { (palavras, indice) ->
            if (contem(texto, *palavras.toTypedArray())) return opcoes.getOrNull(indice)
        }
        indicePedido(texto)?.let { return opcoes.getOrNull(it) }

        // escolha pelo nome da operadora: "pega a da Cometa", "quero a da 1001", "a da Util"
        opcoes.firstOrNull { opcao ->
            normalizar(opcao.viaacao).split(" ").any { palavra -> palavra.length >= 3 && texto.contains(palavra) }
        }?.let { return it }

        acharHora(texto)?.let { (hora, minuto) ->
            opcoes.firstOrNull { it.partida == "%02d:%02d".format(hora, minuto) }?.let { return it }
            opcoes.firstOrNull { it.partida.startsWith("%02d:".format(hora)) }?.let { return it }
        }
        for (classe in listOf("Cama", "Leito", "Semi-leito", "Executivo", "Convencional"))
            if (texto.contains(normalizar(classe))) return opcoes.firstOrNull { it.classe == classe }
        return null
    }

    private fun pareceEscolha(texto: String): Boolean =
        contem(texto, "primeira", "primeiro", "segunda", "segundo", "terceira", "terceiro", "quarta", "quarto",
            "quinta", "quinto", "sexta", "sexto", "ultima", "ultimo", "mais barata", "mais barato",
            "mais confortavel", "melhor", "leito", "cama", "executivo", "semi leito", "convencional",
            "quero a das", "pega a das", "a das", "opcao", "viagem numero", "a viagem de",
            "quero essa viagem", "fica com", "peg", "escolh", "selecion") ||
            acharHora(texto) != null || indicePedido(texto) != null

    private fun conforto(classe: String): Int = when (classe) {
        "Cama" -> 5; "Leito" -> 4; "Semi-leito" -> 3; "Executivo" -> 2; else -> 1
    }

    private fun rotulo(cidade: Achado): String = cidade.rotulo

    private fun diaFalado(data: LocalDate): String = when (data) {
        LocalDate.now() -> "hoje"
        LocalDate.now().plusDays(1) -> "amanhã"
        LocalDate.now().plusDays(2) -> "depois de amanhã"
        else -> "dia ${"%02d/%02d".format(data.dayOfMonth, data.monthValue)}"
    }

    /** A pessoa citou o nome de uma das empresas que estao nos resultados? ("a da Cometa") */
    private fun falaDeEmpresa(texto: String, contexto: ContextoLocal): Boolean {
        val origem = contexto.origemId ?: return false
        val destino = contexto.destinoId ?: return false
        val data = runCatching { LocalDate.parse(contexto.data) }.getOrElse { LocalDate.now() }
        return motor.buscar(origem, destino, data, contexto.passageiros.coerceAtLeast(1)).any { opcao ->
            normalizar(opcao.viaacao).split(" ").any { palavra -> palavra.length >= 3 && texto.contains(palavra) }
        }
    }

    /** "opcao 3", "viagem 3", "a numero 3" ou "a terceira posicao" -> indice na lista (0 = primeira). */
    private fun indicePedido(texto: String): Int? {
        val m = Regex("(opcao|viagem|numero|posicao)\\s+(\\d{1,2})").find(texto)
            ?: Regex("\\b(\\d{1,2})\\s*(a|ª)?\\s*(opcao|viagem)\\b").find(texto)
        val numero = m?.groupValues?.lastOrNull()?.toIntOrNull() ?: return null
        return (numero - 1).takeIf { it in 0..20 }
    }

    /** Lista falada por extenso: "2, 3, 4 e 5" — a pessoa ouve todos os assentos livres, um por um. */
    private fun listar(numeros: List<Int>): String = when {
        numeros.isEmpty() -> "nenhum"
        numeros.size == 1 -> "${numeros.first()}"
        else -> numeros.dropLast(1).joinToString(", ") + " e " + numeros.last()
    }

    private fun soletrar(codigo: String): String = codigo.toCharArray().joinToString(" ")

    private fun contem(texto: String, vararg termos: String): Boolean = termos.any { texto.contains(it) }

    private fun resposta(
        fala: String, acao: String, contexto: ContextoLocal, ok: Boolean = true,
        filtrosMudaram: Boolean = false
    ): RespostaInterpretada {
        val filtros = lerFiltros(contexto.filtros)
        return RespostaInterpretada(
            fala = fala, acao = acao, ok = ok, contexto = contexto.serializar(),
            origemId = contexto.origemId, destinoId = contexto.destinoId, data = contexto.data,
            passageiros = contexto.passageiros, viagemId = contexto.viagemId, reservaId = contexto.reservaId,
            assentos = contexto.assentos,
            ordem = if (filtrosMudaram) filtros.ordem.rotulo else null,
            periodo = if (filtrosMudaram) filtros.periodo else null,
            classe = if (filtrosMudaram) filtros.classe else null,
            somenteDireto = if (filtrosMudaram) filtros.somenteDireto else null,
            filtrosAtualizados = filtrosMudaram,
            dataVolta = contexto.dataVolta
        )
    }

    companion object {
        fun normalizar(texto: String): String {
            // 1) tira acento (NFD + marcas combinantes) 2) pontuacao vira espaco 3) espacos colapsados
            val semAcento = Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("[\\u0300-\\u036f]"), "")
                .map { if (it.code < 128 && it.isLetterOrDigit()) it else ' ' }
                .joinToString("")
            return semAcento.split(' ').filter { it.isNotBlank() }.joinToString(" ")
        }
    }
}

/** Texto simples dos filtros correntes, guardado dentro do contexto da conversa. */
private fun FiltrosDeBusca.serializar(): String = listOf(periodo ?: "", classe ?: "", if (somenteDireto) "direto" else "", ordem.name).joinToString("~")

private fun lerFiltros(texto: String?): FiltrosDeBusca {
    if (texto.isNullOrBlank()) return FiltrosDeBusca()
    val partes = texto.split("~")
    fun valor(i: Int) = partes.getOrNull(i)?.takeIf { it.isNotBlank() }
    return FiltrosDeBusca(
        periodo = valor(0), classe = valor(1), somenteDireto = valor(2) == "direto",
        ordem = OrdemDaBusca.entries.firstOrNull { it.name == valor(3) } ?: OrdemDaBusca.RECOMENDADA
    )
}

/** Memoria curta da conversa (o que ja foi dito), guardada como texto simples no proprio app. */
data class ContextoLocal(
    val origemId: String? = null,
    val destinoId: String? = null,
    val data: String? = null,
    val passageiros: Int = 1,
    val viagemId: String? = null,
    val reservaId: String? = null,
    val assentos: List<Int> = emptyList(),
    val etapa: String? = null,
    val filtros: String = "",
    val dataVolta: String? = null
) {
    fun serializar(): String = listOf(
        origemId, destinoId, data, passageiros, viagemId, reservaId,
        assentos.joinToString("-"), etapa, filtros, dataVolta
    ).joinToString("|")

    companion object {
        fun ler(texto: String?): ContextoLocal {
            if (texto.isNullOrBlank()) return ContextoLocal()
            val partes = texto.split("|")
            fun valor(i: Int): String? = partes.getOrNull(i)?.takeIf { it.isNotBlank() && it != "null" }
            return ContextoLocal(
                origemId = valor(0), destinoId = valor(1), data = valor(2),
                passageiros = valor(3)?.toIntOrNull() ?: 1,
                viagemId = valor(4), reservaId = valor(5),
                assentos = valor(6)?.split("-")?.mapNotNull { it.toIntOrNull() } ?: emptyList(),
                etapa = valor(7),
                filtros = valor(8) ?: "",
                dataVolta = valor(9)
            )
        }
    }
}
