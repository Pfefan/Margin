package app.margin.core.design.components

import app.margin.core.design.theme.Palette
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class BannerSeverityColorTest {
    @Test
    fun `warning maps to status warn color`() {
        assertEquals(Palette.StatusWarn, accentColor(BannerSeverity.WARNING))
    }

    @Test
    fun `error maps to status alert color`() {
        assertEquals(Palette.StatusAlert, accentColor(BannerSeverity.ERROR))
    }
}
