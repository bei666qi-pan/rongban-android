package io.github.bei666qipan.rongban.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import java.io.File
import java.time.ZoneId
import java.time.Instant

object CardRenderer {
 const val MAX_BODY_LENGTH = 20_000
 private const val WIDTH = 1080
 private const val HEIGHT = 1440
 private const val TEXT_WIDTH = 816
 private const val BODY_HEIGHT = 805
 private const val INK = 0xFF29392F.toInt()

 private data class Material(val label: String, val tint: Int, val paper: Int, val accent: Int)
 private fun material(template: String) = when (template) {
  "memory" -> Material("记忆便签", 0xFFECDAC8.toInt(), 0xFFFFF6E9.toInt(), 0xFF71482F.toInt())
  "review" -> Material("今日回顾", 0xFFD5E4E7.toInt(), 0xFFF3F8F9.toInt(), 0xFF375C65.toInt())
  else -> Material("对话摘录", 0xFFDCE7D8.toInt(), 0xFFF3F7EE.toInt(), 0xFF405D49.toInt())
 }
 private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
 private fun textPaint(size: Float, color: Int, style: Int = Typeface.NORMAL) =
  TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
   textSize = size
   this.color = color
   typeface = Typeface.create("sans-serif", style)
  }
 private data class Page(val start: Int, val end: Int, val top: Int, val bottom: Int)
 private data class Body(val layout: StaticLayout, val pages: List<Page>)

 // Paginate the final StaticLayout, not substrings: a page starts on a real line
 // boundary and retains the original wrapping, paragraph direction and emojis.
 private fun prepareBody(text: String): Body {
  require(text.length <= MAX_BODY_LENGTH) { "卡片内容过长，请先精简到 20000 字以内" }
  val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint(40f, INK), TEXT_WIDTH)
   .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(17f, 1f).setIncludePad(false).build()
  val pages = mutableListOf<Page>()
  var first = 0
  while (first < layout.lineCount) {
   var last = first
   while (last + 1 < layout.lineCount &&
    layout.getLineBottom(last + 1) - layout.getLineTop(first) <= BODY_HEIGHT
   ) last++
   pages += Page(layout.getLineStart(first), layout.getLineEnd(last), layout.getLineTop(first), layout.getLineBottom(last))
   first = last + 1
  }
  return Body(layout, pages.ifEmpty { listOf(Page(0, 0, 0, 0)) })
 }

 fun pageRanges(body: String): List<IntRange> = prepareBody(body).pages.map { it.start until it.end }

 private fun cat(canvas: Canvas, x: Float, y: Float, size: Float, tint: Int) {
  canvas.save()
  canvas.translate(x, y)
  canvas.scale(size / 108f, size / 108f)
  canvas.drawCircle(54f, 54f, 50f, paint(tint))
  val outline = Path().apply {
   moveTo(22f, 55f); quadTo(15f, 12f, 37f, 30f); quadTo(54f, 23f, 71f, 30f)
   quadTo(93f, 12f, 86f, 55f); quadTo(92f, 91f, 54f, 94f); quadTo(16f, 91f, 22f, 55f)
   close()
  }
  canvas.drawPath(outline, paint(0xFFFFF9EB.toInt()))
  val ink = paint(0xFF41473F.toInt())
  canvas.drawOval(34f, 47f, 40f, 55f, ink)
  canvas.drawOval(65f, 47f, 71f, 55f, ink)
  val smile = Path().apply { moveTo(49f, 66f); quadTo(54f, 72f, 59f, 66f) }
  canvas.drawPath(smile, ink.apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND })
  val blush = paint(0xFFE7AE89.toInt())
  canvas.drawOval(24f, 62f, 34f, 68f, blush)
  canvas.drawOval(69f, 62f, 79f, 68f, blush)
  canvas.restore()
 }

 fun render(card: CardDraft, p: Preferences, page: Int = 0, includeWatermark: Boolean = false): Bitmap =
  renderPage(card, p, prepareBody(card.body), page, includeWatermark)

 data class Preview(val bitmap: Bitmap, val page: Int, val pageCount: Int)

 fun preview(card: CardDraft, p: Preferences, requestedPage: Int, includeWatermark: Boolean = false): Preview {
  val body = prepareBody(card.body)
  val page = requestedPage.coerceIn(body.pages.indices)
  return Preview(renderPage(card, p, body, page, includeWatermark), page, body.pages.size)
 }

 private fun renderPage(card: CardDraft, p: Preferences, body: Body, index: Int, includeWatermark: Boolean): Bitmap {
  require(index in body.pages.indices)
  val m = material(card.template)
  val page = body.pages[index]
  val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
  val c = Canvas(bitmap)
  c.drawColor(m.tint)
  c.drawRoundRect(54f, 62f, 1026f, 1390f, 46f, 46f, paint(m.accent).apply { alpha = 38 })
  c.drawRoundRect(54f, 50f, 1026f, 1378f, 46f, 46f, paint(m.paper))
  c.drawRoundRect(92f, 86f, 988f, 1342f, 28f, 28f,
   paint(m.accent).apply { alpha = 68; style = Paint.Style.STROKE; strokeWidth = 2f })
  c.drawText("绒伴  /  RONGBAN", 132f, 155f, textPaint(25f, m.accent, Typeface.BOLD))
  c.drawText(m.label, 132f, 201f, textPaint(29f, m.accent))
  cat(c, 827f, 109f, 120f, m.tint)
  c.drawLine(132f, 239f, 948f, 239f, paint(m.accent).apply { alpha = 72; strokeWidth = 2f })

  val cleanTitle = card.title.ifBlank { m.label }.replace(Regex("[\\r\\n]+"), " ")
  // Bound both the stored title processed here and the number of visible lines.
  val titlePaint = textPaint(57f, INK, Typeface.BOLD)
  val limitedTitle = cleanTitle.take(240)
  val title = StaticLayout.Builder.obtain(limitedTitle, 0, limitedTitle.length, titlePaint, TEXT_WIDTH)
   .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
  c.save()
  c.translate(132f, 287f)
  title.draw(c)
  c.restore()

  val singleShortPage = body.pages.size == 1 && page.bottom - page.top < 220
  val textY = if (singleShortPage) 521f else 450f
  if (singleShortPage) {
   c.drawRoundRect(111f, 480f, 970f, 506f + (page.bottom - page.top).coerceAtLeast(75) + 56f,
    27f, 27f, paint(m.tint).apply { alpha = 119 })
   c.drawLine(132f, 497f, 183f, 497f, paint(m.accent).apply { strokeWidth = 5f; strokeCap = Paint.Cap.ROUND })
   // A soft compass/star motif keeps a one-sentence card intentional, not empty.
   c.drawCircle(540f, 975f, 118f, paint(m.tint).apply { alpha = 114 })
   cat(c, 449f, 884f, 182f, m.tint)
   val stars = paint(m.accent).apply { alpha = 160; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND }
   c.drawLine(713f, 903f, 737f, 903f, stars)
   c.drawLine(725f, 891f, 725f, 915f, stars)
   c.drawCircle(346f, 1033f, 5f, stars)
   c.drawCircle(687f, 1056f, 4f, stars)
  }
  c.save()
  c.translate(132f, textY)
  c.clipRect(0f, 0f, TEXT_WIDTH.toFloat(), (page.bottom - page.top).toFloat())
  c.translate(0f, -page.top.toFloat())
  body.layout.draw(c)
  c.restore()

  c.drawLine(132f, 1268f, 948f, 1268f, paint(m.accent).apply { alpha = 72; strokeWidth = 2f })
  val date = Instant.ofEpochMilli(card.created).atZone(ZoneId.systemDefault()).toLocalDate()
  c.drawText("$date  ·  留给自己的小片刻", 132f, 1315f, textPaint(24f, m.accent))
  if (body.pages.size > 1) {
   val pageText = textPaint(24f, m.accent).apply { textAlign = Paint.Align.RIGHT }
   c.drawText("${index + 1} / ${body.pages.size}", 948f, 1315f, pageText)
  }
  if (includeWatermark && p.studentName.isNotBlank() && p.studentNumber.isNotBlank()) {
   val markPaint = textPaint(22f, m.accent)
   val watermark = "${p.studentName}  ${p.studentNumber}".replace(Regex("[\\r\\n]+"), " ")
   c.drawText(TextUtils.ellipsize(watermark, markPaint, TEXT_WIDTH.toFloat(), TextUtils.TruncateAt.END).toString(),
    132f, 1411f, markPaint)
  }
  return bitmap
 }

 fun export(context: Context, card: CardDraft, p: Preferences, includeWatermark: Boolean = false): List<File> {
  val body = prepareBody(card.body)
  val directory = File(context.cacheDir, "cards").apply { mkdirs() }
  directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
   ?.forEach { it.deleteRecursively() }
  // A fresh directory per export prevents a later edit/export from changing the
  // contents already handed to an OS file picker or a sharing recipient.
  val output = File(directory, newId())
  check(output.mkdir()) { "无法准备导出文件" }
  return try {
   body.pages.indices.map { page ->
    val file = File(output, "绒伴卡片-%03d.png".format(java.util.Locale.ROOT, page + 1))
    val bitmap = renderPage(card, p, body, page, includeWatermark)
    try {
     file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "图片写入失败" } }
    } finally { bitmap.recycle() }
    file
   }
  } catch (e: Exception) { output.deleteRecursively(); throw e }
 }

 fun uri(context: Context, file: File) =
  FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
