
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF10131B)
private val Panel = Color(0xFF1D2330)
private val Accent = Color(0xFFF97316)
private val Muted = Color(0xFFA1A1AA)
private val White = Color(0xFFF8FAFC)

private const val SERVER_URL =
    "https://promptvideoandroid.onrender.com"

private const val API_KEY =
    "GUVENLI_ISTEMCI_KIMLIGI_BURAYA"

class MainActivity : ComponentActivity() {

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
                    onCreateVideo = { prompt, style, duration, update ->
                        createVideo(prompt, style, duration, update)
                    },
                    onOpenVideo = { videoUrl ->
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(videoUrl)
                        )
                        startActivity(intent)
                    }
                )
            }
        }
    }

    private fun createVideo(
        prompt: String,
        style: String,
        duration: Int,
        update: (String, String?) -> Unit
    ) {
        Thread {
            try {
                update("Sunucuya bağlanılıyor...", null)

                val connection = URL(
                    "$SERVER_URL/v1/videos"
                ).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 60000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )
                connection.setRequestProperty(
                    "x-api-key",
                    API_KEY
                )

                val body = JSONObject().apply {
                    put("prompt", prompt)
                    put("style", style)
                    put("durationSeconds", duration)
                    put("aspectRatio", "9:16")
                    put("provider", "FREE")
                }

                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode

                val responseText =
                    if (responseCode in 200..299) {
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
                val jobId = response.getString("jobId")

                update("Video oluşturuluyor... Lütfen bekle.", null)

                var attempts = 0

                while (attempts < 60) {
                    Thread.sleep(4000)
                    attempts++

                    val statusConnection = URL(
                        "$SERVER_URL/v1/videos/$jobId"
                    ).openConnection() as HttpURLConnection

                    statusConnection.requestMethod = "GET"
                    statusConnection.connectTimeout = 30000
                    statusConnection.readTimeout = 30000
                    statusConnection.setRequestProperty(
                        "x-api-key",
                        API_KEY
                    )

                    val statusCode = statusConnection.responseCode

                    val statusText =
                        if (statusCode in 200..299) {
                            statusConnection.inputStream.bufferedReader().use {
                                it.readText()
                            }
                        } else {
                            statusConnection.errorStream?.bufferedReader()?.use {
                                it.readText()
                            } ?: "Durum kontrol hatası: $statusCode"
                        }

                    statusConnection.disconnect()

                    if (statusCode !in 200..299) {
                        throw Exception(statusText)
                    }

                    val result = JSONObject(statusText)
                    val status = result.optString("status")

                    when (status) {
                        "COMPLETED" -> {
                            val videoUrl =
                                result.optString("videoUrl")

                            if (videoUrl.isNotBlank() &&
                                videoUrl != "null"
                            ) {
                                update(
                                    "Video hazır! Aşağıdaki butona dokun.",
                                    videoUrl
                                )
                                return@Thread
                            } else {
                                throw Exception(
                                    "Video tamamlandı ancak bağlantı alınamadı."
                                )
                            }
                        }

                        "FAILED" -> {
                            throw Exception(
                                result.optString(
                                    "errorMessage",
                                    "Video oluşturulamadı."
                                )
                            )
                        }

                        else -> {
                            update(
                                "Video hazırlanıyor... (%${
                                    result.optInt("progress", 0)
                                })",
                                null
                            )
                        }
                    }
                }

                throw Exception(
                    "İşlem zaman aşımına uğradı. Daha sonra tekrar kontrol et."
                )

            } catch (error: Exception) {
                update(
                    "Hata: ${error.message ?: "Bilinmeyen hata"}",
                    null
                )
            }
        }.start()
    }
}

@Composable
private fun PromptVideoScreen(
    onCreateVideo: (
        String,
        String,
        Int,
        (String, String?) -> Unit
    ) -> Unit,
    onOpenVideo: (String) -> Unit
) {
    var prompt by remember {
        mutableStateOf(
            "A black Opel Insignia driving on a beautiful coastal road in Turkey, realistic cinematic video, wide camera shot"
        )
    }

    var selectedStyle by remember {
        mutableStateOf("REALISTIC")
    }

    var selectedDuration by remember {
        mutableIntStateOf(5)
    }

    var statusText by remember {
        mutableStateOf("Hazır. Bir video açıklaması yaz.")
    }

    var videoUrl by remember {
        mutableStateOf<String?>(null)
    }

    var isGenerating by remember {
        mutableStateOf(false)
    }

    val styles = listOf(
        Triple("Sinematik", "REALISTIC", "🎬"),
        Triple("Anime", "ANIME", "✨"),
        Triple("3D", "3D", "🧊"),
        Triple("Gerçekçi", "REALISTIC", "📷")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        Accent,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "▶",
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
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
                "9:16 Dikey",
                color = Color(0xFF86EFAC),
                fontSize = 12.sp
            )
        }

        Text(
            "Ne videosu oluşturmak istiyorsun?",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = prompt,
            onValueChange = {
                prompt = it
                videoUrl = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            placeholder = {
                Text(
                    "Hayalindeki videoyu anlat...",
                    color = Muted
                )
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Color(0xFF343B49),
                focusedTextColor = White,
                unfocusedTextColor = White,
                cursorColor = Accent
            )
        )

        Text(
            "Video stilini seç",
            color = White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        styles.chunked(2).forEach { rowStyles ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowStyles.forEach { item ->
                    val name = item.first
                    val value = item.second
                    val emoji = item.third
                    val selected = selectedStyle == value

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedStyle = value
                            },
                        colors = CardDefaults.cardColors(
                            containerColor =
                                if (selected) Color(0xFF3B2A20)
                                else Panel
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selected) Accent
                            else Color(0xFF343B49)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(emoji, fontSize = 24.sp)
                            Text(
                                name,
                                color = White,
                                fontWeight = FontWeight.Bold
                            )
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

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(5, 10, 15).forEach { seconds ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            selectedDuration = seconds
                        },
                    color = if (selectedDuration == seconds)
                        Accent else Panel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selectedDuration == seconds)
                            Accent else Color(0xFF343B49)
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
                isGenerating = true
                videoUrl = null
                statusText = "İstek gönderiliyor..."

                onCreateVideo(
                    prompt,
                    selectedStyle,
                    selectedDuration
                ) { message, url ->
                    statusText = message
                    if (url != null) {
                        videoUrl = url
                    }
                    if (url != null || message.startsWith("Hata:")) {
                        isGenerating = false
                    }
                }
            },
            enabled = prompt.isNotBlank() && !isGenerating,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                if (isGenerating)
                    "Video hazırlanıyor..."
                else
                    "▶  Video Oluştur",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Surface(
            color = Panel,
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                statusText,
                color = White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                textAlign = TextAlign.Center
            )
        }

        if (videoUrl != null) {
            Button(
                onClick = {
                    onOpenVideo(videoUrl!!)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF16834A)
                )
            ) {
                Text(
                    "▶  Videoyu Aç",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            "PROMPT VIDEO • İlk sürüm 0.2.0",
            color = Muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
