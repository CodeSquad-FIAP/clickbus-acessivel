package br.fiap.clickbusacessivel.data.local

import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.ReservaLocal
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Guarda as reservas num arquivo do proprio aplicativo (sem banco, sem servidor). */
class ArmazemEmArquivo(private val arquivo: File) : ArmazemDeReservas {

    private val formato = ListSerializer(ReservaLocal.serializer())

    override fun ler(): List<ReservaLocal> =
        runCatching {
            if (!arquivo.exists()) emptyList()
            else kotlinx.serialization.json.Json.decodeFromString(formato, arquivo.readText())
        }.getOrDefault(emptyList())

    /** Deixa o armazenamento limpo: cada abertura do aplicativo comeca sem compras nem reservas. */
    fun limpar() {
        runCatching { if (arquivo.exists()) arquivo.delete() }
    }

    override fun salvar(reservas: List<ReservaLocal>) {
        runCatching {
            arquivo.parentFile?.mkdirs()
            arquivo.writeText(kotlinx.serialization.json.Json.encodeToString(formato, reservas))
        }
    }
}
