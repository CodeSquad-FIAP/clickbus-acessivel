package br.fiap.clickbusacessivel.feature.seats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando
import br.fiap.clickbusacessivel.core.ui.components.EstadoErro
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.domain.model.Assento
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun SeatScreen(vm: AppViewModel, aoPreparar: () -> Unit) {
    val viagem = vm.detalhe
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Escolher assentos", viagem?.let { "${it.viaacao} · ${it.partidaLabel}" })

        when {
            vm.carregandoDetalhe -> EstadoCarregando("Carregando a viagem…")
            vm.erroDetalhe != null -> EstadoErro(vm.erroDetalhe!!) { viagem?.let { vm.abrirViagem(it.id) } }
            viagem == null -> EstadoErro("Escolha uma viagem para continuar.") { }
            else -> {
                Cartao {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${viagem.origem} → ${viagem.destino}",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(Dimens.space8))
                        LinhaResumo("Partida", viagem.partidaLabel)
                        LinhaResumo("Chegada", viagem.chegadaLabel)
                        LinhaResumo("Classe", viagem.classe)
                        LinhaResumo("Por pessoa", viagem.precoLabel)
                    }
                }

                Spacer(Modifier.height(Dimens.space16))
                Text(
                    "Assentos (${vm.assentosEscolhidos.size} de ${vm.passageiros} escolhidos)",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(Dimens.space8))
                GradeAssentos(viagem.assentos, vm.assentosEscolhidos.toSet()) { numero -> vm.alternarAssento(numero) }
                Spacer(Modifier.height(Dimens.space12))
                LegendaDosAssentos()
                Spacer(Modifier.height(Dimens.space8))
                Text(
                    "Assento riscado está ocupado e não pode ser escolhido; o leitor de tela também anuncia o estado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.InkMuted
                )

                Spacer(Modifier.height(Dimens.space16))
                LinhaResumo("Passageiro", vm.nomePassageiro)
                Text(
                    "O nome vem da sua conta e já sai no bilhete.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.InkMuted
                )

                if (vm.erroReserva != null) {
                    FaixaAviso(vm.erroReserva!!, TipoAviso.ERRO)
                    Spacer(Modifier.height(Dimens.space12))
                }

                BotaoPrincipal(
                    texto = if (vm.preparandoReserva) "Preparando reserva…" else "Revisar e continuar",
                    aoClicar = { vm.prepararReserva(); aoPreparar() },
                    carregando = vm.preparandoReserva,
                    habilitado = vm.assentosEscolhidos.isNotEmpty() && vm.nomePassageiro.isNotBlank(),
                    testTag = "botao-preparar"
                )
            }
        }
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

/** Legenda: mostra os tres estados em quadradinhos, sem texto apertado dentro do assento. */
@Composable
private fun LegendaDosAssentos() {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16), verticalAlignment = Alignment.CenterVertically) {
        ItemDaLegenda("Livre", MaterialTheme.colorScheme.surface, AppColors.Border, AppColors.Ink, false)
        ItemDaLegenda("Ocupado", AppColors.Divider, AppColors.Border, AppColors.InkMuted, true)
        ItemDaLegenda("Escolhido", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, false)
    }
}

@Composable
private fun ItemDaLegenda(
    rotulo: String,
    fundo: androidx.compose.ui.graphics.Color,
    borda: androidx.compose.ui.graphics.Color,
    corDoTexto: androidx.compose.ui.graphics.Color,
    riscado: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(Dimens.space24)
                .background(fundo, RoundedCornerShape(Dimens.radiusSmall))
                .border(Dimens.borderThin, borda, RoundedCornerShape(Dimens.radiusSmall)),
            contentAlignment = Alignment.Center
        ) {
            Text("1", style = MaterialTheme.typography.labelSmall, color = corDoTexto, textDecoration = if (riscado) TextDecoration.LineThrough else null)
        }
        Spacer(Modifier.width(Dimens.space4))
        Text(rotulo, style = MaterialTheme.typography.bodySmall, color = AppColors.InkMuted)
    }
}

/** Grade de assentos: linhas de 6, cada assento e um alvo grande com estado descrito em texto. */
@Composable
private fun GradeAssentos(assentos: List<Assento>, escolhidos: Set<Int>, aoAlternar: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        assentos.chunked(6).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                linha.forEach { assento ->
                    val escolhido = escolhidos.contains(assento.numero)
                    val descricao = when {
                        !assento.disponivel -> "Assento ${assento.numero}, ocupado"
                        escolhido -> "Assento ${assento.numero}, escolhido"
                        else -> "Assento ${assento.numero}, livre"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(Dimens.touchTargetLarge)
                            .testTag("assento-${assento.numero}")
                            .semantics { contentDescription = descricao }
                            .background(
                                when {
                                    !assento.disponivel -> AppColors.Divider
                                    escolhido -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                RoundedCornerShape(Dimens.radiusSmall)
                            )
                            .border(
                                Dimens.borderThin,
                                if (escolhido) MaterialTheme.colorScheme.primary else AppColors.Border,
                                RoundedCornerShape(Dimens.radiusSmall)
                            )
                            .clickable(enabled = assento.disponivel, role = Role.Checkbox) { aoAlternar(assento.numero) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${assento.numero}",
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            textDecoration = if (assento.disponivel) null else TextDecoration.LineThrough,
                            color = when {
                                !assento.disponivel -> AppColors.InkMuted
                                escolhido -> MaterialTheme.colorScheme.onPrimary
                                else -> AppColors.Ink
                            }
                        )
                    }
                }
                repeat(6 - linha.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
