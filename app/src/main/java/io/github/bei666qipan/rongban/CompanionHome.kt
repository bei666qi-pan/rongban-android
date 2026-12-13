package io.github.bei666qipan.rongban

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bei666qipan.rongban.core.*
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One rounded stroke language. The parent button owns the accessible name. */
@Composable internal fun CompanionIcon(name: String, modifier: Modifier = Modifier.size(23.dp)) {
 val ink = LocalContentColor.current
 Canvas(modifier) {
  val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
  scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
   fun line(x: Float, y: Float, u: Float, v: Float) =
    drawLine(ink, Offset(x, y), Offset(u, v), stroke.width, StrokeCap.Round)
   fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), ink, style = stroke)
   when (name) {
    "home" -> path {
     moveTo(3f, 10f); lineTo(12f, 2.8f); lineTo(21f, 10f); lineTo(21f, 19f)
     quadraticTo(21f, 21f, 19f, 21f); lineTo(5f, 21f)
     quadraticTo(3f, 21f, 3f, 19f); close()
     moveTo(9f, 15f); quadraticTo(12f, 18f, 15f, 15f)
    }
    "chats" -> {
     path {
      moveTo(7f, 19f); lineTo(3.5f, 21f); lineTo(4f, 16f)
      cubicTo(-1f, 8f, 5f, 3f, 12f, 3f); cubicTo(25f, 3f, 25f, 20f, 12f, 20f)
      quadraticTo(9f, 20f, 7f, 19f)
     }
     repeat(3) { drawCircle(ink, 1.1f, Offset(8f + 4 * it, 11.5f)) }
    }
    "memories" -> path {
     moveTo(12f, 21f); cubicTo(-8f, 9f, 7f, -2f, 12f, 7f)
     cubicTo(17f, -2f, 32f, 9f, 12f, 21f); close()
    }
    "skills" -> path {
     moveTo(10f, 4f); quadraticTo(11f, 12f, 18f, 13f)
     quadraticTo(11f, 14f, 10f, 22f); quadraticTo(9f, 14f, 2f, 13f)
     quadraticTo(9f, 12f, 10f, 4f)
     moveTo(18f, 2f); lineTo(18f, 8f); moveTo(15f, 5f); lineTo(21f, 5f)
    }
    "settings" -> {
     drawCircle(ink, 4.3f, Offset(12f, 7f), style = stroke)
     path { moveTo(4f, 21f); cubicTo(4f, 12f, 20f, 12f, 20f, 21f); close() }
    }
    "card" -> {
     drawRoundRect(ink, Offset(2f, 5f), Size(20f, 14f), CornerRadius(3f), style = stroke)
     path { moveTo(3f, 7f); lineTo(12f, 13f); lineTo(21f, 7f) }
    }
    "voice" -> listOf(4f, 10f, 16f, 9f, 5f).forEachIndexed { i, h ->
     line(4f + i * 4, 12f - h / 2, 4f + i * 4, 12f + h / 2)
    }
    "stop" -> drawRoundRect(ink, Offset(5f, 5f), Size(14f, 14f), CornerRadius(3f))
    "write" -> path {
     moveTo(4f, 16f); lineTo(16.5f, 3.5f); quadraticTo(18f, 2f, 20f, 4f)
     quadraticTo(22f, 6f, 20.5f, 7.5f); lineTo(8f, 20f); lineTo(3f, 21f); close()
     moveTo(14f, 6f); lineTo(18f, 10f); moveTo(14f, 20f); lineTo(21f, 20f)
    }
   }
  }
 }
}

@Composable private fun Meadow(modifier: Modifier) {
 val dark = MaterialTheme.colorScheme.background.luminance() < .4f
 Canvas(modifier) {
  val w = size.width; val h = size.height
  val sky = if (dark) listOf(Color(0xFF243941), Color(0xFF53655E))
   else listOf(Color(0xFFD8EAE1), Color(0xFFFAEFD4))
  drawRect(Brush.verticalGradient(sky))
  drawCircle(Color(0xFFFFF4CF).copy(alpha = .26f), h * .21f, Offset(w * .78f, h * .25f))
  drawCircle(if (dark) Color(0xFFF9F6D9) else Color(0xFFFFD99F), h * .15f, Offset(w * .78f, h * .25f))
  if (dark) drawCircle(Color(0xFF32474A), h * .135f, Offset(w * .82f, h * .21f))
  else {
   val white = Color(0xFFFFFCF3)
   drawRoundRect(white, Offset(w * .09f, h * .24f), Size(w * .18f, h * .047f), CornerRadius(h))
   drawCircle(white, h * .06f, Offset(w * .15f, h * .224f))
   drawCircle(white, h * .04f, Offset(w * .193f, h * .228f))
  }
  fun hill(y: Float, up: Float, end: Float, color: Color) {
   drawPath(Path().apply {
    moveTo(0f, y * h); cubicTo(.44f * w, up * h, .64f * w, end * h, w, (end - .12f) * h)
    lineTo(w, h); lineTo(0f, h); close()
   }, color)
  }
  hill(.58f, .35f, .92f, if (dark) Color(0xFF42605B) else Color(0xFFC1D7C1))
  hill(.89f, .74f, .63f, if (dark) Color(0xFF38524D) else Color(0xFFA7C4AE))
  hill(.76f, .65f, 1f, if (dark) Color(0xFF2A463D) else Color(0xFF8FB59D))
  fun daisy(x: Float, y: Float, r: Float) {
   val a = Offset(x * w, y * h); val radius = r * h
   drawLine(Color(0xFF63876C), a, a + Offset(0f, radius * 4), radius * .32f)
   repeat(5) { i ->
    val angle = 2 * Math.PI * i / 5
    drawCircle(Color(0xFFFFFCED), radius * .57f, a + Offset(kotlin.math.sin(angle).toFloat(), kotlin.math.cos(angle).toFloat()) * radius * .8f)
   }
   drawCircle(Color(0xFFF9BD75), radius * .58f, a)
  }
  daisy(.08f, .70f, .033f); daisy(.135f, .77f, .021f)
  daisy(.88f, .655f, .028f); daisy(.93f, .75f, .035f)
 }
}

