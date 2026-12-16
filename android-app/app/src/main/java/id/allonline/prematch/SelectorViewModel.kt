package id.allonline.prematch

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class SelectorState(
    val profile: PlayerProfile = PlayerProfile(),
    val selectedGame: String = Genres.ALL,
    val onlyBots: Boolean = false,
    val skillBelowMe: Boolean = false,
    val levelBelowMe: Boolean = false,
    val newPlayerOnly: Boolean = false,
    val maxLevel: Int = 100,
    val tierFilter: Set<Tier> = emptySet(),
    val opponents: List<Opponent> = emptyList(),
    val matches: List<MatchLog> = emptyList(),
    val syncCode: String = "",
    val cloud: Boolean = false,
    val syncNote: String = "",
    val message: String? = null
) {
    val lockedOpponent: Opponent? get() = opponents.firstOrNull { it.id == profile.lockedId }
}

/** Kandidat sesuai semua filter aktif; bot ditampilkan lebih dulu. */
fun filterOpponents(s: SelectorState): List<Opponent> =
    s.opponents.filter {
        (s.selectedGame == Genres.ALL || it.gameTitle == s.selectedGame) &&
            (!s.onlyBots || it.isBot) &&
            (!s.skillBelowMe || it.skillScore < s.profile.playerSkillScore) &&
            (!s.levelBelowMe || it.level < s.profile.playerLevel) &&
            (!s.newPlayerOnly || it.isNewPlayer) &&
            it.level <= s.maxLevel &&
            (s.tierFilter.isEmpty() || it.tier in s.tierFilter)
    }.sortedWith(compareByDescending<Opponent> { it.isBot }.thenBy { it.skillScore })

// Harus sama dengan DEFAULT_SYNC_CODE di web-netlify/js/firebaseConfig.js
const val DEFAULT_SYNC_CODE = "pm-zbezwjkmtu9vqv"

class SelectorViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("prematch", Context.MODE_PRIVATE)
    private val codeRegex = Regex("^[a-z0-9_-]{6,40}$")

    var state by mutableStateOf(SelectorState(syncCode = prefs.getString("syncCode", "").orEmpty().ifBlank { DEFAULT_SYNC_CODE }))
        private set

    private var repo: PreMatchRepository = LocalRepository()
    private var jobs: List<Job> = emptyList()

    private fun update(block: SelectorState.() -> SelectorState) {
        state = state.block()
    }

    private fun msg(text: String) = update { copy(message = text) }

    init {
        connect(state.syncCode)
    }

    fun consumeMessage() = update { copy(message = null) }

    private fun firebaseReady(): Boolean =
        FirebaseApp.getApps(getApplication<Application>()).isNotEmpty()

    /** Hubungkan ke Firestore dengan kode sinkron; kosong atau tanpa konfigurasi = mode lokal. */
    fun connect(raw: String) {
        val code = raw.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").ifEmpty { DEFAULT_SYNC_CODE }
        if (code.isNotEmpty() && !codeRegex.matches(code)) {
            msg("Kode sinkron 6-40 karakter: huruf kecil, angka, - atau _")
            return
        }
        jobs.forEach { it.cancel() }
        prefs.edit().putString("syncCode", code).apply()

        val cloud = code.isNotEmpty() && firebaseReady()
        repo = if (cloud) FirestoreRepository(code) { msg(it) } else LocalRepository()
        val note = when {
            cloud -> "Tersinkron ke Firebase dengan kode \"$code\". Pakai kode yang sama di web."
            else -> "Gagal: google-services.json belum dipasang di android-app/app/, cloud tidak aktif."
        }
        update {
            copy(syncCode = code, cloud = cloud, syncNote = note, opponents = emptyList(), matches = emptyList())
        }
        val r = repo
        jobs = listOf(
            viewModelScope.launch {
                try { r.prepare() } catch (e: Exception) { msg("Gagal menyiapkan data: ${e.message}") }
            },
            viewModelScope.launch { r.opponents().collect { list -> update { copy(opponents = list) } } },
            viewModelScope.launch { r.profile().collect { p -> update { copy(profile = p) } } },
            viewModelScope.launch { r.matches().collect { m -> update { copy(matches = m) } } }
        )
    }

    private fun save(p: PlayerProfile) {
        viewModelScope.launch {
            try { repo.saveProfile(p) } catch (e: Exception) { msg("Gagal menyimpan: ${e.message}") }
        }
    }

    // Slider: ubah tampilan langsung, simpan ke cloud saat dilepas.
    fun setPlayerLevel(v: Int) = update { copy(profile = profile.copy(playerLevel = v.coerceIn(1, 100))) }
    fun setPlayerSkill(v: Int) = update { copy(profile = profile.copy(playerSkillScore = v.coerceIn(1, 100))) }
    fun commitProfile() = save(state.profile)

    fun setPreMatchActive(on: Boolean) {
        val p = state.profile.copy(
            preMatchActive = on,
            lockedId = if (on) state.profile.lockedId else null
        )
        update { copy(profile = p, message = if (on) "Mode sebelum main online aktif" else "Mode nonaktif, kunci lawan dilepas") }
        save(p)
    }

    fun selectGame(title: String) = update { copy(selectedGame = title) }
    fun setOnlyBots(v: Boolean) = update { copy(onlyBots = v) }
    fun setSkillBelow(v: Boolean) = update { copy(skillBelowMe = v) }
    fun setLevelBelow(v: Boolean) = update { copy(levelBelowMe = v) }
    fun setNewPlayerOnly(v: Boolean) = update { copy(newPlayerOnly = v) }
    fun setMaxLevel(v: Int) = update { copy(maxLevel = v.coerceIn(1, 100)) }

    fun toggleTier(t: Tier) = update {
        copy(tierFilter = if (t in tierFilter) tierFilter - t else tierFilter + t)
    }

    fun resetFilters() = update {
        copy(
            onlyBots = false, skillBelowMe = false, levelBelowMe = false,
            newPlayerOnly = false, maxLevel = 100, tierFilter = emptySet()
        )
    }

    fun gameList(): List<String> =
        listOf(Genres.ALL) + state.opponents.map { it.gameTitle }.distinct().sorted()

    fun genreOf(title: String): String? =
        state.opponents.firstOrNull { it.gameTitle.equals(title.trim(), ignoreCase = true) }?.onlineGenre

    fun lock(id: String) {
        if (!state.profile.preMatchActive) {
            msg("Aktifkan mode sebelum main online terlebih dahulu")
            return
        }
        val p = state.profile.copy(lockedId = id)
        update { copy(profile = p, message = "Lawan dikunci untuk sesi berikutnya") }
        save(p)
    }

    fun unlock() {
        val p = state.profile.copy(lockedId = null)
        update { copy(profile = p, message = "Kunci lawan dilepas") }
        save(p)
    }

    /**
     * Pilih otomatis dalam cakupan game yang dipilih (dan batas level maksimal):
     * skill harus di bawah pemain, dan (bot ATAU level di bawah pemain).
     * Prioritas: bot, lalu pemain baru main, lalu skill terendah.
     */
    fun autoPick() {
        val s = state
        if (!s.profile.preMatchActive) {
            msg("Aktifkan mode sebelum main online terlebih dahulu")
            return
        }
        val best = s.opponents
            .filter { s.selectedGame == Genres.ALL || it.gameTitle == s.selectedGame }
            .filter { it.level <= s.maxLevel }
            .filter { it.skillScore < s.profile.playerSkillScore && (it.isBot || it.level < s.profile.playerLevel) }
            .sortedWith(
                compareByDescending<Opponent> { it.isBot }
                    .thenByDescending { it.isNewPlayer }
                    .thenBy { it.skillScore }
            )
            .firstOrNull()
        if (best == null) {
            msg("Tidak ada kandidat di bawah profil Anda untuk pilihan ini")
        } else {
            lock(best.id)
            msg("Terpilih otomatis: ${best.name}")
        }
    }

    fun logMatch(result: String) {
        val lk = state.lockedOpponent ?: return
        val log = MatchLog(
            id = "", opponentId = lk.id, opponentName = lk.name, gameTitle = lk.gameTitle,
            result = result, notes = "", createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            try {
                repo.addMatch(log)
                msg("Pertandingan dicatat: $result")
            } catch (e: Exception) {
                msg("Gagal mencatat: ${e.message}")
            }
        }
    }

    fun addOpponent(
        name: String, game: String, genre: String,
        isBot: Boolean, isNew: Boolean, level: Int, skill: Int, notes: String
    ): Boolean {
        val n = name.trim()
        val g = game.trim()
        if (n.isEmpty() || g.isEmpty()) {
            msg("Nama dan game online wajib diisi")
            return false
        }
        val opp = Opponent(
            id = "", name = n.take(40), gameTitle = g.take(40),
            onlineGenre = genreOf(g) ?: genre,
            isBot = isBot, level = level.coerceIn(1, 100),
            skillScore = skill.coerceIn(1, 100), isNewPlayer = isNew,
            tier = tierForSkill(skill), notes = notes.trim().take(200),
            createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            try {
                repo.addOpponent(opp)
                msg("$n ditambahkan ke $g")
            } catch (e: Exception) {
                msg("Gagal menambah: ${e.message}")
            }
        }
        return true
    }
}
