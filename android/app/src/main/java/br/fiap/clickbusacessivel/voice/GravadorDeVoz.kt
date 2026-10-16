package br.fiap.clickbusacessivel.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Grava um turno de fala e para sozinho quando a pessoa cala a boca — e o que da a sensacao de
 * conversa continua (sem tocar no microfone a cada frase). O audio sai como WAV 16 kHz mono, que e
 * o formato aceito pelo Whisper gratuito da Groq.
 */
class GravadorDeVoz(private val contexto: Context) {

    companion object {
        private const val TAXA = 16_000
        private const val BLOCO = 3_200            // 100 ms de PCM16 mono
        private const val ESPERA_FALA_MS = 6_000   // quanto tempo espera a pessoa comecar
        private const val SILENCIO_FIM_MS = 900    // silencio que encerra o turno
        private const val LIMITE_TURNO_MS = 15_000 // teto de seguranca
        private const val LIMITE_SEM_FALA_MS = 400
    }

    @Volatile
    private var atual: AudioRecord? = null

    /** Interrompe o turno em andamento (a pessoa tocou para parar de ouvir). */
    fun cancelar() { runCatching { atual?.stop() } }

    /** Dados suficientes para valer uma transcricao (evita mandar chiado de fundo). */
    fun temFala(wav: ByteArray): Boolean = wav.size > 44 + 8_000

    /**
     * Grava ate a pessoa parar de falar. Devolve o WAV completo, ou null se nao ouviu nada.
     * [aoFalar] avisa quando a fala comecou (a tela muda de estado antes de terminar o turno).
     */
    suspend fun gravarTurno(aoFalar: () -> Unit = {}): ByteArray? = withContext(Dispatchers.IO) {
        val minimo = AudioRecord.getMinBufferSize(TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val gravador = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(TAXA)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minimo, BLOCO * 4))
                .build()
        }.getOrNull() ?: return@withContext null

        if (runCatching { gravador.startRecording() }.isFailure) {
            runCatching { gravador.release() }
            return@withContext null
        }
        atual = gravador

        val saida = java.io.ByteArrayOutputStream()
        val bloco = ByteArray(BLOCO)
        var falando = false
        var inicio = System.currentTimeMillis()
        var ultimoSom = 0L
        var comecouEm = 0L

        try {
            while (currentCoroutineContext().isActive) {
                val lidos = gravador.read(bloco, 0, bloco.size)
                if (lidos <= 0) continue
                val agora = System.currentTimeMillis()
                val temSom = volumeRms(bloco, lidos) > LIMITE_SEM_FALA_MS

                if (temSom) {
                    if (!falando) {
                        falando = true
                        comecouEm = agora
                        aoFalar()
                    }
                    ultimoSom = agora
                }

                if (falando) {
                    saida.write(bloco, 0, lidos)
                    if (agora - ultimoSom >= SILENCIO_FIM_MS) break
                    if (agora - comecouEm >= LIMITE_TURNO_MS) break
                } else if (agora - inicio >= ESPERA_FALA_MS) {
                    break
                }
            }
        } finally {
            atual = null
            runCatching { gravador.stop() }
            runCatching { gravador.release() }
        }

        val pcm = saida.toByteArray()
        if (!temFala(pcm)) return@withContext null

        // Corta o silencio do comeco e do fim (fora os primeiros 300 ms para nao comer a fala).
        val wav = comCabecalhoWav(pcm)
        wav
    }

    private fun volumeRms(amostras: ByteArray, tamanho: Int): Double {
        var soma = 0.0
        var i = 0
        while (i + 1 < tamanho) {
            val amostra = ((amostras[i + 1].toInt() shl 8) or (amostras[i].toInt() and 0xFF)).toShort().toDouble()
            soma += amostra * amostra
            i += 2
        }
        val quantidade = (tamanho / 2).coerceAtLeast(1)
        return sqrt(soma / quantidade)
    }

    private fun comCabecalhoWav(pcm: ByteArray, canais: Int = 1, bits: Int = 16): ByteArray {
        val tamanho = pcm.size
        val buffer = ByteBuffer.allocate(44 + tamanho).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + tamanho)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(canais.toShort())
        buffer.putInt(TAXA)
        buffer.putInt(TAXA * canais * bits / 8)
        buffer.putShort((canais * bits / 8).toShort())
        buffer.putShort(bits.toShort())
        buffer.put("data".toByteArray())
        buffer.putInt(tamanho)
        buffer.put(pcm)
        return buffer.array()
    }
}
