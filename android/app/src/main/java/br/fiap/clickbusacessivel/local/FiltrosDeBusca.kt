package br.fiap.clickbusacessivel.local

import br.fiap.clickbusacessivel.domain.model.ViagemOpcao

/** Trecho da viagem mostrado na tela de resultados quando a pessoa pesquisa ida e volta. */
enum class TrechoDaViagem(val rotulo: String) { IDA("Ida"), VOLTA("Volta") }

/** Como a lista de resultados esta sendo apresentada. */
enum class OrdemDaBusca(val rotulo: String) {
    RECOMENDADA("Recomendada"), MAIS_BARATA("Mais barata"), MAIS_CEDO("Mais cedo");

    companion object {
        fun porRotulo(texto: String?): OrdemDaBusca? =
            entries.firstOrNull { it.rotulo.equals(texto, ignoreCase = true) }
    }
}

/**
 * Filtros da busca. Sao os MESMOS para a pesquisa manual e para a voz: a conversa escreve aqui e a
 * tela le daqui, entao um pedido falado ("so direto", "a mais barata") muda o que esta na tela.
 */
data class FiltrosDeBusca(
    val periodo: String? = null,          // Manhã | Tarde | Noite
    val classe: String? = null,           // Convencional | Executivo | Semi-leito | Leito | Cama
    val somenteDireto: Boolean = false,
    val ordem: OrdemDaBusca = OrdemDaBusca.RECOMENDADA
) {
    val ativos: List<String>
        get() = buildList {
            periodo?.let { add(it) }
            classe?.let { add(it) }
            if (somenteDireto) add("Somente direto")
            if (ordem != OrdemDaBusca.RECOMENDADA) add(ordem.rotulo)
        }

    val vazio: Boolean get() = ativos.isEmpty()

    fun aplicar(opcoes: List<ViagemOpcao>): List<ViagemOpcao> {
        var lista = opcoes
        periodo?.let { p -> lista = lista.filter { it.periodo.rotulo.equals(p, ignoreCase = true) } }
        classe?.let { c -> lista = lista.filter { it.classe.equals(c, ignoreCase = true) } }
        if (somenteDireto) lista = lista.filter { it.paradas == 0 }
        return when (ordem) {
            OrdemDaBusca.MAIS_BARATA -> lista.sortedBy { it.preco }
            OrdemDaBusca.MAIS_CEDO -> lista.sortedBy { it.partida }
            OrdemDaBusca.RECOMENDADA -> lista.sortedWith(compareBy({ it.paradas }, { it.preco }))
        }
    }

    /** Aplica um refinamento pedido por voz; devolve o novo conjunto de filtros. */
    fun com(ordem: String? = null, periodo: String? = null, classe: String? = null, somenteDireto: Boolean? = null): FiltrosDeBusca =
        copy(
            ordem = OrdemDaBusca.porRotulo(ordem) ?: this.ordem,
            periodo = periodo?.let { texto -> listOf("Manhã", "Tarde", "Noite").firstOrNull { it.equals(texto, true) } } ?: this.periodo,
            classe = classe ?: this.classe,
            somenteDireto = somenteDireto ?: this.somenteDireto
        )

    fun descricao(): String = if (vazio) "sem filtros" else "com ${ativos.joinToString(", ").lowercase()}"
}
