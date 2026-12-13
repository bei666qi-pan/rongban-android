package io.github.bei666qipan.rongban

import android.app.*
import android.content.*
import android.content.pm.ApplicationInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bei666qipan.rongban.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import java.io.File
import javax.inject.Inject

@HiltViewModel class AppViewModel @Inject constructor(val dao:RongbanDao,val settings:SettingsStore,val credentials:CredentialStore,private val ai:AiClient,@ApplicationContext private val context:Context):ViewModel() {
 val preferences=settings.flow.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),Preferences())
 val conversations=dao.conversations().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val memories=dao.memories().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val skills=dao.skills().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val active=MutableStateFlow<String?>(null)
 val busy=MutableStateFlow(false)
 val speechState=CompanionState.emotion
 val voiceText=MutableStateFlow("")
 val recognizedText=MutableStateFlow("")
 val status=MutableStateFlow<String?>(null)
 val ready=MutableStateFlow(false)
 private val speech=SpeechEngine(context)
 private var request:Job?=null
 private var voice:Job?=null
 private var requestVersion=0
 private var voiceVersion=0
 private var memoryWork:Job?=null
 private val pendingCommands=mutableMapOf<String,Command.Missing>()
 private val providerLock = Mutex()
 // A one-shot navigation event: wait for Room before handing a draft to the second activity.
 val openDraft = MutableStateFlow<String?>(null)
 private var creatingDraft = false
 init {
  viewModelScope.launch {
   dao.recoverInterruptedReplies()
   for(skill in BuiltinSkills.all) if(dao.skillList().none { it.id==skill.id }) dao.put(skill)
   val file=File(context.filesDir,"credential-once.json")
   if(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0 && file.exists()) {
    try { val obj=Json.parseToJsonElement(file.readText()).jsonObject;credentials.put(obj["id"]!!.jsonPrimitive.content,obj["key"]!!.jsonPrimitive.content);val name=obj["studentName"]?.jsonPrimitive?.contentOrNull.orEmpty();val number=obj["studentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty();if(name.isNotBlank() && number.isNotBlank()) settings.update {it.copy(studentName=name,studentNumber=number)} } finally { file.delete() }
   };ready.value=true
  }
 }
 fun notify(text:String) {status.value=text}
 fun updatePreferences(block:(Preferences)->Preferences) {viewModelScope.launch {settings.update(block)}}
 fun createConversation(after:(String)->Unit) {viewModelScope.launch {val c=Conversation();dao.put(c);active.value=c.id;after(c.id)}}
 fun removeConversation(c:Conversation) {pendingCommands.remove(c.id); memoryWork?.cancel();viewModelScope.launch {dao.deleteConversation(c.id);if(active.value==c.id) active.value=null}}
 fun saveMemory(m: Memory) {
  viewModelScope.launch {
   val records = dao.memoryList()
   val previous = records.firstOrNull { it.id == m.id }
   if (records.any { it.id != m.id && it.content.trim() == m.content.trim() }) {
    notify("这件事已经在记忆里了")
    return@launch
   }
   val clearSummaries = previous != null && previous.kind != "summary" &&
    (previous.content != m.content || previous.enabled != m.enabled)
   if (clearSummaries) memoryWork?.cancel()
   val source = if (previous?.pending == true && !m.pending) {
    if (m.kind == "summary") "对话情境摘要，用户已确认" else "AI 提取，用户已确认"
   } else m.source
   dao.saveReviewed(m.copy(source = source, updated = System.currentTimeMillis()), clearSummaries)
   notify("记忆已保存")
  }
 }
 fun forget(m:Memory) {memoryWork?.cancel();viewModelScope.launch {dao.forgetMemory(m.id, !m.pending && m.kind != "summary");notify(if (m.pending) "已忽略这条建议" else "这条记忆已移除，后续相遇不再引用")}}
 fun saveSkill(s:Skill) {viewModelScope.launch {dao.put(s);notify("技能已保存")}}
 fun importSkill(content:String) {viewModelScope.launch {runCatching {BuiltinSkills.parse(content)}.onSuccess {dao.put(it);notify("技能已导入")}.onFailure {notify(it.message ?: "技能格式无法识别")}}}
 fun deleteSkill(s:Skill) {viewModelScope.launch {dao.deleteSkill(s.id)}}
 private suspend fun providerKey(config: ProviderConfig, input: String?): String {
  require(config.canReuseKey(config)) { "请填写完整的 HTTPS 地址，不要放入密钥或查询参数" }
  if (!input.isNullOrBlank()) return input.trim()
  val previous = settings.flow.first().providers.firstOrNull { it.id == config.id } ?: return ""
  val stored = withContext(Dispatchers.IO) { credentials.get(config.id) }
  require(stored.isBlank() || config.canReuseKey(previous)) { "服务地址已更换，请重新输入 API Key" }
  return stored
 }

 fun saveProvider(config: ProviderConfig, key: String?) {
  viewModelScope.launch {
   try {
    providerLock.withLock {
     providerKey(config, key)
     val previous = settings.flow.first().providers.firstOrNull { it.id == config.id }
     // Changing server and key must not associate either server with the other's credentials.
     val replacement = if (previous != null && !config.canReuseKey(previous)) config.copy(id = newId()) else config
     if (!key.isNullOrBlank()) withContext(Dispatchers.IO) { credentials.put(replacement.id, key.trim()) }
     settings.update { p -> p.copy(providers = p.providers.filterNot { it.id == config.id } + replacement, activeProvider = replacement.id) }
     if (replacement.id != config.id) withContext(Dispatchers.IO) { credentials.put(config.id, "") }
     notify("模型配置已保存")
    }
   } catch (e: CancellationException) { throw e }
   catch (e: IllegalArgumentException) { notify(e.message ?: "请检查配置") }
   catch (e: Exception) { notify("配置未能保存，请重试") }
  }
 }

 fun testProvider(config: ProviderConfig, key: String?) {
  viewModelScope.launch {
   notify("正在测试连接……")
   try {
    val resolved = providerLock.withLock { providerKey(config, key) }
    ai.complete(config, resolved, listOf("user" to "请只回复：连接成功。"))
    notify("连接成功：${config.model}")
   } catch (e: CancellationException) { throw e }
   catch (e: Exception) { notify(e.message ?: "连接失败") }
  }
 }

 fun disableContext() {
  memoryWork?.cancel()
  updatePreferences { it.copy(memoryEnabled = false) }
 }

 fun cancel() {requestVersion++;request?.cancel();memoryWork?.cancel();stopSpeech();busy.value=false;speechState.value="idle";notify("已停止生成")}
 fun stopSpeech() {voiceVersion++;speech.stop();voice?.cancel();speechState.value="idle"}
 fun listen(id:String) {
  if(speechState.value=="listening") {speech.stop();return}
  stopSpeech();voiceText.value=""
  val version=voiceVersion
  voice=viewModelScope.launch {
   speechState.value="preparing"
   try {val result=speech.listen(onPartial={if(version==voiceVersion) voiceText.value=it},onStarted={if(version==voiceVersion) speechState.value="listening"});if(result.isBlank()) notify("没有听清，可以再试一次或输入文字") else {recognizedText.value=result;notify("识别完成，可以编辑后发送")}} catch(e:CancellationException) {throw e} catch(e:Exception) {notify(e.message ?: "语音不可用，请用文字输入")} finally {if(version==voiceVersion) speechState.value="idle"}
  }
 }
 fun speak(text:String) {stopSpeech();val version=voiceVersion;voice=viewModelScope.launch {speechState.value="speaking";try {speech.speak(text)} catch(e:CancellationException) {throw e} catch(e:Exception) {notify("朗读暂时不可用，请阅读文字")} finally {if(version==voiceVersion) speechState.value="idle"}}}
 fun startFocus(minutes:Int,label:String) {
  val ends=System.currentTimeMillis()+minutes*60000L
  updatePreferences {it.copy(focusEnds=ends,focusLabel=label)}
  val pending=PendingIntent.getBroadcast(context,41,Intent(context,FocusReceiver::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,ends,pending)
 }
 fun stopFocus() {updatePreferences {it.copy(focusEnds=0,focusLabel="")};context.getSystemService(AlarmManager::class.java).cancel(PendingIntent.getBroadcast(context,41,Intent(context,FocusReceiver::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))}
 fun saveCard(title: String, body: String, template: String = "conversation") {
  if (creatingDraft || body.isBlank()) return
  creatingDraft = true
  viewModelScope.launch {
   try {
    val card = CardDraft(title = title, body = body, template = template)
    dao.put(card)
    openDraft.value = card.id
   } catch (e: CancellationException) { throw e }
   catch (e: Exception) { notify("草稿保存失败，请重试") }
   finally { creatingDraft = false }
  }
 }
 fun send(id:String,text:String,chosenSkill:Skill?=null) {
  if(text.isBlank() || busy.value) return
  stopSpeech();val version=++requestVersion
  busy.value=true
  request=viewModelScope.launch {
   busy.value=true;speechState.value="thinking"
   var streamingId:String?=null
   try {
    dao.put(Message(conversationId=id,role="user",content=text.trim()))
    val list=dao.messageList(id).filter {it.state=="complete"}
    if(list.count {it.role=="user"}==1) dao.put(Conversation(id=id,title=text.take(22)))
    val command=if(chosenSkill?.executor=="prompt") Command.Chat else pendingCommands.remove(id)?.let {CommandParser.continueWith(it,text)} ?: CommandParser.parse(text)
    if(command is Command.Missing) pendingCommands[id]=command
    val required=when(command) {is Command.Remember->"remember";is Command.Recall->"recall";is Command.Focus->"focus";Command.Review->"review";Command.Card->"card";Command.Encourage->"encourage";else->null}
    val disabled=required!=null && dao.skillList().none {it.id==required && it.enabled}
    val response=if(disabled) "这个技能已关闭，你可以在技能页重新开启。" else when(command) {
     is Command.Remember -> {
      val same = dao.memoryList().firstOrNull { it.kind != "summary" && it.content.trim() == command.content.trim() }
      when {
       same == null -> {
        dao.put(Memory(title = command.content.take(24), content = command.content, source = "明确语音 / 文字指令", sourceConversationId = id))
        "记住了：${command.content}。你随时可以在记忆页修改或移除。"
       }
       same.pending -> "记忆小屋里有一条相同的建议，确认后我才会引用它。"
       !same.enabled -> "这条记忆已停用。想重新使用，可以在记忆小屋里打开它。"
       else -> "这件事我已经记得了。"
      }
     }
     is Command.Recall -> {
      val records = dao.memoryList()
      val found = withContext(Dispatchers.Default) { MemoryContext.recall(records, command.query) }
      when {
       found.isNotEmpty() -> "我记得这些：\n" + found.joinToString("\n") { "· ${it.content}" }
       command.query.isBlank() -> "我还没有可以回忆的内容。试着告诉我：记住，我喜欢……"
       else -> "没找到和「${command.query.take(40)}」有关的记忆。试试更短的关键词，或去记忆小屋看看。"
      }
     }
     is Command.Focus->{startFocus(command.minutes,command.label);"好，陪你专注 ${command.minutes} 分钟。开始之前，把手边最重要的一件事放在眼前。"}
     is Command.Missing->command.hint
     Command.Card->{val body=list.filter {it.role=="assistant"}.lastOrNull()?.content ?: "与你相遇的这一刻。";dao.put(CardDraft(title="我们的相遇",body=body,source=id));"卡片草稿已经准备好了。从卡片工作室打开，就能预览和分享。"}
     else -> {
      val pref=settings.flow.first();val config=pref.provider()
      val memoryList=dao.memoryList()
      val instruction=when(command) {Command.Review->"根据用户今天的对话做简短回顾。今天的对话："+dao.recentMessages().filter {it.created>=java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()}.reversed().joinToString("\n") {it.content.take(300)};Command.Encourage->"结合用户心情给出温柔具体的鼓励。";else->chosenSkill?.body.orEmpty()}
      val system=MemoryContext.system(pref,memoryList,text,instruction)
      val responseId = newId()
      streamingId = responseId
      val buffer = StringBuilder()
      var lastWrite = 0L
      val reply = Message(id = responseId, conversationId = id, role = "assistant", content = "", state = "streaming")
      dao.put(reply)
      val savedKey = withContext(Dispatchers.IO) { credentials.get(config.id) }
      ai.stream(config, savedKey, listOf("system" to system) + list.takeLast(16).map { it.role to it.content.take(2000) }).collect { delta ->
       buffer.append(delta)
       val now = android.os.SystemClock.elapsedRealtime()
       if (lastWrite == 0L || now - lastWrite >= 80L) {
        dao.put(reply.copy(content = buffer.toString()))
        lastWrite = now
       }
      }
      val assembled = buffer.toString()
      check(assembled.isNotBlank()) {"模型没有返回文字，请重试"};dao.put(reply.copy(content = assembled, state = "complete"))
      if(pref.memoryEnabled && command is Command.Chat && chosenSkill==null) extractMemory(id,text,config)
      assembled
     }
    }
    if(dao.messageList(id).lastOrNull()?.role!="assistant") dao.put(Message(conversationId=id,role="assistant",content=response))
   } catch(e:CancellationException) {withContext(NonCancellable) {dao.messageList(id).firstOrNull {it.id==streamingId && it.state=="streaming"}?.let {dao.put(it.copy(content=it.content.ifBlank {"已停止生成。"},state="cancelled"))}};throw e} catch(e:Exception) {val message=e.message ?: "没有完成，请重试";dao.messageList(id).firstOrNull {it.id==streamingId && it.state=="streaming"}?.let {dao.put(it.copy(content=it.content.ifBlank {message},state="error"))};notify(message)} finally {if(version==requestVersion) {busy.value=false;speechState.value="idle"}}
  }
 }
 private fun extractMemory(id:String,user:String,provider:ProviderConfig) {
  memoryWork?.cancel()
  memoryWork=viewModelScope.launch {
   val pref=settings.flow.first();if(!pref.memoryEnabled) return@launch
   val p=pref.provider();if(p!=provider) return@launch
   runCatching {
    val result=ai.complete(p,credentials.get(p.id),listOf("system" to "从用户直接陈述中提取一个稳定偏好或重要事实。不要从助手回答中推测。只输出 JSON：{\"title\":\"短标题\",\"content\":\"用户事实\",\"aliases\":\"关键词\"}。没有合适事实则输出 {}。", "user" to user.take(2000)))
    val clean=result.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val obj=Json.parseToJsonElement(clean).jsonObject
    val content=obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1000)
    currentCoroutineContext().ensureActive()
    if(content.isNotBlank() && dao.messageList(id).isNotEmpty() && dao.memoryList().none {it.content.trim()==content.trim()}) dao.put(Memory(title=obj["title"]?.jsonPrimitive?.contentOrNull ?: content.take(24),content=content,aliases=obj["aliases"]?.jsonPrimitive?.contentOrNull.orEmpty(),source="AI 提取，等待你的确认",sourceConversationId=id,pending=true))
    val history=dao.messageList(id)
    if(history.count {it.role=="user"}%6==0) {
     val summary=ai.complete(p,credentials.get(p.id),listOf("system" to "把这段对话概括为 150 字以内的情境摘要。只依据真实内容，避免推测。", "user" to history.takeLast(12).joinToString("\n") {it.content.take(600)}))
     currentCoroutineContext().ensureActive()
     if(dao.messageList(id).isNotEmpty()) dao.put(Memory(title="最近的一段相遇",content=summary.take(1200),kind="summary",source="对话情境摘要，等待你的确认",sourceConversationId=id,pending=true))
    }
   }
  }
 }
 override fun onCleared() {speech.stop();super.onCleared()}
}
