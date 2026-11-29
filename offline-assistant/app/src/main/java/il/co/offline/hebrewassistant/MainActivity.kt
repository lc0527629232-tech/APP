package il.co.offline.hebrewassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.whispercpp.whisper.WhisperContext
import io.shubham0204.smollm.SmolLM
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs by lazy { getSharedPreferences("offline_assistant", MODE_PRIVATE) }

    private lateinit var root: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var chatArea: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var micButton: Button

    private var llmPath: String? = null
    private var whisperPath: String? = null
    private var llm: SmolLM? = null
    @Volatile private var recording = false
    private var busy = false

    private data class ChatItem(val role: String, val text: String)
    private val history = mutableListOf<ChatItem>()

    companion object {
        private const val PICK_LLM = 7101
        private const val PICK_WHISPER = 7102
        private const val REQUEST_MIC = 7103
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        llmPath = prefs.getString("llm_path", null)
        whisperPath = prefs.getString("whisper_path", null)
        buildScreen()
        restoreHistory()
        updateStatus()
    }

    private fun buildScreen() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(12), dp(14), dp(10))
            setBackgroundColor(Color.rgb(244, 247, 252))
        }

        val header = TextView(this).apply {
            text = "בינה מלאכותית מקומית"
            textSize = 23f
            setTextColor(Color.rgb(24, 38, 68))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(2))
        }
        root.addView(header, matchWrap())

        val subHeader = TextView(this).apply {
            text = "צ׳אט וזיהוי דיבור בעברית • ללא אינטרנט"
            textSize = 13f
            setTextColor(Color.rgb(86, 101, 128))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(subHeader, matchWrap())

        val modelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val llmButton = makeButton("מודל צ׳אט GGUF", Color.rgb(45, 94, 181))
        llmButton.setOnClickListener { chooseFile(PICK_LLM) }
        val whisperButton = makeButton("מודל דיבור עברית", Color.rgb(32, 137, 119))
        whisperButton.setOnClickListener { chooseFile(PICK_WHISPER) }
        modelRow.addView(llmButton, weightedButtonParams())
        modelRow.addView(space(dp(8)), LinearLayout.LayoutParams(dp(8), 1))
        modelRow.addView(whisperButton, weightedButtonParams())
        root.addView(modelRow, matchWrap())

        statusView = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.rgb(73, 89, 116))
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(Color.WHITE, dp(10))
        }
        val statusParams = matchWrap()
        statusParams.topMargin = dp(8)
        root.addView(statusView, statusParams)

        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            background = rounded(Color.WHITE, dp(14))
            clipToPadding = false
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        chatArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        chatScroll.addView(chatArea, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        val scrollParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        scrollParams.topMargin = dp(10)
        scrollParams.bottomMargin = dp(10)
        root.addView(chatScroll, scrollParams)

        messageInput = EditText(this).apply {
            hint = "כתוב הודעה בעברית..."
            textSize = 16f
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP or Gravity.RIGHT
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(Color.WHITE, dp(12))
        }
        root.addView(messageInput, matchWrap())

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        sendButton = makeButton("שלח", Color.rgb(45, 94, 181))
        sendButton.setOnClickListener { sendMessage() }
        micButton = makeButton("🎙 הקלט", Color.rgb(32, 137, 119))
        micButton.setOnClickListener { toggleRecording() }
        val clearButton = makeButton("שיחה חדשה", Color.rgb(92, 105, 128))
        clearButton.setOnClickListener { clearConversation() }
        actionRow.addView(sendButton, weightedButtonParams())
        actionRow.addView(space(dp(7)), LinearLayout.LayoutParams(dp(7), 1))
        actionRow.addView(micButton, weightedButtonParams())
        actionRow.addView(space(dp(7)), LinearLayout.LayoutParams(dp(7), 1))
        actionRow.addView(clearButton, weightedButtonParams())
        val actionsParams = matchWrap()
        actionsParams.topMargin = dp(8)
        root.addView(actionRow, actionsParams)

        val footer = TextView(this).apply {
            text = "הודעות והמודלים נשמרים במכשיר בלבד"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(120, 131, 151))
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(footer, matchWrap())
        setContentView(root)
    }

    private fun sendMessage() {
        val question = messageInput.text.toString().trim()
        if (question.isEmpty() || busy) return
        val path = llmPath
        if (path.isNullOrBlank() || !File(path).isFile) {
            toast("תחילה בחר קובץ מודל שפה בפורמט GGUF")
            return
        }

        messageInput.setText("")
        history.add(ChatItem("user", question))
        addBubble("user", question)
        saveHistory()
        busy = true
        sendButton.isEnabled = false
        val answerView = addBubble("assistant", "חושב...")
        val response = StringBuilder()

        uiScope.launch {
            try {
                ensureLlmLoaded()
                val engine = llm ?: error("לא נטען מודל שפה")
                response.clear()
                answerView.text = "העוזר\n"
                engine.getResponseAsFlow(question).collect { piece ->
                    response.append(piece)
                    answerView.text = "העוזר\n" + response.toString()
                    chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                }
                val finalText = response.toString().trim()
                if (finalText.isNotEmpty()) {
                    history.add(ChatItem("assistant", finalText))
                    saveHistory()
                } else {
                    answerView.text = "העוזר\nלא התקבלה תשובה מהמודל."
                }
                setStatus("מוכן • עובד מקומית על המכשיר")
            } catch (e: Exception) {
                answerView.text = "העוזר\nשגיאה: " + (e.message ?: "לא ניתן להפעיל את המודל")
                setStatus("בדוק שהמודל מתאים ל־GGUF ושיש מספיק זיכרון פנוי")
            } catch (e: OutOfMemoryError) {
                answerView.text = "העוזר\nאין מספיק זיכרון להפעלת המודל. נסה מודל קטן יותר."
                setStatus("הזיכרון במכשיר אינו מספיק למודל שנבחר")
            } finally {
                busy = false
                sendButton.isEnabled = true
                chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
    }

    private suspend fun ensureLlmLoaded() {
        if (llm != null) return
        val path = llmPath ?: error("לא נבחר מודל שפה")
        val engine = withContext(Dispatchers.IO) {
            SmolLM().also { model ->
                model.load(
                    path,
                    SmolLM.InferenceParams(
                        temperature = 0.7f,
                        minP = 0.1f,
                        storeChats = true,
                        contextSize = 512L,
                        numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 3),
                        useMmap = true
                    )
                )
            }
        }
        llm = engine
        engine.addSystemPrompt(
            "אתה עוזר בינה מלאכותית מקומי. ענה בעברית ברורה ומדויקת. " +
            "אין לך גישה לאינטרנט. אם אינך יודע תשובה, אמור זאת במפורש ואל תמציא עובדות."
        )
        // The final item is the new question; getResponseAsFlow adds it itself.
        history.dropLast(1).forEach { item ->
            if (item.role == "user") engine.addUserMessage(item.text)
            else if (item.role == "assistant") engine.addAssistantMessage(item.text)
        }
    }

    private fun toggleRecording() {
        if (recording) {
            recording = false
            micButton.text = "🎙 הקלט"
            setStatus("מסיים הקלטה ומפענח בעברית...")
            return
        }

        val path = whisperPath
        if (path.isNullOrBlank() || !File(path).isFile) {
            toast("תחילה בחר מודל דיבור עברי מסוג BIN")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
            return
        }

        recording = true
        micButton.text = "סיים הקלטה"
        setStatus("מקליט... לחץ שוב לסיום")
        uiScope.launch {
            try {
                unloadLlm()
                val samples = withContext(Dispatchers.IO) { recordUntilStopped() }
                recording = false
                micButton.text = "🎙 הקלט"
                if (samples.size < 8000) {
                    setStatus("ההקלטה קצרה מדי או שלא נקלט קול")
                    return@launch
                }
                setStatus("טוען מודל עברית ומפענח קול מקומית...")
                val transcript = withContext(Dispatchers.IO) {
                    val context = WhisperContext.createContextFromFile(path)
                    try {
                        context.transcribeData(samples, printTimestamp = false)
                    } finally {
                        context.release()
                    }
                }.trim()
                if (transcript.isNotEmpty()) {
                    messageInput.append(transcript)
                    setStatus("הזיהוי הושלם • אפשר לערוך ולשלוח את הטקסט")
                } else {
                    setStatus("לא זוהה דיבור בהקלטה")
                }
            } catch (e: Exception) {
                recording = false
                micButton.text = "🎙 הקלט"
                setStatus("שגיאה בזיהוי הדיבור: " + (e.message ?: "לא ניתן לפענח"))
            } catch (e: OutOfMemoryError) {
                recording = false
                micButton.text = "🎙 הקלט"
                setStatus("אין מספיק זיכרון למודל הדיבור. נסה דגם קטן יותר.")
            }
        }
    }

    private suspend fun recordUntilStopped(): FloatArray {
        val sampleRate = 16000
        val minimum = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        require(minimum > 0) { "המכשיר אינו תומך בהקלטה בקצב 16kHz" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimum, 8192)
        )
        require(recorder.state == AudioRecord.STATE_INITIALIZED) { "לא ניתן לפתוח את המיקרופון" }
        val result = ArrayList<Float>(sampleRate * 20)
        val buffer = ShortArray(2048)
        try {
            recorder.startRecording()
            while (recording && result.size < sampleRate * 60) {
                val count = recorder.read(buffer, 0, buffer.size)
                if (count > 0) {
                    for (i in 0 until count) result.add(buffer[i] / 32768.0f)
                }
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
        return FloatArray(result.size) { index -> result[index] }
    }

    private suspend fun unloadLlm() {
        val current = llm ?: return
        withContext(Dispatchers.IO) { current.close() }
        llm = null
    }

    private fun chooseFile(requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, requestCode)
    }

    @Deprecated("Legacy file picker callback kept for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        if (requestCode != PICK_LLM && requestCode != PICK_WHISPER) return
        val uri = data.data!!
        uiScope.launch {
            try {
                setStatus("מעתיק את קובץ המודל לזיכרון האפליקציה...")
                val fileName = contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "model"
                val lowerName = fileName.lowercase(Locale.ROOT)
                if (requestCode == PICK_LLM && !lowerName.endsWith(".gguf")) {
                    toast("מודל הצ׳אט חייב להיות קובץ GGUF")
                    return@launch
                }
                if (requestCode == PICK_WHISPER && !lowerName.endsWith(".bin")) {
                    toast("מודל הדיבור חייב להיות קובץ BIN")
                    return@launch
                }

                val destination = File(
                    File(filesDir, "models").apply { mkdirs() },
                    if (requestCode == PICK_LLM) "chat-model.gguf" else "hebrew-whisper.bin"
                )
                val temporary = File(destination.parentFile, destination.name + ".tmp")
                withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri).use { input ->
                        requireNotNull(input) { "לא ניתן לקרוא את הקובץ שנבחר" }
                        FileOutputStream(temporary).use { output -> input.copyTo(output) }
                    }
                    if (destination.exists()) destination.delete()
                    check(temporary.renameTo(destination)) { "לא ניתן לשמור את קובץ המודל" }
                }

                if (requestCode == PICK_LLM) {
                    unloadLlm()
                    llmPath = destination.absolutePath
                    prefs.edit().putString("llm_path", llmPath).apply()
                } else {
                    whisperPath = destination.absolutePath
                    prefs.edit().putString("whisper_path", whisperPath).apply()
                }
                updateStatus()
                toast("המודל נשמר במכשיר")
            } catch (e: Exception) {
                setStatus("שגיאה בהעתקת המודל: " + (e.message ?: ""))
            }
        }
    }

    private fun restoreHistory() {
        val raw = prefs.getString("history", null) ?: return
        try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val role = item.optString("role")
                val text = item.optString("text")
                if ((role == "user" || role == "assistant") && text.isNotBlank()) {
                    history.add(ChatItem(role, text))
                    addBubble(role, text)
                }
            }
        } catch (_: Exception) {
            history.clear()
        }
    }

    private fun saveHistory() {
        val array = JSONArray()
        history.forEach { item ->
            array.put(JSONObject().put("role", item.role).put("text", item.text))
        }
        prefs.edit().putString("history", array.toString()).apply()
    }

    private fun clearConversation() {
        if (busy || recording) return
        try {
            llm?.clearMessages()
        } catch (_: Exception) {
        }
        history.clear()
        chatArea.removeAllViews()
        prefs.edit().remove("history").apply()
        setStatus("נפתחה שיחה חדשה")
    }

    private fun addBubble(role: String, text: String): TextView {
        val isUser = role == "user"
        val label = if (isUser) "אתה" else "העוזר"
        val bubble = TextView(this).apply {
            this.text = label + "\n" + text
            textSize = 15f
            setTextColor(if (isUser) Color.WHITE else Color.rgb(32, 43, 64))
            gravity = Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(3).toFloat(), 1.0f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(
                if (isUser) Color.rgb(45, 94, 181) else Color.rgb(239, 243, 250),
                dp(13)
            )
        }
        val params = matchWrap()
        params.bottomMargin = dp(9)
        chatArea.addView(bubble, params)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        return bubble
    }

    private fun updateStatus() {
        val chatName = if (llmPath != null && File(llmPath!!).isFile) "צ׳אט: נבחר" else "צ׳אט: חסר מודל"
        val speechName = if (whisperPath != null && File(whisperPath!!).isFile) "דיבור: נבחר" else "דיבור: חסר מודל"
        setStatus(chatName + "  |  " + speechName + "  |  ללא אינטרנט")
    }

    private fun setStatus(message: String) {
        if (::statusView.isInitialized) statusView.text = message
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun makeButton(label: String, color: Int): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            background = rounded(color, dp(10))
            minHeight = dp(45)
            stateListAnimator = null
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun weightedButtonParams() = LinearLayout.LayoutParams(
        0, dp(46), 1f
    )

    private fun space(width: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(width, 1)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MIC) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                toggleRecording()
            } else {
                toast("נדרשת הרשאת מיקרופון לזיהוי דיבור")
            }
        }
    }

    override fun onDestroy() {
        recording = false
        try {
            llm?.close()
        } catch (_: Exception) {
        }
        llm = null
        uiScope.cancel()
        super.onDestroy()
    }
}
