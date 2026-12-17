package app.tsundoku.book.reader.ui.covers

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher

internal actual fun coverHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            dispatcher(Dispatcher().apply { maxRequestsPerHost = COVERS_PER_HOST })
        }
    }
    configure()
}
