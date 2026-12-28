package az.texnotelekom.app

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

private const val SUPPORT_GROUP_ADMIN_UID = "FflCErahavNIb8ZXsvHIyrxZYZH3"
private val GroupPurple = Color(0xFF8500FF)
private val GroupDeep = Color(0xFF090313)
private val GroupPanel = Color(0xFF1A1028)
private val GroupGlow = Color(0xFFB34CFF)

private data class SupportGroupMessage(
    val id: String,
    val uid: String,
    val nickname: String,
    val text: String,
    val createdAt: Long
)

@Composable
internal fun SupportGroupScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val user = FirebaseAuth.getInstance().currentUser
    val context = LocalContext.current
    val messages = remember { mutableStateListOf<SupportGroupMessage>() }
    val reacted = remember { mutableStateMapOf<String, Boolean>() }
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<SupportGroupMessage?>(null) }
    var error by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val isAdmin = user?.uid == SUPPORT_GROUP_ADMIN_UID

    DisposableEffect(user?.uid) {
        var registration: ListenerRegistration? = null
        if (user != null) {
            registration = db.collection("support_group_messages")
                .orderBy("created_at").limit(250)
                .addSnapshotListener { snapshot, exception ->
                    if (exception != null) {
                        error = "Mesajlar yüklənmədi: ${exception.localizedMessage}"
                    } else if (snapshot != null) {
                        messages.clear()
                        snapshot.documents.forEach { doc ->
                            messages.add(SupportGroupMessage(
                                id = doc.id,
                                uid = doc.getString("uid").orEmpty(),
                                nickname = doc.getString("nickname") ?: "İstifadəçi",
                                text = doc.getString("text").orEmpty(),
                                createdAt = doc.getTimestamp("created_at")?.toDate()?.time ?: 0L
                            ))
                        }
                    }
                }
        }
        onDispose { registration?.remove() }
    }

    Column(Modifier.fillMaxSize().background(GroupDeep)) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF17052B), Color(0xFF3A0875), Color(0xFF160528))))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Geri", tint = Color.White)
            }
            Box(
                Modifier.size(43.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF9C32FF), Color(0xFF16052D))))
                    .border(1.dp, Color(0xFFE0B5FF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("T", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TEXNO DƏSTƏK QRUPU", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Text("✦", color = GroupGlow, fontSize = 15.sp)
                }
                Text("8.4K üzv  •  Aktivdir 🟢", color = Color(0xFFC9B5DD), fontSize = 11.sp)
            }
            Box {
                var expanded by remember { mutableStateOf(false) }
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Daha çox", tint = Color.White)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Qrup məlumatı") }, onClick = {
                        expanded = false
                        Toast.makeText(context, "TEXNO DƏSTƏK QRUPU", Toast.LENGTH_SHORT).show()
                    })
                }
            }
        }

        GroupHeroBanner()

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF26113F), Color(0xFF180D2A))))
                .clickable { Toast.makeText(context, "Qrup qaydaları: hörmətlə ünsiyyət saxlayın.", Toast.LENGTH_LONG).show() }
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.PushPin, contentDescription = null, tint = GroupGlow)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Sabitlənmiş mesaj", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("✳ Qrup qaydaları ilə tanış olun!", color = Color(0xFFCAB6E0), fontSize = 11.sp)
            }
            Text("›", color = Color.White, fontSize = 23.sp)
        }

        if (user == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Qrupa qoşulmaq üçün hesabınıza daxil olun.", color = Color.White)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 11.dp),
                contentPadding = PaddingValues(top = 5.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        GroupBubble(
                            nickname = "AQŞİN KƏRİMOV", body = "Hər kəsə salam 🙌\nQrupa xoş gəlmisiniz\nProblemləriniz varsa, buyurun yazın",
                            mine = false, admin = true, likes = 45, hearts = 18,
                            onLike = {}, onHeart = {}, onReply = {}, onShare = {}, onDelete = null
                        )
                    }
                    item {
                        Text("İlk mesajı sən yaz və söhbətə qoşul!", color = Color(0xFFBFA8D8), fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(10.dp))
                    }
                }
                items(messages, key = { it.id }) { item ->
                    val mine = item.uid == user.uid
                    GroupBubble(
                        nickname = item.nickname,
                        body = item.text,
                        mine = mine,
                        admin = item.uid == SUPPORT_GROUP_ADMIN_UID,
                        likes = if (reacted[item.id] == true) 1 else 0,
                        hearts = 0,
                        onLike = { reacted[item.id] = !(reacted[item.id] ?: false) },
                        onHeart = { reacted[item.id] = !(reacted[item.id] ?: false) },
                        onReply = { replyTo = item },
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${item.nickname}: ${item.text}")
                            }
                            context.startActivity(Intent.createChooser(send, "Mesajı paylaş"))
                        },
                        onDelete = if (isAdmin || mine) ({ db.collection("support_group_messages").document(item.id).delete() }) else null
                    )
                }
            }
            if (error.isNotBlank()) {
                Text(error, color = Color(0xFFFF8999), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp))
            }
            if (replyTo != null) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF241438)).padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Cavab: ${replyTo!!.nickname}", color = GroupGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(replyTo!!.text, color = Color.White, fontSize = 11.sp, maxLines = 1)
                    }
                    IconButton(onClick = { replyTo = null }) {
                        Text("×", color = Color.White, fontSize = 22.sp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF130D20)).padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { Toast.makeText(context, "Emoji paneli tezliklə əlavə ediləcək.", Toast.LENGTH_SHORT).show() }) {
                    Icon(Icons.Default.EmojiEmotions, contentDescription = "Emoji", tint = Color(0xFFE4D6F2))
                }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF21172F)).border(1.dp, Color(0xFF49315E), RoundedCornerShape(22.dp))
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (draft.isEmpty()) Text("Mesaj yazın...", color = Color(0xFFB9A9C9), fontSize = 14.sp)
                        BasicTextField(
                            value = draft, onValueChange = { if (it.length <= 1000) draft = it },
                            modifier = Modifier.fillMaxWidth(), textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                            maxLines = 4
                        )
                    }
                    IconButton(onClick = { Toast.makeText(context, "Fayl əlavə etmə funksiyası hazırlanır.", Toast.LENGTH_SHORT).show() }, modifier = Modifier.size(30.dp)) {
                        Text("📎", fontSize = 18.sp)
                    }
                    IconButton(onClick = { Toast.makeText(context, "Kamera funksiyası hazırlanır.", Toast.LENGTH_SHORT).show() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Kamera", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.width(5.dp))
                IconButton(
                    enabled = draft.isNotBlank() && !sending,
                    onClick = {
                        val current = user
                        val text = draft.trim()
                        if (current != null && text.isNotEmpty()) {
                            sending = true
                            val name = current.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "İstifadəçi"
                            val payload = hashMapOf<String, Any>(
                                "uid" to current.uid,
                                "nickname" to name.take(50),
                                "text" to (replyTo?.let { "↪ ${it.nickname}: ${it.text.take(90)}\n$text" } ?: text),
                                "created_at" to FieldValue.serverTimestamp()
                            )
                            db.collection("support_group_messages").add(payload)
                                .addOnSuccessListener {
                                    draft = ""; replyTo = null; error = ""; sending = false
                                }
                                .addOnFailureListener {
                                    error = "Mesaj göndərilmədi: ${it.localizedMessage}"
                                    sending = false
                                }
                        }
                    },
                    modifier = Modifier.size(43.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFB52CFF), Color(0xFF6800D8))))
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Göndər", tint = Color.White)
                }
            }
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF10091B)).padding(horizontal = 13.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                GroupAction(Icons.Default.Favorite, "Reaksiya") { Toast.makeText(context, "Mesajın altındakı 👍 və ❤️ düymələrindən istifadə edin.", Toast.LENGTH_SHORT).show() }
                GroupAction(Icons.Default.Reply, "Cavab") { replyTo = messages.lastOrNull() }
                GroupAction(Icons.Default.Share, "Paylaş") {
                    val text = messages.lastOrNull()?.text ?: "TEXNO DƏSTƏK QRUPU"
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                    context.startActivity(Intent.createChooser(send, "Paylaş"))
                }
                GroupAction(Icons.Default.MoreVert, "Daha çox") { Toast.makeText(context, "Qrup menyusu yuxarı sağ küncdədir.", Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

@Composable
private fun GroupHeroBanner() {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)
            .height(150.dp).clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF12002D), Color(0xFF5600A8), Color(0xFF08051D))))
            .border(1.dp, Color(0xFF9D40FF), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text("⚡          👑          ⚡", color = Color(0xFFFFD33D), fontSize = 29.sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(38.dp))
            Text("TEXNO", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black)
            Text("DƏSTƏK QRUPU", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
            Text("Sual ver  •  Dəstək al  •  Birlikdə öyrən", color = Color(0xFFFFD33D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("🤖", fontSize = 25.sp)
            Text("📱", fontSize = 25.sp)
            Text("💻", fontSize = 25.sp)
        }
    }
}

@Composable
private fun GroupBubble(
    nickname: String, body: String, mine: Boolean, admin: Boolean, likes: Int, hearts: Int,
    onLike: () -> Unit, onHeart: () -> Unit, onReply: () -> Unit, onShare: () -> Unit, onDelete: (() -> Unit)?
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!mine) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.linearGradient(listOf(GroupPurple, Color(0xFF3A00A0)))),
                contentAlignment = Alignment.Center) {
                Text(nickname.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
        }
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(17.dp))
                .background(if (mine) Brush.linearGradient(listOf(Color(0xFF7823C8), Color(0xFF4A168C))) else Brush.linearGradient(listOf(Color(0xFF211A30), Color(0xFF191325))))
                .border(1.dp, if (mine) Color(0xFFB64CFF) else Color(0xFF39294B), RoundedCornerShape(17.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nickname, color = if (mine) Color(0xFFE2B5FF) else Color(0xFFD3A1FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (admin) {
                    Spacer(Modifier.width(5.dp))
                    Text("Admin", color = Color.White, fontSize = 9.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF7300D8)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(body, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x332A1B40)).clickable { onLike() }.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("👍", fontSize = 13.sp); Spacer(Modifier.width(4.dp)); Text(likes.toString(), color = Color.White, fontSize = 11.sp)
                }
                Spacer(Modifier.width(5.dp))
                Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x332A1B40)).clickable { onHeart() }.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("❤️", fontSize = 13.sp); Spacer(Modifier.width(4.dp)); Text(hearts.toString(), color = Color.White, fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("20:37", color = Color(0xFFB8A9C7), fontSize = 9.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onReply, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.height(28.dp)) {
                    Icon(Icons.Default.Reply, contentDescription = null, tint = Color(0xFFD8B4F4), modifier = Modifier.size(14.dp))
                    Text("Cavab", color = Color(0xFFD8B4F4), fontSize = 10.sp)
                }
                TextButton(onClick = onShare, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.height(28.dp)) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFFD8B4F4), modifier = Modifier.size(14.dp))
                    Text("Paylaş", color = Color(0xFFD8B4F4), fontSize = 10.sp)
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.height(28.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Sil", tint = Color(0xFFFF8A9A), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        if (mine) Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun GroupAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = label, tint = GroupGlow, modifier = Modifier.size(21.dp))
        Text(label, color = Color.White, fontSize = 10.sp)
    }
}
