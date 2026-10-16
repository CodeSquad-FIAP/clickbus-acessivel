package br.fiap.clickbusacessivel.domain

import br.fiap.clickbusacessivel.domain.model.Periodo
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import org.junit.Assert.assertEquals
import org.junit.Test

/** Filtro por periodo da lista de resultados: limites de horario. */
class PeriodoTest {

    private fun viagem(partida: String) = ViagemOpcao(
        id = "v", viaacao = "Viação", origem = "A", destino = "B", data = "01/01/2026",
        partida = partida, chegada = "23:00", duracao = "6h00", preco = 100.0,
        precoLabel = "R$ 100,00", assentosLivres = 10, classe = "Convencional"
    )

    @Test
    fun `madrugada e manha entram em manha`() {
        assertEquals(Periodo.MANHA, viagem("00:30").periodo)
        assertEquals(Periodo.MANHA, viagem("11:59").periodo)
    }

    @Test
    fun `meio da tarde entra em tarde`() {
        assertEquals(Periodo.TARDE, viagem("12:00").periodo)
        assertEquals(Periodo.TARDE, viagem("17:59").periodo)
    }

    @Test
    fun `noite cobre o fim do dia`() {
        assertEquals(Periodo.NOITE, viagem("18:00").periodo)
        assertEquals(Periodo.NOITE, viagem("23:55").periodo)
    }

    @Test
    fun `horario invalido nao quebra a tela`() {
        assertEquals(Periodo.TARDE, viagem("--:--").periodo)
    }
}
