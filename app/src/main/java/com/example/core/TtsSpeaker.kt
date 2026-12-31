package com.example.core

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume

class TtsSpeaker(private val context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var longPlayJob: Job? = null
    private var ready = false
    private var pendingText: String? = null
    private var pendingRate: Float = 0.95f
    private val audioCacheDir = File(appContext.cacheDir, "word_audio").apply { mkdirs() }

    init {
        val preferredEngine = if (hasGoogleTts(appContext)) GOOGLE_TTS_PACKAGE else null
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureBestEnglishVoice()
                ready = true
                pendingText?.let { text ->
                    speakWithTts(text, pendingRate)
                    pendingText = null
                }
            } else {
                Log.e(TAG, "TextToSpeech init failed with status=$status (engine=$preferredEngine)")
            }
        }
        tts = if (preferredEngine != null) {
            TextToSpeech(appContext, listener, preferredEngine)
        } else {
            TextToSpeech(appContext, listener)
        }
    }

    private fun configureBestEnglishVoice() {
        val engine = tts ?: return
        try {
            val voices = engine.voices.orEmpty()
            val bestVoice = voices
                .filter { it.locale.language.equals("en", ignoreCase = true) }
                .sortedWith(
                    compareByDescending<android.speech.tts.Voice> {
                        it.locale.country.equals("US", ignoreCase = true)
                    }.thenByDescending {
                        !it.isNetworkConnectionRequired
                    }.thenByDescending {
                        it.quality
                    }
                )
                .firstOrNull()

            if (bestVoice != null) {
                engine.voice = bestVoice
                Log.d(TAG, "Selected English voice: ${bestVoice.name} (${bestVoice.locale})")
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not query voices list", e)
        }

        val selectedLocale = listOf(Locale.US, Locale.UK, Locale.ENGLISH).firstOrNull { locale ->
            val res = engine.setLanguage(locale)
            res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
        Log.d(TAG, "Fallback TTS locale selected: $selectedLocale")
    }

    fun speak(text: String, rate: Float = 0.95f) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        stopLongPlayback()

        // Always prefer crisp online en-US audio (cached offline) over Vivo CN ROM built-in TTS.
        scope.launch {
            val isSingleWord = cleaned.matches(Regex("^[a-zA-Z][a-zA-Z\\-']{0,40}$"))
            val played = if (isSingleWord) {
                playCachedOrFetchDictionaryAudio(cleaned.lowercase(Locale.US)) ||
                    playCachedOrFetchGoogleTranslateTts(cleaned.take(180), rate)
            } else {
                playCachedOrFetchGoogleTranslateTts(cleaned.take(180), rate)
            }
            if (!played) {
                speakWithTts(cleaned, rate)
            }
        }
    }

    /**
     * Plays a multi-sentence reading/listening passage sequentially using free cached TTS chunks,
     * falling back to device TTS when needed.
     */
    fun speakLong(
        text: String,
        rate: Float = 0.95f,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        onDone: () -> Unit = {}
    ) {
        val chunks = splitIntoTtsChunks(text)
        if (chunks.isEmpty()) {
            onDone()
            return
        }

        stopLongPlayback()
        longPlayJob = scope.launch {
            try {
                for ((index, chunk) in chunks.withIndex()) {
                    if (!isActive) break
                    withContext(Dispatchers.Main) {
                        onProgress(index + 1, chunks.size)
                    }
                    val mp3File = ensureGoogleTranslateTtsFile(chunk, rate)
                    if (mp3File != null && isActive) {
                        playMp3FileAndWait(mp3File)
                    } else if (isActive) {
                        speakWithTts(chunk, rate)
                        // Estimate duration so fallback device TTS chunks don't immediately overwrite each other.
                        val estimatedMs = ((chunk.length * 68L) / rate.coerceIn(0.6f, 1.4f)).toLong().coerceIn(900L, 12_000L)
                        kotlinx.coroutines.delay(estimatedMs)
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    onDone()
                }
            }
        }
    }

    fun stop() {
        stopLongPlayback()
        stopAudioPlayers()
    }

    private fun stopLongPlayback() {
        longPlayJob?.cancel()
        longPlayJob = null
    }

    @Synchronized
    private fun stopAudioPlayers() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    private fun playCachedOrFetchDictionaryAudio(wordLower: String): Boolean {
        return try {
            val safeFile = File(audioCacheDir, "dict_${hashKey(wordLower)}.mp3")
            if (!safeFile.exists() || safeFile.length() < 512L) {
                val audioUrl = fetchDictionaryAudioUrl(wordLower) ?: return false
                downloadToFile(audioUrl, safeFile)
            }
            if (!safeFile.exists() || safeFile.length() < 512L) return false
            playMp3File(safeFile)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Dictionary audio failed for '$wordLower': ${e.message}")
            false
        }
    }

    private fun ensureGoogleTranslateTtsFile(text: String, rate: Float): File? {
        return try {
            val speed = if (rate < 0.85f) "0.8" else "1"
            val safeFile = File(audioCacheDir, "gt_${hashKey("${speed}_${text.lowercase(Locale.US)}")}.mp3")
            if (!safeFile.exists() || safeFile.length() < 512L) {
                val encoded = URLEncoder.encode(text, "UTF-8")
                val url = "https://translate.google.com/translate_tts?ie=UTF-8&tl=en-US&client=tw-ob&ttsspeed=$speed&q=$encoded"
                downloadToFile(url, safeFile)
            }
            if (safeFile.exists() && safeFile.length() >= 512L) safeFile else null
        } catch (e: Exception) {
            Log.w(TAG, "Google Translate TTS failed for '$text': ${e.message}")
            null
        }
    }

    private fun playCachedOrFetchGoogleTranslateTts(text: String, rate: Float): Boolean {
        val file = ensureGoogleTranslateTtsFile(text, rate) ?: return false
        return try {
            playMp3File(file)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play cached TTS file", e)
            false
        }
    }

    private suspend fun playMp3FileAndWait(file: File): Boolean = suspendCancellableCoroutine { cont ->
        try {
            synchronized(this) {
                try {
                    mediaPlayer?.release()
                } catch (_: Exception) {
                }
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    setOnCompletionListener { player ->
                        player.release()
                        synchronized(this@TtsSpeaker) {
                            if (mediaPlayer === player) mediaPlayer = null
                        }
                        if (cont.isActive) cont.resume(true)
                    }
                    setOnErrorListener { player, _, _ ->
                        player.release()
                        synchronized(this@TtsSpeaker) {
                            if (mediaPlayer === player) mediaPlayer = null
                        }
                        if (cont.isActive) cont.resume(false)
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = mp
            }
            cont.invokeOnCancellation {
                stopAudioPlayers()
            }
        } catch (e: Exception) {
            Log.w(TAG, "playMp3FileAndWait failed", e)
            if (cont.isActive) cont.resume(false)
        }
    }

    private fun fetchDictionaryAudioUrl(wordLower: String): String? {
        val encoded = URLEncoder.encode(wordLower, "UTF-8")
        val conn = (URL("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        return try {
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val entries = JSONArray(body)
            var fallbackUrl: String? = null
            for (i in 0 until entries.length()) {
                val phonetics = entries.optJSONObject(i)?.optJSONArray("phonetics") ?: continue
                for (j in 0 until phonetics.length()) {
                    val audio = phonetics.optJSONObject(j)?.optString("audio").orEmpty().trim()
                    if (audio.startsWith("https://")) {
                        if (audio.contains("-us", ignoreCase = true)) return audio
                        if (fallbackUrl == null) fallbackUrl = audio
                    }
                }
            }
            fallbackUrl
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadToFile(urlStr: String, target: File) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            if (conn.responseCode != 200) return
            val tmp = File(target.parentFile, "${target.name}.tmp")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (tmp.length() >= 512L) {
                tmp.renameTo(target)
            } else {
                tmp.delete()
            }
        } finally {
            conn.disconnect()
        }
    }

    @Synchronized
    private fun playMp3File(file: File) {
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setDataSource(file.absolutePath)
            setOnCompletionListener { mp ->
                mp.release()
                if (mediaPlayer === mp) mediaPlayer = null
            }
            setOnErrorListener { mp, _, _ ->
                mp.release()
                if (mediaPlayer === mp) mediaPlayer = null
                true
            }
            prepare()
            start()
        }
    }

    private fun speakWithTts(text: String, rate: Float) {
        if (!ready) {
            pendingText = text
            pendingRate = rate
            return
        }
        try {
            tts?.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lingodeck_tts_${System.nanoTime()}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to speak text", e)
        }
    }

    private fun hashKey(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun release() {
        stopLongPlayback()
        scope.cancel()
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing TTS", e)
        } finally {
            tts = null
            ready = false
        }
    }

    companion object {
        private const val TAG = "TtsSpeaker"
        const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"

        internal fun splitIntoTtsChunks(text: String, maxChunkLength: Int = 160): List<String> {
            val normalized = text
                .replace(Regex("\\s+"), " ")
                .trim()
            if (normalized.isEmpty()) return emptyList()

            val rawSentences = normalized.split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val chunks = mutableListOf<String>()
            for (sentence in rawSentences) {
                if (sentence.length <= maxChunkLength) {
                    chunks.add(sentence)
                } else {
                    // Split overly long sentences at commas/semicolons or word boundaries
                    val words = sentence.split(" ")
                    val current = StringBuilder()
                    for (word in words) {
                        if (current.isEmpty()) {
                            current.append(word)
                        } else if (current.length + 1 + word.length <= maxChunkLength) {
                            current.append(' ').append(word)
                        } else {
                            chunks.add(current.toString())
                            current.clear()
                            current.append(word)
                        }
                    }
                    if (current.isNotEmpty()) chunks.add(current.toString())
                }
            }
            return chunks
        }

        fun hasGoogleTts(context: Context): Boolean {
            return try {
                context.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }
}
