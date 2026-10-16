package br.fiap.clickbusacessivel.local

/**
 * O que o modelo entendeu da fala, em campos. O modelo NUNCA escreve dados: ele so diz a intencao e
 * os parametros; quem busca, calcula preco, escolhe assento e fala os numeros e o motor local.
 */
data class IntencaoDoModelo(
    val intencao: String,
    val origem: String? = null,
    val destino: String? = null,
    val data: String? = null,
    val volta: String? = null,
    val passageiros: Int? = null,
    val indice: Int? = null,
    val horario: String? = null,
    val classe: String? = null,
    val ordem: String? = null,
    val periodo: String? = null,
    val somenteDireto: Boolean? = null,
    val limparFiltros: Boolean = false,
    val assentos: List<Int> = emptyList(),
    val confirmacao: String? = null,
    val falaOriginal: String? = null
) {
    val conhecida: Boolean get() = intencao in CONHECIDAS

    companion object {
        val CONHECIDAS = setOf(
            "buscar", "escolher", "assentos", "reservar", "confirmar", "cancelar", "remarcar",
            "bilhete", "embarque", "minhas_viagens", "filtrar", "ajuda", "nenhuma"
        )

        /**
         * Le o JSON devolvido pelo modelo, tolerando campos faltando, tipos trocados e texto em volta.
         * Nunca lanca: qualquer coisa estranha vira "nenhuma" e a conversa segue pelas regras.
         */
        fun deJson(corpo: String, falaOriginal: String): IntencaoDoModelo {
            val json = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(extrairJson(corpo)) }.getOrNull()
                ?: return IntencaoDoModelo("nenhuma", falaOriginal = falaOriginal)
            val obj = runCatching { json as kotlinx.serialization.json.JsonObject }.getOrNull()
                ?: return IntencaoDoModelo("nenhuma", falaOriginal = falaOriginal)

            fun texto(chave: String): String? =
                obj[chave]?.let { runCatching { it.toString().trim('"') }.getOrNull() }
                    ?.takeIf { it.isNotBlank() && it != "null" }

            fun numero(chave: String): Int? =
                obj[chave]?.toString()?.trim('"')?.toDoubleOrNull()?.toInt()

            fun booleano(chave: String): Boolean? =
                obj[chave]?.toString()?.trim('"')?.let { if (it == "true") true else if (it == "false") false else null }

            val assentos = runCatching {
                (obj["assentos"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { it.toString().trim('"').toDoubleOrNull()?.toInt() }
                    ?: emptyList()
            }.getOrDefault(emptyList())

            return IntencaoDoModelo(
                intencao = texto("intencao")?.lowercase() ?: "nenhuma",
                origem = texto("origem"),
                destino = texto("destino"),
                data = texto("data"),
                volta = texto("volta"),
                passageiros = numero("passageiros"),
                indice = numero("indice"),
                horario = texto("horario"),
                classe = texto("classe"),
                ordem = texto("ordem"),
                periodo = texto("periodo"),
                somenteDireto = booleano("somenteDireto"),
                limparFiltros = booleano("limparFiltros") == true,
                assentos = assentos,
                confirmacao = texto("confirmacao"),
                falaOriginal = falaOriginal
            )
        }

        /** Aceita resposta com texto em volta (modelos as vezes escrevem antes do JSON). */
        private fun extrairJson(corpo: String): String {
            val inicio = corpo.indexOf('{')
            val fim = corpo.lastIndexOf('}')
            return if (inicio >= 0 && fim > inicio) corpo.substring(inicio, fim + 1) else corpo
        }
    }
}
