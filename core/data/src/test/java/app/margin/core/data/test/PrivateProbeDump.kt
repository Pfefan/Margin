package app.margin.core.data.test

import java.io.File

object PrivateProbeDump {
    const val RELATIVE_PATH = "core/data/src/test/fixtures/private/official"

    fun resolve(start: File = File(".")): Resolution {
        val root = repositoryRoot(start) ?: return Resolution.NotFound(File(RELATIVE_PATH).absoluteFile)
        val dir = File(root, RELATIVE_PATH)
        return when {
            !dir.isDirectory -> Resolution.NotFound(dir)
            dir.listFiles()?.isEmpty() != false -> Resolution.NotFound(dir)
            else -> Resolution.Found(dir)
        }
    }

    fun require(start: File = File(".")): File {
        val r = resolve(start)
        if (r is Resolution.Found) return r.dir
        val expected = (r as Resolution.NotFound).expected
        throw NoSuchElementException(
            "private probe dump not found at $expected; copy a garmin_probe.py v3.2 dump there to run this test",
        )
    }

    internal fun repositoryRoot(start: File): File? {
        var dir = if (start.isDirectory) start.absoluteFile else start.absoluteFile.parentFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        return null
    }
}

sealed interface Resolution {
    val dir: File

    data class Found(
        override val dir: File,
    ) : Resolution

    data class NotFound(
        val expected: File,
    ) : Resolution {
        override val dir: File get() = expected
    }
}
