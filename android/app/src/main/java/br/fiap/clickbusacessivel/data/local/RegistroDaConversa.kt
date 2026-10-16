package br.fiap.clickbusacessivel.data.local

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Registro da conversa em arquivo, para diagnostico — NADA disso aparece na tela do aplicativo.
 * Fica em files/voz.log, limitado a [LIMITE_BYTES]: quando enche, mantem so as linhas mais recentes,
 * entao o espaco usado nunca cresce sem controle.
 */
class RegistroDaConversa(context: Context) {

    private val arquivo = File(context.applicationContext.filesDir, "voz.log")
    private val instante = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss")

    @Synchronized
    fun registrar(origem: String, texto: String) {
        runCatching {
            val linha = "${LocalDateTime.now().format(instante)} [$origem] ${texto.replace("\n", " ").take(300)}\n"
            arquivo.appendText(linha)
            if (arquivo.length() > LIMITE_BYTES) aparar()
        }
    }

    /** Mantem o arquivo pequeno: guarda apenas as ultimas linhas. */
    private fun aparar() {
        val linhas = arquivo.readLines()
        val manter = linhas.takeLast(LINHAS_MANTIDAS)
        arquivo.writeText(manter.joinToString("\n", postfix = "\n"))
    }

    fun caminho(): String = arquivo.absolutePath

    fun tamanhoLegivel(): String {
        val kb = arquivo.length() / 1024.0
        return if (kb < 1) "${arquivo.length()} bytes" else String.format("%.1f KB", kb)
    }

    companion object {
        const val LIMITE_BYTES = 64L * 1024
        const val LINHAS_MANTIDAS = 250
    }
}
