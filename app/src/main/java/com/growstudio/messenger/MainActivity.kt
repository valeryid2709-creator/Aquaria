package com.growstudio.messenger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF100D15)
private val Bar = Color(0xFF191520)
private val CardBg = Color(0xFF211B2A)
private val Purple = Color(0xFF9B83C8)
private val TextMain = Color(0xFFF6F3F8)
private val TextMuted = Color(0xFF9C93A8)
private val Green = Color(0xFF7EBA98)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(25, 21, 32)
        window.navigationBarColor = android.graphics.Color.rgb(16, 13, 21)
        setContent { MessengerRoot() }
    }
}

private enum class Page { Chats, Customize, Settings }
private data class Chat(val name: String, val preview: String, val time: String, val avatar: String, val unread: Int = 0, val online: Boolean = false, val pinned: Boolean = false)

@Composable
private fun MessengerRoot() {
    var page by remember { mutableStateOf(Page.Chats) }
    var opened by remember { mutableStateOf<Chat?>(null) }
    val chats = remember { listOf(
        Chat("Избранное", "Заметки и сохранённые сообщения", "12:54", "★", pinned = true),
        Chat("Александр", "Окей, договорились", "12:48", "А", 2, true, true),
        Chat("Команда", "Илья: макет уже готов", "11:32", "К", 5, pinned = true),
        Chat("Мария", "Отправила тебе файл", "Вчера", "М", online = true),
        Chat("Разработка", "Новый экран выглядит лучше", "Вт", "Р"),
        Chat("Даниил", "Спасибо!", "Пн", "Д")
    ) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Bg, surface = Bar, onSurface = TextMain)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (opened != null) Conversation(opened!!, { opened = null })
            else Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (page) {
                        Page.Chats -> ChatList(chats) { opened = it }
                        Page.Customize -> PlaceholderPage("Кастомизация", "Настрой внешний вид приложения", Icons.Rounded.Palette)
                        Page.Settings -> PlaceholderPage("Настройки", "Параметры приложения и профиля", Icons.Rounded.Settings)
                    }
                }
                BottomTabs(page) { page = it }
            }
        }
    }
}

