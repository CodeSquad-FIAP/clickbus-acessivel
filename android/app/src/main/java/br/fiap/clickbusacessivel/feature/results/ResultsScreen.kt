package br.fiap.clickbusacessivel.feature.results

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.ChipEscolha
import br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando
import br.fiap.clickbusacessivel.core.ui.components.EstadoErro
import br.fiap.clickbusacessivel.core.ui.components.EstadoVazio
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.domain.model.Periodo
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import br.fiap.clickbusacessivel.local.OrdemDaBusca
import br.fiap.clickbusacessivel.local.TrechoDaViagem
import br.fiap.clickbusacessivel.ui.AppViewModel

/**
 * Resultados da busca — os MESMOS para a pesquisa por voz e para a manual. Filtros e ordenacao
 * escrevem no estado compartilhado, entao um pedido falado ("a mais barata", "so direto") reordena
 * esta lista na hora, sem refazer a pesquisa.
 */
@Composable
fun ResultsScreen(vm: AppViewModel, aoEscolher: (String) -> Unit, aoBuscar: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)) {
        CabecalhoSecao(
            vm.rotuloDoTrecho,
            "${if (vm.trecho == TrechoDaViagem.VOLTA) vm.dataVoltaFormatada else vm.dataFormatada} · ${vm.passageiros} passageiro(s)"
        )

        // Ida e volta: alterna entre os trechos sem perder filtros nem conversa
        if (vm.temVolta) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ChipEscolha("Ida · ${vm.dataFormatada}", vm.trecho == TrechoDaViagem.IDA, { vm.definirTrecho(TrechoDaViagem.IDA) }, testTag = "trecho-ida")
                ChipEscolha("Volta · ${vm.dataVoltaFormatada}", vm.trecho == TrechoDaViagem.VOLTA, { vm.definirTrecho(TrechoDaViagem.VOLTA) }, testTag = "trecho-volta")
            }
            Spacer(Modifier.height(Dimens.space12))
        }

        // Filtros: ordenacao, horario e diretas
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ChipEscolha("Recomendada", vm.filtros.ordem == OrdemDaBusca.RECOMENDADA, { vm.definirOrdemDaBusca(OrdemDaBusca.RECOMENDADA) }, testTag = "ordem-recomendada")
            ChipEscolha("Mais barata", vm.filtros.ordem == OrdemDaBusca.MAIS_BARATA, { vm.definirOrdemDaBusca(OrdemDaBusca.MAIS_BARATA) }, testTag = "ordem-barata")
            ChipEscolha("Mais cedo", vm.filtros.ordem == OrdemDaBusca.MAIS_CEDO, { vm.definirOrdemDaBusca(OrdemDaBusca.MAIS_CEDO) }, testTag = "ordem-cedo")
            ChipEscolha("Só direto", vm.filtros.somenteDireto, { vm.alternarSomenteDireto() }, testTag = "filtro-direto")
        }
        Spacer(Modifier.height(Dimens.space8))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ChipEscolha("Todos os horários", vm.filtros.periodo == null, { vm.definirPeriodo(null) }, testTag = "filtro-todos")
            Periodo.entries.forEach { periodo ->
                ChipEscolha(periodo.rotulo, vm.filtros.periodo == periodo.rotulo, { vm.definirPeriodo(periodo) }, testTag = "filtro-${periodo.name.lowercase()}")
            }
            vm.filtros.classe?.let { classe ->
                ChipEscolha("$classe ✕", true, { vm.definirClasseDesejada(null) }, testTag = "filtro-classe")
            }
        }

        Spacer(Modifier.height(Dimens.space12))
        val lista = vm.resultadosFiltrados
        val total = vm.totalDoTrecho
        if (!vm.buscando && vm.erroBusca == null) {
            Text(
                if (vm.filtros.vazio) "$total viagens encontradas"
                else "$total viagens nesse dia · mostrando ${lista.size} com ${vm.filtros.ativos.joinToString(", ").lowercase()}",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.InkMuted,
                modifier = Modifier.testTag("resumo-resultados")
            )
        }

        Spacer(Modifier.height(Dimens.space12))

        when {
            vm.buscando -> EstadoCarregando("Procurando as melhores opções…")
            vm.erroBusca != null -> EstadoErro(vm.erroBusca!!) { vm.buscar() }
            lista.isEmpty() && !vm.filtros.vazio -> EstadoVazio(
                titulo = "Nada com esses filtros",
                mensagem = "Nenhuma viagem atende ${vm.filtros.ativos.joinToString(", ").lowercase()} nesse dia.",
                textoAcao = "Limpar filtros",
                aoAcao = { vm.limparFiltros() }
            )
            lista.isEmpty() -> EstadoVazio(
                titulo = "Nenhuma viagem encontrada",
                mensagem = "Não encontramos horários para esse dia e trajeto.",
                textoAcao = "Pesquisar outra data",
                aoAcao = aoBuscar
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                items(lista, key = { it.id }) { opcao -> CartaoViagem(opcao) { aoEscolher(opcao.id) } }
                item {
                    Column {
                        Spacer(Modifier.height(Dimens.space8))
                        FaixaAviso("Rotas, horários e valores de referência para teste do aplicativo.", TipoAviso.INFO)
                        Spacer(Modifier.height(Dimens.screenBottom))
                    }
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
                    Text("${opcao.partida} → ${opcao.chegada}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
                "${opcao.duracao} · ${opcao.classe} · ${opcao.paradasLabel} · ${opcao.assentosLivres} assentos livres",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.InkMuted
            )
            Spacer(Modifier.height(Dimens.space12))
            BotaoSecundario("Escolher esta viagem", aoEscolher, testTag = "escolher-${opcao.id}")
        }
    }
}
