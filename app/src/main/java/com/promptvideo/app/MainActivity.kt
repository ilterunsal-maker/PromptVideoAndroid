
package com.promptvideo.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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

private const val API_BASE = "https://promptvideoandroid.onrender.com"

class MainActivity : ComponentActivity() {

    private val executor = Executors.newSingleThreadExecutor()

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
                        executor.execute {
                            try {
                                runOnUiThread {
                                    update("Sunucuya bağlanılıyor...", null, true)
                                }

                                val requestBody = JSONObject().apply {
                                    put("prompt", prompt)
                                    put("style", style)
                                    put("durationSeconds", duration)
                                    put("aspectRatio", "9:16")
                                    put("provider", "FREE")
                                }

                                val createResponse = apiRequest(
                                    path = "/v1/videos",
                                    method = "POST",
                                    apiKey = apiKey,
                                    body = requestBody.toString()
                                )

                                val jobId = createResponse.getString("jobId")
                                var completedUrl: String? = null
                                var finished = false

                                for (attempt in 1..150) {
                                    Thread.sleep(4000)

                                    val statusResponse = apiRequest(
                                        path = "/v1/videos/$jobId",
                                        method = "GET",
                                        apiKey = apiKey
                                    )

                                    val status = statusResponse
                                        .optString("status")
                                        .uppercase()

                                    val progress = statusResponse
                                        .optInt("progress", 0)

                                    if (status == "COMPLETED") {
                                        completedUrl = statusResponse
                                            .optString("videoUrl")
                                        finished = true
                                        break
                                    }

                                    if (status == "FAILED") {
                                        throw Exception(
                                            statusResponse.optString(
                                                "errorMessage",
                                                "Video oluşturulamadı."
                                            )
                                        )
                                    }

                                    runOnUiThread {
                                        update(
                                            "Video hazırlanıyor... %$progress",
                                            null,
                                            true
                                        )
                                    }
                                }

                                if (!finished || completedUrl.isNullOrBlank()) {
                                    throw Exception(
                                        "İşlem zaman aşımına uğradı. Daha sonra tekrar deneyin."
                                    )
                                }

                                runOnUiThread {
                                    update(
                                        "Video başarıyla oluşturuldu!",
                                        completedUrl,
                                        false
                                    )
                                }

                            } catch (error: Exception) {
                                runOnUiThread {
                                    update(
                                        "Hata: ${error.message ?: "Bağlantı kurulamadı."}",
                                        null,
                                        false
                                    )
                                }
                            }
                        }
                    },
                    onPlayVideo = { videoUrl ->
                        try {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(videoUrl)
                            )
                            startActivity(intent)
                        } catch (_: Exception) {
                            // Cihazda uygun video oynatıcı bulunamazsa işlem yapılmaz.
                        }
                    }
                )
            }
        }
    }

    private fun apiRequest(
        path: String,
        method: String,
        apiKey: String,
        body: String? = null
    ): JSONObject {

        val connection = URL(API_BASE + path)
            .openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 60000
            connection.readTimeout = 60000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("X-API-KEY", apiKey)

            if (method == "POST") {
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                connection.outputStream.use {
                    it.write(body!!.toByteArray(Charsets.UTF_8))
                }
            }

            val responseCode = connection.responseCode

            val stream = if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val responseText = stream?.bufferedReader()?.use {
                it.readText()
            } ?: ""

            if (responseCode !in 200..299) {
                val message = try {
                    JSONObject(responseText).optString(
                        "detail",
                        responseText
                    )
                } catch (_: Exception) {
                    responseText
                }

                throw Exception("Sunucu hatası ($responseCode): $message")
            }

            return JSONObject(responseText)

        } finally {
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun PromptVideoScreen(
    onCreateVideo: (
        String,
        String,
        Int,
        String,
        (String, String?, Boolean) -> Unit
    ) -> Unit,
    onPlayVideo: (String) -> Unit
) {

    var prompt by remember {
        mutableStateOf(
            "Gün batımında sahil yolunda ilerleyen siyah Opel Insignia, sinematik kamera hareketleri, gerçekçi görüntü"
        )
    }

    var apiKey by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("Sinematik") }
    var selectedDuration by remember { mutableIntStateOf(10) }

    var statusText by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(false) }

    val styles = listOf(
        Triple("Sinematik", "🎬", "Film kalitesinde"),
        Triple("Anime", "✨", "Anime dünyası"),
        Triple("3D", "🧊", "3 boyutlu animasyon"),
        Triple("Gerçekçi", "📷", "Gerçek görüntü")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Accent, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = Color.White, fontSize = 23.sp)
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "TRNC AI",
                    color = White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "AI VIDEO STUDIO",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            Surface(
                color = Color(0xFF183B2D),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    "9:16 Dikey",
                    color = Color(0xFF86EFAC),
                    modifier = Modifier.padding(12.dp),
                    fontSize = 11.sp
                )
            }
        }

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
            label = { Text("Video açıklaması") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                focusedBorderColor = Accent,
                focusedTextColor = White,
                unfocusedTextColor = White
            ),
            shape = RoundedCornerShape(16.dp)
        )

        Text(
            "API anahtarı",
            color = White,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Render API anahtarını gir") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                focusedBorderColor = Accent,
                focusedTextColor = White,
                unfocusedTextColor = White
            )
        )

        Text(
            "Anahtar bu ekranda oturum boyunca kullanılır; uygulama içine sabit olarak yazılmaz.",
            color = Muted,
            fontSize = 11.sp
        )

        Text(
            "Video stilini seç",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        styles.chunked(2).forEach { rowStyles ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { (name, emoji, description) ->
                    val selected = selectedStyle == name

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (!isGenerating) selectedStyle = name
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected)
                                Color(0xFF3B2A20) else Panel
                        ),
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) Accent else Color(0xFF343B49)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(emoji, fontSize = 25.sp)
                            Text(
                                name,
                                color = White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                description,
                                color = Muted,
                                fontSize = 11.sp
                            )
                            if (selected) {
                                Text("✓ Seçildi", color = Accent)
                            }
                        }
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
            listOf(10, 15).forEach { duration ->
                val selected = selectedDuration == duration

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (!isGenerating) selectedDuration = duration
                        },
                    color = if (selected) Accent else Panel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) Accent else Color(0xFF343B49)
                    )
                ) {
                    Text(
                        "$duration saniye",
                        color = White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        Surface(
            color = Color(0xFF202A38),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Çıktı formatı", color = White)
                    Text(
                        "YouTube Shorts • Reels • TikTok",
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
        }

        Button(
            onClick = {
                videoUrl = null
                statusText = ""
                isGenerating = true

                onCreateVideo(
                    prompt,
                    selectedStyle,
                    selectedDuration,
                    apiKey
                ) { message, url, loading ->
                    statusText = message
                    videoUrl = url
                    isGenerating = loading
                }
            },
            enabled = !isGenerating &&
                prompt.isNotBlank() &&
                apiKey.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                if (isGenerating) "Video hazırlanıyor..." else "▶ Video Oluştur",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (statusText.isNotBlank()) {
            Text(
                statusText,
                color = if (videoUrl != null)
                    Color(0xFF86EFAC) else White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (videoUrl != null) {
            Button(
                onClick = {
                    onPlayVideo(videoUrl!!)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF18864B)
                )
            ) {
                Text("▶ Videoyu Oynat")
            }
        }

        Text(
            "TRNC AI • 0.3.0",
            color = Muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
