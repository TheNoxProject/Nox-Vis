package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EditPlannerTest {
    private val entries = listOf(
        EditTarget(10, "Roti", "1 medium roti", 2f, 170),
        EditTarget(11, "Chai", "1 cup", 1f, 90)
    )

    @Test fun parsesAllThreeActionTypes() {
        val text = """{"actions":[
            {"type":"set_multiplier","id":10,"multiplier":3},
            {"type":"delete","id":11},
            {"type":"add","text":"1 katori dal"}]}"""
        val actions = EditPlanner.parseActions(text, entries)
        assertEquals(EditAction.SetMultiplier(10, "Roti", 3f), actions[0])
        assertEquals(EditAction.Delete(11, "Chai"), actions[1])
        assertEquals(EditAction.Add("1 katori dal"), actions[2])
    }

    @Test fun summariesAreReadable() {
        assertEquals("Change Roti to \u00D73", EditAction.SetMultiplier(10, "Roti", 3f).summary)
        assertEquals("Change Dal to \u00D70.5", EditAction.SetMultiplier(1, "Dal", 0.5f).summary)
        assertEquals("Remove Chai", EditAction.Delete(11, "Chai").summary)
    }

    @Test fun inventedIdsAreDropped() {
        val text = """{"actions":[{"type":"delete","id":99},{"type":"delete","id":11}]}"""
        assertEquals(listOf<EditAction>(EditAction.Delete(11, "Chai")), EditPlanner.parseActions(text, entries))
    }

    @Test fun onlyInventedIdsIsABadAnswer() {
        try {
            EditPlanner.parseActions("""{"actions":[{"type":"delete","id":99}]}""", entries)
            fail()
        } catch (e: AiException) {
            assertEquals(AiErrorKind.BAD_RESPONSE, e.kind)
        }
    }

    @Test fun emptyActionsMeansNotUnderstood() {
        assertTrue(EditPlanner.parseActions("""{"actions":[]}""", entries).isEmpty())
    }

    @Test fun multiplierIsClamped() {
        val a = EditPlanner.parseActions("""{"actions":[{"type":"set_multiplier","id":10,"multiplier":500}]}""", entries)
        assertEquals(20f, (a.single() as EditAction.SetMultiplier).multiplier, 0f)
    }

    @Test fun missingActionsListIsBad() {
        try {
            EditPlanner.parseActions("""{"foo":1}""", entries)
            fail()
        } catch (e: AiException) {
            assertEquals(AiErrorKind.BAD_RESPONSE, e.kind)
        }
    }

    @Test fun planGoesThroughTheFallbackChain() = runTest {
        var seen = ""
        val provider = object : AiProvider {
            override val type = ProviderType.CLAUDE
            override val supportsImages = true
            override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
                seen = user
                return """{"actions":[{"type":"delete","id":11}]}"""
            }
        }
        val out = EditPlanner(FallbackManager({ listOf(provider) })).plan("chai hata do", entries)
        assertTrue(out is AiOutcome.Success)
        assertTrue(seen.contains("id=11 | Chai"))
        assertTrue(seen.contains("chai hata do"))
    }
}
