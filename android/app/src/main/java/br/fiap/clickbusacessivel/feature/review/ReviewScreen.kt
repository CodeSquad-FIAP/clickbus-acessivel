package br.fiap.clickbusacessivel.feature.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun ReviewScreen(vm: AppViewModel, aoConfirmar: () -> Unit) {
    val reserva = vm.reserva
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Revisar e confirmar", "Confira os dados antes de concluir a compra.")

        if (reserva == null) {
            FaixaAviso("Prepare a reserva na tela anterior para revisar aqui.", TipoAviso.ATENCAO)
            return@Column
        }

        Cartao {
            Column {
                Text(
                    "${reserva.origem} → ${reserva.destino}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Dimens.space8))
                LinhaResumo("Partida", reserva.partidaLabel)
                LinhaResumo("Duração", reserva.duracao)
                LinhaResumo("Assentos", reserva.assentos.joinToString(", "))
                LinhaResumo("Passageiro", vm.nomePassageiro)
                LinhaResumo("Total", reserva.precoLabel)
                Spacer(Modifier.height(Dimens.space8))
            }
        }

        Spacer(Modifier.height(Dimens.space12))
        FaixaAviso(
            "Nenhum dado de cartão fica armazenado neste aplicativo.",
            TipoAviso.INFO
        )

        Spacer(Modifier.height(Dimens.space16))
        FaixaAviso(
            "Para concluir, diga \"sim, confirmo\" ou toque no botão abaixo. Um \"sim\" genérico não conclui a compra.",
            TipoAviso.ATENCAO
        )
        Spacer(Modifier.height(Dimens.space12))

        if (vm.erroConfirmacao != null) {
            FaixaAviso(vm.erroConfirmacao!!, TipoAviso.ERRO)
            Spacer(Modifier.height(Dimens.space12))
        }

        if (reserva.status == "Confirmed") {
            // ja comprado: o caminho adiante e explicito, nunca automatico
            CabecalhoSecao(
                "Compra confirmada",
                reserva.codigo?.let { "Código $it — esta viagem já foi comprada." } ?: "Seu bilhete está pronto."
            )
            BotaoPrincipal(
                texto = "Ver bilhete e embarque",
                aoClicar = aoConfirmar,
                testTag = "botao-ver-bilhete"
            )
        } else {
            BotaoPrincipal(
                texto = if (vm.confirmando) "Confirmando…" else "Sim, confirmo a compra",
                aoClicar = { vm.confirmarCompra("sim, confirmo") },
                carregando = vm.confirmando,
                testTag = "botao-confirmar"
            )
        }
        Spacer(Modifier.height(Dimens.space8))
        BotaoSecundario("Descartar reserva", { vm.limparMensagem() })
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}
