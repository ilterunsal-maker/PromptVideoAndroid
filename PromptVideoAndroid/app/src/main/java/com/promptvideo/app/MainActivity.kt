
package com.promptvideo.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private val Bg = Color(0xFF10131B)
private val Panel = Color(0xFF1D2330)
private val Accent = Color(0xFFF97316)
private val Muted = Color(0xFFA1A1AA)
private val White = Color(0xFFF8FAFC)

private const val SERVER_URL = "https://promptvideoandroid.onrender.com"
private val executor = Executors.newSingleThreadExecutor()

class MainActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    background = Bg,
                    surface = Panel,
                    onPrimary = Color.White,
                    onBackground = White,
                    onSurface = White
                )
            ) {
                PromptVideoScreen(
                    onCreateVideo = { prompt, style, duration, apiKey, update ->
                        createVideo(
                            prompt,
                            style,
                            duration,
                            apiKey,
                            update
                        )
                    },
                    onOpenVideo = { videoUrl ->
                        try {
                            startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(videoUrl)
                                )
                            )
                        } catch (e: Exception) {
                            Toast.makeText(
                                this,
                                "Video bağlantısı açılamadı.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )
            }
        }
    }

    private fun createVideo(
        prompt: String,
        style: String,
        duration: Int,
        apiKey: String,
        update: (String, String?) -> Unit
    ) {
        update("Video isteği gönderiliyor...", null)

        executor.execute {
            try {
                val connection = URL("$SERVER_URL/v1/videos")
                    .openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("x-api-key", apiKey)

                val body = JSONObject().apply {
                    put("prompt", prompt)
                    put("style", style.uppercase())
                    put("durationSeconds", duration)
                    put("aspectRatio", "9:16")
                    put("provider", "FREE")
                }

                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode
                val responseText = if (responseCode in 200..299) {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                        ?: "Sunucu hatası: $responseCode"
                }

                connection.disconnect()

                if (responseCode !in 200..299) {
                    throw Exception(responseText)
                }

                val response = JSONObject(responseText)
                val jobId = response.getString("jobId")

                handler.post {
                    update("Video oluşturuluyor... Lütfen bekle.", null)
                }

                checkVideoStatus(jobId, apiKey, update)

            } catch (e: Exception) {
                handler.post {
                    update(
                        "Hata: ${e.message ?: "Bağlantı kurulamadı."}",
                        null
                    )
                }
            }
        }
    }

    private fun checkVideoStatus(
        jobId: String,
        apiKey: String,
        update: (String, String?) -> Unit
    ) {
        executor.execute {
            try {
                var attempts = 0
                var finished = false

                while (!finished && attempts < 120) {
                    Thread.sleep(5000)
                    attempts++

                    val connection = URL("$SERVER_URL/v1/videos/$jobId")
                        .openConnection() as HttpURLConnection

                    connection.requestMethod = "GET"
                    connection.connectTimeout = 30000
                    connection.readTimeout = 60000
                    connection.setRequestProperty("x-api-key", apiKey)

                    val responseCode = connection.responseCode
                    val responseText = if (responseCode in 200..299) {
                        connection.inputStream.bufferedReader().use {
                            it.readText()
                        }
                    } else {
                        connection.errorStream?.bufferedReader()?.use {
                            it.readText()
                        } ?: "Sunucu hatası: $responseCode"
                    }

                    connection.disconnect()

                    if (responseCode !in 200..299) {
                        throw Exception(responseText)
                    }

                    val response = JSONObject(responseText)
                    val status = response.optString("status", "PROCESSING")
                    val progress = response.optInt("progress", 0)

                    when (status.uppercase()) {
                        "COMPLETED" -> {
                            val videoUrl = response.optString("videoUrl", "")

                            if (videoUrl.isNotBlank() && videoUrl != "null") {
                                finished = true
                                handler.post {
                                    update("Video hazır! İzlemek için aşağıya dokun.", videoUrl)
                                }
                            } else {
                                throw Exception("Video tamamlandı ancak bağlantı bulunamadı.")
                            }
                        }

                        "FAILED" -> {
                            finished = true
                            val error = response.optString(
                                "errorMessage",
                                "Video oluşturulamadı."
                            )
                            handler.post {
                                update("Video oluşturulamadı: $error", null)
                            }
                        }

                        else -> {
                            handler.post {
                                update(
                                    "Video hazırlanıyor... %$progress",
                                    null
                                )
                            }
                        }
                    }
                }

                if (!finished) {
                    handler.post {
                        update(
                            "İşlem uzun sürdü. Daha sonra tekrar kontrol edebilirsin.",
                            null
                        )
                    }
                }

            } catch (e: Exception) {
                handler.post {
                    update(
                        "Kontrol hatası: ${e.message ?: "Bilinmeyen hata"}",
                        null
                    )
                }
            }
        }
    }
}

