package br.fiap.clickbusacessivel.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.EstadoErro
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.ui.AppViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SearchScreen(vm: AppViewModel, aoBuscar: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Buscar passagens", "Escolha o trajeto e a data — ou peça por voz na aba Voz.")

        if (vm.erroConexao != null || vm.cidades.isEmpty()) {
            FaixaAviso(
                "As cidades ainda não carregaram. Confira se a API está rodando e toque em tentar novamente.",
                TipoAviso.ATENCAO
            )
            Spacer(Modifier.height(Dimens.space12))
            BotaoSecundario("Tentar novamente", { vm.tentarNovamente() }, icone = Icons.Filled.Refresh)
            Spacer(Modifier.height(Dimens.space12))
        }

        Cartao {
            Column {
                SeletorCidade("Origem", vm.nomeCidadeOrigem, vm.cidades.map { it.rotulo }) { indice ->
                    vm.cidades.getOrNull(indice)?.let { vm.definirOrigem(it.id) }
                }
                Spacer(Modifier.height(Dimens.space12))
                SeletorCidade("Destino", vm.nomeCidadeDestino, vm.cidades.map { it.rotulo }) { indice ->
                    vm.cidades.getOrNull(indice)?.let { vm.definirDestino(it.id) }
                }
                Spacer(Modifier.height(Dimens.space12))

                Text("Data da viagem: ${vm.dataFormatada}", style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.fillMaxWidth()) {
                    BotaoSecundario("Hoje", { vm.definirData(LocalDate.now().toString()) }, Modifier.weight(1f))
                    BotaoSecundario("Amanhã", { vm.definirData(LocalDate.now().plusDays(1).toString()) }, Modifier.weight(1f))
                    BotaoSecundario("Depois", { vm.definirData(LocalDate.now().plusDays(2).toString()) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(Dimens.space12))
                Text("Trajetos mais buscados", style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.fillMaxWidth()) {
                    BotaoSecundario("SP → Rio", { vm.definirOrigem("cidade-sao-paulo"); vm.definirDestino("cidade-rio-de-janeiro") }, Modifier.weight(1f))
                    BotaoSecundario("Rio → SP", { vm.definirOrigem("cidade-rio-de-janeiro"); vm.definirDestino("cidade-sao-paulo") }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(Dimens.space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.fillMaxWidth()) {
                    BotaoSecundario("SP → Curitiba", { vm.definirOrigem("cidade-sao-paulo"); vm.definirDestino("cidade-curitiba") }, Modifier.weight(1f))
                    BotaoSecundario("SP → BH", { vm.definirOrigem("cidade-sao-paulo"); vm.definirDestino("cidade-belo-horizonte") }, Modifier.weight(1f))
                }

                Spacer(Modifier.height(Dimens.space16))

                Text("Passageiros", style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                    ContadorIcone(Icons.Filled.Remove, "Diminuir passageiros", "menos-passageiros") {
                        vm.definirPassageiros(vm.passageiros - 1)
                    }
                    Text(
                        "${vm.passageiros}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("contador-passageiros")
                    )
                    ContadorIcone(Icons.Filled.Add, "Aumentar passageiros", "mais-passageiros") {
                        vm.definirPassageiros(vm.passageiros + 1)
                    }
                }

                if (vm.origemId == vm.destinoId) {
                    Spacer(Modifier.height(Dimens.space12))
                    FaixaAviso("Origem e destino precisam ser diferentes.", TipoAviso.ATENCAO)
                }

                Spacer(Modifier.height(Dimens.space16))
                BotaoPrincipal(
                    texto = if (vm.buscando) "Buscando…" else "Buscar viagens",
                    aoClicar = { vm.buscar(); aoBuscar() },
                    carregando = vm.buscando,
                    habilitado = vm.origemId != vm.destinoId && vm.cidades.isNotEmpty(),
                    icone = Icons.Filled.Search,
                    testTag = "botao-buscar"
                )
            }
        }

        if (vm.erroBusca != null) {
            Spacer(Modifier.height(Dimens.space12))
            EstadoErro(vm.erroBusca!!) { vm.buscar(); aoBuscar() }
        }

        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

@Composable
private fun ContadorIcone(
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    descricao: String,
    testTag: String,
    aoClicar: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(Dimens.touchTargetLarge)
            .padding(horizontal = Dimens.space8)
            .testTag(testTag)
            .clickable(onClick = aoClicar),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icone, contentDescription = descricao, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SeletorCidade(rotulo: String, selecionado: String, opcoes: List<String>, aoEscolher: (Int) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Column {
        Text(rotulo, style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
        Spacer(Modifier.height(Dimens.space4))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.touchTargetLarge)
                .testTag("seletor-$rotulo")
                .clickable(onClick = { aberto = true }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(selecionado.ifBlank { "Escolher" }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Abrir lista de $rotulo", tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            opcoes.forEachIndexed { indice, texto ->
                DropdownMenuItem(
                    text = { Text(texto) },
                    onClick = { aoEscolher(indice); aberto = false }
                )
            }
        }
    }
}
