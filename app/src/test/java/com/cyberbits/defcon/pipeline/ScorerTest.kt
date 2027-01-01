package com.cyberbits.defcon.pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ScorerTest {

    @Test fun emptyInputScoresZero() {
        val r = Scorer.computeArticleScore("", "")
        assertEquals(0.0, r.score, 0.0)
        assertEquals(null, r.trigger)
    }

    @Test fun triggerArticleUsesTrackAWhenHigher() {
        val r = Scorer.computeArticleScore(
            "Critical zero-day actively exploited in the wild",
            "Attackers are exploiting CVE-2024-9999 affecting millions of users."
        )
        assertTrue("score should be >= activeExploitation base 70", r.score >= 70.0)
        assertEquals(TriggerType.ACTIVE_EXPLOITATION, r.trigger)
    }

    @Test fun publicExploitBitlockerZeroDayScores() {
        val r = Scorer.computeArticleScore(
            "Microsoft's worst 'Nightmare' unleashes BitLocker bypass 0-day",
            "Another day, another Windows exploit code"
        )
        assertEquals(TriggerType.PUBLIC_EXPLOIT, r.trigger)
        assertTrue("score should be >= public_exploit base 65", r.score >= 65.0)
    }

    @Test fun publicExploitPublishedDefenderExploitScores() {
        val r = Scorer.computeArticleScore(
            "New GreatXML Exploit Bypasses Windows BitLocker via Recovery Partition XML Files",
            "Security researcher has released a new Windows BitLocker bypass dubbed GreatXML, " +
                "a day after they published an exploit for Microsoft Defender."
        )
        assertEquals(TriggerType.PUBLIC_EXPLOIT, r.trigger)
        assertTrue("score should be >= public_exploit base 65", r.score >= 65.0)
    }

    @Test fun newsletterTitleSuppressesTrigger() {
        val r = Scorer.computeArticleScore(
            "Weekly Roundup: actively exploited zero-day in chrome",
            "Body mentions exploitation."
        )
        assertEquals(null, r.trigger)
    }

    @Test fun cvssMaxSeverityPhraseScores9() {
        // "max severity" / "maximum severity" → infers CVSS 9.0 → cveScore 27
        val r = Scorer.computeArticleScore(
            "Ubiquiti patches three max severity unifi os vulnerabilities",
            ""
        )
        assertEquals(27.0, r.cve, 0.1)
    }

    @Test fun cvssExplicitWindowExtracts() {
        val r = Scorer.computeArticleScore(
            "Vendor patches bug",
            "CVSS: 9.8 critical flaw in widget."
        )
        // cveRaw = 9.8 → cveScore = 9.8/10 * 30 = 29.4
        assertEquals(29.4, r.cve, 0.1)
    }

    @Test fun levelThresholds() {
        assertEquals(1, Scorer.levelFromScore(85.0))
        assertEquals(2, Scorer.levelFromScore(60.0))
        assertEquals(3, Scorer.levelFromScore(40.0))
        assertEquals(4, Scorer.levelFromScore(20.0))
        assertEquals(5, Scorer.levelFromScore(0.0))
    }

    @Test fun globalScoreCombinesWeightedMaxAndVolume() {
        val now = 1_700_000_000_000L
        val h = 3600_000L
        val window = listOf(
            Scorer.WindowArticle("title-a", 60.0, null, now - 1L * h),
            Scorer.WindowArticle("title-b", 80.0, null, now - 18L * h),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 20, baseline = 10.0, now = now, windowHours = 24.0)
        assertTrue("score <= 100", r.score <= 100.0)
        assertTrue("score > weightedMax-only", r.score > r.weightedMax - 0.001)
    }

    @Test fun currentWindowHoursWeekendVsWeekday() {
        // 2026-05-23 is a Saturday (UTC). 2026-05-25 is a Monday (UTC).
        val saturdayUtc = java.time.ZonedDateTime.of(2026, 5, 23, 12, 0, 0, 0, java.time.ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val mondayUtc = java.time.ZonedDateTime.of(2026, 5, 25, 12, 0, 0, 0, java.time.ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        assertEquals(72.0, Scorer.currentWindowHours(saturdayUtc), 0.0)
        assertEquals(48.0, Scorer.currentWindowHours(mondayUtc), 0.0)
    }

    @Test fun globalScoreHonoursExplicitWindowHours() {
        val now = 1_700_000_000_000L
        val h = 3600_000L
        val window = listOf(
            Scorer.WindowArticle("old-high", 90.0, null, now - 50L * h),
        )
        // 48h window → 50h-old article is fully decayed → 0
        val r48 = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(0.0, r48.weightedMax, 0.001)
        // 72h window → weight = 1 - 50/72 = 22/72, score = 90 * 22/72 ≈ 27.5
        val r72 = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 72.0)
        assertEquals(90.0 * 22.0 / 72.0, r72.weightedMax, 0.1)
    }

    @Test fun triggerArticlePublishedAtPropagates() {
        val now = 1_700_000_000_000L
        val h = 3600_000L
        val publishedAt = now - 2L * h
        val window = listOf(
            Scorer.WindowArticle("winner", 80.0, null, publishedAt),
            Scorer.WindowArticle("loser", 30.0, null, now - 1L * h),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(publishedAt, r.triggerArticlePublishedAt)
    }

    @Test fun triggerArticlePublishedAtNullForEmptyWindow() {
        val r = Scorer.computeGlobalScore(emptyList(), newCount = 0, baseline = null, now = 1L, windowHours = 48.0)
        assertEquals(null, r.triggerArticlePublishedAt)
    }

    // --- distribution-aware aggregation: one lone article must not max the gauge ---

    @Test fun globalScoreLoneHighNonToptierPulledDownByDistribution() {
        val now = 1_700_000_000_000L
        val window = listOf(
            Scorer.WindowArticle("lone", 65.0, TriggerType.MALWARE_CAMPAIGN, now),
            Scorer.WindowArticle("second", 45.0, null, now),
            Scorer.WindowArticle("low1", 10.0, null, now),
            Scorer.WindowArticle("low2", 5.0, null, now),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(0.6 * 65 + 0.4 * 45, r.weightedMax, 0.1) // 57, not 65
        assertTrue("lone article no longer drives gauge", r.weightedMax < 65.0)
        assertEquals("lone", r.triggerArticleTitle)
    }

    @Test fun globalScoreToptierSingleEventStillSpikes() {
        val now = 1_700_000_000_000L
        val window = listOf(
            Scorer.WindowArticle("crit", 80.0, TriggerType.ACTIVE_EXPLOITATION, now),
            Scorer.WindowArticle("low1", 20.0, null, now),
            Scorer.WindowArticle("low2", 15.0, null, now),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(80.0, r.weightedMax, 0.1)
        assertEquals(TriggerType.ACTIVE_EXPLOITATION, r.trigger)
        assertEquals("crit", r.triggerArticleTitle)
    }

    @Test fun globalScoreMalwareCampaignDoesNotGetSpikeCarveout() {
        val now = 1_700_000_000_000L
        val window = listOf(
            Scorer.WindowArticle("lone", 65.0, TriggerType.MALWARE_CAMPAIGN, now),
            Scorer.WindowArticle("second", 30.0, null, now),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(0.6 * 65 + 0.4 * 30, r.weightedMax, 0.1) // 51, not 65
    }

    @Test fun globalScoreTwoHighArticlesReachLevel2() {
        val now = 1_700_000_000_000L
        val window = listOf(
            Scorer.WindowArticle("a", 65.0, TriggerType.MALWARE_CAMPAIGN, now),
            Scorer.WindowArticle("b", 62.0, TriggerType.MALWARE_CAMPAIGN, now),
        )
        val r = Scorer.computeGlobalScore(window, newCount = 0, baseline = null, now = now, windowHours = 48.0)
        assertEquals(0.6 * 65 + 0.4 * 62, r.weightedMax, 0.1) // 63.8
        assertEquals(2, Scorer.levelFromScore(r.score))
    }

    // --- volume bonus baseline floor: sparse per-cycle counts must not saturate ---

    @Test fun volumeBonusLowBaselineSingleArticleNoBonus() {
        val now = 1_700_000_000_000L
        val window = listOf(Scorer.WindowArticle("a", 50.0, null, now))
        val r = Scorer.computeGlobalScore(window, newCount = 1, baseline = 0.16, now = now, windowHours = 48.0)
        assertEquals(0.0, r.volumeBonus, 0.001)
    }

    @Test fun volumeBonusFloorRequiresRealSurge() {
        val now = 1_700_000_000_000L
        val window = listOf(Scorer.WindowArticle("a", 50.0, null, now))
        val r = Scorer.computeGlobalScore(window, newCount = 3, baseline = 0.5, now = now, windowHours = 48.0)
        assertEquals(0.0, r.volumeBonus, 0.001)
    }

    @Test fun scoringDoesNotDependOnDeviceLocale() {
        // Turkish lowercases a capital I to dotless ı: "In The Wild" must still hit the trigger.
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val r = Scorer.computeArticleScore("Critical Zero-Day Actively Exploited In The Wild", "")
            assertEquals(TriggerType.ACTIVE_EXPLOITATION, r.trigger)
        } finally {
            Locale.setDefault(original)
        }
    }
}
