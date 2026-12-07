package app.margin.app.today

import android.content.Context
import androidx.core.content.edit
import app.margin.core.domain.insights.SleepGoalMode
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

interface SleepPlannerStore {
    fun loadGoal(): SleepGoalMode

    fun saveGoal(goal: SleepGoalMode)

    fun loadWakeMinutes(): Int

    fun saveWakeMinutes(minutes: Int)

    companion object {
        const val DEFAULT_WAKE_MINUTES = 7 * 60
    }
}

class InMemorySleepPlannerStore(
    private var goal: SleepGoalMode = SleepGoalMode.PERFORM,
    private var wakeMinutes: Int = SleepPlannerStore.DEFAULT_WAKE_MINUTES,
) : SleepPlannerStore {
    override fun loadGoal(): SleepGoalMode = goal

    override fun saveGoal(goal: SleepGoalMode) {
        this.goal = goal
    }

    override fun loadWakeMinutes(): Int = wakeMinutes

    override fun saveWakeMinutes(minutes: Int) {
        this.wakeMinutes = minutes
    }
}

@Singleton
class SharedPrefsSleepPlannerStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SleepPlannerStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        override fun loadGoal(): SleepGoalMode {
            val saved = prefs.getString(KEY_GOAL, null) ?: return SleepGoalMode.PERFORM
            return SleepGoalMode.entries.firstOrNull { it.name == saved } ?: SleepGoalMode.PERFORM
        }

        override fun saveGoal(goal: SleepGoalMode) {
            prefs.edit { putString(KEY_GOAL, goal.name) }
        }

        override fun loadWakeMinutes(): Int = prefs.getInt(KEY_WAKE_MINUTES, SleepPlannerStore.DEFAULT_WAKE_MINUTES)

        override fun saveWakeMinutes(minutes: Int) {
            prefs.edit { putInt(KEY_WAKE_MINUTES, minutes) }
        }

        companion object {
            private const val PREFS_NAME = "margin_sleep_planner"
            private const val KEY_GOAL = "sleep_goal"
            private const val KEY_WAKE_MINUTES = "wake_minutes"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SleepPlannerStoreModule {
    @Binds
    @Singleton
    abstract fun bindSleepPlannerStore(impl: SharedPrefsSleepPlannerStore): SleepPlannerStore
}
