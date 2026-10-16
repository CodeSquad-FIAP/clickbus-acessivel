package br.fiap.clickbusacessivel.feature.trips

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando
import br.fiap.clickbusacessivel.core.ui.components.EstadoErro
import br.fiap.clickbusacessivel.core.ui.components.EstadoVazio
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun MyTripsScreen(vm: AppViewModel, aoVerBilhete: (String, String) -> Unit) {
    LaunchedEffect(Unit) { vm.carregarMinhasViagens() }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Minhas viagens", "Consulte, veja o bilhete, remarque ou cancele.")

        if (!vm.mensagemSucesso.isNullOrBlank()) {
            FaixaAviso(vm.mensagemSucesso!!, TipoAviso.SUCESSO)
            Spacer(Modifier.height(Dimens.space12))
        }
        if (vm.erroViagens != null) {
            FaixaAviso(vm.erroViagens!!, TipoAviso.ERRO)
            Spacer(Modifier.height(Dimens.space12))
        }

        when {
            vm.carregandoViagens && vm.minhasViagens.isEmpty() -> EstadoCarregando("Buscando suas viagens…")
            vm.minhasViagens.isEmpty() && vm.erroViagens != null ->
                EstadoErro(vm.erroViagens!!) { vm.carregarMinhasViagens() }
            vm.minhasViagens.isEmpty() -> EstadoVazio(
                titulo = "Nenhuma viagem por aqui",
                mensagem = "Quando você comprar uma passagem, ela aparece nesta lista com o bilhete e o embarque.",
                textoAcao = "Atualizar lista",
                aoAcao = { vm.carregarMinhasViagens() }
            )
            else -> vm.minhasViagens.forEach { reserva ->
                CartaoViagem(reserva, vm, aoVerBilhete)
                Spacer(Modifier.height(Dimens.space12))
            }
        }

        Spacer(Modifier.height(Dimens.space8))
        BotaoSecundario("Atualizar lista", { vm.carregarMinhasViagens() })
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

@Composable
private fun CartaoViagem(reserva: Reserva, vm: AppViewModel, aoVerBilhete: (String, String) -> Unit) {
    var confirmacao by remember { mutableStateOf("") }

    Cartao(Modifier.testTag("minha-viagem-${reserva.id}")) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${reserva.origem} → ${reserva.destino}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    reserva.statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reserva.status == "Confirmed") AppColors.Success else AppColors.InkMuted
                )
            }
            Spacer(Modifier.height(Dimens.space8))
            LinhaResumo("Partida", reserva.partidaLabel)
            LinhaResumo("Assentos", reserva.assentos.joinToString(", "))
            LinhaResumo("Valor", reserva.precoLabel)
            reserva.codigo?.let { LinhaResumo("Código", it) }
            reserva.reembolsoLabel?.let { LinhaResumo("Reembolso", it) }
            Spacer(Modifier.height(Dimens.space8))
            Text(reserva.proximoPasso, style = MaterialTheme.typography.bodySmall, color = AppColors.InkMuted)

            if (reserva.status == "Confirmed") {
                Spacer(Modifier.height(Dimens.space12))
                BotaoSecundario("Ver bilhete e embarque", { aoVerBilhete(reserva.viagemId, reserva.id) })

                Spacer(Modifier.height(Dimens.space12))
                if (vm.cotacao == null) {
                    BotaoSecundario("Cancelar viagem", { vm.carregarCotacao(reserva.id) })
                } else {
                    FaixaAviso(
                        "Ao cancelar: taxa simulada de ${vm.cotacao!!.taxaLabel} (${vm.cotacao!!.taxaPercentual}%) e " +
                            "reembolso de ${vm.cotacao!!.reembolsoLabel}. ${vm.cotacao!!.explicacao}",
                        TipoAviso.ATENCAO
                    )
                    Spacer(Modifier.height(Dimens.space8))
                    CampoTexto(
                        rotulo = "Escreva \"sim, confirmo\" para cancelar",
                        valor = confirmacao,
                        aoMudar = { confirmacao = it },
                        ajuda = "Cancelamento só acontece com confirmação explícita.",
                        testTag = "campo-cancelamento"
                    )
                    BotaoPrincipal(
                        texto = if (vm.processandoGestao) "Processando…" else "Sim, confirmo o cancelamento",
                        aoClicar = { vm.cancelarViagem(reserva.id, confirmacao) },
                        carregando = vm.processandoGestao,
                        testTag = "botao-cancelar"
                    )
                }
            }
        }
    }
}
