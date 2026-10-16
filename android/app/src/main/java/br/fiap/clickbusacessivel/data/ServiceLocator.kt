package br.fiap.clickbusacessivel.data

import android.content.Context
import br.fiap.clickbusacessivel.data.remote.ApiClient
import br.fiap.clickbusacessivel.data.repository.AuthRepository
import br.fiap.clickbusacessivel.data.repository.BookingsRepository
import br.fiap.clickbusacessivel.data.repository.TripsRepository
import br.fiap.clickbusacessivel.data.repository.VoiceRepository
import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import br.fiap.clickbusacessivel.voice.GeminiVoiceClient
import br.fiap.clickbusacessivel.voice.GravadorDeVoz
import br.fiap.clickbusacessivel.voice.LocalVoiceEngine
import br.fiap.clickbusacessivel.voice.MotorDeVozTempoReal
import br.fiap.clickbusacessivel.voice.RealtimeVoiceClient
import br.fiap.clickbusacessivel.voice.VoiceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Montagem unica das dependencias (mesmo papel do container de Injecao de Dependencia do backend).
 */
object ServiceLocator {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var api: ApiClient private set
    lateinit var trips: TripsRepository private set
    lateinit var auth: AuthRepository private set
    lateinit var bookings: BookingsRepository private set
    lateinit var voiceRepo: VoiceRepository private set
    lateinit var voice: VoiceController private set

    private var realtime: MotorDeVozTempoReal? = null
    private var gemini: MotorDeVozTempoReal? = null
    private var local: LocalVoiceEngine? = null
    private var gravador: GravadorDeVoz? = null

    fun init(context: Context) {
        if (::api.isInitialized) return
        val app = context.applicationContext
        api = ApiClient()
        trips = TripsRepository(api)
        auth = AuthRepository(api)
        bookings = BookingsRepository(api)
        voiceRepo = VoiceRepository(api)
        realtime = RealtimeVoiceClient(app, voiceRepo, escopo)   // OpenAI Realtime (WebRTC, pago)
        gemini = GeminiVoiceClient(app, voiceRepo, escopo)       // Gemini Live (WebSocket, gratuito)
        local = LocalVoiceEngine(app)
        gravador = GravadorDeVoz(app)
        voice = VoiceController(escopo)
    }

    /**
     * Define o modo de voz com base na sessao devolvida pelo backend: Gemini Live quando a sessao
     * vem do provedor gratuito, OpenAI Realtime quando vier da Realtime API, voz do aparelho sem chave.
     */
    fun configurarVoz(sessao: SessaoVoz, transcricaoNoServidor: Boolean = false) {
        val motorTempoReal = if (sessao.modo.contains("gemini", ignoreCase = true)) gemini else realtime
        voice.configurar(sessao, motorTempoReal, local, gravador, transcricaoNoServidor)
    }
}
