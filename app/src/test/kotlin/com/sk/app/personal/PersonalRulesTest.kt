package com.sk.app.personal

import org.junit.Assert.*
import org.junit.Test

class PersonalRulesTest {
    @Test fun `goals calculate stage progress without division by zero`() {
        assertNull(PersonalDetails(progressFromChecks=true).effectiveProgress())
        assertEquals(50,PersonalDetails(progressFromChecks=true,checks=listOf(PersonalCheck(text="one",checked=true),PersonalCheck(text="two"))).effectiveProgress())
        assertEquals(27,PersonalDetails(progress=27).effectiveProgress())
    }
    @Test fun `game completed statuses count once`() {
        assertTrue(PersonalRules.isComplete(PersonalKind.GAME,"На 100%"))
        assertTrue(PersonalRules.isComplete(PersonalKind.GAME,"Пройдено"))
        assertFalse(PersonalRules.isComplete(PersonalKind.GAME,"В процессе"))
    }
    @Test fun `completion timestamp survives equivalent transition and clears on reopen`() {
        val old=PersonalRules.changeStatus(PersonalKind.GAME,PersonalDetails(),"Пройдено",123L)
        assertEquals(123L,PersonalRules.changeStatus(PersonalKind.GAME,old,"На 100%",456L).completedAt)
        assertNull(PersonalRules.changeStatus(PersonalKind.GAME,old,"В процессе",789L).completedAt)
    }
    @Test fun `folders cannot cross section or become their own parent`() {
        val folder=PersonalEntry(section="NOTES",area="notes",kind="FOLDER",title="Root")
        val work=PersonalEntry(section="WORK",area="notes",kind="NOTE",title="Work",parentId=folder.id)
        assertFalse(PersonalRules.canContain(folder,work));assertFalse(PersonalRules.canContain(folder,folder))
    }
    @Test(expected=IllegalArgumentException::class) fun `cycle validation rejects corrupt backup`() {
        val a=PersonalEntry(section="NOTES",area="notes",kind="FOLDER")
        val b=PersonalEntry(section="NOTES",area="notes",kind="FOLDER",parentId=a.id)
        PersonalRules.validateTree(listOf(a.copy(parentId=b.id),b))
    }
    @Test fun `valid tree resolves full path`() {
        val game=PersonalEntry(section="GAMES",area="games",kind="GAME",title="Game")
        val section=PersonalEntry(section="GAMES",area="builds",kind="SECTION",parentId=game.id,title="Builds")
        val note=PersonalEntry(section="GAMES",area="builds",kind="NOTE",parentId=section.id,title="Build")
        PersonalRules.validateTree(listOf(note,game,section));assertEquals("Game / Builds / Build",PersonalRules.path(note,listOf(note,game,section)))
    }
    @Test fun `archived workspace excludes all nested records from global results`() {
        val work=PersonalEntry(section="WORK",area="work",kind="WORKPLACE",title="Old workplace")
            .withDetails(PersonalDetails(status="Архив"))
        val folder=PersonalEntry(section="WORK",area="work_notes",kind="SECTION",parentId=work.id,title="Notes")
        val note=PersonalEntry(section="WORK",area="work_notes",kind="NOTE",parentId=folder.id,title="Private")
        val active=PersonalEntry(section="WORK",area="work",kind="WORKPLACE",title="Active")
        assertEquals(setOf(work.id,folder.id,note.id),PersonalRules.archivedIds(listOf(active,note,work,folder)))
    }
    @Test fun `search excerpt includes a match late in the note`() {
        val body="a".repeat(300)+"Match"+"b".repeat(250)
        val excerpt=PersonalRules.searchExcerpt(body,"match")
        assertTrue(excerpt.contains("Match"));assertTrue(excerpt.startsWith("…"));assertTrue(excerpt.endsWith("…"))
        assertTrue(excerpt.length<200)
    }
}