@Composable
private fun ChatList(chats: List<Chat>, onOpen: (Chat) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Bar).padding(start = 18.dp, end = 12.dp, top = 13.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Messenger", color = TextMain, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("личные сообщения", color = TextMuted, fontSize = 11.sp)
            }
            IconButton(onClick = {}) { Icon(Icons.Rounded.Search, null, tint = TextMain) }
            IconButton(onClick = {}) { Icon(Icons.Rounded.Edit, null, tint = Purple) }
            IconButton(onClick = {}) { Icon(Icons.Rounded.MoreVert, null, tint = TextMain) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            FilterChip("Все", true)
            FilterChip("Личные", false)
            FilterChip("Группы", false)
            FilterChip("Непрочитанные", false)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 10.dp)) {
            items(chats) { chat ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(chat) }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(if (chat.name == "Избранное") Purple.copy(.22f) else CardBg).border(1.dp, Purple.copy(.22f), CircleShape), contentAlignment = Alignment.Center) {
                        if (chat.name == "Избранное") Icon(Icons.Rounded.Bookmark, null, tint = Purple, modifier = Modifier.size(25.dp))
                        else Text(chat.avatar, color = Purple, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(chat.name, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (chat.pinned) { Spacer(Modifier.width(5.dp)); Icon(Icons.Rounded.PushPin, null, tint = TextMuted, modifier = Modifier.size(12.dp)) }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(chat.preview, color = TextMuted, fontSize = 12.sp, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(chat.time, color = TextMuted, fontSize = 10.sp)
                        if (chat.unread > 0) {
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.clip(CircleShape).background(Purple).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                Text(chat.unread.toString(), color = Bg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        } else if (chat.online) {
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Green))
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = .045f), modifier = Modifier.padding(start = 78.dp))
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, active: Boolean) {
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (active) Purple.copy(.22f) else CardBg).border(1.dp, if (active) Purple.copy(.45f) else Color.White.copy(.05f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = if (active) Purple else TextMuted, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Conversation(chat: Chat, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Bar).padding(horizontal = 5.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, null, tint = TextMain) }
            Box(Modifier.size(40.dp).clip(CircleShape).background(CardBg), contentAlignment = Alignment.Center) { Text(chat.avatar, color = Purple, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(chat.name, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(if (chat.online) "в сети" else "был(а) недавно", color = TextMuted, fontSize = 11.sp)
            }
            IconButton(onClick = {}) { Icon(Icons.Rounded.Call, null, tint = TextMain) }
            IconButton(onClick = {}) { Icon(Icons.Rounded.MoreVert, null, tint = TextMain) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Wallpaper()
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).background(Bar.copy(.9f)).padding(horizontal = 12.dp, vertical = 5.dp)) { Text("Сегодня", color = TextMuted, fontSize = 11.sp) }
                Bubble("Привет! Как тебе новый интерфейс?", "12:41", false)
                Bubble("Выглядит спокойно. Фиолетовый не слишком яркий — это хорошо.", "12:43", true)
                Bubble("Тогда оставляем эту палитру и двигаемся дальше.", "12:45", false)
                Bubble("Окей, тогда на связи", "12:48", true)
                Spacer(Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().background(Bar).padding(horizontal = 7.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {}) { Icon(Icons.Rounded.AttachFile, null, tint = Purple) }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(CardBg).padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Сообщение", Modifier.weight(1f), color = TextMuted, fontSize = 14.sp)
                Icon(Icons.Rounded.EmojiEmotions, null, tint = TextMuted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(5.dp))
            IconButton(onClick = {}) { Icon(Icons.Rounded.Mic, null, tint = Purple) }
        }
    }
}

@Composable
private fun Bubble(text: String, time: String, outgoing: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start) {
        Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(if (outgoing) Color(0xFFEDE8F4) else Color.White).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(text, color = Color(0xFF211D26), fontSize = 14.sp, lineHeight = 19.sp)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text(time, color = Color(0xFF827B89), fontSize = 9.sp)
                if (outgoing) { Spacer(Modifier.width(3.dp)); Icon(Icons.Rounded.DoneAll, null, tint = VioletSoft, modifier = Modifier.size(13.dp)) }
            }
        }
    }
}

@Composable
private fun Wallpaper() {
    Canvas(Modifier.fillMaxSize().background(Color(0xFF100D16))) {
        val step = 68.dp.toPx()
        for (x in -1..(size.width / step).toInt() + 1) for (y in -1..(size.height / step).toInt() + 1) {
            val px = x * step + if (y % 2 == 0) 0f else step / 2
            val py = y * step
            drawCircle(Purple.copy(alpha = .075f), 12.dp.toPx(), Offset(px, py), style = Stroke(1.dp.toPx()))
            drawCircle(Purple.copy(alpha = .055f), 2.dp.toPx(), Offset(px + step / 2, py + step / 2))
        }
    }
}

@Composable
private fun PlaceholderPage(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().padding(22.dp)) {
        Text(title, color = TextMain, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bar).padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Purple, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Text("Раздел пока в разработке", color = TextMain, fontSize = 14.sp)
        }
    }
}

@Composable
private fun BottomTabs(selected: Page, onSelect: (Page) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Bar).navigationBarsPadding().padding(top = 7.dp, bottom = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        TabButton(Icons.Rounded.ChatBubble, "Чаты", selected == Page.Chats) { onSelect(Page.Chats) }
        TabButton(Icons.Rounded.Palette, "Кастомизация", selected == Page.Customize) { onSelect(Page.Customize) }
        TabButton(Icons.Rounded.Settings, "Настройки", selected == Page.Settings) { onSelect(Page.Settings) }
    }
}

@Composable
private fun TabButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(100.dp).clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (active) Purple else TextMuted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (active) Purple else TextMuted, fontSize = 10.sp, maxLines = 1)
    }
}
