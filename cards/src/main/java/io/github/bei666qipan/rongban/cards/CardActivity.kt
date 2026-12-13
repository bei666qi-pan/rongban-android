package io.github.bei666qipan.rongban.cards

import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import io.github.bei666qipan.rongban.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@AndroidEntryPoint class CardActivity : ComponentActivity() {
 private val vm: CardViewModel by viewModels()
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  val requestedDraft = intent.getStringExtra(CARD_DRAFT_ID)
  setContent { CardsApp(vm, requestedDraft, ::finish) }
 }
 companion object { const val CARD_DRAFT_ID = "io.github.bei666qipan.rongban.CARD_DRAFT_ID" }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable private fun CardsApp(vm: CardViewModel, requestedDraft: String?, onExit: () -> Unit) {
 val p by vm.preferences.collectAsStateWithLifecycle()
 val cards by vm.cards.collectAsStateWithLifecycle()
 val memories by vm.memories.collectAsStateWithLifecycle()
 val busy by vm.busy.collectAsStateWithLifecycle()
 val status by vm.status.collectAsStateWithLifecycle()
 val context = androidx.compose.ui.platform.LocalContext.current
 val scope = rememberCoroutineScope()
 val snackbar = remember { SnackbarHostState() }
 var editing by rememberSaveable { mutableStateOf(requestedDraft) }
 var directLinkChecked by rememberSaveable { mutableStateOf(false) }
 var fromCompanion by rememberSaveable { mutableStateOf(requestedDraft != null) }
 var deleteDraft by remember { mutableStateOf<CardDraft?>(null) }
 LaunchedEffect(requestedDraft) {
  if (requestedDraft != null && !directLinkChecked) {
   val matchingDraft = vm.dao.cards().first().any { it.id == requestedDraft }
   directLinkChecked = true
   if (!matchingDraft) {
    editing = null
    vm.status.value = "没有找到这张草稿，可以从工作室重新选择。"
   }
  }
 }
 var chooseSource by remember { mutableStateOf(false) }
 var recent by remember { mutableStateOf<List<Message>>(emptyList()) }
 var pendingPaths by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
 val pendingFiles = pendingPaths.map(::File)
 var exporting by remember { mutableStateOf(false) }
 val savePng = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
  if (uri == null) vm.status.value = "已取消保存"
  else scope.launch {
   runCatching { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { output -> pendingFiles.first().inputStream().use { it.copyTo(output) } } } }
    .onSuccess { vm.status.value = "图片已保存" }
    .onFailure { vm.status.value = "保存失败，请重新选择位置" }
  }
 }
 val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
  if (uri == null) vm.status.value = "已取消保存"
  else scope.launch {
   runCatching {
    withContext(Dispatchers.IO) {
     ZipOutputStream(context.contentResolver.openOutputStream(uri)!!).use { zip ->
      pendingFiles.forEach { file -> zip.putNextEntry(ZipEntry(file.name)); file.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
     }
    }
   }.onSuccess { vm.status.value = "分页图片已保存" }.onFailure { vm.status.value = "保存失败，请重新选择位置" }
  }
 }
 LaunchedEffect(status) { status?.let { snackbar.showSnackbar(it); vm.status.value = null } }
 fun export(card: CardDraft, share: Boolean, includeWatermark: Boolean) {
  scope.launch {
   exporting = true
   try {
    val files = withContext(Dispatchers.IO) { CardRenderer.export(context, card, p, includeWatermark) }
    pendingPaths = files.mapTo(arrayListOf()) { it.absolutePath }
    if (share) {
     val uris = files.map { CardRenderer.uri(context, it) }
     val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType("image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
     if (uris.size == 1) intent.putExtra(Intent.EXTRA_STREAM, uris.first()) else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
     intent.clipData = ClipData.newUri(context.contentResolver, "绒伴卡片", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
     context.startActivity(Intent.createChooser(intent, "分享这张绒伴卡片"))
    } else if (files.size == 1) savePng.launch("绒伴卡片.png") else saveZip.launch("绒伴分页卡片.zip")
   } catch (e: CancellationException) { throw e }
   catch (e: Exception) {
    vm.status.value = "导出失败：${e.message ?: "请稍后重试"}"
   } finally { exporting = false }
  }
 }
 RongbanTheme(p.theme) {
  Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
   Column(Modifier.fillMaxSize().padding(padding).semantics { testTagsAsResourceId = true }) {
    val card = cards.firstOrNull { it.id == editing }
    if (editing != null && card != null) {
     var title by rememberSaveable(card.id) { mutableStateOf(card.title) }
     var body by rememberSaveable(card.id) { mutableStateOf(card.body) }
     var template by rememberSaveable(card.id) { mutableStateOf(card.template) }
     val draft = card.copy(title = title, body = body, template = template)
     val validLength = body.length <= CardRenderer.MAX_BODY_LENGTH
     var includeWatermark by rememberSaveable(card.id) { mutableStateOf(false) }
     val canWatermark = p.studentName.isNotBlank() && p.studentNumber.isNotBlank()
     val watermark = canWatermark && includeWatermark
     var preview by remember { mutableStateOf<CardRenderer.Preview?>(null) }
     var previewPage by rememberSaveable(card.id) { mutableIntStateOf(0) }
     var previewError by remember { mutableStateOf<String?>(null) }
     var previewCurrent by remember { mutableStateOf(false) }
     var frameWatermark by remember { mutableStateOf(false) }
     var summary by remember { mutableStateOf<String?>(null) }
     var confirmAi by remember { mutableStateOf(false) }
     LaunchedEffect(draft, previewPage, watermark, if (watermark) p.studentName else "", if (watermark) p.studentNumber else "") {
      previewCurrent = false
      previewError = null
      if (!validLength) {
       preview = null
       return@LaunchedEffect
      }
      delay(220)
      try {
       val frame = withContext(Dispatchers.Default) { CardRenderer.preview(draft, p, previewPage, watermark) }
       preview = frame
       frameWatermark = watermark
       previewCurrent = true
      } catch (e: CancellationException) { throw e }
      catch (e: Exception) { preview = null; previewError = e.message ?: "预览失败，请精简内容后重试" }
     }
     // Store edits while the user is working, and flush on leave/background.
     LaunchedEffect(draft) { if (draft != card) { delay(450); vm.save(draft) } }
     LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (draft != card) vm.save(draft) }
     BackHandler(enabled = !exporting) {
      vm.save(draft) { if (fromCompanion) onExit() else editing = null }
     }
     if (confirmAi) AlertDialog(
      onDismissRequest = { confirmAi = false },
      title = { Text("发送正文来生成精简建议？") },
      text = { Text("仅将这张卡片的正文片段发送给你配置的模型服务，不会附带记忆库内容或课程水印。原文不会自动被替换。") },
      confirmButton = { TextButton(onClick = { confirmAi = false; vm.summarize(draft) { summary = it } }) { Text("发送正文") } },
      dismissButton = { TextButton(onClick = { confirmAi = false }) { Text("取消") } }
     )
     summary?.let { suggestion ->
      AlertDialog(
       onDismissRequest = { summary = null },
       title = { Text("精简建议") },
       text = { Text(suggestion, Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) },
       confirmButton = { TextButton(onClick = { body = suggestion; previewPage = 0; summary = null }) { Text("替换正文") } },
       dismissButton = { TextButton(onClick = { summary = null }) { Text("保留原文") } }
      )
     }
     LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      item {
       Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { vm.save(draft) { editing = null; fromCompanion = false } }) { Text("‹ 工作室") }
        Text("卡片预览", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
       }
      }
      item { CardPreviewFrame(preview?.bitmap?.takeIf { frameWatermark == watermark }, previewError ?: if (validLength) "正在生成预览……" else "超过 20000 字，精简后可预览") }
      item {
       val pageCount = preview?.pageCount ?: 1
       val shownPage = preview?.page ?: 0
       Row(verticalAlignment = Alignment.CenterVertically) {
        Text(when { previewCurrent -> "${shownPage + 1} / $pageCount · 1080 × 1440"; !validLength || previewError != null -> "尚无可用预览"; else -> "正在更新预览" }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (pageCount > 1) {
         TextButton(enabled = previewCurrent && shownPage > 0, onClick = { previewPage = shownPage - 1 }) { Text("上一页") }
         TextButton(enabled = previewCurrent && shownPage < pageCount - 1, onClick = { previewPage = shownPage + 1 }) { Text("下一页") }
        }
       }
      }
      item {
       Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("conversation" to "对话摘录", "memory" to "记忆便签", "review" to "今日回顾").forEach { (key, label) ->
         FilterChip(template == key, { template = key }, label = { Text(label) })
        }
       }
      }
      if (canWatermark) item {
       CompanionPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
         Text("在导出图片添加课程水印", Modifier.weight(1f))
         Switch(includeWatermark, { includeWatermark = it })
        }
        Text("开启后，预览和分享图片会包含姓名、学号。新打开的草稿默认不包含。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
       }
      }
      item {
       Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val canExport = !exporting && body.isNotBlank() && validLength
        Button(enabled = canExport, onClick = { vm.save(draft); export(draft, false, watermark) }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text(if (exporting) "正在导出" else "保存图片") }
        FilledTonalButton(enabled = canExport, onClick = { vm.save(draft); export(draft, true, watermark) }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text("分享到其他 App") }
       }
      }
      item { Text("单页保存为 PNG，长文自动分页并打包为 ZIP。分享前请检查卡片是否包含隐私内容。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
      item { OutlinedTextField(title, { title = it }, label = { Text("标题") }, modifier = Modifier.fillMaxWidth().testTag("card-title"), shape = MaterialTheme.shapes.medium) }
      item { OutlinedTextField(body, { body = it }, label = { Text("卡片内容") }, modifier = Modifier.fillMaxWidth().testTag("card-body"), minLines = 4, maxLines = 10, shape = MaterialTheme.shapes.medium) }
      item {
       Row {
        TextButton(enabled = !busy && body.isNotBlank(), onClick = { confirmAi = true }) { Text(if (busy) "正在整理……" else "AI 精简") }
        TextButton(onClick = { vm.save(draft) { vm.status.value = "草稿已保存" } }) { Text("保存草稿") }
       }
      }
     }
    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
     item {
      CompanionHeader("卡片工作室", "把值得留住的瞬间，送给自己或别人。", "返回", onExit)
     }
     item { Button(onClick = { chooseSource = true; scope.launch { recent = vm.dao.recentMessages().filter { it.state == "complete" && it.content.isNotBlank() } } }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = MaterialTheme.shapes.large) { Text("＋ 从记忆或对话创建") } }
     item { OutlinedButton(onClick = { vm.create("值得留住的一刻", "", "conversation") { editing = it } }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = MaterialTheme.shapes.large) { Text("写一张新的卡片") } }
     if (cards.isEmpty()) item { CompanionEmpty("还没有卡片，从一条记忆开始吧。", "记忆确认后，会出现在这里。") }
     items(cards, key = { it.id }) { d ->
      CompanionNote(d.title.ifBlank { "未命名卡片" }, d.body.ifBlank { "还没有写内容。" }, onClick = { editing = d.id }) {
       StatusMark(when (d.template) { "memory" -> "记忆便签"; "review" -> "今日回顾"; else -> "对话摘录" })
       Spacer(Modifier.weight(1f))
       TextButton(onClick = { deleteDraft = d }) { Text("删除草稿") }
      }
     }
    }
   }
  }
  deleteDraft?.let { draft ->
   AlertDialog(
    onDismissRequest = { deleteDraft = null },
    title = { Text("删除这张草稿？") },
    text = { Text("卡片草稿会移除，原始记忆和对话不会受影响。") },
    confirmButton = { TextButton(onClick = { vm.delete(draft.id); deleteDraft = null }) { Text("删除") } },
    dismissButton = { TextButton(onClick = { deleteDraft = null }) { Text("保留") } }
   )
  }
  if (chooseSource) AlertDialog(
   onDismissRequest = { chooseSource = false },
   title = { Text("选择要分享的内容") },
   text = {
    LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     if (memories.none { !it.pending } && recent.isEmpty()) item { Text("主 App 还没有数据。可以先添加记忆，或者写一张新卡片。") }
     items(memories.filter { !it.pending }) { m -> TextButton(onClick = { vm.create(m.title, m.content, "memory") { editing = it }; chooseSource = false }) { Text("记忆 · ${m.title}", maxLines = 2, overflow = TextOverflow.Ellipsis) } }
     items(recent.take(30)) { m -> TextButton(onClick = { vm.create("这一段相遇", m.content, "conversation") { editing = it }; chooseSource = false }) { Text("${if (m.role == "user") "你" else "绒伴"} · ${m.content.take(40)}") } }
    }
   },
   confirmButton = { TextButton(onClick = { chooseSource = false }) { Text("关闭") } }
  )
 }
}
