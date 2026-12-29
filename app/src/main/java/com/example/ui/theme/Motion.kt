package com.example.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset

val LocalReducedMotion = staticCompositionLocalOf { false }

fun isSystemReducedMotionEnabled(context: Context): Boolean {
    return runCatching {
        val animatorScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        animatorScale <= 0f
    }.getOrDefault(false)
}

@Composable
fun rememberSystemReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    var reduced by remember(context) {
        mutableStateOf(isSystemReducedMotionEnabled(context))
    }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = isSystemReducedMotionEnabled(context)
            }
        }
        runCatching {
            if (uri != null) {
                resolver.registerContentObserver(uri, false, observer)
            }
        }
        reduced = isSystemReducedMotionEnabled(context)
        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }

    return reduced
}

object OniriaMotion {
    fun duration(reducedMotion: Boolean, normalMillis: Int): Int {
        return if (reducedMotion) 0 else normalMillis
    }

    fun <T> finiteSpec(
        reducedMotion: Boolean,
        normalMillis: Int = 280,
        easing: Easing = FastOutSlowInEasing
    ): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = normalMillis, easing = easing)
        }
    }

    fun screenEnter(reducedMotion: Boolean): EnterTransition {
        return if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                slideInHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    initialOffsetX = { (it * 0.08f).toInt() }
                )
        }
    }

    fun screenExit(reducedMotion: Boolean): ExitTransition {
        return if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    targetOffsetX = { -(it * 0.05f).toInt() }
                )
        }
    }

    fun screenPopEnter(reducedMotion: Boolean): EnterTransition {
        return if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                slideInHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    initialOffsetX = { -(it * 0.06f).toInt() }
                )
        }
    }

    fun screenPopExit(reducedMotion: Boolean): ExitTransition {
        return if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    targetOffsetX = { (it * 0.08f).toInt() }
                )
        }
    }

    fun expandEnter(reducedMotion: Boolean): EnterTransition {
        return if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                expandVertically(tween(260, easing = FastOutSlowInEasing))
        }
    }

    fun shrinkExit(reducedMotion: Boolean): ExitTransition {
        return if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                shrinkVertically(tween(220, easing = FastOutSlowInEasing))
        }
    }

    fun listPlacementSpec(reducedMotion: Boolean): FiniteAnimationSpec<IntOffset> {
        return if (reducedMotion) snap() else tween(260, easing = FastOutSlowInEasing)
    }

    fun listFadeSpec(reducedMotion: Boolean): FiniteAnimationSpec<Float> {
        return if (reducedMotion) snap() else tween(220, easing = FastOutSlowInEasing)
    }
}
