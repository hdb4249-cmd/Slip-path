package com.example.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

class AdManager(private val application: Application) :
    Application.ActivityLifecycleCallbacks,
    DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val consentInformation: ConsentInformation =
        UserMessagingPlatform.getConsentInformation(application)
    private val mobileAdsInitialized = AtomicBoolean(false)

    val cooldownPolicy = AdCooldownPolicy()

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _isPrivacyOptionsRequired = MutableStateFlow(false)
    val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

    private val _isRewardedReady = MutableStateFlow(false)
    val isRewardedReady: StateFlow<Boolean> = _isRewardedReady.asStateFlow()

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var appOpenAd: AppOpenAd? = null
    private var appOpenLoadTimeMs: Long = 0L

    var onFullScreenAdVisibilityChanged: ((Boolean) -> Unit)? = null

    private var isLoadingInterstitial = false
    private var isLoadingRewarded = false
    private var isLoadingAppOpen = false
    private var isShowingFullScreenAd = false

    private fun setFullScreenAdShowing(showing: Boolean) {
        isShowingFullScreenAd = showing
        onFullScreenAdVisibilityChanged?.invoke(showing)
    }

    private var currentActivityRef: WeakReference<Activity>? = null

    init {
        application.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun gatherConsentAndInitialize(activity: Activity) {
        val params = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    refreshConsentFlags()
                    initializeAdsIfPermitted()
                }
            },
            {
                refreshConsentFlags()
                initializeAdsIfPermitted()
            }
        )
        refreshConsentFlags()
        if (consentInformation.canRequestAds()) {
            initializeAdsIfPermitted()
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismiss: () -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            refreshConsentFlags()
            initializeAdsIfPermitted()
            onDismiss()
        }
    }

    private fun refreshConsentFlags() {
        _canRequestAds.value = consentInformation.canRequestAds()
        _isPrivacyOptionsRequired.value =
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initializeAdsIfPermitted() {
        if (!consentInformation.canRequestAds()) return
        if (mobileAdsInitialized.compareAndSet(false, true)) {
            val mainExecutor = ContextCompat.getMainExecutor(application)
            scope.launch {
                runCatching {
                    MobileAds.initialize(application) {
                        mainExecutor.execute {
                            preloadAll()
                        }
                    }
                }
            }
        } else {
            ContextCompat.getMainExecutor(application).execute {
                preloadAll()
            }
        }
    }

    private fun preloadAll() {
        preloadInterstitial()
        preloadRewarded()
        preloadAppOpen()
    }

    fun preloadInterstitial() {
        if (!_canRequestAds.value || isLoadingInterstitial || interstitialAd != null) return
        isLoadingInterstitial = true
        InterstitialAd.load(
            application,
            BuildConfig.AD_UNIT_INTERSTITIAL,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoadingInterstitial = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isLoadingInterstitial = false
                }
            }
        )
    }

    fun preloadRewarded() {
        if (!_canRequestAds.value || isLoadingRewarded || rewardedAd != null) return
        isLoadingRewarded = true
        RewardedAd.load(
            application,
            BuildConfig.AD_UNIT_REWARDED,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    isLoadingRewarded = false
                    _isRewardedReady.value = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    isLoadingRewarded = false
                    _isRewardedReady.value = false
                }
            }
        )
    }

    fun preloadAppOpen() {
        if (!_canRequestAds.value || isLoadingAppOpen || isAppOpenFresh()) return
        isLoadingAppOpen = true
        AppOpenAd.load(
            application,
            BuildConfig.AD_UNIT_APP_OPEN,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    appOpenLoadTimeMs = SystemClock.elapsedRealtime()
                    isLoadingAppOpen = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                    isLoadingAppOpen = false
                }
            }
        )
    }

    private fun isAppOpenFresh(): Boolean {
        val maxAgeMs = 4L * 60L * 60L * 1000L // 4 hours per AdMob guidance
        return appOpenAd != null && (SystemClock.elapsedRealtime() - appOpenLoadTimeMs) < maxAgeMs
    }

    fun recordLevelCompleted() {
        cooldownPolicy.onLevelCompleted()
    }

    fun maybeShowInterstitial(
        activity: Activity,
        completedLevelNumber: Int,
        onComplete: () -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        val ad = interstitialAd
        if (!_canRequestAds.value || isShowingFullScreenAd || ad == null ||
            !cooldownPolicy.canShowInterstitial(completedLevelNumber, now)
        ) {
            preloadInterstitial()
            onComplete()
            return
        }

        setFullScreenAdShowing(true)
        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                cooldownPolicy.onInterstitialShown(SystemClock.elapsedRealtime())
            }

            override fun onAdDismissedFullScreenContent() {
                setFullScreenAdShowing(false)
                preloadInterstitial()
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                setFullScreenAdShowing(false)
                preloadInterstitial()
                onComplete()
            }
        }
        ad.show(activity)
    }

    fun showRewarded(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewardedAd
        if (!_canRequestAds.value || isShowingFullScreenAd || ad == null) {
            preloadRewarded()
            onUnavailable()
            return
        }

        setFullScreenAdShowing(true)
        rewardedAd = null
        _isRewardedReady.value = false
        var rewardGranted = false

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                cooldownPolicy.onRewardedShown(SystemClock.elapsedRealtime())
            }

            override fun onAdDismissedFullScreenContent() {
                setFullScreenAdShowing(false)
                preloadRewarded()
                if (rewardGranted) {
                    onRewardEarned()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                setFullScreenAdShowing(false)
                preloadRewarded()
                onUnavailable()
            }
        }

        ad.show(activity) {
            rewardGranted = true
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val now = SystemClock.elapsedRealtime()
        val activity = currentActivityRef?.get()
        if (!cooldownPolicy.canShowAppOpen(now, isShowingFullScreenAd)) {
            cooldownPolicy.clearBackgroundTimestamp()
            return
        }
        val ad = appOpenAd
        if (!_canRequestAds.value || activity == null || activity.isFinishing || ad == null || !isAppOpenFresh()) {
            cooldownPolicy.clearBackgroundTimestamp()
            preloadAppOpen()
            return
        }

        setFullScreenAdShowing(true)
        appOpenAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                cooldownPolicy.onAppOpenShown(SystemClock.elapsedRealtime())
            }

            override fun onAdDismissedFullScreenContent() {
                setFullScreenAdShowing(false)
                preloadAppOpen()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                setFullScreenAdShowing(false)
                preloadAppOpen()
            }
        }
        ad.show(activity)
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!isShowingFullScreenAd) {
            cooldownPolicy.onAppBackgrounded(SystemClock.elapsedRealtime())
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (!isShowingFullScreenAd) {
            currentActivityRef = WeakReference(activity)
        }
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivityRef = WeakReference(activity)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivityRef?.get() === activity) currentActivityRef = null
    }
}
