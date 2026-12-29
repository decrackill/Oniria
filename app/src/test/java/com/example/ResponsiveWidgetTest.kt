package com.example

import android.app.Application
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.ui.util.formatTimeOnly
import com.example.widget.OniriaQuickWidgetProvider
import com.example.widget.WidgetSizeBucket
import com.example.widget.WidgetStatusCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResponsiveWidgetTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WidgetStatusCache.clear(app)
    }

    @Test
    fun `resolveBucket maps 2x1 3x1 4x1 4x2 and 4x3 sizes accurately`() {
        assertEquals(WidgetSizeBucket.COMPACT_2X1, OniriaQuickWidgetProvider.resolveBucket(128, 64))
        assertEquals(WidgetSizeBucket.COMPACT_2X1, OniriaQuickWidgetProvider.resolveBucket(150, 120))
        assertEquals(WidgetSizeBucket.STRIP_4X1, OniriaQuickWidgetProvider.resolveBucket(180, 64))
        assertEquals(WidgetSizeBucket.STRIP_4X1, OniriaQuickWidgetProvider.resolveBucket(280, 100))
        assertEquals(WidgetSizeBucket.STANDARD_4X2, OniriaQuickWidgetProvider.resolveBucket(250, 140))
        assertEquals(WidgetSizeBucket.STANDARD_4X2, OniriaQuickWidgetProvider.resolveBucket(320, 210))
        assertEquals(WidgetSizeBucket.EXPANDED_4X3, OniriaQuickWidgetProvider.resolveBucket(250, 240))
        assertEquals(WidgetSizeBucket.EXPANDED_4X3, OniriaQuickWidgetProvider.resolveBucket(380, 300))
    }

    @Test
    fun `2x1 layout shows only Anotar and Dictar icon buttons with 48dp minimum and lock badge`() {
        val views = OniriaQuickWidgetProvider.buildForBucket(app, WidgetSizeBucket.COMPACT_2X1)
        val inflated = views.apply(app, null)
        measureAndLayout(inflated, widthDp = 128, heightDp = 64)

        val texts = collectTexts(inflated)
        assertTrue("2x1 layout should be icon-only with zero text views", texts.isEmpty())

        val writeBtn = inflated.findViewById<View>(R.id.widget_btn_write_dream)
        val dictateBtn = inflated.findViewById<View>(R.id.widget_btn_dictate_dream)
        val lockBadge = inflated.findViewById<ImageView>(R.id.widget_privacy_badge)

        assertNotNull(writeBtn)
        assertNotNull(dictateBtn)
        assertNotNull(lockBadge)
        assertEquals("Anotar sueño", writeBtn.contentDescription.toString())
        assertEquals("Dictar sueño", dictateBtn.contentDescription.toString())
        assertTrue("Write button height must be >= 48dp (was ${writeBtn.height})", writeBtn.height >= 48)
        assertTrue("Dictate button height must be >= 48dp (was ${dictateBtn.height})", dictateBtn.height >= 48)
        assertTrue("Write button width must be >= 48dp (was ${writeBtn.width})", writeBtn.width >= 48)
        assertTrue("Dictate button width must be >= 48dp (was ${dictateBtn.width})", dictateBtn.width >= 48)
    }

    @Test
    fun `4x1 layout renders 4 icon buttons with short single-line autosized labels`() {
        val views = OniriaQuickWidgetProvider.buildForBucket(app, WidgetSizeBucket.STRIP_4X1)
        val inflated = views.apply(app, null)
        measureAndLayout(inflated, widthDp = 280, heightDp = 72)

        val texts = collectTexts(inflated)
        assertEquals(listOf("Anotar", "Dictar", "Noche", "Meditar"), texts)

        collectTextViews(inflated).forEach { tv ->
            assertEquals("Label '${tv.text}' must be single-line", 1, tv.maxLines)
            assertEquals(
                "Label '${tv.text}' must use uniform autosize",
                TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM,
                tv.autoSizeTextType
            )
            assertTrue("Label '${tv.text}' must fit cleanly with width > 0", tv.width > 0)
        }

        listOf(
            R.id.widget_btn_write_dream,
            R.id.widget_btn_dictate_dream,
            R.id.widget_btn_lucid_night,
            R.id.widget_btn_meditate
        ).forEach { id ->
            val btn = inflated.findViewById<View>(id)
            assertNotNull(btn)
            assertTrue("Button $id height must be >= 48dp (was ${btn.height})", btn.height >= 48)
        }
        assertNotNull(inflated.findViewById<View>(R.id.widget_privacy_badge))
    }

    @Test
    fun `4x2 layout switches monitor button text and style when active and keeps zero dream content`() {
        val inactiveViews = OniriaQuickWidgetProvider.buildForBucket(
            context = app,
            bucket = WidgetSizeBucket.STANDARD_4X2,
            isMonitorActiveOverride = false
        )
        val inactiveRoot = inactiveViews.apply(app, null)
        measureAndLayout(inactiveRoot, widthDp = 280, heightDp = 210)

        val inactiveTexts = collectTexts(inactiveRoot)
        assertTrue(inactiveTexts.contains("Oniria"))
        assertTrue(inactiveTexts.contains("Privado"))
        assertTrue(inactiveTexts.contains("Anotar sueño"))
        assertTrue(inactiveTexts.contains("Dictar sueño"))
        assertTrue(inactiveTexts.contains("Noche lúcida"))
        assertTrue(inactiveTexts.contains("Meditar"))
        assertTrue(inactiveTexts.contains("Monitor · Iniciar"))
        assertFalse(inactiveTexts.any { it.contains("sueños", ignoreCase = true) })

        val inactiveBtn = inactiveRoot.findViewById<View>(R.id.widget_btn_sound_monitor)
        val inactiveLabel = inactiveRoot.findViewById<TextView>(R.id.widget_sound_monitor_label)
        assertTrue(
            "Monitor button height must be >= 48dp (was ${inactiveBtn.height})",
            inactiveBtn.height >= 48
        )

        val activeViews = OniriaQuickWidgetProvider.buildForBucket(
            context = app,
            bucket = WidgetSizeBucket.STANDARD_4X2,
            isMonitorActiveOverride = true,
            monitorStatusLabelOverride = "Escuchando"
        )
        val activeRoot = activeViews.apply(app, null)
        measureAndLayout(activeRoot, widthDp = 280, heightDp = 210)

        val activeLabel = activeRoot.findViewById<TextView>(R.id.widget_sound_monitor_label)
        assertEquals("Escuchando · Detener", activeLabel.text.toString())
        assertNotEquals(
            "Active monitor label color should visually change",
            inactiveLabel.currentTextColor,
            activeLabel.currentTextColor
        )

        listOf(
            R.id.widget_btn_write_dream,
            R.id.widget_btn_dictate_dream,
            R.id.widget_btn_lucid_night,
            R.id.widget_btn_meditate,
            R.id.widget_btn_sound_monitor
        ).forEach { id ->
            val btn = activeRoot.findViewById<View>(id)
            assertTrue("Button $id height must be >= 48dp (was ${btn.height})", btn.height >= 48)
        }
    }

    @Test
    fun `4x3 layout shows live next alarm and monitor state from status cache`() {
        val alarmMillis = 1_760_020_800_000L
        WidgetStatusCache.saveLucidAlarmStatus(app, isActive = true, nextAlarmAtMillis = alarmMillis)

        val views = OniriaQuickWidgetProvider.buildForBucket(
            context = app,
            bucket = WidgetSizeBucket.EXPANDED_4X3,
            isMonitorActiveOverride = true,
            monitorStatusLabelOverride = "Escuchando"
        )
        val root = views.apply(app, null)
        measureAndLayout(root, widthDp = 280, heightDp = 260)

        val alarmTv = root.findViewById<TextView>(R.id.widget_status_alarm)
        val monitorTv = root.findViewById<TextView>(R.id.widget_status_monitor)

        assertEquals("Alarma: ${formatTimeOnly(alarmMillis)}", alarmTv.text.toString())
        assertEquals("Monitor: Escuchando", monitorTv.text.toString())
        assertEquals(1, alarmTv.maxLines)
        assertEquals(1, monitorTv.maxLines)

        val pausedViews = OniriaQuickWidgetProvider.buildForBucket(
            context = app,
            bucket = WidgetSizeBucket.EXPANDED_4X3,
            isMonitorActiveOverride = true,
            monitorStatusLabelOverride = "En pausa: alarma",
            nextAlarmMillisOverride = 0L
        )
        val pausedRoot = pausedViews.apply(app, null)
        measureAndLayout(pausedRoot, widthDp = 280, heightDp = 260)

        assertEquals(
            "Alarma: Sin programar",
            pausedRoot.findViewById<TextView>(R.id.widget_status_alarm).text.toString()
        )
        assertEquals(
            "Monitor: En pausa: alarma",
            pausedRoot.findViewById<TextView>(R.id.widget_status_monitor).text.toString()
        )
        assertEquals(
            "En pausa: alarma · Detener",
            pausedRoot.findViewById<TextView>(R.id.widget_sound_monitor_label).text.toString()
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "notnight")
    fun `light theme resolves distinct light widget palette`() {
        val bgStart = ContextCompat.getColor(app, R.color.widget_bg_start)
        val textPrimary = ContextCompat.getColor(app, R.color.widget_text_primary)
        assertTrue("Light theme background must be bright", Color.luminance(bgStart) > 0.7f)
        assertTrue("Light theme primary text must be dark", Color.luminance(textPrimary) < 0.15f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "night")
    fun `dark theme resolves nocturnal dark widget palette`() {
        val bgStart = ContextCompat.getColor(app, R.color.widget_bg_start)
        val textPrimary = ContextCompat.getColor(app, R.color.widget_text_primary)
        assertTrue("Dark theme background must be nocturnal dark", Color.luminance(bgStart) < 0.05f)
        assertTrue("Dark theme primary text must be light", Color.luminance(textPrimary) > 0.75f)
    }

    @Test
    fun `large font scale keeps all 4x2 and 4x3 buttons readable and single line`() {
        val largeConfig = Configuration(app.resources.configuration).apply {
            fontScale = 1.8f
        }
        val largeContext = app.createConfigurationContext(largeConfig)

        listOf(
            Triple(WidgetSizeBucket.STRIP_4X1, 280, 72),
            Triple(WidgetSizeBucket.STANDARD_4X2, 280, 210),
            Triple(WidgetSizeBucket.EXPANDED_4X3, 280, 260)
        ).forEach { (bucket, w, h) ->
            val views = OniriaQuickWidgetProvider.buildForBucket(largeContext, bucket)
            val root = views.apply(largeContext, null)
            measureAndLayout(root, widthDp = w, heightDp = h)

            collectTextViews(root).forEach { tv ->
                assertEquals(
                    "Bucket $bucket label '${tv.text}' must stay single line at 1.8x fontScale",
                    1,
                    tv.maxLines
                )
                assertTrue(
                    "Bucket $bucket label '${tv.text}' must have non-zero measured width",
                    tv.width > 0
                )
            }
        }
    }

    private fun measureAndLayout(view: View, widthDp: Int, heightDp: Int) {
        val density = app.resources.displayMetrics.density
        val widthPx = (widthDp * density).toInt()
        val heightPx = (heightDp * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }

    private fun collectTexts(root: View): List<String> =
        collectTextViews(root).mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }

    private fun collectTextViews(root: View): List<TextView> {
        val result = mutableListOf<TextView>()
        if (root is TextView) {
            result.add(root)
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                result.addAll(collectTextViews(root.getChildAt(i)))
            }
        }
        return result
    }
}
