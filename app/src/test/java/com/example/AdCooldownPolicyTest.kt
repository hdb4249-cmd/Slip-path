package com.example

import com.example.ads.AdCooldownPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdCooldownPolicyTest {

    @Test
    fun interstitial_skipsFirstTwoLevels() {
        val policy = AdCooldownPolicy()
        policy.onLevelCompleted()
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 1, nowMs = 120_000L))
        policy.onLevelCompleted()
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 2, nowMs = 240_000L))
        policy.onLevelCompleted()
        assertTrue(policy.canShowInterstitial(completedLevelNumber = 3, nowMs = 300_000L))
    }

    @Test
    fun interstitial_requiresBothLevelCountAndCooldown() {
        val policy = AdCooldownPolicy(minLevelsBetweenInterstitials = 2, interstitialCooldownMs = 90_000L)
        policy.onLevelCompleted()
        policy.onLevelCompleted()
        assertTrue(policy.canShowInterstitial(completedLevelNumber = 4, nowMs = 100_000L))
        policy.onInterstitialShown(nowMs = 100_000L)

        // Immediately completing 2 more levels within 90s must NOT show ad
        policy.onLevelCompleted()
        policy.onLevelCompleted()
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 6, nowMs = 150_000L))

        // After 90s cooldown elapses with >= 2 levels done, ad is allowed
        assertTrue(policy.canShowInterstitial(completedLevelNumber = 6, nowMs = 190_000L))
    }

    @Test
    fun rewardedAd_resetsInterstitialCounterAndCooldown() {
        val policy = AdCooldownPolicy(minLevelsBetweenInterstitials = 2, interstitialCooldownMs = 90_000L)
        policy.onLevelCompleted()
        policy.onLevelCompleted()
        policy.onRewardedShown(nowMs = 200_000L)

        // Even after 90s, level counter must rebuild to >= 2
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 5, nowMs = 350_000L))
        policy.onLevelCompleted()
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 6, nowMs = 360_000L))
        policy.onLevelCompleted()
        assertTrue(policy.canShowInterstitial(completedLevelNumber = 7, nowMs = 370_000L))
    }

    @Test
    fun appOpen_suppressesFirstLaunchShortBackgroundAndRecentAds() {
        val policy = AdCooldownPolicy(
            appOpenMinBackgroundMs = 30_000L,
            appOpenCooldownMs = 600_000L,
            appOpenPostFullScreenBufferMs = 60_000L
        )
        // First start never shows app open
        assertFalse(policy.canShowAppOpen(nowMs = 10_000L, isFullScreenAdCurrentlyShowing = false))

        // Short background (< 30s) blocked
        policy.onAppBackgrounded(nowMs = 20_000L)
        assertFalse(policy.canShowAppOpen(nowMs = 40_000L, isFullScreenAdCurrentlyShowing = false))

        // Background >= 30s allowed
        policy.onAppBackgrounded(nowMs = 50_000L)
        assertTrue(policy.canShowAppOpen(nowMs = 85_000L, isFullScreenAdCurrentlyShowing = false))
        policy.onAppOpenShown(nowMs = 85_000L)

        // Blocked inside 10-minute cooldown
        policy.onAppBackgrounded(nowMs = 200_000L)
        assertFalse(policy.canShowAppOpen(nowMs = 400_000L, isFullScreenAdCurrentlyShowing = false))

        // Allowed again after 10-minute cooldown
        policy.onAppBackgrounded(nowMs = 650_000L)
        assertTrue(policy.canShowAppOpen(nowMs = 700_000L, isFullScreenAdCurrentlyShowing = false))

        // Blocked immediately after a rewarded/interstitial ad
        policy.onRewardedShown(nowMs = 710_000L)
        policy.onAppBackgrounded(nowMs = 715_000L)
        assertFalse(policy.canShowAppOpen(nowMs = 750_000L, isFullScreenAdCurrentlyShowing = false))
    }

    @Test
    fun cooldowns_enforceExactBoundaryTicksAndFullScreenFlag() {
        val policy = AdCooldownPolicy(
            minLevelsBetweenInterstitials = 2,
            interstitialCooldownMs = 90_000L,
            appOpenMinBackgroundMs = 30_000L,
            appOpenCooldownMs = 600_000L,
            appOpenPostFullScreenBufferMs = 60_000L
        )

        // Exact interstitial cooldown boundary: 89_999ms blocked, 90_000ms allowed
        policy.onInterstitialShown(nowMs = 100_000L)
        policy.onLevelCompleted()
        policy.onLevelCompleted()
        assertFalse(policy.canShowInterstitial(completedLevelNumber = 5, nowMs = 189_999L))
        assertTrue(policy.canShowInterstitial(completedLevelNumber = 5, nowMs = 190_000L))

        // First start consumes initial guard
        assertFalse(policy.canShowAppOpen(nowMs = 195_000L, isFullScreenAdCurrentlyShowing = false))

        // Exact app-open background boundary: 29_999ms blocked, 30_000ms allowed
        policy.onAppBackgrounded(nowMs = 200_000L)
        assertFalse(policy.canShowAppOpen(nowMs = 229_999L, isFullScreenAdCurrentlyShowing = false))
        assertTrue(policy.canShowAppOpen(nowMs = 230_000L, isFullScreenAdCurrentlyShowing = false))

        // Suppress while another full-screen ad is showing
        assertFalse(policy.canShowAppOpen(nowMs = 230_000L, isFullScreenAdCurrentlyShowing = true))
    }
}
