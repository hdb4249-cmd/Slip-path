package com.example.ads

/**
 * Pure Kotlin monetization policy engine (100% unit-testable).
 * Enforces Play-safe natural-break frequency caps across interstitial,
 * rewarded, and app open ad formats.
 */
class AdCooldownPolicy(
    private val minLevelsBetweenInterstitials: Int = 2,
    private val interstitialCooldownMs: Long = 90_000L,
    private val appOpenMinBackgroundMs: Long = 30_000L,
    private val appOpenCooldownMs: Long = 600_000L,
    private val appOpenPostFullScreenBufferMs: Long = 60_000L
) {
    private var levelsCompletedSinceLastAd: Int = 0
    private var lastFullScreenAdShownMs: Long = -1L
    private var lastAppOpenShownMs: Long = -1L
    private var backgroundedAtMs: Long? = null
    private var hasSeenInitialStart: Boolean = false

    fun onLevelCompleted() {
        levelsCompletedSinceLastAd++
    }

    fun canShowInterstitial(completedLevelNumber: Int, nowMs: Long): Boolean {
        // Protect first-time users on Levels 1–2
        if (completedLevelNumber <= 2) return false
        if (levelsCompletedSinceLastAd < minLevelsBetweenInterstitials) return false
        if (lastFullScreenAdShownMs >= 0L && (nowMs - lastFullScreenAdShownMs) < interstitialCooldownMs) {
            return false
        }
        return true
    }

    fun onInterstitialShown(nowMs: Long) {
        levelsCompletedSinceLastAd = 0
        lastFullScreenAdShownMs = nowMs
    }

    fun onRewardedShown(nowMs: Long) {
        // Rewarded video resets interstitial counter & starts cooldown so users aren't double-hit.
        levelsCompletedSinceLastAd = 0
        lastFullScreenAdShownMs = nowMs
    }

    fun onAppBackgrounded(nowMs: Long) {
        backgroundedAtMs = nowMs
    }

    fun canShowAppOpen(nowMs: Long, isFullScreenAdCurrentlyShowing: Boolean): Boolean {
        if (!hasSeenInitialStart) {
            hasSeenInitialStart = true
            return false
        }
        if (isFullScreenAdCurrentlyShowing) return false

        val bgAt = backgroundedAtMs ?: return false
        if ((nowMs - bgAt) < appOpenMinBackgroundMs) return false

        if (lastFullScreenAdShownMs >= 0L && (nowMs - lastFullScreenAdShownMs) < appOpenPostFullScreenBufferMs) {
            return false
        }
        if (lastAppOpenShownMs >= 0L && (nowMs - lastAppOpenShownMs) < appOpenCooldownMs) {
            return false
        }
        return true
    }

    fun onAppOpenShown(nowMs: Long) {
        lastAppOpenShownMs = nowMs
        backgroundedAtMs = null
    }

    fun clearBackgroundTimestamp() {
        backgroundedAtMs = null
    }
}
