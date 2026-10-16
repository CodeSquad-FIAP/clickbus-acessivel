package br.fiap.clickbusacessivel.core.design

import androidx.compose.ui.unit.dp

/**
 * Escala de espacamento e medidas. Tudo em multiplos de 4 dp para manter o ritmo visual,
 * com alvos de toque acima do minimo recomendado (48 dp) por causa do publico-alvo.
 */
object Dimens {
    val space2 = 2.dp
    val space4 = 4.dp
    val space8 = 8.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space20 = 20.dp
    val space24 = 24.dp
    val space32 = 32.dp
    val space40 = 40.dp

    val screenHorizontal = 20.dp
    val screenTop = 16.dp
    val screenBottom = 32.dp

    /** Altura minima de qualquer elemento tocavel. */
    val touchTarget = 48.dp
    val touchTargetLarge = 56.dp

    val radiusSmall = 10.dp
    val radiusMedium = 16.dp
    val radiusLarge = 22.dp
    val radiusPill = 999.dp

    val iconSmall = 18.dp
    val iconMedium = 24.dp
    val iconLarge = 32.dp

    val borderThin = 1.dp
    val borderThick = 2.dp
    val elevation = 2.dp
}
