package br.fiap.clickbusacessivel.feature.home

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
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.SeloSimulado
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun HomeScreen(
    vm: AppViewModel,
    aoBuscar: () -> Unit,
    aoFalar: () -> Unit,
    aoVerViagens: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    vm.usuario?.let { "Olá, ${it.nome.split(" ").first()}" } ?: "Bem-vindo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppColors.Ink
                )
                Text(
                    "Fale ou toque para começar a sua viagem.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.InkMuted
                )
            }
            SeloSimulado()
        }

        if (vm.erroConexao != null) {
            Spacer(Modifier.height(Dimens.space16))
            br.fiap.clickbusacessivel.core.ui.components.EstadoErro(
                "Não consegui falar com o serviço: ${vm.erroConexao}. Verifique se a API está ligada.",
                aoTentarNovamente = { vm.tentarNovamente() }
            )
            Spacer(Modifier.height(Dimens.space16))
        }

        Spacer(Modifier.height(Dimens.space20))

        Cartao {
            Column {
                Text("Sua jornada começa aqui", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(Dimens.space4))
                Text(
                    "Escolha origem, destino e data. A gente mostra as opções e cuida do resto com você.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.InkMuted
                )
                Spacer(Modifier.height(Dimens.space16))
                BotaoPrincipal("Buscar passagens", aoBuscar, icone = Icons.Filled.Search, testTag = "home-buscar")
            }
        }

        Spacer(Modifier.height(Dimens.space16))

        if (vm.avisoVoz.isNotBlank()) {
            FaixaAviso(vm.avisoVoz, br.fiap.clickbusacessivel.core.ui.components.TipoAviso.INFO)
            Spacer(Modifier.height(Dimens.space16))
        }

        CabecalhoSecao("Atalhos")
        BotaoPrincipal("Falar com o assistente", aoFalar, icone = Icons.Filled.Mic, testTag = "home-falar")
        Spacer(Modifier.height(Dimens.space8))
        BotaoSecundario("Minhas viagens", aoVerViagens, icone = Icons.Filled.ConfirmationNumber, testTag = "home-viagens")

        Spacer(Modifier.height(Dimens.space20))

        if (vm.carregandoInicial) {
            br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando("Conectando ao serviço…")
            Spacer(Modifier.height(Dimens.space16))
        }

        if (vm.minhasViagens.isNotEmpty()) {
            val proxima = vm.minhasViagens.first { it.status == "Confirmed" }
            Cartao {
                Column {
                    Text("Próxima viagem", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Dimens.space8))
                    Text(
                        "${proxima.origem} → ${proxima.destino}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(proxima.partidaLabel, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted)
                    Text(
                        "Assento(s) ${proxima.assentos.joinToString(", ")} · ${proxima.precoLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.InkMuted
                    )
                }
            }
        } else {
            FaixaAviso(
                "Protótipo acadêmico: horários, preços e assentos são de demonstração e nenhuma compra movimenta dinheiro.",
                br.fiap.clickbusacessivel.core.ui.components.TipoAviso.ATENCAO
            )
        }

        Spacer(Modifier.height(Dimens.screenBottom))
    }
}
