package com.example.ads

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.ui.theme.LocalSlipPathPalette
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Policy-safe persistent slim Banner strip container (320×50dp).
 * - Uses fixed AdSize.BANNER so the ad stays a compact 50dp strip on phones and tablets.
 * - Reserves the 50dp strip while loading so content never shifts upward mid-tap when an ad arrives,
 *   and collapses smoothly when offline/no-fill.
 * - Keeps AdView mounted at 0dp height while collapsed so subsequent refreshes fire cleanly.
 */
@Composable
fun BannerAdSlot(
    adManager: AdManager,
    modifier: Modifier = Modifier
) {
    val canRequestAds by adManager.canRequestAds.collectAsStateWithLifecycle()
    if (!canRequestAds) {
        Box(modifier = modifier.fillMaxWidth().navigationBarsPadding())
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalSlipPathPalette.current

    var adLoaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    var isDisposed by remember { mutableStateOf(false) }

    val adView = remember {
        AdView(context).apply {
            adUnitId = BuildConfig.AD_UNIT_BANNER
            setAdSize(AdSize.BANNER)
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    if (!isDisposed) {
                        adLoaded = true
                        loadFailed = false
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!isDisposed) {
                        adLoaded = false
                        loadFailed = true
                    }
                }
            }
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView, lifecycleOwner) {
        isDisposed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> adView.resume()
                Lifecycle.Event.ON_PAUSE -> adView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            adView.adListener = object : AdListener() {}
            adView.destroy()
        }
    }

    val showSlot = adLoaded || !loadFailed
    val contentAlpha by animateFloatAsState(
        targetValue = if (adLoaded) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "banner_alpha"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (showSlot) {
                    Modifier.background(palette.surface)
                } else {
                    Modifier
                }
            )
            .navigationBarsPadding()
            .animateContentSize(animationSpec = tween(durationMillis = 220))
    ) {
        if (showSlot) {
            HorizontalDivider(thickness = 1.dp, color = palette.outline)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showSlot) Modifier.height(50.dp) else Modifier)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                    val reportedHeight = if (showSlot) placeable.height else 0
                    layout(placeable.width, reportedHeight) {
                        if (showSlot) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                }
                .graphicsLayer { alpha = contentAlpha },
            contentAlignment = Alignment.Center
        ) {
            key(adView) {
                AndroidView(factory = { adView })
            }
        }
    }
}
