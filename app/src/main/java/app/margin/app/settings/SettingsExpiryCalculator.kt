package app.margin.app.settings

import app.margin.core.domain.key.KeyExpiryState
import java.time.Clock
import java.time.LocalDate

internal object SettingsExpiryCalculator {
    fun bannerFromState(expiry: KeyExpiryState): ExpiryBanner {
        val days = expiry.daysRemaining ?: return ExpiryBanner.NONE
        return when {
            expiry.expired -> ExpiryBanner.EXPIRED
            days <= SettingsConfig.EXPIRY_SOON_DAYS -> ExpiryBanner.SOON
            days <= SettingsConfig.EXPIRY_WARN_DAYS -> ExpiryBanner.WARN
            else -> ExpiryBanner.NONE
        }
    }

    fun bannerFromDate(
        date: LocalDate,
        clock: Clock,
    ): ExpiryBanner {
        val days = daysFromNow(date, clock)
        return when {
            days < 0 -> ExpiryBanner.EXPIRED
            days <= SettingsConfig.EXPIRY_SOON_DAYS -> ExpiryBanner.SOON
            days <= SettingsConfig.EXPIRY_WARN_DAYS -> ExpiryBanner.WARN
            else -> ExpiryBanner.NONE
        }
    }

    fun daysFromNow(
        date: LocalDate,
        clock: Clock,
    ): Long = date.toEpochDay() - LocalDate.now(clock).toEpochDay()
}
