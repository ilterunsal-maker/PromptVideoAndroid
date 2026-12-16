package com.promptvideo.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF10131B)
private val Panel = Color(0xFF1D2330)
private val Accent = Color(0xFFF97316)
private val Muted = Color(0xFFA1A1AA)
private val White = Color(0xFFF8FAFC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, background = Bg, surface = Panel,
                onPrimary = Color.White, onBackground = White, onSurface = White
            )) {
                PromptVideoScreen(onCreateVideo = { prompt, style, duration ->
                    Toast.makeText(
                        this,
                        "Arayüz hazır. Video motoru sonraki aşamada bağlanacak.",
                        Toast.LENGTH_LONG
                    ).show()
                })
            }
        }
    }
}

@Composable
private fun PromptVideoScreen(onCreateVideo: (String, String, String) -> Unit) {
    var prompt by remember {
        mutableStateOf("Gün batımında sahil yolunda ilerleyen spor bir otomobil, sinematik kamera hareketleri, gerçekçi görüntü, etkileyici ışıklar")
    }
    var selectedStyle by remember { mutableStateOf("Sinematik") }
    var selectedDuration by remember { mutableStateOf("15 saniye") }
    val styles = listOf(
        Triple("Sinematik", "🎬", "Film kalitesinde"),
        Triple("Anime", "✨", "Anime dünyası"),
        Triple("3D", "🧊", "3 boyutlu animasyon"),
        Triple("Gerçekçi", "📷", "Gerçek görüntü")
    )
    val durations = listOf("10 saniye", "15 saniye", "30 saniye", "60 saniye")

    Column(
        modifier = Modifier.fillMaxSize().background(Bg)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).background(Accent, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) { Text("▶", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("PROMPT VIDEO", color = White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("AI SHORTS STUDIO", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
            }
            Surface(color = Color(0xFF183B2D), shape = RoundedCornerShape(50)) {
                Text("9:16 Dikey", color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ne videosu oluşturmak istiyorsun?", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth().height(156.dp),
                placeholder = { Text("Hayalindeki videoyu anlat...", color = Muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Panel, unfocusedContainerColor = Panel,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF343B49),
                    focusedTextColor = White, unfocusedTextColor = White,
                    cursorColor = Accent
                ),
                shape = RoundedCornerShape(16.dp)
            )
            Text("Sadece yaz, gerisini AI yapsın.  •  ${prompt.length} karakter", color = Muted, fontSize = 11.sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Video stilini seç", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            styles.chunked(2).forEach { rowStyles ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowStyles.forEach { (name, emoji, description) ->
                        val selected = selectedStyle == name
                        Card(
                            modifier = Modifier.weight(1f).clickable { selectedStyle = name },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF3B2A20) else Panel),
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Accent else Color(0xFF343B49))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(emoji, fontSize = 25.sp)
                                    Spacer(Modifier.weight(1f))
                                    if (selected) Text("✓", color = Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                }
                                Text(name, color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(description, color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                    if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Video süresi", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                durations.forEach { duration ->
                    val selected = selectedDuration == duration
                    Surface(
                        modifier = Modifier.weight(1f).clickable { selectedDuration = duration },
                        color = if (selected) Accent else Panel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) Accent else Color(0xFF343B49))
                    ) {
                        Text(duration.substringBefore(" ") + " sn", color = White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp, horizontal = 2.dp))
                    }
                }
            }
        }

        Surface(color = Color(0xFF202A38), shape = RoundedCornerShape(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Çıktı formatı", color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("YouTube Shorts • Instagram Reels • TikTok", color = Muted, fontSize = 10.sp)
                }
                Text("9:16", color = Color(0xFF86EFAC), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Button(
            onClick = { onCreateVideo(prompt, selectedStyle, selectedDuration) },
            enabled = prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Color(0xFF68402A))
        ) {
            Text("▶   Video Oluştur", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Text("PROMPT VIDEO  •  İlk sürüm 0.1.0", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
    }
}
