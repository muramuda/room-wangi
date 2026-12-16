package id.allonline.prematch

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

interface PreMatchRepository {
    val isCloud: Boolean
    fun opponents(): Flow<List<Opponent>>
    fun profile(): Flow<PlayerProfile>
    fun matches(): Flow<List<MatchLog>>
    suspend fun prepare() {}
    suspend fun addOpponent(o: Opponent)
    suspend fun saveProfile(p: PlayerProfile)
    suspend fun addMatch(m: MatchLog)
}

/** Mode demo: data di memori, tanpa Firebase. */
class LocalRepository : PreMatchRepository {
    override val isCloud = false
    private val opp = MutableStateFlow(SampleData.opponents)
    private val prof = MutableStateFlow(PlayerProfile())
    private val logs = MutableStateFlow<List<MatchLog>>(emptyList())

    override fun opponents(): Flow<List<Opponent>> = opp
    override fun profile(): Flow<PlayerProfile> = prof
    override fun matches(): Flow<List<MatchLog>> = logs

    override suspend fun addOpponent(o: Opponent) {
        val item = if (o.id.isBlank()) o.copy(id = "l" + System.currentTimeMillis()) else o
        opp.value = opp.value + item
    }

    override suspend fun saveProfile(p: PlayerProfile) { prof.value = p }

    override suspend fun addMatch(m: MatchLog) {
        logs.value = (listOf(m.copy(id = "m" + System.currentTimeMillis())) + logs.value).take(30)
    }
}

/** Firestore: syncSpaces/{kode}/opponents, /meta/profile, /matches (sama dengan versi web). */
class FirestoreRepository(
    code: String,
    private val onError: (String) -> Unit
) : PreMatchRepository {
    override val isCloud = true
    private val db = FirebaseFirestore.getInstance()
    private val root = db.collection("syncSpaces").document(code)
    private val oppCol = root.collection("opponents")
    private val matchCol = root.collection("matches")
    private val profileDoc = root.collection("meta").document("profile")

    override suspend fun prepare() {
        val first = oppCol.limit(1).get().await()
        if (first.isEmpty) {
            val batch = db.batch()
            SampleData.opponents.forEach { batch.set(oppCol.document(it.id), it.toMap()) }
            batch.commit().await()
        }
    }

    override fun opponents(): Flow<List<Opponent>> = callbackFlow {
        val reg = oppCol.addSnapshotListener { snap, err ->
            if (err != null) {
                onError(err.message ?: "Gagal membaca daftar lawan")
                return@addSnapshotListener
            }
            if (snap != null) trySend(snap.documents.mapNotNull { it.toOpponent() })
        }
        awaitClose { reg.remove() }
    }

    override fun profile(): Flow<PlayerProfile> = callbackFlow {
        val reg = profileDoc.addSnapshotListener { snap, err ->
            if (err != null) {
                onError(err.message ?: "Gagal membaca profil")
                return@addSnapshotListener
            }
            trySend(snap?.toProfile() ?: PlayerProfile())
        }
        awaitClose { reg.remove() }
    }

    override fun matches(): Flow<List<MatchLog>> = callbackFlow {
        val reg = matchCol.orderBy("createdAt", Query.Direction.DESCENDING).limit(30)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    onError(err.message ?: "Gagal membaca riwayat")
                    return@addSnapshotListener
                }
                if (snap != null) trySend(snap.documents.mapNotNull { it.toMatchLog() })
            }
        awaitClose { reg.remove() }
    }

    override suspend fun addOpponent(o: Opponent) {
        val ref = if (o.id.isBlank()) oppCol.document() else oppCol.document(o.id)
        ref.set(o.copy(id = ref.id).toMap()).await()
    }

    override suspend fun saveProfile(p: PlayerProfile) {
        val data = hashMapOf<String, Any?>(
            "playerLevel" to p.playerLevel,
            "playerSkillScore" to p.playerSkillScore,
            "preMatchActive" to p.preMatchActive,
            "lockedId" to p.lockedId,
            "updatedAt" to System.currentTimeMillis()
        )
        profileDoc.set(data, SetOptions.merge()).await()
    }

    override suspend fun addMatch(m: MatchLog) {
        val data = hashMapOf<String, Any>(
            "opponentId" to m.opponentId,
            "opponentName" to m.opponentName,
            "gameTitle" to m.gameTitle,
            "result" to m.result,
            "notes" to m.notes,
            "createdAt" to m.createdAt
        )
        matchCol.add(data).await()
    }
}

private fun Opponent.toMap(): HashMap<String, Any> = hashMapOf(
    "id" to id,
    "name" to name,
    "gameTitle" to gameTitle,
    "onlineGenre" to onlineGenre,
    "isBot" to isBot,
    "level" to level,
    "skillScore" to skillScore,
    "isNewPlayer" to isNewPlayer,
    "tier" to tier.label,
    "notes" to notes,
    "createdAt" to createdAt
)

private fun DocumentSnapshot.toOpponent(): Opponent? {
    val name = getString("name") ?: return null
    val game = getString("gameTitle") ?: return null
    val level = getLong("level")?.toInt() ?: return null
    val skill = getLong("skillScore")?.toInt() ?: return null
    return Opponent(
        id = id,
        name = name,
        gameTitle = game,
        onlineGenre = getString("onlineGenre") ?: "",
        isBot = getBoolean("isBot") ?: false,
        level = level,
        skillScore = skill,
        isNewPlayer = getBoolean("isNewPlayer") ?: false,
        tier = tierFromLabel(getString("tier")),
        notes = getString("notes") ?: "",
        createdAt = getLong("createdAt") ?: 0L
    )
}

private fun DocumentSnapshot.toProfile(): PlayerProfile {
    if (!exists()) return PlayerProfile()
    return PlayerProfile(
        playerLevel = getLong("playerLevel")?.toInt() ?: 40,
        playerSkillScore = getLong("playerSkillScore")?.toInt() ?: 55,
        preMatchActive = getBoolean("preMatchActive") ?: false,
        lockedId = getString("lockedId")
    )
}

private fun DocumentSnapshot.toMatchLog(): MatchLog? {
    val result = getString("result") ?: return null
    return MatchLog(
        id = id,
        opponentId = getString("opponentId") ?: "",
        opponentName = getString("opponentName") ?: "",
        gameTitle = getString("gameTitle") ?: "",
        result = result,
        notes = getString("notes") ?: "",
        createdAt = getLong("createdAt") ?: 0L
    )
}
