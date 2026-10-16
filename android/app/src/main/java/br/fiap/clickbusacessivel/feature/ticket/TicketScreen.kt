package br.fiap.clickbusacessivel.feature.ticket

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.EstadoCarregando
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.ui.AppViewModel

@Composable
fun TicketScreen(vm: AppViewModel, aoVerViagens: () -> Unit) {
    val bilhete = vm.bilhete
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Seu bilhete", "Apresente este código no embarque simulado.")

        if (bilhete == null) {
            EstadoCarregando("Carregando seu bilhete…")
            return@Column
        }

        Cartao(Modifier.testTag("cartao-bilhete")) {
            Column {
                Text("Código ${bilhete.codigo}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Dimens.space8))
                LinhaResumo("Trajeto", bilhete.trajeto)
                LinhaResumo("Passageiro", bilhete.passageiro)
                LinhaResumo("Partida", bilhete.partidaLabel)
                LinhaResumo("Assentos", bilhete.assentos.joinToString(", "))
                Spacer(Modifier.height(Dimens.space12))
                val imagem = remember(bilhete.qrDataUri) {
                    val base64 = bilhete.qrDataUri.substringAfter("base64,", "")
                    if (base64.isBlank()) null else runCatching {
                        val bytes = Base64.decode(base64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }.getOrNull()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (imagem != null) {
                        Image(
                            bitmap = imagem.asImageBitmap(),
                            contentDescription = "Código QR do bilhete ${bilhete.codigo}, apenas demonstrativo",
                            modifier = Modifier.size(196.dp)
                        )
                    }
                }
                Spacer(Modifier.height(Dimens.space8))
                Text(bilhete.aviso, style = MaterialTheme.typography.bodySmall, color = AppColors.InkMuted)
            }
        }

        Spacer(Modifier.height(Dimens.space16))
        CabecalhoSecao("Embarque")
        val embarque = vm.embarque
        if (embarque == null) {
            EstadoCarregando("Buscando informações de embarque…")
        } else {
            Cartao {
                Column {
                    Text(embarque.situacao, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(Dimens.space8))
                    LinhaResumo("Plataforma", embarque.plataforma)
                    LinhaResumo("Portão", embarque.portao)
                    LinhaResumo("Início", embarque.inicioEmbarque)
                    LinhaResumo("Atualizado", embarque.atualizadoEm)
                    Spacer(Modifier.height(Dimens.space8))
                    FaixaAviso(embarque.instrucoes, TipoAviso.INFO)
                    Spacer(Modifier.height(Dimens.space8))
                    Text(embarque.aviso, style = MaterialTheme.typography.bodySmall, color = AppColors.InkMuted)
                }
            }
        }

        Spacer(Modifier.height(Dimens.space16))
        BotaoSecundario("Ver minhas viagens", aoVerViagens, testTag = "bilhete-ver-viagens")
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}
