package com.example.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.BuildConfig
import com.example.MainActivity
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
    private val mainHandler = Handler(Looper.getMainLooper())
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
    @Volatile private var isShowingFullScreenAd = false
    @Volatile private var isShowingConsentForm = false
    @Volatile private var isAppInForeground = true

    private var interstitialRetryAttempt = 0
    private var rewardedRetryAttempt = 0
    private var appOpenRetryAttempt = 0

    private var interstitialRetryRunnable: Runnable? = null
    private var rewardedRetryRunnable: Runnable? = null
    private var appOpenRetryRunnable: Runnable? = null

    private val retryDelaysMs = longArrayOf(15_000L, 30_000L, 60_000L)

    private var currentActivityRef: WeakReference<Activity>? = null

    init {
        application.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    private fun setFullScreenAdShowing(showing: Boolean) {
        isShowingFullScreenAd = showing
        onFullScreenAdVisibilityChanged?.invoke(showing)
    }

    private fun isActivityUsable(activity: Activity?): Boolean =
        activity != null && !activity.isFinishing && !activity.isDestroyed

    private fun trackIfHostActivity(activity: Activity) {
        if (!isShowingFullScreenAd && activity is MainActivity) {
            currentActivityRef = WeakReference(activity)
        }
    }

    fun gatherConsentAndInitialize(activity: Activity) {
        val params = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                if (!isActivityUsable(activity)) {
                    refreshConsentFlags()
                    initializeAdsIfPermitted()
                    return@requestConsentInfoUpdate
                }
                isShowingConsentForm = true
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    isShowingConsentForm = false
                    refreshConsentFlags()
                    initializeAdsIfPermitted()
                }
            },
            {
                isShowingConsentForm = false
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
        if (!isActivityUsable(activity)) {
            onDismiss()
            return
        }
        isShowingConsentForm = true
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            isShowingConsentForm = false
            refreshConsentFlags()
            initializeAdsIfPermitted()
            onDismiss()
        }
    }

    private fun refreshConsentFlags() {
        val canRequest = consentInformation.canRequestAds()
        _canRequestAds.value = canRequest
        if (!canRequest) {
            cancelAllRetries()
        }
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

    private fun cancelAllRetries() {
        interstitialRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        rewardedRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        appOpenRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        interstitialRetryRunnable = null
        rewardedRetryRunnable = null
        appOpenRetryRunnable = null
    }

    private fun scheduleRetry(
        attempt: Int,
        setAttempt: (Int) -> Unit,
        cancelExisting: () -> Unit,
        setRunnable: (Runnable) -> Unit,
        action: () -> Unit
    ) {
        if (!_canRequestAds.value || !isAppInForeground) return
        cancelExisting()
        val idx = attempt.coerceIn(0, retryDelaysMs.lastIndex)
        val delayMs = retryDelaysMs[idx]
        setAttempt((attempt + 1).coerceAtMost(retryDelaysMs.lastIndex))
        val runnable = Runnable {
            if (_canRequestAds.value && isAppInForeground) action()
        }
        setRunnable(runnable)
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun preloadInterstitial() {
        if (!_canRequestAds.value || isLoadingInterstitial || interstitialAd != null) return
        interstitialRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        interstitialRetryRunnable = null
        isLoadingInterstitial = true
        InterstitialAd.load(
            application,
            BuildConfig.AD_UNIT_INTERSTITIAL,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoadingInterstitial = false
                    interstitialRetryAttempt = 0
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isLoadingInterstitial = false
                    scheduleRetry(
                        attempt = interstitialRetryAttempt,
                        setAttempt = { interstitialRetryAttempt = it },
                        cancelExisting = {
                            interstitialRetryRunnable?.let { mainHandler.removeCallbacks(it) }
                        },
                        setRunnable = { interstitialRetryRunnable = it },
                        action = ::preloadInterstitial
                    )
                }
            }
        )
    }

    fun preloadRewarded() {
        if (!_canRequestAds.value || isLoadingRewarded || rewardedAd != null) return
        rewardedRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        rewardedRetryRunnable = null
        isLoadingRewarded = true
        RewardedAd.load(
            application,
            BuildConfig.AD_UNIT_REWARDED,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    isLoadingRewarded = false
                    rewardedRetryAttempt = 0
                    _isRewardedReady.value = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    isLoadingRewarded = false
                    _isRewardedReady.value = false
                    scheduleRetry(
                        attempt = rewardedRetryAttempt,
                        setAttempt = { rewardedRetryAttempt = it },
                        cancelExisting = {
                            rewardedRetryRunnable?.let { mainHandler.removeCallbacks(it) }
                        },
                        setRunnable = { rewardedRetryRunnable = it },
                        action = ::preloadRewarded
                    )
                }
            }
        )
    }

    fun preloadAppOpen() {
        if (!_canRequestAds.value || isLoadingAppOpen || isAppOpenFresh()) return
        appOpenRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        appOpenRetryRunnable = null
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
                    appOpenRetryAttempt = 0
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                    isLoadingAppOpen = false
                    scheduleRetry(
                        attempt = appOpenRetryAttempt,
                        setAttempt = { appOpenRetryAttempt = it },
                        cancelExisting = {
                            appOpenRetryRunnable?.let { mainHandler.removeCallbacks(it) }
                        },
                        setRunnable = { appOpenRetryRunnable = it },
                        action = ::preloadAppOpen
                    )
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
        if (!_canRequestAds.value ||
            !isActivityUsable(activity) ||
            isShowingFullScreenAd ||
            isShowingConsentForm ||
            ad == null ||
            !cooldownPolicy.canShowInterstitial(completedLevelNumber, now)
        ) {
            preloadInterstitial()
            onComplete()
            return
        }

        val completedOnce = AtomicBoolean(false)
        fun finishOnce() {
            if (completedOnce.compareAndSet(false, true)) {
                mainHandler.post(onComplete)
            }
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
                finishOnce()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                setFullScreenAdShowing(false)
                preloadInterstitial()
                finishOnce()
            }
        }
        runCatching {
            ad.show(activity)
        }.onFailure {
            setFullScreenAdShowing(false)
            preloadInterstitial()
            finishOnce()
        }
    }

    fun showRewarded(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewardedAd
        if (!_canRequestAds.value ||
            !isActivityUsable(activity) ||
            isShowingFullScreenAd ||
            isShowingConsentForm ||
            ad == null
        ) {
            preloadRewarded()
            mainHandler.post(onUnavailable)
            return
        }

        setFullScreenAdShowing(true)
        rewardedAd = null
        _isRewardedReady.value = false
        val rewardGranted = AtomicBoolean(false)
        val callbackDispatched = AtomicBoolean(false)

        fun dispatchRewardOnce() {
            if (rewardGranted.get() && callbackDispatched.compareAndSet(false, true)) {
                mainHandler.post(onRewardEarned)
            }
        }

        fun dispatchUnavailableOnce() {
            if (callbackDispatched.compareAndSet(false, true)) {
                mainHandler.post(onUnavailable)
            }
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                cooldownPolicy.onRewardedShown(SystemClock.elapsedRealtime())
            }

            override fun onAdDismissedFullScreenContent() {
                setFullScreenAdShowing(false)
                preloadRewarded()
                dispatchRewardOnce()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                setFullScreenAdShowing(false)
                preloadRewarded()
                dispatchUnavailableOnce()
            }
        }

        runCatching {
            ad.show(activity) {
                rewardGranted.set(true)
            }
        }.onFailure {
            setFullScreenAdShowing(false)
            preloadRewarded()
            dispatchUnavailableOnce()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        isAppInForeground = true
        if (_canRequestAds.value) {
            interstitialRetryAttempt = 0
            rewardedRetryAttempt = 0
            appOpenRetryAttempt = 0
            preloadAll()
        }
        val now = SystemClock.elapsedRealtime()
        val activity = currentActivityRef?.get()
        if (!cooldownPolicy.canShowAppOpen(now, isShowingFullScreenAd || isShowingConsentForm)) {
            cooldownPolicy.clearBackgroundTimestamp()
            return
        }
        val ad = appOpenAd
        if (!_canRequestAds.value || !isActivityUsable(activity) || ad == null || !isAppOpenFresh()) {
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
        runCatching {
            ad.show(activity!!)
        }.onFailure {
            setFullScreenAdShowing(false)
            preloadAppOpen()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        isAppInForeground = false
        cancelAllRetries()
        if (!isShowingFullScreenAd && !isShowingConsentForm) {
            cooldownPolicy.onAppBackgrounded(SystemClock.elapsedRealtime())
        }
    }

    override fun onActivityStarted(activity: Activity) {
        trackIfHostActivity(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        trackIfHostActivity(activity)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivityRef?.get() === activity) currentActivityRef = null
    }
}
