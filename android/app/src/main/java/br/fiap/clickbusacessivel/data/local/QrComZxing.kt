package br.fiap.clickbusacessivel.data.local

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import br.fiap.clickbusacessivel.local.GeradorDeQr
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.io.ByteArrayOutputStream

/** Desenha o QR do bilhete no aparelho (mesmo conteudo que o servidor gerava). */
class QrComZxing(private val tamanho: Int = 512) : GeradorDeQr {

    override fun dataUri(conteudo: String): String {
        val matriz = MultiFormatWriter().encode(conteudo, BarcodeFormat.QR_CODE, tamanho, tamanho)
        val bitmap = Bitmap.createBitmap(tamanho, tamanho, Bitmap.Config.ARGB_8888)
        for (x in 0 until tamanho) {
            for (y in 0 until tamanho) {
                bitmap.setPixel(x, y, if (matriz[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        val saida = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, saida)
        val base64 = Base64.encodeToString(saida.toByteArray(), Base64.NO_WRAP)
        return "data:image/png;base64,$base64"
    }
}
