package app.tsundoku.book.reader.server

/** Settings from the environment (the .env file in Docker). */
data class Config(
    val port: Int,
    val openRouterKey: String,
    val appToken: String,
    val model: String,
    val requestsPerHour: Int,
    /** Requests an hour from everyone together: the ceiling on spending if the app token is copied. */
    val globalRequestsPerHour: Int,
    /** Where the mood cache is saved between restarts; null keeps it in memory only. */
    val cacheDir: String?
) {
    companion object {
        const val DEFAULT_MODEL = "google/gemini-3.5-flash-lite"
        private const val MIN_TOKEN_LENGTH = 32

        fun fromEnvironment(env: Map<String, String> = System.getenv()): Config {
            val key = env["OPENROUTER_API_KEY"].orEmpty().trim()
            val token = env["APP_TOKEN"].orEmpty().trim()
            require(key.isNotEmpty()) { "Set OPENROUTER_API_KEY." }
            require(token.length >= MIN_TOKEN_LENGTH) { "Set APP_TOKEN to at least $MIN_TOKEN_LENGTH characters (openssl rand -hex 32)." }
            return Config(
                port = env["PORT"]?.toIntOrNull() ?: 8787,
                openRouterKey = key,
                appToken = token,
                model = env["OPENROUTER_MODEL"]?.trim()?.ifEmpty { null } ?: DEFAULT_MODEL,
                requestsPerHour = env["REQUESTS_PER_HOUR"]?.toIntOrNull() ?: 60,
                globalRequestsPerHour = env["GLOBAL_REQUESTS_PER_HOUR"]?.toIntOrNull() ?: 300,
                cacheDir = env["CACHE_DIR"]?.trim()?.ifEmpty { null }
            )
        }
    }
}
