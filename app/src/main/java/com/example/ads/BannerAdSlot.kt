package com.example.ads

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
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
import com.example.BuildConfig
import com.example.ui.theme.LocalSlipPathPalette
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Policy-safe Anchored Adaptive Banner container.
 * - Buckets width to 16dp steps to avoid resize request storms in split-screen.
 * - Keys both adLoaded state and AndroidView identity to the active AdView instance.
 * - Keeps AdView mounted at 0dp height while unloaded so subsequent refreshes fire cleanly.
 */
@Composable
fun BannerAdSlot(
    adManager: AdManager,
    modifier: Modifier = Modifier
) {
    val canRequestAds by adManager.canRequestAds.collectAsState()
    if (!canRequestAds) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val palette = LocalSlipPathPalette.current
        val rawWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adWidthDp = ((rawWidthDp / 16) * 16).coerceAtLeast(320)

        var adLoaded by remember(adWidthDp) { mutableStateOf(false) }

        val adView = remember(adWidthDp) {
            AdView(context).apply {
                adUnitId = BuildConfig.AD_UNIT_BANNER
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp))
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        adLoaded = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        adLoaded = false
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        }

        DisposableEffect(adView, lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> adView.resume()
                    Lifecycle.Event.ON_PAUSE -> adView.pause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                adView.destroy()
            }
        }

        val contentAlpha by animateFloatAsState(
            targetValue = if (adLoaded) 1f else 0f,
            animationSpec = tween(durationMillis = 220),
            label = "banner_alpha"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (adLoaded) {
                        Modifier
                            .padding(top = 12.dp)
                            .background(palette.surface)
                    } else {
                        Modifier
                    }
                )
        ) {
            if (adLoaded) {
                HorizontalDivider(thickness = 1.dp, color = palette.outline)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minHeight = 0))
                        val reportedHeight = if (adLoaded) placeable.height else 0
                        layout(placeable.width, reportedHeight) {
                            if (adLoaded) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                    }
                    .then(if (adLoaded) Modifier.padding(vertical = 4.dp) else Modifier)
                    .graphicsLayer { alpha = contentAlpha },
                contentAlignment = Alignment.Center
            ) {
                key(adView) {
                    AndroidView(factory = { adView })
                }
            }
        }
    }
}