@Composable internal fun HomePage(
 p: Preferences, memoryCount: Int, vm: AppViewModel,
 onChat: () -> Unit, onVoice: () -> Unit, onCards: () -> Unit, onMemory: () -> Unit,
 onNotification: () -> Unit
) {
 val state by vm.speechState.collectAsStateWithLifecycle()
 var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
 LaunchedEffect(p.focusEnds) {
  now = System.currentTimeMillis()
  while (p.focusEnds > now) { delay(1000); now = System.currentTimeMillis() }
 }
 val focusing = p.focusEnds > now
 var pat by remember { mutableIntStateOf(0) }
 LaunchedEffect(pat) { if (pat > 0) { delay(2200); pat = 0 } }
 val line = when {
  focusing -> "安静陪你专注"
  pat > 0 -> "呼噜呼噜，摸到我啦。"
  p.mood == "有点累" -> "辛苦了，陪你歇一会儿。"
  p.mood == "焦虑" -> "先慢慢呼口气，我在呢。"
  p.mood == "开心" -> "今天有什么好事呀？"
  else -> "有件小事，想说给我听吗？"
 }
 val scheme = MaterialTheme.colorScheme
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item {
   Row(verticalAlignment = Alignment.CenterVertically) {
    Text("绒伴   RONGBAN", Modifier.weight(1f), color = scheme.primary, style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("M 月 d 日  EEEE", Locale.CHINA)), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
   }
   Text("今天，也陪着你。", Modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
  }
  item {
   Surface(shape = RoundedCornerShape(30.dp), color = scheme.surface) {
    Column {
     Box(Modifier.fillMaxWidth().height(178.dp)
      .clickable(onClickLabel = "摸摸桌宠", role = Role.Button) { if (!focusing) pat++ }
      .semantics { contentDescription = p.petName + if (focusing) "正在安静陪伴" else "，摸摸我" },
      contentAlignment = Alignment.BottomCenter) {
      Meadow(Modifier.matchParentSize())
      Pet(Modifier.size(174.dp), when {
       focusing -> "sleep"
       pat > 0 || p.mood == "开心" -> "happy"
       else -> state
      })
     }
     Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(p.petName.take(8), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
      AnimatedContent(line, modifier = Modifier.weight(1f), label = "宠物心情") {
       Text(it, style = MaterialTheme.typography.bodyMedium)
      }
     }
    }
   }
  }
  item {
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Button(onClick = onVoice, modifier = Modifier.weight(1f).heightIn(min = 54.dp), contentPadding = PaddingValues(8.dp)) {
     CompanionIcon("voice"); Spacer(Modifier.width(8.dp)); Text("和我说话", style = MaterialTheme.typography.titleSmall)
    }
    FilledTonalButton(onClick = onChat, modifier = Modifier.weight(1f).heightIn(min = 54.dp), contentPadding = PaddingValues(8.dp)) {
     CompanionIcon("write", Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("写点什么", style = MaterialTheme.typography.titleSmall)
    }
   }
  }
  if (focusing) item {
   Surface(color = scheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
     Column(Modifier.weight(1f)) {
      Text(p.focusLabel, style = MaterialTheme.typography.titleSmall)
      val seconds = (p.focusEnds - now + 999) / 1000
      Text("%02d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.headlineMedium)
     }
     TextButton(onClick = vm::stopFocus) { Text("结束专注") }
    }
   }
  }
  item {
   Text("此刻的心情", style = MaterialTheme.typography.titleMedium)
   Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("平静", "开心", "有点累", "焦虑").forEach { mood ->
     FilterChip(selected = p.mood == mood, onClick = { vm.updatePreferences { it.copy(mood = mood) } },
      shape = CircleShape, label = { Text(mood) },
      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = scheme.primaryContainer, selectedLabelColor = scheme.onPrimaryContainer))
    }
   }
  }
  item {
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    listOf(true, false).forEach { memory ->
     Card(onClick = if (memory) onMemory else onCards, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = if (memory) scheme.primaryContainer else scheme.secondaryContainer)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
       CompanionIcon(if (memory) "memories" else "card")
       Text(if (memory) "记忆小屋" else "卡片工作室", style = MaterialTheme.typography.titleMedium)
       Text(if (memory) "珍藏了 ${memoryCount} 条记忆" else "把一句话做成卡片", style = MaterialTheme.typography.labelMedium)
      }
     }
    }
   }
  }
  if (!focusing) item {
   CompanionPanel {
    Text("一起，专注一小会儿", style = MaterialTheme.typography.titleMedium)
    Text("计时在本机完成。后台提醒可能稍有延迟。", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    TextButton(onClick = { vm.startFocus(25, "陪你专注"); onNotification() }) { Text("开始 25 分钟") }
   }
  }
 }
}
