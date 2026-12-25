package app.privatepdf.data

import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageManagerTest {
    @Test
    fun measuresAndClearsOnlyCacheContents() = runTest {
        val root = Files.createTempDirectory("pwarpdf-storage")
        try {
            val cache = root.resolve("cache")
            val nested = cache.resolve("nested")
            val documents = root.resolve("documents")
            Files.createDirectories(nested)
            Files.createDirectories(documents)
            Files.write(cache.resolve("one.bin"), ByteArray(3))
            Files.write(nested.resolve("two.bin"), ByteArray(5))
            val retained = Files.write(documents.resolve("document.pdf"), ByteArray(7))
            val manager = StorageManager(
                AppPaths(
                    rootDirectory = root.toString().toPath(),
                    cacheDirectory = cache.toString().toPath(),
                ),
            )

            assertEquals(8L, manager.cacheSizeBytes())
            assertEquals(8L, manager.clearCache())
            assertEquals(0L, manager.cacheSizeBytes())
            assertTrue(Files.isDirectory(cache))
            assertFalse(Files.exists(cache.resolve("one.bin")))
            assertFalse(Files.exists(nested))
            assertTrue(Files.exists(retained))
            assertEquals(0L, manager.clearCache())
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