@Composable
private fun PromptVideoScreen(
    onCreateVideo: (
        String,
        String,
        Int,
        String,
        (String, String?) -> Unit
    ) -> Unit,
    onOpenVideo: (String) -> Unit
) {
    var prompt by remember {
        mutableStateOf(
            "A black Opel Insignia driving on a beautiful coastal road in Turkey, realistic cinematic video, wide camera shot"
        )
    }

    var apiKey by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("REALISTIC") }
    var selectedDuration by remember { mutableIntStateOf(5) }
    var status by remember { mutableStateOf("Video oluşturmaya hazır.") }
    var videoUrl by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(false) }

    val styles = listOf(
        "REALISTIC",
        "CINEMATIC",
        "ANIME",
        "3D"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Accent,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "▶",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "PROMPT VIDEO",
                    color = White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "AI SHORTS STUDIO",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            Text(
                "9:16",
                color = Color(0xFF86EFAC),
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            "Video API anahtarı",
            color = White,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Render API anahtarını gir") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = White,
                unfocusedTextColor = White,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Muted,
                cursorColor = Accent
            )
        )

        Text(
            "Anahtarını kimseyle paylaşma.",
            color = Muted,
            fontSize = 11.sp
        )

        Text(
            "Ne videosu oluşturmak istiyorsun?",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            placeholder = { Text("Videonu anlat...") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                focusedTextColor = White,
                unfocusedTextColor = White,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Muted,
                cursorColor = Accent
            ),
            shape = RoundedCornerShape(14.dp)
        )

        Text(
            "Video stili",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        styles.chunked(2).forEach { rowStyles ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { style ->
                    val selected = selectedStyle == style

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedStyle = style },
                        color = if (selected) Color(0xFF3B2A20) else Panel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) Accent else Color(0xFF343B49)
                        )
                    ) {
                        Text(
                            style,
                            color = White,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }

        Text(
            "Video süresi",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(5, 10, 15).forEach { seconds ->
                val selected = selectedDuration == seconds

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedDuration = seconds },
                    color = if (selected) Accent else Panel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) Accent else Color(0xFF343B49)
                    )
                ) {
                    Text(
                        "$seconds sn",
                        color = White,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        Button(
            onClick = {
                if (apiKey.isBlank()) {
                    status = "Önce API anahtarını gir."
                } else if (prompt.isBlank()) {
                    status = "Lütfen bir video açıklaması yaz."
                } else {
                    isGenerating = true
                    videoUrl = null

                    onCreateVideo(
                        prompt,
                        selectedStyle,
                        selectedDuration,
                        apiKey
                    ) { newStatus, newUrl ->
                        status = newStatus
                        videoUrl = newUrl
                        if (newUrl != null || newStatus.startsWith("Hata:") ||
                            newStatus.startsWith("Video oluşturulamadı:") ||
                            newStatus.startsWith("Kontrol hatası:")
                        ) {
                            isGenerating = false
                        }
                    }
                }
            },
            enabled = !isGenerating,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                if (isGenerating) "Video hazırlanıyor..." else "▶  Video Oluştur",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Surface(
            color = Panel,
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "İşlem durumu",
                    color = White,
                    fontWeight = FontWeight.Bold
                )
                Text(status, color = Muted)

                if (videoUrl != null) {
                    Button(
                        onClick = { onOpenVideo(videoUrl!!) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16834A)
                        )
                    ) {
                        Text("▶  Videoyu İzle")
                    }
                }
            }
        }

        Text(
            "PROMPT VIDEO • 0.2.0",
            color = Muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
