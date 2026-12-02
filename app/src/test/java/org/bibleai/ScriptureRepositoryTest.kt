package org.bibleai
import org.junit.Assert.*
import org.junit.Test
class ScriptureRepositoryTest {
 @Test fun unsupportedCanonNeverFallsBack() {
  val edition = ScriptureEdition("test",BibleLanguage.HINDI,BibleCanon.PROTESTANT,"Fixture","Test license","Test attribution")
  assertTrue(availableEditions(listOf(edition),BibleLanguage.HINDI,BibleCanon.CATHOLIC).isEmpty())
  assertEquals(listOf(edition),availableEditions(listOf(edition),BibleLanguage.HINDI,BibleCanon.PROTESTANT))
 }
 @Test fun selectionUsesFullAddress() {
  val a = ScriptureAddress("GEN",1,1)
  val b = ScriptureAddress("GEN",1,2)
  val rows = listOf(ScriptureVerse(a,"fixture A"),ScriptureVerse(b,"fixture B"))
  assertEquals(1,selectedVerseIndex(rows,b))
  assertNull(selectedVerseIndex(rows,ScriptureAddress("EXO",1,2)))
 }
 @Test(expected=IllegalArgumentException::class) fun invalidVerseRejected() {
  ScriptureAddress("GEN",1,0)
 }
}
