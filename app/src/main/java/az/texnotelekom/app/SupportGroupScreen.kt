package az.texnotelekom.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

private const val SUPPORT_GROUP_ADMIN_UID = "FflCErahavNIb8ZXsvHIyrxZYZH3"

private data class SupportGroupMessage(
    val id: String,
    val uid: String,
    val nickname: String,
    val text: String,
    val createdAt: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SupportGroupScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val user = FirebaseAuth.getInstance().currentUser
    val messages = remember { mutableStateListOf<SupportGroupMessage>() }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val isAdmin = user?.uid == SUPPORT_GROUP_ADMIN_UID

    DisposableEffect(user?.uid) {
        var registration: ListenerRegistration? = null
        if (user != null) {
            registration = db.collection("support_group_messages")
                .orderBy("created_at")
                .limit(250)
                .addSnapshotListener { snapshot, exception ->
                    if (exception != null) {
                        error = "Mesajlar yüklənmədi: ${exception.localizedMessage}"
                    } else if (snapshot != null) {
                        messages.clear()
                        snapshot.documents.forEach { doc ->
                            messages.add(
                                SupportGroupMessage(
                                    id = doc.id,
                                    uid = doc.getString("uid").orEmpty(),
                                    nickname = doc.getString("nickname") ?: "İstifadəçi",
                                    text = doc.getString("text").orEmpty(),
                                    createdAt = doc.getTimestamp("created_at")?.toDate()?.time ?: 0L
                                )
                            )
                        }
                    }
                }
        }
        onDispose { registration?.remove() }
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF090512))
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF210B3D), Color(0xFF5B13A8), Color(0xFF160B2D))))
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Geri", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("TEXNO DƏSTƏK QRUPU", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text("Bütün qeydiyyatlı istifadəçilər üçün açıqdır", color = Color(0xFFDCC3FF), fontSize = 11.sp)
            }
            Text("●", color = Color(0xFF5CFFB0), fontSize = 13.sp)
        }
        if (user == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Qrupa qoşulmaq üçün hesabınıza daxil olun.", color = Color.White)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text("Hələ mesaj yoxdur. İlk salamı sən yaz!", color = Color(0xFFBFA8D8), modifier = Modifier.fillMaxWidth().padding(18.dp))
                    }
                }
                items(messages, key = { it.id }) { item ->
                    val mine = item.uid == user.uid
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Column(
                            Modifier.widthIn(max = 300.dp)
                                .background(
                                    if (mine) Color(0xFF482078) else Color(0xFF1B1526),
                                    RoundedCornerShape(18.dp)
                                )
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            Text(item.nickname, color = Color(0xFFD8A8FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(item.text, color = Color.White, fontSize = 15.sp)
                            if (isAdmin) {
                                TextButton(
                                    onClick = { db.collection("support_group_messages").document(item.id).delete() },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Sil", tint = Color(0xFFFF8A9A), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sil", color = Color(0xFFFF8A9A), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF8999), modifier = Modifier.padding(horizontal = 14.dp))
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF151020)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 1000) draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Mesaj yaz...", color = Color(0xFFB7A8C9)) },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFB45CFF), unfocusedBorderColor = Color(0xFF59416D),
                        cursorColor = Color(0xFFD6A0FF)
                    )
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = draft.isNotBlank() && !sending,
                    onClick = {
                        val current = user
                        val text = draft.trim()
                        if (current != null && text.isNotEmpty()) {
                            sending = true
                            val name = current.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "İstifadəçi"
                            db.collection("support_group_messages").add(
                                mapOf(
                                    "uid" to current.uid,
                                    "nickname" to name.take(50),
                                    "text" to text,
                                    "created_at" to FieldValue.serverTimestamp()
                                )
                            ).addOnSuccessListener {
                                draft = ""
                                error = ""
                                sending = false
                            }.addOnFailureListener {
                                error = "Mesaj göndərilmədi: ${it.localizedMessage}"
                                sending = false
                            }
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Göndər", tint = Color(0xFFD19BFF))
                }
            }
        }
    }
}
