package app.tsundoku.book.reader.ui.covers

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin

internal actual fun coverHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(Darwin) {
    engine {
        configureSession { HTTPMaximumConnectionsPerHost = COVERS_PER_HOST.toLong() }
    }
    configure()
}
