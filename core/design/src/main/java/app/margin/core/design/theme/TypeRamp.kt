package app.margin.core.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.margin.core.design.R

object Fonts {
    val Words =
        FontFamily(
            Font(R.font.plex_regular, FontWeight.Normal),
            Font(R.font.plex_semibold, FontWeight.SemiBold),
            Font(R.font.plex_bold, FontWeight.Bold),
        )
    val Numbers =
        FontFamily(
            Font(R.font.barlow_medium, FontWeight.Medium),
            Font(R.font.barlow_semibold, FontWeight.SemiBold),
            Font(R.font.barlow_bold, FontWeight.Bold),
        )
}

object TypeRamp {
    val ScreenTitle =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = 0.5.sp,
        )
    val SectionTitle =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.4.sp,
        )
    val CardTitle =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.3.sp,
        )
    val Label =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.1.sp,
        )
    val MicroLabel =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            letterSpacing = 1.0.sp,
        )
    val Body =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
    val BodySmall =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
    val ButtonText =
        TextStyle(
            fontFamily = Fonts.Words,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            letterSpacing = 1.2.sp,
        )
    val HeroValue =
        TextStyle(
            fontFamily = Fonts.Numbers,
            fontWeight = FontWeight.Bold,
            fontSize = 64.sp,
            lineHeight = 72.sp,
            fontFeatureSettings = "tnum",
        )
    val GaugeValue =
        TextStyle(
            fontFamily = Fonts.Numbers,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            fontFeatureSettings = "tnum",
        )
    val MetricValue =
        TextStyle(
            fontFamily = Fonts.Numbers,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontFeatureSettings = "tnum",
        )
    val MetricValueSmall =
        TextStyle(
            fontFamily = Fonts.Numbers,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFeatureSettings = "tnum",
        )
}

val MarginTypography = Typography()
