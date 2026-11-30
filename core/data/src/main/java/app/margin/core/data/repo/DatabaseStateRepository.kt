package app.margin.core.data.repo

import app.margin.core.data.db.DatabaseAccess
import app.margin.core.data.db.DatabaseState
import javax.inject.Inject
import javax.inject.Singleton

interface DatabaseStateRepository {
    fun state(): DatabaseState

    suspend fun reset()
}

@Singleton
internal class DefaultDatabaseStateRepository
    @Inject
    constructor(
        private val access: DatabaseAccess,
    ) : DatabaseStateRepository {
        override fun state(): DatabaseState = access.state()

        override suspend fun reset() {
            access.reset()
        }
    }
