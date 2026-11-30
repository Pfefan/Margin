package app.margin.core.data.test

import java.io.File
import java.nio.file.Files
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class PrivateProbeDumpTest {
    private fun tempTree(): File = Files.createTempDirectory("probe-dump-test").toFile().apply { deleteOnExit() }

    @Test
    fun `resolve returns NotFound when no repository root exists`() {
        val tmp = tempTree()
        val r = PrivateProbeDump.resolve(tmp)
        assertTrue(r is Resolution.NotFound)
        assertFalse((r as Resolution.NotFound).expected.absolutePath.isBlank())
    }

    @Test
    fun `resolve returns NotFound when the official directory is absent`() {
        val tmp = tempTree()
        File(tmp, "settings.gradle.kts").writeText("rootProject.name = \"margin\"\n")
        val nested = File(tmp, "core/data/src/test").apply { mkdirs() }
        val r = PrivateProbeDump.resolve(nested)
        assertTrue(r is Resolution.NotFound)
        val expected = (r as Resolution.NotFound).expected
        assertEquals("official", expected.name)
        assertFalse(expected.isDirectory)
    }

    @Test
    fun `resolve returns NotFound when the official directory is empty`() {
        val tmp = tempTree()
        File(tmp, "settings.gradle.kts").writeText("rootProject.name = \"margin\"\n")
        File(tmp, "core/data/src/test/fixtures/private/official").mkdirs()
        val r = PrivateProbeDump.resolve(tmp)
        assertTrue(r is Resolution.NotFound)
    }

    @Test
    fun `resolve returns Found when the official directory contains files`() {
        val tmp = tempTree()
        File(tmp, "settings.gradle.kts").writeText("rootProject.name = \"margin\"\n")
        val dir = File(tmp, "core/data/src/test/fixtures/private/official").apply { mkdirs() }
        File(dir, "sleep_range.json").writeText("{}")
        val r = PrivateProbeDump.resolve(tmp)
        assertTrue(r is Resolution.Found)
        assertEquals(dir, (r as Resolution.Found).dir)
    }

    @Test
    fun `resolve walks up from a nested working directory`() {
        val tmp = tempTree()
        File(tmp, "settings.gradle.kts").writeText("rootProject.name = \"margin\"\n")
        val dir = File(tmp, "core/data/src/test/fixtures/private/official").apply { mkdirs() }
        File(dir, "sleep_range.json").writeText("{}")
        val deepWorkingDir = File(tmp, "core/data/build/tmp/work").apply { mkdirs() }
        val r = PrivateProbeDump.resolve(deepWorkingDir)
        assertTrue(r is Resolution.Found)
        assertEquals(dir, (r as Resolution.Found).dir)
    }

    @Test
    fun `require throws when the dump is absent`() {
        val tmp = tempTree()
        File(tmp, "settings.gradle.kts").writeText("rootProject.name = \"margin\"\n")
        assertThrows(NoSuchElementException::class.java) {
            PrivateProbeDump.require(tmp)
        }
    }
}
