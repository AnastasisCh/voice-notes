package gr.voicenotes.ml

import gr.voicenotes.domain.cleanTranscript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The request to the Worker: the audio as it is in the body, the key in a header, and `{"text": "..."}` back. */
class TranscriberApi(private val url: String, private val key: String) {
    suspend fun transcribe(audio: ByteArray, limitMillis: Long): CloudResult = withContext(Dispatchers.IO) {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            return@withContext CloudResult.Failed("λάθος διεύθυνση")
        }
        // The timeouts of a connection do not cover a slow upload. Closing it from outside does.
        val limit = launch(Dispatchers.Default) {
            delay(limitMillis)
            connection.disconnect()
        }
        try {
            send(connection, audio, limitMillis.toInt())
        } catch (e: IOException) {
            CloudResult.Failed("δεν ήρθε απάντηση")
        } catch (e: JSONException) {
            CloudResult.Failed("η απάντηση δεν διαβάζεται")
        } finally {
            limit.cancel()
            connection.disconnect()
        }
    }

    private fun send(connection: HttpURLConnection, audio: ByteArray, limitMillis: Int): CloudResult {
        connection.requestMethod = "POST"
        connection.connectTimeout = 6_000
        connection.readTimeout = limitMillis
        connection.doOutput = true
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Content-Type", "audio/mp4")
        connection.setRequestProperty("X-App-Key", key)
        connection.setFixedLengthStreamingMode(audio.size)
        connection.outputStream.use { it.write(audio) }
        val code = connection.responseCode
        if (code == 401) return CloudResult.Failed("ο διακομιστής δεν δέχτηκε το κλειδί")
        if (code != 200) return CloudResult.Failed("σφάλμα $code")
        val answer = JSONObject(connection.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8))
        return CloudResult.Written(cleanTranscript(answer.getString("text")))
    }
}
