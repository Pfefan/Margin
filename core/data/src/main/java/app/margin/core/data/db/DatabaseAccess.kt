package app.margin.core.data.db

import android.content.Context
import androidx.room.Room
import app.margin.core.data.security.DiagnosticLogger
import app.margin.core.data.security.MissingPassphraseException
import app.margin.core.data.security.SecretStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Singleton
internal class DatabaseAccess
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val secretStore: SecretStore,
        private val logger: DiagnosticLogger,
    ) {
        private val resetMutex = Mutex()

        @Volatile private var opened: MarginDatabase? = null

        @Volatile private var state: DatabaseState = DatabaseState.READY

        fun state(): DatabaseState = state

        fun database(): MarginDatabase {
            opened?.let { return it }
            return synchronized(this) {
                opened?.let { return it }
                val db = open()
                opened = db
                db
            }
        }

        suspend fun reset() =
            resetMutex.withLock {
                val current = opened
                opened = null
                state = DatabaseState.READY
                current?.close()
                context.deleteDatabase(DB_NAME)
                secretStore.clearSecret(SecretStore.KEY_DB_PASSPHRASE)
            }

        private fun open(): MarginDatabase {
            System.loadLibrary("sqlcipher")
            return try {
                val passphrase =
                    secretStore.readOrCreatePassphraseBlocking(SecretStore.KEY_DB_PASSPHRASE) {
                        databaseFile().exists()
                    }
                val db =
                    Room
                        .databaseBuilder(context, MarginDatabase::class.java, DB_NAME)
                        .openHelperFactory(SupportOpenHelperFactory(passphrase))
                        .addMigrations(
                            MarginDatabase.MIGRATION_1_2,
                            MarginDatabase.MIGRATION_2_3,
                            MarginDatabase.MIGRATION_3_4,
                        ).build()
                state = DatabaseState.READY
                logger.event(EVENT_DB_OPENED)
                db
            } catch (missing: MissingPassphraseException) {
                state = DatabaseState.UNREADABLE
                logger.event(EVENT_DB_UNREADABLE)
                throw missing
            } catch (openFailure: RuntimeException) {
                state = DatabaseState.UNREADABLE
                logger.event(EVENT_DB_UNREADABLE)
                throw openFailure
            }
        }

        private fun databaseFile(): File = context.getDatabasePath(DB_NAME)

        companion object {
            private const val DB_NAME = "margin.db"
            private const val EVENT_DB_OPENED = "db: opened"
            private const val EVENT_DB_UNREADABLE = "db: unreadable"
        }
    }
