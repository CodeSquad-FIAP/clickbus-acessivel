package br.fiap.clickbusacessivel.feature.results

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.EstadoVazio
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.domain.model.Periodo
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun ResultsScreen(vm: AppViewModel, aoEscolher: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)) {
        CabecalhoSecao(
            "${vm.nomeCidadeOrigem} → ${vm.nomeCidadeDestino}",
            "${vm.dataFormatada} · ${vm.passageiros} passageiro(s)"
        )

        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            BotaoSecundario(
                if (vm.filtroPeriodo == null) "Todos os horários ✓" else "Todos os horários",
                { vm.definirFiltroPeriodo(null) },
                Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(Dimens.space8))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            Periodo.entries.forEach { periodo ->
                BotaoSecundario(
                    if (vm.filtroPeriodo == periodo) "${periodo.rotulo} ✓" else periodo.rotulo,
                    { vm.definirFiltroPeriodo(if (vm.filtroPeriodo == periodo) null else periodo) },
                    Modifier.weight(1f),
                    testTag = "filtro-${periodo.name.lowercase()}"
                )
            }
        }

        Spacer(Modifier.height(Dimens.space16))

        val lista = vm.resultadosFiltrados
        when {
            vm.buscando -> br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando("Procurando as melhores opções…")
            vm.erroBusca != null -> br.fiap.clickbusacessivel.core.ui.components.EstadoErro(vm.erroBusca!!) { vm.buscar() }
            lista.isEmpty() -> EstadoVazio(
                titulo = "Nenhuma viagem encontrada",
                mensagem = "Não há horários para esse dia e trajeto na demonstração. Tente outra data.",
                textoAcao = "Voltar para a busca",
                aoAcao = { vm.definirFiltroPeriodo(null) }
            )
            else -> {
                if (vm.avisoDados.isNotBlank()) {
                    FaixaAviso(vm.avisoDados, TipoAviso.ATENCAO)
                    Spacer(Modifier.height(Dimens.space12))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                    items(lista, key = { it.id }) { opcao ->
                        CartaoViagem(opcao) { aoEscolher(opcao.id) }
                    }
                    item { Spacer(Modifier.height(Dimens.screenBottom)) }
                }
            }
        }
    }
}

@Composable
private fun CartaoViagem(opcao: ViagemOpcao, aoEscolher: () -> Unit) {
    Cartao(Modifier.testTag("opcao-${opcao.id}")) {
        Column(Modifier.clickable(onClick = aoEscolher)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${opcao.partida} → ${opcao.chegada}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(opcao.viaacao, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted)
                }
                Text(
                    opcao.precoLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(Dimens.space8))
            Text(
                "Duração ${opcao.duracao} · ${opcao.classe} · ${opcao.assentosLivres} assentos livres",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.InkMuted
            )
            Spacer(Modifier.height(Dimens.space12))
            BotaoSecundario("Escolher esta viagem", aoEscolher, testTag = "escolher-${opcao.id}")
        }
    }
}
