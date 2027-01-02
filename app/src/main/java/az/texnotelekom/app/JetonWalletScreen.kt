package az.texnotelekom.app

import android.os.Handler
import android.os.Looper
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val JETON_API = "https://texno-telekom-push-v2.aqsin-kerimov-2025.workers.dev"

@Composable
fun JetonWalletScreen(onBack: () -> Unit) {
    var balance by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Hər gün 50 pulsuz jeton!") }
    var busy by remember { mutableStateOf(false) }

    fun request(action: String, onDone: (JSONObject?) -> Unit) {
        if (busy) return
        busy = true
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) { busy = false; status = "Əvvəlcə hesabınıza daxil olun."; return }
        user.getIdToken(false).addOnSuccessListener { tokenResult ->
            val token = tokenResult.token ?: run { busy = false; status = "Hesab təsdiqlənmədi."; return@addOnSuccessListener }
            Thread {
                var data: JSONObject? = null
                try {
                    val conn = URL(JETON_API).openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 15000
                    conn.readTimeout = 15000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(JSONObject().put("idToken", token).put("action", action).toString().toByteArray()) }
                    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                    data = JSONObject(stream.bufferedReader().use { it.readText() })
                    conn.disconnect()
                } catch (e: Exception) { status = e.localizedMessage ?: "Şəbəkə xətası" }
                Handler(Looper.getMainLooper()).post {
                    busy = false
                    if (data?.optBoolean("ok") == true) {
                        balance = data?.optInt("balance", balance) ?: balance
                        status = data?.optString("message", "Balans yeniləndi.") ?: "Balans yeniləndi."
                    } else status = data?.optString("error", status) ?: status
                    onDone(data)
                }
            }.start()
        }.addOnFailureListener { busy = false; status = it.localizedMessage ?: "Giriş xətası" }
    }

    LaunchedEffect(Unit) { request("jeton_balance") {} }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080311), Color(0xFF24103D), Color(0xFF080311))))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 34.sp, modifier = Modifier.clickable { onBack() }.padding(end = 14.dp))
            Text("TEXNO-JETON", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF32145A)), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🪙", fontSize = 48.sp)
                Text("JETON BALANSIN", color = Color(0xFFE3D3F4), fontWeight = FontWeight.Bold)
                Text(balance.toString(), color = Color(0xFFFFD45C), fontSize = 44.sp, fontWeight = FontWeight.Black)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF171022)), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🎁 GÜNDƏLİK 50 PULSUZ JETON", color = Color(0xFFFFD45C), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Hər gün balansına 50 jeton əlavə et.", color = Color.White)
                Button(onClick = { request("jeton_claim_daily") {} }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9B39E8))) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("50 JETON GÖTÜR")
                }
            }
        }
        Text(status, color = Color(0xFFE6D5F5), fontSize = 13.sp)
        Text("Ödənişli jeton paketləri və canlı yayım hədiyyələri növbəti mərhələdə qoşulacaq.", color = Color(0xFFB9A8C9), fontSize = 12.sp)
    }
}
