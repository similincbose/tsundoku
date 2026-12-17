package app.tsundoku.book.reader.ui.covers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.tsundoku.book.reader.utils.CoverUrls
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.LocalPlatformContext
import coil3.decode.BlackholeDecoder
import coil3.intercept.Interceptor
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.crossfade
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The platform's HTTP engine, set up for covers: many small files spread over
 * dozens of archive.org servers. The defaults fetch 4 or 5 at a time from one
 * server, and Android's keeps only 5 idle connections, so most covers paid for
 * a new connection (0.5 to 1.5 s).
 */
internal expect fun coverHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient

internal const val COVERS_PER_HOST = 16

@OptIn(ExperimentalCoilApi::class)
fun coverImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(ArchiveCovers)
        add(
            KtorNetworkFetcherFactory(
                httpClient = {
                    coverHttpClient {
                        install(HttpTimeout) {
                            connectTimeoutMillis = 8_000
                            socketTimeoutMillis = 10_000
                        }
                    }
                },
                // A cover scrolled to while it's being prefetched waits for that download
                concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() }
            )
        )
    }
    // BookCover does its own fade
    .crossfade(false)
    .build()

/**
 * Asks archive.org for a cover directly, saving the redirect through Open
 * Library, and goes back to Open Library's address if that fails. Both caches
 * stay keyed by Open Library's address, whichever one answered.
 */
internal object ArchiveCovers : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String
        val archiveUrl = url?.let(CoverUrls::archiveUrl) ?: return chain.proceed()
        val direct = request.newBuilder().data(archiveUrl).memoryCacheKey(url).diskCacheKey(url).build()
        val result = chain.withRequest(direct).proceed()
        return if (result is ErrorResult) chain.proceed() else result
    }
}

/**
 * Saves covers to disk before they're scrolled to, a few at a time so those on
 * screen come first. Stops when the caller leaves the screen.
 */
@Composable
fun PrefetchCovers(urls: List<String>) {
    val context = LocalPlatformContext.current
    LaunchedEffect(urls) {
        val loader = SingletonImageLoader.get(context)
        val permits = Semaphore(PREFETCH_AT_ONCE)
        urls.filterNot { it in prefetched }.forEach { url ->
            launch {
                permits.withPermit {
                    if (loader.execute(prefetchRequest(context, url)) is SuccessResult) prefetched += url
                }
            }
        }
    }
}

/** [PrefetchCovers] for a list of anything with a cover, given how to find its address. */
@Composable
fun <T> PrefetchCovers(books: List<T>, url: (T) -> String?) {
    PrefetchCovers(remember(books) { books.mapNotNull(url).distinct() })
}

private fun prefetchRequest(context: PlatformContext, url: String): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    // To disk only: decoding covers nobody may look at would push others out of memory
    .memoryCachePolicy(CachePolicy.DISABLED)
    .decoderFactory(BlackholeDecoder.Factory())
    .build()

/** Saved since the app started, so going back to a screen doesn't check them all again. Main thread only. */
private val prefetched = HashSet<String>()

private const val PREFETCH_AT_ONCE = 6
