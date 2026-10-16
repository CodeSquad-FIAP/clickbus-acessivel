package br.fiap.clickbusacessivel.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garante que a identidade visual use exatamente as cores das duas marcas e que os pares de
 * texto/fundo usados na interface passem em WCAG AA (4,5:1 para texto normal).
 */
class BrandPaletteTest {

    @Test
    fun `cores do ClickBus sao as da identidade atual da marca`() {
        assertEquals(0xFFA528FF.toInt(), ClickBusBrand.ElectricViolet.toArgb())
        assertEquals(0xFFDCADFF.toInt(), ClickBusBrand.Mauve.toArgb())
        assertEquals(0xFF085DA8.toInt(), ClickBusBrand.EndeavourBlue.toArgb())
        assertEquals(0xFFA3DEDE.toInt(), ClickBusBrand.Teal.toArgb())
        assertEquals(0xFF20B16D.toInt(), ClickBusBrand.GreenBrand.toArgb())
    }

    @Test
    fun `cores da FIAP sao as da identidade institucional`() {
        assertEquals(0xFFED145B.toInt(), FiapBrand.Magenta.toArgb())
        assertEquals(0xFF0E0F10.toInt(), FiapBrand.AtomicBlack.toArgb())
        assertEquals(0xFF75838B.toInt(), FiapBrand.OvercastGray.toArgb())
        assertEquals(0xFFACC1CC.toInt(), FiapBrand.Ultrasonic.toArgb())
        assertEquals(0xFFBDBFC7.toInt(), FiapBrand.FrostedSilver.toArgb())
        assertEquals(0xFFD9D9D9.toInt(), FiapBrand.SweetGrey.toArgb())
    }

    @Test
    fun `texto branco sobre o roxo da marca passa em AA`() {
        assertTrue(contraste(Color.White, ClickBusBrand.ElectricViolet) >= 4.5)
    }

    @Test
    fun `textos sobre as superficies do app passam em AA`() {
        val pares = listOf(
            "texto principal" to (AppColors.Ink to AppColors.Surface),
            "texto secundario" to (AppColors.InkMuted to AppColors.Surface),
            "texto secundario sobre fundo suave" to (AppColors.InkMuted to AppColors.SurfaceMuted),
            "link roxo sobre branco" to (ClickBusBrand.VioletDeep to Color.White),
            "magenta institucional em texto" to (FiapBrand.MagentaText to Color.White),
            "texto sobre o painel escuro" to (AppColors.DarkOnSurface to AppColors.DarkSurface)
        )
        pares.forEach { (nome, cores) ->
            val razao = contraste(cores.first, cores.second)
            assertTrue("$nome tem contraste ${"%.2f".format(razao)}:1 (minimo 4,5:1)", razao >= 4.5)
        }
    }

    @Test
    fun `avisos coloridos tambem passam em AA`() {
        val pares = listOf(
            "informacao" to (AppColors.Info to AppColors.InfoTint),
            "sucesso" to (AppColors.Success to AppColors.SuccessTint),
            "atencao" to (AppColors.Warning to AppColors.WarningTint),
            "erro" to (AppColors.Error to AppColors.ErrorTint)
        )
        pares.forEach { (nome, cores) ->
            val razao = contraste(cores.first, cores.second)
            assertTrue("aviso de $nome tem contraste ${"%.2f".format(razao)}:1 (minimo 4,5:1)", razao >= 4.5)
        }
    }

    /** Razao de contraste da WCAG 2.2: (L1 + 0,05) / (L2 + 0,05). */
    private fun contraste(a: Color, b: Color): Double {
        val la = luminancia(a)
        val lb = luminancia(b)
        val claro = maxOf(la, lb)
        val escuro = minOf(la, lb)
        return (claro + 0.05) / (escuro + 0.05)
    }

    private fun luminancia(cor: Color): Double {
        fun canal(valor: Float): Double {
            val v = valor.toDouble()
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * canal(cor.red) + 0.7152 * canal(cor.green) + 0.0722 * canal(cor.blue)
    }
}
