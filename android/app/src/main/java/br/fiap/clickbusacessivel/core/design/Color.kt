package br.fiap.clickbusacessivel.core.design

import androidx.compose.ui.graphics.Color

/**
 * Paleta da marca combinando ClickBus e FIAP.
 *
 * Base factual (identidade real das duas marcas):
 *  - ClickBus (rebranding 2023, agencia Ana Couto): roxo protagonista #A528FF, mauve #DCADFF,
 *    azul Endeavour #085DA8, teal #A3DEDE e verde #20B16D.
 *  - FIAP: magenta #ED145B, preto atomico #0E0F10, cinza overcast #75838B,
 *    azul ultrasonic #ACC1CC, prata frosted #BDBFC7 e cinza sweet #D9D9D9.
 *
 * Regra de uso: o roxo ClickBus conduz a acao principal (produto e da ClickBus) e o magenta FIAP
 * entra como acento institucional. Tons de texto foram escolhidos para passar em AA (4,5:1) —
 * os pares estao cobertos por teste automatizado em `BrandContrastTest`.
 */
object ClickBusBrand {
    val ElectricViolet = Color(0xFFA528FF)
    val VioletPressed = Color(0xFF8A1FD6)
    val VioletDeep = Color(0xFF4A0F79)      // texto roxo sobre fundo claro (>= 10:1)
    val VioletTint = Color(0xFFF8F0FF)
    val VioletSoft = Color(0xFFEBD9FF)
    val Mauve = Color(0xFFDCADFF)

    val EndeavourBlue = Color(0xFF085DA8)
    val BlueTint = Color(0xFFE7F1FA)
    val Teal = Color(0xFFA3DEDE)
    val GreenBrand = Color(0xFF20B16D)

    val LegacyRed = Color(0xFFED1C24)
}

object FiapBrand {
    val Magenta = Color(0xFFED145B)
    val MagentaText = Color(0xFFC60E4A)     // variante legivel em texto (>= 4,5:1)
    val MagentaTint = Color(0xFFFFE7EE)
    val AtomicBlack = Color(0xFF0E0F10)
    val OvercastGray = Color(0xFF75838B)
    val Ultrasonic = Color(0xFFACC1CC)
    val FrostedSilver = Color(0xFFBDBFC7)
    val SweetGrey = Color(0xFFD9D9D9)
}

/** Tokens semanticos usados pelos componentes (nunca cor crua direto na tela). */
object AppColors {
    val Ink = FiapBrand.AtomicBlack
    val InkMuted = Color(0xFF5A6672)        // texto secundario legivel em AA
    val Border = FiapBrand.Ultrasonic
    val Divider = FiapBrand.SweetGrey
    val Surface = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF6F7F9)
    val SurfaceBrand = ClickBusBrand.VioletTint

    val Success = Color(0xFF127A47)
    val SuccessTint = Color(0xFFE4F5EC)
    val Warning = Color(0xFF8A6100)
    val WarningTint = Color(0xFFFFF6DD)
    val Error = Color(0xFFB3261E)
    val ErrorTint = Color(0xFFFFEBEE)
    val Info = ClickBusBrand.EndeavourBlue
    val InfoTint = ClickBusBrand.BlueTint

    // Painel escuro (cabecalho de destaque, faixa de embarque)
    val DarkSurface = Color(0xFF1B1030)
    val DarkOnSurface = Color(0xFFF4EEFF)
}
