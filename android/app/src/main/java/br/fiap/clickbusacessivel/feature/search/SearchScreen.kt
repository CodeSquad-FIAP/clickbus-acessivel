package br.fiap.clickbusacessivel.feature.search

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.ChipEscolha
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.domain.model.Periodo
import br.fiap.clickbusacessivel.ui.AppViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Aba de pesquisa tradicional: funciona sozinha, sem falar com o assistente. Os campos escrevem no
 * MESMO estado que a voz usa, entao um pedido falado aparece aqui e vice-versa.
 */
@Composable
fun SearchScreen(vm: AppViewModel, aoPesquisar: () -> Unit) {
    val dias = remember { (0 until 7).map { LocalDate.now().plusDays(it.toLong()) } }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE dd/MM", Locale("pt", "BR")) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Pesquisar passagens", "Preencha e pesquise, ou fale com o assistente pelo microfone abaixo.")

        Cartao {
            Column {
                SeletorDeCidade("Origem", vm.cidades.map { it.id to it.rotulo }, vm.origemId, "origem") { vm.definirOrigem(it) }
                Spacer(Modifier.height(Dimens.space12))
                SeletorDeCidade("Destino", vm.cidades.map { it.id to it.rotulo }, vm.destinoId, "destino") { vm.definirDestino(it) }

                Spacer(Modifier.height(Dimens.space16))
                Text("Data de ida", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    dias.forEach { dia ->
                        ChipEscolha(
                            rotuloDoDia(dia, fmt),
                            vm.dataBusca == dia.toString(),
                            { vm.definirData(dia.toString()) },
                            testTag = "data-$dia"
                        )
                    }
                }

                Spacer(Modifier.height(Dimens.space16))
                Text("Data de volta (opcional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ChipEscolha("Sem volta", vm.dataVolta == null, { vm.definirDataVolta(null) }, testTag = "volta-nenhuma")
                    dias.forEach { dia ->
                        ChipEscolha(
                            rotuloDoDia(dia, fmt),
                            vm.dataVolta == dia.toString(),
                            { vm.definirDataVolta(dia.toString()) },
                            testTag = "volta-$dia"
                        )
                    }
                }

                Spacer(Modifier.height(Dimens.space16))
                Text("Passageiros", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Dimens.space8))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    BotaoSecundario("−", { vm.definirPassageiros(vm.passageiros - 1) }, Modifier.width(Dimens.touchTarget), testTag = "passageiros-menos")
                    Text(
                        "${vm.passageiros}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = Dimens.space16).testTag("passageiros-valor")
                    )
                    BotaoSecundario("+", { vm.definirPassageiros(vm.passageiros + 1) }, Modifier.width(Dimens.touchTarget), testTag = "passageiros-mais")
                }

                Spacer(Modifier.height(Dimens.space16))
                Text("Classe da viagem", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ChipEscolha("Todas", vm.filtros.classe == null, { vm.definirClasseDesejada(null) }, testTag = "classe-todas")
                    listOf("Convencional", "Executivo", "Semi-leito", "Leito", "Cama").forEach { classe ->
                        ChipEscolha(
                            classe,
                            vm.filtros.classe == classe,
                            { vm.definirClasseDesejada(if (vm.filtros.classe == classe) null else classe) },
                            testTag = "classe-${classe.lowercase()}"
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Dimens.space16))
        BotaoPrincipal(
            texto = if (vm.buscando) "Pesquisando…" else "Pesquisar passagens",
            aoClicar = { vm.pesquisarManual(); aoPesquisar() },
            carregando = vm.buscando,
            testTag = "botao-pesquisar"
        )

        if (!vm.filtros.vazio) {
            Spacer(Modifier.height(Dimens.space16))
            Cartao {
                Column {
                    LinhaResumo("Filtros ativos", vm.filtros.ativos.joinToString(", "))
                    Spacer(Modifier.height(Dimens.space8))
                    BotaoSecundario("Limpar filtros", { vm.limparFiltros() }, testTag = "limpar-filtros-busca")
                }
            }
        }

        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

/** Escolha de cidade por lista, sem digitacao: a pessoa abre e toca na cidade. */
@Composable
private fun SeletorDeCidade(
    rotulo: String,
    cidades: List<Pair<String, String>>,
    escolhida: String,
    testTag: String,
    aoEscolher: (String) -> Unit
) {
    var aberto by remember { mutableStateOf(false) }
    val atual = cidades.firstOrNull { it.first == escolhida }?.second ?: rotulo
    BotaoSecundario("$rotulo: $atual", { aberto = true }, Modifier.fillMaxWidth(), testTag = testTag)

    if (aberto) {
        AlertDialog(
            onDismissRequest = { aberto = false },
            title = { Text(rotulo) },
            text = {
                LazyColumn(Modifier.height(320.dp)) {
                    items(cidades.sortedBy { it.second }) { (id, nome) ->
                        TextButton(onClick = { aoEscolher(id); aberto = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(nome, color = AppColors.Ink)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { aberto = false }) { Text("Fechar") } }
        )
    }
}

/** "Hoje", "Amanhã" ou "sáb 18/10" — sem digitacao e sem calendario. */
private fun rotuloDoDia(dia: LocalDate, formato: DateTimeFormatter): String = when (dia) {
    LocalDate.now() -> "Hoje"
    LocalDate.now().plusDays(1) -> "Amanhã"
    else -> dia.format(formato).replaceFirstChar { it.uppercase() }
}
