package nl.xiro.xplorerv.v1532

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.StreamAlertMachine
import nl.xiro.xplorerv.telemetry.StreamAlertSample
import nl.xiro.xplorerv.telemetry.StreamBannerLevel
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.vision.DetectionBox
import nl.xiro.xplorerv.vision.DutchCocoLabels
import nl.xiro.xplorerv.vision.HitBoxCategories
import nl.xiro.xplorerv.vision.HitBoxSettings
import nl.xiro.xplorerv.vision.HitBoxSteerArrow
import nl.xiro.xplorerv.vision.HitBoxTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V1532ClosedLoopTest {
    @Test
    fun everyGroupMapsExactlyItsLabelsAndAllEightyBelongToOneGroup() {
        assertEquals(80, HitBoxCategories.MODEL_LABELS.size)
        assertEquals(80, HitBoxCategories.MODEL_LABELS.toSet().size)
        val seen = mutableMapOf<String, String>()
        HitBoxCategories.GROUPS.forEach { group ->
            val labels = HitBoxCategories.labelsFor(group)
            assertTrue(group, labels.isNotEmpty())
            labels.forEach { label ->
                assertTrue(label, label in HitBoxCategories.MODEL_LABELS)
                assertNull("$label already in ${seen[label]}", seen.put(label, group))
                assertEquals(group, HitBoxCategories.groupFor(label))
            }
        }
        assertEquals(HitBoxCategories.MODEL_LABELS.toSet(), seen.keys)
        assertEquals(setOf("person"), HitBoxCategories.labelsFor(HitBoxCategories.PEOPLE))
        assertEquals(
            setOf("car", "bicycle", "motorcycle", "bus", "truck", "train"),
            HitBoxCategories.labelsFor(HitBoxCategories.VEHICLES),
        )
        assertEquals(setOf("airplane", "boat"), HitBoxCategories.labelsFor(HitBoxCategories.AIR))
        assertEquals(
            setOf("bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe"),
            HitBoxCategories.labelsFor(HitBoxCategories.ANIMALS),
        )
        assertEquals(
            setOf("traffic light", "fire hydrant", "stop sign", "parking meter", "bench"),
            HitBoxCategories.labelsFor(HitBoxCategories.STREET),
        )
        assertEquals(
            setOf(
                "frisbee", "skis", "snowboard", "sports ball", "kite", "baseball bat",
                "baseball glove", "skateboard", "surfboard", "tennis racket",
            ),
            HitBoxCategories.labelsFor(HitBoxCategories.SPORT),
        )
        assertEquals(
            setOf("backpack", "umbrella", "handbag", "tie", "suitcase"),
            HitBoxCategories.labelsFor(HitBoxCategories.BELONGINGS),
        )
        HitBoxCategories.MODEL_LABELS.forEach { label ->
            assertTrue(label, DutchCocoLabels.dutchNames().containsKey(label))
            assertTrue(DutchCocoLabels.label(label, dutch = true).isNotBlank())
            assertEquals(label, DutchCocoLabels.label(label, dutch = false))
        }
        assertEquals("verkeerslicht", DutchCocoLabels.label("traffic light", dutch = true))
        assertEquals("persoon", HitBoxSettings.overlayLabel(box("person", 0.9f), HitBoxSettings.LABEL_NAME, dutch = true))
        assertEquals("person", HitBoxSettings.overlayLabel(box("person", 0.9f), HitBoxSettings.LABEL_NAME, dutch = false))
    }

    @Test
    fun multiSelectCombinationsFilterAndMigrationSanitize() {
        val boxes = listOf(
            box("person", 0.91f, 0.10f),
            box("car", 0.88f, 0.30f),
            box("airplane", 0.86f, 0.50f),
            box("dog", 0.84f, 0.70f),
            box("bench", 0.82f, 0.15f),
        )
        val defaults = AppSettings.defaults()
        assertEquals("all", defaults.hitBoxCategory)
        assertTrue(defaults.hitBoxSteerArrow)
        assertTrue(defaults.streamAlertBeepEnabled)
        assertTrue(defaults.streamAlertVibrateEnabled)

        val peopleCars = HitBoxSettings.apply(
            boxes,
            defaults.copy(hitBoxCategory = "people,vehicles", hitBoxConfidencePct = 50, hitBoxMaxBoxes = 10),
        )
        assertEquals(listOf("person", "car"), peopleCars.map { it.englishLabel })

        val airAnimals = HitBoxSettings.apply(
            boxes,
            defaults.copy(hitBoxCategory = "air,animals", hitBoxConfidencePct = 50, hitBoxMaxBoxes = 10),
        )
        assertEquals(listOf("airplane", "dog"), airAnimals.map { it.englishLabel })

        assertEquals("all", HitBoxCategories.sanitize("all"))
        assertEquals("people", HitBoxCategories.sanitize("people"))
        assertEquals("animals", HitBoxCategories.sanitize("animals"))
        assertEquals("vehicles,air", HitBoxCategories.sanitize("vehicles"))
        assertEquals("all", HitBoxCategories.sanitize(""))
        assertEquals("all", HitBoxCategories.sanitize("plants"))
        assertEquals("all", HitBoxCategories.sanitize(HitBoxCategories.encode(emptySet())))
        assertEquals("Alles", HitBoxCategories.summary("all", dutch = true))
        assertEquals("3 categorieën", HitBoxCategories.summary("people,vehicles,air", dutch = true))
        assertEquals("3 categories", HitBoxCategories.summary("people,vehicles,air", dutch = false))
        assertEquals(
            "people,animals",
            HitBoxCategories.toggle("people", HitBoxCategories.ANIMALS),
        )
        assertEquals("all", HitBoxSettings.sanitize(defaults.copy(hitBoxCategory = "plants")).hitBoxCategory)
        assertEquals("vehicles,air", HitBoxSettings.sanitize(defaults.copy(hitBoxCategory = "vehicles")).hitBoxCategory)
    }

    @Test
    fun extraThinStrokeIsFirstAndDefaultStaysNormal() {
        assertEquals(HitBoxSettings.STROKE_EXTRA_THIN, HitBoxSettings.STROKES.first())
        assertEquals(1f, HitBoxSettings.strokeDp(HitBoxSettings.STROKE_EXTRA_THIN), 0.0001f)
        assertEquals("Extra dun (1 dp)", HitBoxSettings.strokeName(HitBoxSettings.STROKE_EXTRA_THIN, dutch = true))
        assertEquals("Extra thin (1 dp)", HitBoxSettings.strokeName(HitBoxSettings.STROKE_EXTRA_THIN, dutch = false))
        assertEquals("normal", AppSettings.defaults().hitBoxStroke)
        assertEquals(2.5f, HitBoxSettings.strokeDp(AppSettings.defaults().hitBoxStroke), 0.0001f)
        assertEquals(
            HitBoxSettings.STROKE_EXTRA_THIN,
            HitBoxSettings.sanitize(AppSettings.defaults().copy(hitBoxStroke = "extra_thin")).hitBoxStroke,
        )
    }

    @Test
    fun trackerKeepsIdsThroughFlickerCrossingAndHysteresis() {
        val tracker = HitBoxTracker()
        val threshold = HitBoxSettings.scoreThreshold(AppSettings.defaults().hitBoxConfidencePct)
        val first = tracker.update(listOf(box("person", 0.90f, 0.10f, 0.10f, 0.30f, 0.40f)), 1_000L, threshold).single()
        tracker.update(emptyList(), 1_200L, threshold)
        tracker.update(emptyList(), 1_400L, threshold)
        val back = tracker.update(listOf(box("person", 0.88f, 0.11f, 0.11f, 0.31f, 0.41f)), 1_500L, threshold).single()
        assertEquals(first.trackId, back.trackId)
        assertFalse(back.held)

        val leaving = HitBoxTracker()
        leaving.update(listOf(box("car", 0.80f, 0.60f, 0.60f, 0.80f, 0.80f)), 2_000L, threshold)
        assertEquals(1, leaving.update(emptyList(), 2_000L + HitBoxTracker.GRACE_MS, threshold).size)
        assertTrue(leaving.update(emptyList(), 2_000L + HitBoxTracker.GRACE_MS + 1, threshold).isEmpty())

        val crossing = HitBoxTracker()
        val left = crossing.update(
            listOf(
                box("person", 0.90f, 0.10f, 0.10f, 0.28f, 0.40f),
                box("person", 0.89f, 0.70f, 0.55f, 0.88f, 0.85f),
            ),
            3_000L,
            threshold,
        )
        val leftId = left.first { it.top < 0.4f }.trackId
        val rightId = left.first { it.top > 0.4f }.trackId
        var now = 3_200L
        var leftBox = 0.10f
        var rightBox = 0.70f
        repeat(24) {
            leftBox += 0.025f
            rightBox -= 0.025f
            val step = crossing.update(
                listOf(
                    box("person", 0.90f, leftBox, 0.10f, leftBox + 0.18f, 0.40f),
                    box("person", 0.89f, rightBox, 0.55f, rightBox + 0.18f, 0.85f),
                ),
                now,
                threshold,
            )
            now += 200L
            assertEquals(2, step.size)
            assertEquals(leftId, step.first { it.top < 0.4f }.trackId)
            assertEquals(rightId, step.first { it.top > 0.4f }.trackId)
        }
        assertTrue(leftBox > rightBox)

        val highlightTracker = HitBoxTracker()
        val shown = highlightTracker.update(
            listOf(
                box("person", 0.90f, 0.10f, 0.20f, 0.28f, 0.50f),
                box("person", 0.89f, 0.40f, 0.20f, 0.58f, 0.50f),
            ),
            4_000L,
            threshold,
        )
        val marked = shown.first { it.left < 0.3f }
        val later = highlightTracker.update(
            listOf(
                box("person", 0.90f, 0.16f, 0.20f, 0.34f, 0.50f),
                box("person", 0.89f, 0.42f, 0.20f, 0.60f, 0.50f),
            ),
            4_200L,
            threshold,
        )
        val followed = HitBoxSettings.trackHighlight(marked, later)
        assertNotNull(followed)
        assertEquals(marked.trackId, followed!!.trackId)
        assertTrue(HitBoxSettings.isHighlighted(followed, marked))
        assertFalse(HitBoxSettings.isHighlighted(later.first { it.trackId != marked.trackId }, marked))

        val hyst = HitBoxTracker()
        hyst.update(listOf(box("dog", 0.60f, 0.20f, 0.20f, 0.40f, 0.40f)), 5_000L, threshold)
        hyst.update(listOf(box("dog", 0.58f, 0.21f, 0.21f, 0.41f, 0.41f)), 5_200L, threshold)
        val kept = hyst.update(listOf(box("dog", threshold - 0.10f, 0.22f, 0.22f, 0.42f, 0.42f)), 5_400L, threshold)
        assertEquals(1, kept.size)
        val fresh = HitBoxTracker()
        assertTrue(fresh.update(listOf(box("dog", threshold - 0.10f, 0.22f, 0.22f, 0.42f, 0.42f)), 6_000L, threshold).isEmpty())
    }

    @Test
    fun steerArrowPointsEachSideAndHidesInsideDeadzoneWithoutNetwork() {
        assertNull(HitBoxSteerArrow.direction(0.50f, 0.50f))
        assertNull(HitBoxSteerArrow.direction(0.50f + 0.07f, 0.50f))
        assertEquals(HitBoxSteerArrow.Direction.LEFT, HitBoxSteerArrow.direction(0.20f, 0.50f))
        assertEquals(HitBoxSteerArrow.Direction.RIGHT, HitBoxSteerArrow.direction(0.80f, 0.50f))
        assertEquals(HitBoxSteerArrow.Direction.UP, HitBoxSteerArrow.direction(0.50f, 0.20f))
        assertEquals(HitBoxSteerArrow.Direction.DOWN, HitBoxSteerArrow.direction(0.50f, 0.80f))
        assertEquals(
            HitBoxSteerArrow.Direction.LEFT,
            HitBoxSteerArrow.directionFor(box("person", 0.9f, 0.05f, 0.40f, 0.20f, 0.60f)),
        )
        val arrow = readMain("java/nl/xiro/xplorerv/vision/HitBoxSteerArrow.kt")
        val overlay = readMain("java/nl/xiro/xplorerv/ui/fpv/DetectionOverlay.kt")
        listOf(arrow, overlay).forEach { source ->
            assertFalse(source.contains("http", ignoreCase = true))
            assertFalse(source.contains("socket", ignoreCase = true))
            assertFalse(source.contains("cmd="))
            assertFalse(source.contains("Novatek"))
        }
    }

    @Test
    fun streamAlertsFollowOwnerTimingsCooldownsAndToggles() {
        val defaults = AppSettings.defaults()
        val machine = StreamAlertMachine()
        val t0 = 10_000L
        assertEquals(StreamBannerLevel.NONE, machine.onSample(sample(t0, first = false, last = 0L, defaults)).banner)

        machine.onSample(live(t0, t0, defaults))
        val hiccup = machine.onSample(live(t0 + 800L, t0, defaults))
        assertEquals(StreamBannerLevel.NONE, hiccup.banner)
        assertNull(hiccup.voicePhrase)
        assertFalse(hiccup.beep)
        assertFalse(hiccup.vibrate)

        val yellow = machine.onSample(live(t0 + 1_200L, t0, defaults))
        assertEquals(StreamBannerLevel.YELLOW, yellow.banner)
        assertEquals("Beeld hapert", yellow.bannerText)
        assertEquals("Beeld hapert", yellow.voicePhrase)
        assertFalse(yellow.beep)
        assertFalse(yellow.vibrate)
        val yellowAgain = machine.onSample(live(t0 + 1_400L, t0, defaults))
        assertEquals(StreamBannerLevel.YELLOW, yellowAgain.banner)
        assertNull(yellowAgain.voicePhrase)

        val redMachine = StreamAlertMachine()
        redMachine.onSample(live(t0, t0, defaults))
        val red = redMachine.onSample(live(t0 + 2_500L, t0, defaults))
        assertEquals(StreamBannerLevel.RED, red.banner)
        assertTrue(red.bannerText!!.startsWith("Beeld weg, opnieuw verbinden..."))
        assertEquals("Beeld weg", red.voicePhrase)
        assertTrue(red.beep)
        assertTrue(red.vibrate)
        val redAgain = redMachine.onSample(live(t0 + 2_800L, t0, defaults))
        assertEquals(StreamBannerLevel.RED, redAgain.banner)
        assertNull(redAgain.voicePhrase)
        assertFalse(redAgain.beep)
        assertFalse(redAgain.vibrate)
        assertTrue(redAgain.redSeconds >= 0)

        val recovered = redMachine.onSample(live(t0 + 3_000L, t0 + 3_000L, defaults))
        assertEquals(StreamBannerLevel.GREEN, recovered.banner)
        assertEquals("Beeld hersteld", recovered.bannerText)
        assertEquals("Beeld hersteld", recovered.voicePhrase)
        val stillGreen = redMachine.onSample(live(t0 + 4_900L, t0 + 4_900L, defaults))
        assertEquals(StreamBannerLevel.GREEN, stillGreen.banner)
        val afterGreen = redMachine.onSample(live(t0 + 5_100L, t0 + 5_100L, defaults))
        assertEquals(StreamBannerLevel.NONE, afterGreen.banner)

        val flap = StreamAlertMachine()
        flap.onSample(live(t0, t0, defaults))
        assertEquals("Beeld hapert", flap.onSample(live(t0 + 1_200L, t0, defaults)).voicePhrase)
        flap.onSample(live(t0 + 1_400L, t0 + 1_400L, defaults))
        val flapYellow = flap.onSample(live(t0 + 2_700L, t0 + 1_400L, defaults))
        assertEquals(StreamBannerLevel.YELLOW, flapYellow.banner)
        assertNull(flapYellow.voicePhrase)

        val muted = defaults.copy(streamAlertBeepEnabled = false, streamAlertVibrateEnabled = false)
        val muteMachine = StreamAlertMachine()
        muteMachine.onSample(live(t0, t0, muted))
        val mutedRed = muteMachine.onSample(live(t0 + 2_500L, t0, muted))
        assertEquals(StreamBannerLevel.RED, mutedRed.banner)
        assertFalse(mutedRed.beep)
        assertFalse(mutedRed.vibrate)
        assertEquals("Beeld weg", mutedRed.voicePhrase)

        val english = StreamAlertMachine()
        english.onSample(live(t0, t0, defaults, dutch = false))
        val enYellow = english.onSample(live(t0 + 1_200L, t0, defaults, dutch = false))
        assertEquals("Video stuttering", enYellow.bannerText)
        assertEquals("Video stuttering", enYellow.voicePhrase)

        val before = StreamAlertMachine()
        val silent = before.onSample(
            sample(t0 + 5_000L, first = false, last = t0, defaults, player = FpvHudFormat.PLAYER_ERROR),
        )
        assertEquals(StreamBannerLevel.NONE, silent.banner)
        assertNull(silent.voicePhrase)
        assertFalse(silent.beep)

        val source = readMain("java/nl/xiro/xplorerv/telemetry/StreamAlertMachine.kt")
        val player = readMain("java/nl/xiro/xplorerv/telemetry/StreamAlertPlayer.kt")
        val vm = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt")
        assertTrue(source.contains("HudAlertEvaluator.linkSeverity"))
        assertFalse(source.contains("seekTo"))
        assertFalse(source.contains("recoverFrozen"))
        assertFalse(player.contains("seekTo"))
        val observe = vm.substringAfter("private fun observeStreamAlerts()").substringBefore("fun syncRtsp")
        assertTrue(observe.contains("StreamAlertObserver.observe"))
        assertTrue(observe.contains("lastRenderedFrameAt()"))
        assertTrue(vm.contains("delay(200)"))
        assertFalse(observe.contains("seekTo"))
        assertFalse(observe.contains("recoverFrozen"))
        assertFalse(observe.contains("restartAfterError"))
        assertFalse(observe.contains("stopRelease"))
    }

    private fun live(
        now: Long,
        last: Long,
        settings: AppSettings,
        dutch: Boolean = true,
    ) = sample(now, first = true, last = last, settings, dutch = dutch)

    private fun sample(
        now: Long,
        first: Boolean,
        last: Long,
        settings: AppSettings,
        dutch: Boolean = true,
        player: String = FpvHudFormat.PLAYER_LIVE,
    ) = StreamAlertSample(
        nowMs = now,
        dutch = dutch,
        firstFrameSeen = first,
        lastFrameAtMs = last,
        playerState = player,
        wasLive = first,
        firstFrameRendered = first,
        lastRenderedFrameAtMs = last,
        beepEnabled = settings.streamAlertBeepEnabled,
        vibrateEnabled = settings.streamAlertVibrateEnabled,
        voiceEnabled = settings.voiceAlertsEnabled,
    )

    private fun readMain(relative: String): String {
        val candidates = listOf(
            File("src/main/$relative"),
            File("app/src/main/$relative"),
        )
        return candidates.first { it.isFile }.readText()
    }

    private fun box(
        label: String,
        score: Float,
        left: Float = 0.10f,
        top: Float = 0.10f,
        right: Float = 0.25f,
        bottom: Float = 0.25f,
    ) = DetectionBox(left, top, right, bottom, label, score, label)
}
