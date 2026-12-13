package io.github.bei666qipan.rongban

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bei666qipan.rongban.core.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Offline, opt-in visual acceptance. Use only on a fresh, disposable virtual device. */
@RunWith(AndroidJUnit4::class)
class OfflineJourneyTest {
 @get:Rule val ui = createAndroidComposeRule<MainActivity>()
 private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
 private val context get() = instrumentation.targetContext
 private val evidence get() = File(context.getExternalFilesDir(null), "offline-journey").apply { mkdirs() }

 private fun save(name: String, image: Bitmap) {
  try {
   File(evidence, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
  } finally { image.recycle() }
 }
 private fun shot(name: String) {
  ui.waitForIdle()
  Thread.sleep(700)
  save(name, checkNotNull(instrumentation.uiAutomation.takeScreenshot()))
 }
 private fun waitFor(text: String) {
  ui.waitUntil(60_000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
 }
 private fun tap(text: String) {
  waitFor(text)
  ui.onAllNodesWithText(text).onFirst().performClick()
 }
 private fun send(text: String) {
  ui.onNodeWithTag("chat-input").performTextReplacement(text)
  tap("发送")
 }

 @Test fun saveRecallEditAndMakeCard() {
  assumeTrue(InstrumentationRegistry.getArguments().getString("offlineCapture") == "true")
  waitFor("今天，也陪着你。")
  val db = Room.databaseBuilder(context, RongbanDatabase::class.java, "rongban.db").build()
  try {
   runBlocking {
    check(db.dao().memoryList().isEmpty() && db.dao().conversations().first().isEmpty() &&
     db.dao().cards().first().isEmpty() && SettingsStore(context).flow.first() == Preferences()) {
     "Use a clean, disposable emulator for this capture."
    }
   }
   shot("01-home")
   tap("写点什么")
   waitFor("我在这里")
   shot("02-chat")
   val text = "我喜欢喝茶，也喜欢猫咪"
   ui.onNodeWithTag("chat-input").performTextReplacement("记住$text")
   shot("03-input")
   tap("发送")
   waitFor("记住了：$text")
   shot("04-remember")
   send("回忆喝茶")
   waitFor("我记得这些")
   shot("05-recall")
   tap("‹ 返回")
   tap("新的相遇")
   waitFor("我在这里")
   send("回忆喝茶")
   waitFor("我记得这些")
   ui.onNodeWithText("我记得这些：\n· $text").assertExists()
   shot("06-cross-session")
   tap("‹ 返回")
   tap("记忆")
   waitFor(text)
   shot("07-memory")
   tap("编辑")
   waitFor("记忆详情")
   shot("08-edit")
   tap("取消")
   tap("遗忘")
   waitFor("移除这条记忆？")
   shot("09-forget")
   tap("保留")
   tap("做成卡片")
   waitFor("卡片预览")
   waitFor("1080 × 1440")
   shot("10-preview")
   val original = runBlocking { db.dao().cards().first().single() }
   assertEquals(text, original.body)
   save("memory-original", CardRenderer.render(original, Preferences()))
   val body = "忙碌的时候，也记得给自己一杯茶的时间。"
   val title = "给未来的自己"
   ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("card-body"))
   ui.onNodeWithTag("card-title").performTextReplacement(title)
   ui.onNodeWithTag("card-body").performTextReplacement(body)
   ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
   ui.waitUntil(30_000) { runBlocking { db.dao().cards().first().single().body == body } }
   waitFor("1080 × 1440")
   shot("11-finished")
   val saved = runBlocking { db.dao().cards().first().single() }
   assertEquals(title, saved.title)
   CardRenderer.export(context, saved, Preferences()).single().copyTo(File(evidence, "card-final.png"), overwrite = true)
   tap("‹ 工作室")
   waitFor("卡片工作室")
   shot("12-studio")
   androidx.test.uiautomator.UiDevice.getInstance(instrumentation).pressBack()
   waitFor("记忆小屋")
   tap("技能")
   waitFor("技能口袋")
   shot("13-skills")
   tap("对话")
   tap("新的相遇")
   waitFor("我在这里")
   send("开始专注二十五分钟")
   waitFor("陪你专注 25 分钟")
   shot("14-focus-chat")
   tap("‹ 返回")
   tap("陪伴")
   waitFor("结束专注")
   shot("15-focus")
   tap("结束专注")
   tap("我的")
   waitFor("我的绒伴")
   shot("16-settings")
   tap("深色")
   tap("陪伴")
   waitFor("今天，也陪着你。")
   shot("17-night")
  } finally { db.close() }
 }
}
