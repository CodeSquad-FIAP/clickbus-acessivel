package br.fiap.clickbusacessivel.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.voice.EstadoVoz
import kotlin.math.cos
import kotlin.math.sin

/**
 * O orbe da conversa: um globo de luz lilas que respira devagar e muda de cor conforme o estado.
 * Referencia visual: o modo de voz do ChatGPT (fundo preto + orbe luminoso no centro).
 * Ele e o proprio botao de microfone (alvo grande) e o estado vai no texto acessivel.
 */
@Composable
fun OrbeVoz(
    estado: EstadoVoz,
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
    tamanho: Dp = 264.dp
) {
    val cores = PaletaDoOrbe.para(estado)
    val ativo = estado == EstadoVoz.OUVINDO || estado == EstadoVoz.PROCESSANDO || estado == EstadoVoz.FALANDO
    val ciclo = when (estado) {
        EstadoVoz.FALANDO -> 1100
        EstadoVoz.OUVINDO -> 1500
        EstadoVoz.PROCESSANDO -> 1800
        EstadoVoz.CONECTANDO -> 2600
        else -> 3600
    }

    val transicao = rememberInfiniteTransition(label = "orbe")
    // Respiro: o orbe cresce e diminui de leve, sem exagero.
    val respiro by transicao.animateFloat(
        initialValue = 1.00f,
        targetValue = if (ativo) 1.05f else 1.025f,
        animationSpec = infiniteRepeatable(tween(ciclo, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "respiro"
    )
    // Movimento "liquido": duas manchas deslizam em direcoes diferentes dentro do globo.
    val t by transicao.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(9000, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart),
        label = "giro"
    )
    val brilho by transicao.animateFloat(
        initialValue = 0.75f,
        targetValue = if (ativo) 1.25f else 0.95f,
        animationSpec = infiniteRepeatable(tween(ciclo * 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "brilho"
    )

    Box(
        modifier
            .size(tamanho)
            .testTag("botao-microfone")
            .semantics {
                contentDescription = "Microfone. ${estado.descricao}. Toque para ${if (ativo) "parar" else "falar"}."
            }
            .clickable(role = Role.Button) { aoTocar() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(tamanho)) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val escala = respiro

            // 1) brilho de fundo: halo suave que sai do circulo (sem borda dura)
            desenharGlobo(c, r * 1.35f * escala, listOf(cores.halo.copy(alpha = 0.30f * brilho), Color.Transparent))

            // 2) duas manchas internas, deslocadas, dao o efeito de liquido
            val deslocamento = r * 0.22f
            desenharGlobo(c, r * 0.95f * escala,
                listOf(Color.Transparent, cores.mancha.copy(alpha = 0.55f), Color.Transparent),
                offset = Offset(cos(t) * deslocamento, sin(t) * deslocamento))
            desenharGlobo(c, r * 0.90f * escala,
                listOf(Color.Transparent, cores.mancha2.copy(alpha = 0.50f), Color.Transparent),
                offset = Offset(cos(t + 2.2f) * deslocamento, sin(t + 2.2f) * deslocamento))

            // 3) corpo: nucleo claro no alto, borda mais saturada embaixo
            desenharGlobo(c, r * 0.97f * escala,
                listOf(cores.nucleo, cores.meio, cores.borda),
                centroDoGradiente = Offset(c.x - r * 0.18f, c.y - r * 0.26f))
        }

        Icon(
            imageVector = if (ativo) Icons.Filled.Mic else Icons.Filled.MicOff,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (ativo) 0.92f else 0.55f),
            modifier = Modifier.size(58.dp)
        )
    }
}

private fun DrawScope.desenharGlobo(
    centro: Offset,
    raio: Float,
    cores: List<Color>,
    offset: Offset = Offset.Zero,
    centroDoGradiente: Offset? = null
) {
    if (raio <= 0f) return
    val ponto = centro + offset
    drawCircle(
        brush = Brush.radialGradient(
            colors = cores,
            center = centroDoGradiente?.plus(offset) ?: ponto,
            radius = raio
        ),
        radius = raio,
        center = ponto
    )
}

/** Cores do orbe por estado: sempre claras e luminosas, como o modo de voz do ChatGPT. */
private object PaletaDoOrbe {
    data class Cores(val nucleo: Color, val meio: Color, val borda: Color, val halo: Color, val mancha: Color, val mancha2: Color)

    fun para(estado: EstadoVoz): Cores = when (estado) {
        EstadoVoz.OUVINDO -> Cores(
            Color(0xFFFFFFFF), Color(0xFFCBA6FF), Color(0xFFA528FF),
            Color(0xFFB77CFF), Color(0xFFE7D4FF), Color(0xFF9A5CFF)
        )
        EstadoVoz.FALANDO -> Cores(
            Color(0xFFFFF7FB), Color(0xFFFFA7CC), Color(0xFFED145B),
            Color(0xFFFF7FB0), Color(0xFFFFD1E4), Color(0xFFE0518F)
        )
        EstadoVoz.PROCESSANDO -> Cores(
            Color(0xFFF7F3FF), Color(0xFFBCA9FF), Color(0xFF7C4DFF),
            Color(0xFF9E86FF), Color(0xFFDDD2FF), Color(0xFF7C4DFF)
        )
        EstadoVoz.CONECTANDO -> Cores(
            Color(0xFFF4ECFF), Color(0xFFC0A8E8), Color(0xFF8464C4),
            Color(0xFFA48CCB), Color(0xFFDFD2F2), Color(0xFF9478CE)
        )
        EstadoVoz.ERRO -> Cores(
            Color(0xFFFFF1F2), Color(0xFFFFA6AD), Color(0xFFB3261E),
            Color(0xFFFF8A93), Color(0xFFFFD3D7), Color(0xFFD9534F)
        )
        EstadoVoz.DESLIGADO -> Cores(
            Color(0xFFF6EEFF), Color(0xFFC3A6F5), Color(0xFF9268E0),
            Color(0xFFB08CF0), Color(0xFFE2D2FB), Color(0xFF9D74E8)
        )
    }
}
