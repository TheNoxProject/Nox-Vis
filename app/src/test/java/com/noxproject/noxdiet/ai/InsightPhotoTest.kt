package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightPhotoTest {
    private fun day(date: String, kcal: Double, protein: Double = 110.0, target: Int = 2000) =
        DaySummary(date, target, 120, 2000, "", kcal, protein, 200.0, 60.0, 25.0)

    private class Scripted(val reply: String, override val supportsImages: Boolean = true) : AiProvider {
        override val type = ProviderType.GEMINI
        var lastJson: Boolean? = null
        var lastImage: AiImage? = null
        override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
            lastJson = json; lastImage = image; return reply
        }
    }

    private fun manager(p: AiProvider) = FallbackManager({ listOf(p) })

    @Test fun statsIgnoreUnloggedDaysAndCountTargets() {
        val stats = WeeklyStats.compute(
            listOf(day("1", 2000.0), day("2", 2150.0), day("3", 1500.0, protein = 60.0), day("4", 0.0, 0.0)),
            listOf("1" to 80f, "4" to 79.2f)
        )
        assertEquals(3, stats.daysLogged)
        assertEquals(1883, stats.avgKcal)
        assertEquals(2, stats.daysOnCalorieTarget)
        assertEquals(2, stats.daysProteinHit)
        assertEquals(-0.8f, stats.weightChangeKg!!, 0.001f)
    }

    @Test fun noWeightsMeansNoChange() {
        assertNull(WeeklyStats.compute(listOf(day("1", 2000.0)), listOf("1" to 80f)).weightChangeKg)
    }

    @Test fun tooLittleDataSkipsTheAiCall() = runTest {
        val p = Scripted("irrelevant")
        val result = WeeklyInsight(manager(p)).generate(WeeklyStats.compute(listOf(day("1", 2000.0), day("2", 2000.0))))
        assertEquals(InsightResult.TooLittleData, result)
        assertNull(p.lastJson)
    }

    @Test fun insightIsRequestedAsFreeText() = runTest {
        val p = Scripted("You logged most days and stayed close to your target. Add a katori of dal for protein.")
        val stats = WeeklyStats.compute(listOf(day("1", 2000.0), day("2", 2000.0), day("3", 2100.0)))
        val result = WeeklyInsight(manager(p)).generate(stats)
        assertTrue(result is InsightResult.Ready)
        assertEquals(false, p.lastJson)
    }

    @Test fun tinyReplyIsRejected() = runTest {
        val stats = WeeklyStats.compute(listOf(day("1", 2000.0), day("2", 2000.0), day("3", 2100.0)))
        val result = WeeklyInsight(manager(Scripted("ok"))).generate(stats)
        assertTrue(result is InsightResult.Failed)
    }

    @Test fun photoEstimatesAreCappedAtMediumAndSendTheImage() = runTest {
        val p = Scripted("""{"items":[{"name":"Dal","portion":"about 1 katori","calories":150,"protein":8,"carbs":20,"fat":4,"fiber":4,"confidence":"high"}]}""")
        val image = AiImage("image/jpeg", "QUJD")
        val result = PhotoMealParser(manager(p)) { CookingStyle.NORMAL }.parse(image, "dal")
        val found = result as PhotoResult.Found
        assertEquals("medium", found.drafts.single().confidence)
        assertEquals(1f, found.drafts.single().multiplier, 0f)
        assertEquals("gemini", found.provider)
        assertEquals(image, p.lastImage)
    }

    @Test fun photoWithOnlyTextProvidersFailsAsNoProvider() = runTest {
        val manager = FallbackManager({ needsImage -> if (needsImage) emptyList() else listOf(Scripted("x", false)) })
        val result = PhotoMealParser(manager) { CookingStyle.NORMAL }.parse(AiImage("image/jpeg", "AAAA"))
        assertEquals(FailureReason.NO_PROVIDER, (result as PhotoResult.Failed).reason)
    }

    @Test fun connectionTesterReportsOkAndFailure() = runTest {
        assertEquals(TestResult.Ok, ConnectionTester.test(Scripted("{\"ok\":true}")))
        val bad = object : AiProvider {
            override val type = ProviderType.OPENAI
            override val supportsImages = false
            override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String =
                throw AiException(AiErrorKind.INVALID_KEY, "HTTP 401")
        }
        val result = ConnectionTester.test(bad) as TestResult.Failed
        assertEquals(AiErrorKind.INVALID_KEY, result.kind)
        assertTrue(ConnectionTester.describe(result).contains("key"))
    }
}
