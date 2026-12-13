package io.github.bei666qipan.rongban

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bei666qipan.rongban.core.CardDraft
import io.github.bei666qipan.rongban.core.CardRenderer
import io.github.bei666qipan.rongban.core.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardPrivacyTest {
 @Test fun previewAndSavedPngOmitConfiguredWatermarkUnlessOptedIn() {
  val context = InstrumentationRegistry.getInstrumentation().targetContext
  val card = CardDraft(title = "给未来的自己", body = "我喜欢喝茶，也喜欢猫咪", template = "memory")
  val testSettings = Preferences(studentName = "演示者", studentNumber = "DEMO000")
  val unmarked = CardRenderer.render(card, Preferences())
  val configured = CardRenderer.render(card, testSettings)
  val marked = CardRenderer.render(card, testSettings, includeWatermark = true)
  val files = CardRenderer.export(context, card, testSettings)
  try {
   assertEquals(1080, unmarked.width)
   assertEquals(1440, unmarked.height)
   assertTrue("A stored name must not appear in the default preview", unmarked.sameAs(configured))
   assertFalse("The opt-in must change the image", unmarked.sameAs(marked))
   val saved = BitmapFactory.decodeFile(files.single().absolutePath)
   try { assertTrue("The saved PNG must match the unmarked preview", unmarked.sameAs(saved)) }
   finally { saved.recycle() }
  } finally {
   listOf(unmarked, configured, marked).forEach { it.recycle() }
   files.firstOrNull()?.parentFile?.deleteRecursively()
  }
 }

 @Test fun longCardsPreserveSourceTextAndNeverReuseAnExportLocation() {
  val context = InstrumentationRegistry.getInstrumentation().targetContext
  val body = (1..45).joinToString("\n", postfix = "\n") { "第 $it 个片刻：记得喝茶。 🍵 العربية" }
  val card = CardDraft(title = "分页测试", body = body)
  val ranges = CardRenderer.pageRanges(body)
  assertTrue(ranges.size > 1)
  assertEquals(body, ranges.joinToString("") { body.substring(it.first, it.last + 1) })
  val first = CardRenderer.export(context, card, Preferences())
  val second = CardRenderer.export(context, card.copy(body = "$body\n另一份导出。"), Preferences())
  try {
   assertEquals(ranges.size, first.size)
   assertTrue(first.all { it.isFile && it.length() > 0 })
   assertEquals(first.size, first.map { it.name }.toSet().size)
   assertNotEquals(first.first().parentFile, second.first().parentFile)
  } finally {
   listOf(first, second).forEach { it.firstOrNull()?.parentFile?.deleteRecursively() }
  }
 }
}
