package id.struku.app.cloud

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import id.struku.app.CrashLog
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Gemini lewat Firebase AI Logic. Tidak ada API key di dalam aplikasi: kunci dikelola Firebase.
 * Teks yang dikirim selalu sudah disamarkan oleh [id.struku.app.domain.Redactor].
 *
 * Nama model diambil dari Remote Config ("gemini_model"). Bila Google menghentikan model itu
 * ("no longer available", "not found"), StruKu otomatis mencoba model berikutnya, termasuk model
 * yang disarankan di pesan error, lalu mengingat model yang berhasil selama aplikasi berjalan.
 */
object Gemini {
    fun available(context: Context): Boolean = FirebaseSetup.ready(context)

    enum class Failure(val explain: String) {
        NOT_CONFIGURED("AI cloud belum dipasang (google-services.json tidak ada)."),
        APP_CHECK("AI ditolak pemeriksaan keamanan Firebase (App Check). Untuk build debug: daftarkan token di Privasi > Lanjutan, atau matikan App Check di sana dan set Firebase AI Logic ke Unenforced."),
        MODEL("Model Gemini tidak tersedia. Ganti \"gemini_model\" di Remote Config, mis. ${FirebaseSetup.DEFAULT_MODEL}."),
        API_DISABLED("Firebase AI Logic belum diaktifkan di project Firebase (Build > AI Logic > Get started)."),
        QUOTA("Kuota Gemini sedang habis. Coba lagi nanti."),
        NETWORK("Tidak ada koneksi internet."),
        TIMEOUT("Gemini terlalu lama menjawab."),
        OTHER("AI cloud sedang bermasalah."),
    }

    sealed interface Result {
        data class Ok(val text: String, val model: String) : Result
        data class Fail(val failure: Failure, val detail: String = "") : Result
    }

    /** Model yang terakhir berhasil; dicoba paling dulu. Disimpan supaya tidak mencoba model mati tiap buka app. */
    @Volatile private var working: String? = null
    /** Model yang sudah dinyatakan dihentikan Google; dilewati. */
    private val dead = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile private var loaded = false
    private const val PREFS = "struku_ai"

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            working = working ?: p.getString("working", null)
            dead += p.getStringSet("dead", emptySet()).orEmpty()
        }
    }

    private fun save(context: Context) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("working", working).putStringSet("dead", dead.toSet()).apply()
        }
    }

    /** Kegagalan terakhir, untuk layar Tanya StruKu. null bila panggilan terakhir berhasil. */
    @Volatile var lastFailure: Failure? = null
        private set

    /** Model yang terakhir berhasil dipakai (untuk diagnostik). */
    val lastModel: String? get() = working

    private val suggested = Regex("""models/(gemini-[\w.\-]+)""")

    /** Kirim prompt, minta jawaban JSON. null bila gagal apa pun; pakai [generate] untuk tahu sebabnya. */
    suspend fun json(context: Context, prompt: String, timeoutMs: Long = 12_000): String? =
        (generate(context, prompt, timeoutMs) as? Result.Ok)?.text

    suspend fun generate(context: Context, prompt: String, timeoutMs: Long = 12_000): Result {
        if (!available(context)) return Result.Fail(Failure.NOT_CONFIGURED).also { lastFailure = it.failure }
        load(context)
        val all = candidates()
        // Model yang mati dilewati, kecuali semuanya mati (mungkin Google menyalakannya lagi).
        val queue = ArrayDeque(all.filter { it !in dead }.ifEmpty { all })
        val tried = mutableSetOf<String>()
        val started = System.currentTimeMillis()
        var last = Result.Fail(Failure.OTHER)
        var lastError: Throwable? = null
        while (queue.isNotEmpty() && tried.size < 5) {
            val name = queue.removeFirst()
            if (!tried.add(name)) continue
            val left = timeoutMs - (System.currentTimeMillis() - started)
            if (left < 1_500) { last = Result.Fail(Failure.TIMEOUT); break }
            try {
                val text = withTimeout(left) { call(name, prompt) }
                if (!text.isNullOrBlank()) {
                    val changed = working != name
                    working = name
                    lastFailure = null
                    if (changed || tried.size > 1) save(context)
                    // Kegagalan model sebelumnya sudah pulih: laporan error lama tidak perlu ditampilkan lagi.
                    CrashLog.clearNoted("gemini")
                    return Result.Ok(text, name)
                }
                last = Result.Fail(Failure.OTHER, "jawaban kosong")
            } catch (e: TimeoutCancellationException) {
                last = Result.Fail(Failure.TIMEOUT)
                break
            } catch (e: Exception) {
                lastError = e
                val msg = chain(e)
                val f = classify(msg)
                last = Result.Fail(f, msg.take(300))
                if (f != Failure.MODEL) break
                dead += name
                if (working == name) working = null
                save(context)
                // Model dihentikan: coba dulu model yang disarankan di pesan error.
                suggested.findAll(msg).map { it.groupValues[1].trimEnd('.') }.toList().asReversed()
                    .forEach { if (it !in tried) queue.addFirst(it) }
            }
        }
        lastFailure = last.failure
        // Hanya dicatat bila semua percobaan gagal; kegagalan yang tertolong model cadangan tidak dilaporkan.
        lastError?.let { CrashLog.note("gemini", it) }
        return last
    }

    private suspend fun call(modelName: String, prompt: String): String? =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                temperature = 0f
            },
        ).generateContent(prompt).text

    /** Urutan model: yang terakhir berhasil, Remote Config, lalu cadangan bawaan. */
    fun candidates(): List<String> =
        (listOfNotNull(working, FirebaseSetup.geminiModel()) + FirebaseSetup.FALLBACK_MODELS)
            .map { it.trim().removePrefix("models/") }.filter { it.isNotBlank() }.distinct()

    private fun chain(e: Throwable): String {
        val parts = mutableListOf<String>()
        var c: Throwable? = e
        var depth = 0
        while (c != null && depth++ < 6) {
            parts += "${c.javaClass.simpleName}: ${c.message.orEmpty()}"
            c = c.cause
        }
        return parts.joinToString(" | ")
    }

    fun classify(message: String): Failure {
        val m = message.lowercase()
        return when {
            listOf("app check", "appcheck", "app_check", "attestation").any { it in m } -> Failure.APP_CHECK
            listOf(
                "no longer available", "is not found", "not found for api version", "not supported for generatecontent",
                "unknown model", "model not found", "invalid model",
            ).any { it in m } -> Failure.MODEL
            listOf("api has not been used", "service_disabled", "firebasevertexai.googleapis", "firebaseml.googleapis", "ai logic", "api is disabled")
                .any { it in m } -> Failure.API_DISABLED
            listOf("quota", "resource_exhausted", "rate limit", " 429").any { it in m } -> Failure.QUOTA
            listOf("unknownhost", "unable to resolve", "failed to connect", "network is unreachable", "connectexception", "sockettimeout", "no address associated")
                .any { it in m } -> Failure.NETWORK
            "permission_denied" in m || " 403" in m -> Failure.APP_CHECK
            else -> Failure.OTHER
        }
    }
}
