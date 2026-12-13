package io.github.bei666qipan.rongban.core
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
 @Test fun mentioningFocusDoesNotStartATimer() {assertTrue(CommandParser.parse("我今天没法专注，可以陪我聊聊吗") is Command.Chat);assertTrue(CommandParser.parse("开始专注abc分钟") is Command.Missing)}
 @Test fun missingParameterResumesAndExplicitCommandOverrides() {
  val pending=CommandParser.parse("记住") as Command.Missing
  assertEquals("我喜欢喝茶",(CommandParser.continueWith(pending,"我喜欢喝茶") as Command.Remember).content)
  assertTrue(CommandParser.continueWith(pending,"回忆近况") is Command.Recall)
  assertEquals(30,(CommandParser.continueWith(CommandParser.parse("专注200分钟") as Command.Missing,"30") as Command.Focus).minutes)
 }
 @Test fun chineseAndArabicFocusSlots() { assertEquals(25,(CommandParser.parse("开始专注二十五分钟") as Command.Focus).minutes);assertEquals(12,(CommandParser.parse("专注12分钟") as Command.Focus).minutes);assertTrue(CommandParser.parse("专注200分钟") is Command.Missing) }
 @Test fun rememberDoesNotBecomeChat() { assertEquals("我喜欢抹茶",(CommandParser.parse("帮我记住：我喜欢抹茶") as Command.Remember).content);assertTrue(CommandParser.parse("记住") is Command.Missing);assertTrue(CommandParser.parse("你今天怎么样") is Command.Chat) }
 @Test fun disabledAndPendingMemoryNeverEntersContext() { val memories=listOf(Memory(title="偏好",content="抹茶",enabled=false),Memory(title="待审",content="咖啡",pending=true),Memory(title="饮食",content="清淡"));val selected=MemoryContext.retrieve(memories,"饮食");assertEquals(listOf("清淡"),selected.map { it.content }) }
 @Test fun relevantMemoryBeatsRecency() { val old=Memory(title="学校",content="农林大学",aliases="学校",updated=1);val recent=Memory(title="颜色",content="绿色",updated=99);assertEquals(old.id,MemoryContext.retrieve(listOf(recent,old),"学校").first().id) }
 @Test fun csvPreservesQuotesAndBlocksFormulaCells() { val csv=MemoryContext.csv(listOf(Memory(title="=1+2",content="我说\"你好\"\n明天")));assertTrue(csv.contains("'=1+2"));assertTrue(csv.contains("\"\"你好\"\""));assertTrue(csv.startsWith("\uFEFF")) }
 @Test fun skillRequiresValidMetadataAndBody() { assertThrows(IllegalArgumentException::class.java) { BuiltinSkills.parse("plain text") }; val s=BuiltinSkills.parse("---\nname: 温柔教练\ndescription: 帮助复习\n---\n用提问帮我复习");assertEquals("温柔教练",s.name);assertEquals("prompt",s.executor) }
 @Test fun directRecallReturnsOnlyRealMatchesAndSupportsChineseQuestions() {
  val tea=Memory(title="周末",content="我喜欢喝茶，也喜欢猫咪",updated=1)
  val color=Memory(title="颜色",content="绿色",updated=99)
  val meal=Memory(title="吃饭",content="昨晚在家吃饭",kind="event",updated=9)
  val records=listOf(
   tea,color,meal,Memory(title="未确认",content="喝茶",pending=true),
   Memory(title="停用",content="喝茶",enabled=false),Memory(title="摘要",content="喝茶",kind="summary")
  )
  assertEquals(listOf(tea),MemoryContext.recall(records,"喝茶"))
  assertEquals(listOf(tea),MemoryContext.recall(records,"茶"))
  val direct=CommandParser.parse("你还记得我喜欢喝茶吗？") as Command.Recall
  assertEquals(listOf(tea),MemoryContext.recall(records,direct.query))
  val preferences=CommandParser.parse("你还记得我喜欢什么吗？") as Command.Recall
  assertEquals(listOf(color,tea),MemoryContext.recall(records,preferences.query))
  assertEquals(listOf(color,meal,tea),MemoryContext.recall(records,"近况"))
  assertTrue(MemoryContext.recall(records,"咖啡").isEmpty())
  assertTrue(MemoryContext.recall(records,"茶，狗狗").isEmpty())
  assertTrue(MemoryContext.recall(listOf(Memory(title="Vacation",content="Take a break")),"cat").isEmpty())
 }
 @Test fun csvHardensFormulaTokensWithWhitespaceAndFullWidth() {
  val csv=MemoryContext.csv(listOf(Memory(title="  =1+2",content="  ＋１",source="\t@A1")))
  assertTrue(csv.contains("'  =1+2"))
  assertTrue(csv.contains("'  ＋１"))
  assertTrue(csv.contains("'\t@A1"))
  assertTrue(!MemoryContext.csv(listOf(Memory(title="未确认",content="还没同意",pending=true))).contains("还没同意"))
 }
}
