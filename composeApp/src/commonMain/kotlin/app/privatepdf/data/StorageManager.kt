package app.privatepdf.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

class StorageManager(
    private val paths: AppPaths = platformAppPaths(),
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) {
    suspend fun cacheSizeBytes(): Long = withContext(Dispatchers.Default) {
        directorySize(paths.cacheDirectory)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.Default) {
        val size = directorySize(paths.cacheDirectory)
        if (fileSystem.exists(paths.cacheDirectory)) {
            fileSystem.list(paths.cacheDirectory).forEach { child ->
                deleteRecursively(child)
            }
        }
        size
    }

    private fun directorySize(directory: Path): Long {
        if (!fileSystem.exists(directory)) return 0L
        var total = 0L
        fileSystem.list(directory).forEach { path ->
            val metadata = fileSystem.metadata(path)
            val contribution = if (metadata.isDirectory) {
                directorySize(path)
            } else if (metadata.isRegularFile) {
                metadata.size ?: 0L
            } else {
                0L
            }
            total = total + contribution
        }
        return total
    }

    private fun deleteRecursively(path: Path) {
        val metadata = fileSystem.metadata(path)
        if (metadata.isDirectory) {
            fileSystem.list(path).forEach { deleteRecursively(it) }
        }
        fileSystem.delete(path)
    }
}
