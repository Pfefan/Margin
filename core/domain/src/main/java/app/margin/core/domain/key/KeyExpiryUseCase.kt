package app.margin.core.domain.key

import app.margin.core.domain.model.LocalDate
import java.time.Clock
import javax.inject.Inject

data class KeyExpiryState(
    val expiryDate: LocalDate?,
    val daysRemaining: Long?,
    val expired: Boolean,
)

class KeyExpiryUseCase
    @Inject
    constructor(
        private val clock: Clock,
    ) {
        fun state(expiryDate: LocalDate?): KeyExpiryState {
            if (expiryDate == null) return KeyExpiryState(null, null, false)
            val today = java.time.LocalDate.now(clock)
            val expiry = java.time.LocalDate.ofEpochDay(expiryDate.epochDay)
            val days = expiry.toEpochDay() - today.toEpochDay()
            return KeyExpiryState(expiryDate, days, days < 0)
        }
    }
