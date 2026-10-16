package br.fiap.clickbusacessivel.local

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Entende fala livre: pede ao modelo que reescreva o que a pessoa disse na frase que o motor local
 * entende, mantendo o sentido. Quem executa, calcula preço, escolhe assento e fala os números é sempre
 * o motor local — o modelo não inventa dado nenhum.
 *
 * Sem chave, sem rede ou resposta estranha, devolve null e as regras locais seguem com a fala original.
 */
class CerebroDeModelo(
    private val provedor: ProvedorDeModelo,
    private val hoje: () -> LocalDate = { LocalDate.now() }
) {

    /** Devolve a frase no formato entendido pelo motor, ou null quando não há como usar o modelo. */
    suspend fun reformular(fala: String, contexto: ContextoLocal): String? {
        val texto = fala.trim()
        if (texto.isEmpty()) return null
        val resposta = provedor.responder(instrucoes(contexto), texto) ?: return null
        return limpar(resposta)
    }

    /** Aceita JSON {"frase": "..."} ou o texto puro; recusa resposta vazia ou longa demais. */
    internal fun limpar(resposta: String): String? {
        val corpo = resposta.trim()
        val frase = runCatching {
            val json = kotlinx.serialization.json.Json.parseToJsonElement(corpo) as kotlinx.serialization.json.JsonObject
            json["frase"]?.toString()?.trim('"')
        }.getOrNull() ?: corpo
        val limpa = frase.replace("\n", " ").trim().trim('"').trim()
        if (limpa.isBlank() || limpa.length > 240) return null
        // resposta em que o modelo so repete a pergunta ou explica demais nao serve
        if (limpa.contains("{") || limpa.contains("}")) return null
        return limpa
    }

    /** Prompt fechado: só reescrever o sentido, com o estado da conversa e exemplos de variação. */
    internal fun instrucoes(contexto: ContextoLocal): String {
        val hoje = hoje().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val estado = buildString {
            append("Hoje é $hoje. Estado da conversa: ")
            append(
                if (contexto.origemId == null) "nenhuma busca feita ainda"
                else "busca de ${contexto.origemId} para ${contexto.destinoId} em ${contexto.data ?: hoje}"
            )
            contexto.viagemId?.let { append("; viagem escolhida: $it") }
            contexto.reservaId?.let { append("; compra aberta aguardando confirmação") }
            if (contexto.filtros.isNotBlank()) append("; filtros ativos: ${contexto.filtros}")
            if (contexto.assentos.isNotEmpty()) append("; assentos escolhidos: ${contexto.assentos.joinToString(",")}")
            contexto.dataVolta?.let { append("; ida e volta com retorno em $it") }
        }
        return """
Você converte a fala de um brasileiro para o comando curto que o assistente de um app de passagens de ônibus entende.
Reescreva SOMENTE o sentido, sem inventar horário, preço, assento nem cidade que a pessoa não disse.
Responda apenas {"frase":"..."} — nada mais.

$estado

Formas que o assistente entende (use a mais próxima do que a pessoa quis):
- buscar viagens: "quero uma passagem de São Paulo para o Rio amanhã" (troque a data por hoje/amanhã/depois de amanhã/dia 25/10)
- ida e volta: "quero uma passagem de São Paulo para o Rio amanhã com volta no dia 20/10"
- escolher: "quero a primeira", "escolhe a opção 3", "quero a segunda", "escolhe a das 06:30", "escolhe a mais barata"
- assentos: "assento 12", "quais assentos estão livres?" — número dito com a palavra assento/poltrona/cadeira é SEMPRE assento, nunca horário e nunca escolha de viagem
- comprar: "quero preparar a compra" e depois "sim, confirmo"
- filtros: "mais barata", "só as diretas", "só as saídas pela manhã", "mostra só leito", "limpar filtros"
- outros: "meu bilhete", "onde eu embarco", "minhas viagens", "quero cancelar a viagem", "quero remarcar"

Exemplos de variação do usuário -> frase canônica:
"me vê um ônibus pro Rio saindo de SP amanhã cedo" -> quero uma passagem de São Paulo para o Rio amanhã
"tem como eu ir pra Floripa no sábado?" -> quero uma passagem de São Paulo para Florianópolis no sábado
"e se eu quiser voltar no domingo?" -> quero ida e volta com volta no domingo
"me mostra as opções mais em conta" -> filtra por mais barata
"não quero parada no meio do caminho" -> só as diretas
"pode fechar, quero comprar" -> quero preparar a compra
"fechado, pode confirmar" -> sim, confirmo
"me arrependi, quero cancelar" -> quero cancelar a viagem
"cancela essa passagem pra mim" -> quero cancelar a viagem
"desisti da viagem" -> quero cancelar a viagem
"quero trocar pra depois do almoço" -> quero remarcar para mais tarde
"dá pra passar pro dia seguinte?" -> quero remarcar para amanhã
"e se eu quiser ir mais cedo?" -> quero remarcar para mais cedo
"sim" (depois de "quer que eu prepare a compra?") -> quero preparar a compra
"quero sentar na janelinha do fundo" -> assento 44
"quero o assento 17" -> assento 17
"me bota no 17" -> assento 17
"quero o das 17 horas" -> escolher a das 17:00
        """.trimIndent()
    }
}
