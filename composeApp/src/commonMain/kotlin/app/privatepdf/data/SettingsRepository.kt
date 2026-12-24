@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AccentColor {
    PLATFORM,
    BLUE,
    PURPLE,
    GREEN,
}

enum class DocumentLayout {
    LIST,
    GRID,
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: AccentColor = AccentColor.PLATFORM,
    val documentLayout: DocumentLayout = DocumentLayout.LIST,
    val onboardingComplete: Boolean = false,
    val proUnlocked: Boolean = false,
    val conversionDay: String = "",
    val conversionsToday: Int = 0,
    val cacheLimitBytes: Long = 256L * 1024L * 1024L,
)

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings
    suspend fun completeOnboarding()
    suspend fun canConvert(now: Instant = Clock.System.now()): Boolean
    suspend fun recordConversion(now: Instant = Clock.System.now()): Int
    suspend fun setProUnlocked(unlocked: Boolean)
}

class LocalSettingsRepository(
    private val settingsPath: Path,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : SettingsRepository {
    private val state = MutableStateFlow(AppSettings())
    private val mutex = Mutex()
    private var loaded = false
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    override fun observeSettings(): Flow<AppSettings> = flow {
        ensureLoaded()
        emitAll(state)
    }

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings =
        withContext(Dispatchers.Default) {
            ensureLoaded()
            mutex.withLock {
                val updated = transform(state.value)
                persist(updated)
                state.value = updated
                updated
            }
        }

    override suspend fun completeOnboarding() {
        update { it.copy(onboardingComplete = true) }
    }

    override suspend fun canConvert(now: Instant): Boolean {
        ensureLoaded()
        return mutex.withLock {
            val current = currentForDay(state.value, now)
            current.proUnlocked || current.conversionsToday < 3
        }
    }

    override suspend fun recordConversion(now: Instant): Int {
        val current = update { settings ->
            val normalized = currentForDay(settings, now)
            normalized.copy(conversionsToday = normalized.conversionsToday + 1)
        }
        return (3 - current.conversionsToday).coerceAtLeast(0)
    }

    override suspend fun setProUnlocked(unlocked: Boolean) {
        update { it.copy(proUnlocked = unlocked) }
    }

    private fun currentForDay(settings: AppSettings, now: Instant): AppSettings {
        val day = now.toString().substringBefore('T')
        return if (settings.conversionDay == day) settings
        else settings.copy(conversionDay = day, conversionsToday = 0)
    }

    private suspend fun ensureLoaded() {
        mutex.withLock {
            if (loaded) return
            if (fileSystem.exists(settingsPath)) {
                val encoded = fileSystem.source(settingsPath).buffer().use { it.readUtf8() }
                state.value = json.decodeFromString(AppSettings.serializer(), encoded)
            }
            loaded = true
        }
    }

    private fun persist(settings: AppSettings) {
        settingsPath.parent?.let { fileSystem.createDirectories(it) }
        val temporary = settingsPath.parent?.div("settings.json.tmp")
            ?: "settings.json.tmp".toPath()
        fileSystem.sink(temporary).buffer().use {
            it.writeUtf8(json.encodeToString(AppSettings.serializer(), settings))
        }
        fileSystem.atomicMove(temporary, settingsPath)
    }
}
