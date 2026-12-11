package ink.paper.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherConfigJsonTest {

    @Test
    fun roundTripPreservesAllFields() {
        val config = LauncherConfig(
            homeLayout = HomeLayout.TEXT,
            density = Density.COMPACT,
            gridLines = false,
            sort = AppSort.NAME,
            slogan = "hi",
            sloganOn = false,
            hideBars = false,
            clockStyle = ClockStyle.MATRIX,
            clockSize = ClockSize.L,
            clockPosition = ClockPosition.BOTTOM,
            clockAlign = Align.END,
            showDate = false,
            wallpaper = WallpaperKind.IMAGE,
            dim = Dim.STRONG,
            wallpaperPath = "/a",
            landscapeWallpaper = WallpaperKind.GRID,
            landscapeWallpaperPath = "/b",
            fontPath = "/f",
            fontName = "F",
            textScale = TextScale.XL,
            fontWeight = FontWeight.HEAVY,
            textHomeSize = TextScale.L,
            textAlign = Align.CENTER,
            textPositionPercent = 42,
            clockPositionPercent = 77,
            iconStyle = IconStyle.SYSTEM,
            iconPack = "pack",
            firstRunDone = true
        )

        assertEquals(config, launcherConfigFromJson(config.toJson()))
    }

    @Test
    fun importOverridesSchemaAndFirstRunDone() {
        val parsed = launcherConfigFromJson(JSONObject(), schema = 3, firstRunDone = true)

        assertEquals(3, parsed.schema)
        assertTrue(parsed.firstRunDone)
    }

    @Test
    fun legacyPositionPercentIsUsedAsFallback() {
        val json = JSONObject().put("positionPercent", 25)

        assertEquals(25, launcherConfigFromJson(json).clockPositionPercent)
    }
}
