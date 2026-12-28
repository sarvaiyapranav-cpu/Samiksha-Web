package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.ThemePreferencesRepository
import com.example.data.local.CategoryEntity
import com.example.data.local.CoreCategorySeeds
import com.example.data.local.DailyNoteEntity
import com.example.data.local.DailyScoreEntity
import com.example.data.local.SamikshaDao
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class CloudSyncStatus {
    LOCAL_ONLY,
    LOCKED,
    SYNCING,
    SYNCED,
    ERROR
}

enum class VaultLockState {
    SIGNED_OUT,
    CHECKING_VAULT,
    NEEDS_PASSPHRASE_SETUP,
    NEEDS_PASSPHRASE_UNLOCK,
    UNLOCKED
}

data class CloudAccountState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val vaultState: VaultLockState = VaultLockState.SIGNED_OUT,
    val status: CloudSyncStatus = CloudSyncStatus.LOCAL_ONLY,
    val lastSyncedAtMillis: Long? = null,
    val errorMessage: String? = null
)

private sealed interface DecryptedRecord {
    data class Category(val entity: CategoryEntity) : DecryptedRecord
    data class Score(val entity: DailyScoreEntity) : DecryptedRecord
    data class Note(val entity: DailyNoteEntity) : DecryptedRecord
    data class Preferences(val warmDarkMode: Boolean, val updatedAtMillis: Long) : DecryptedRecord
}

private sealed interface LogicalRecordRef {
    data class Category(val id: String, val isCore: Boolean) : LogicalRecordRef
    data class Score(val categoryId: String, val dateIso: String) : LogicalRecordRef
    data class Note(val dateIso: String) : LogicalRecordRef
    data object Preferences : LogicalRecordRef
}

private const val SYNC_TAG = "SamikshaCloudSync"

class SamikshaCloudSync(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val dao: SamikshaDao,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(
        context: Context,
        dao: SamikshaDao,
        themePreferencesRepository: ThemePreferencesRepository
    ) : this(
        appContext = context.applicationContext,
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dao = dao,
        themePreferencesRepository = themePreferencesRepository
    )

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeSyncJob: Job? = null
    private var activeUid: String? = null

    @Volatile
    private var activeKeys: VaultKeys? = null

    @Volatile
    private var activeVaultConfig: VaultConfigPayload? = null

    private val knownRecordIds = ConcurrentHashMap.newKeySet<String>()
    private val recordIndex = ConcurrentHashMap<String, LogicalRecordRef>()

    private val _accountState = MutableStateFlow(CloudAccountState())
    val accountState: StateFlow<CloudAccountState> = _accountState.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        val uid = user?.uid?.takeIf { it.isNotBlank() }
        if (uid != null) {
            if (activeUid != uid) {
                startSyncForUser(
                    uid = uid,
                    displayName = user.displayName,
                    email = user.email
                )
            }
        } else {
            stopSync(clearLocalVaultKey = false)
        }
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    fun startSyncForUser(uid: String, displayName: String?, email: String?) {
        if (uid.isBlank()) return
        stopSyncInternal(resetToLocalOnly = false, clearLocalVaultKey = false)
        activeUid = uid
        _accountState.value = CloudAccountState(
            isSignedIn = true,
            uid = uid,
            displayName = displayName,
            email = email,
            vaultState = VaultLockState.CHECKING_VAULT,
            status = CloudSyncStatus.SYNCING,
            lastSyncedAtMillis = null,
            errorMessage = null
        )

        activeSyncJob = syncScope.launch {
            try {
                dao.insertCategoriesIgnore(CoreCategorySeeds.defaultCategories())
                val vaultDoc = db.collection("users").document(uid)
                    .collection("vault").document("config")
                    .get().await()

                if (!vaultDoc.exists()) {
                    activeVaultConfig = null
                    activeKeys = null
                    _accountState.update {
                        it.copy(
                            vaultState = VaultLockState.NEEDS_PASSPHRASE_SETUP,
                            status = CloudSyncStatus.LOCKED,
                            errorMessage = null
                        )
                    }
                    return@launch
                }

                val config = parseVaultConfig(vaultDoc)
                if (config == null) {
                    _accountState.update {
                        it.copy(
                            vaultState = VaultLockState.NEEDS_PASSPHRASE_SETUP,
                            status = CloudSyncStatus.LOCKED,
                            errorMessage = null
                        )
                    }
                    return@launch
                }

                activeVaultConfig = config
                val cachedKeys = SamikshaVaultCrypto.loadCachedKeys(appContext, uid, config.saltBase64)
                if (cachedKeys != null && SamikshaVaultCrypto.verifyKeysAgainstConfig(cachedKeys, config)) {
                    activeKeys = cachedKeys
                    beginUnlockedSync(uid, cachedKeys)
                } else {
                    SamikshaVaultCrypto.clearCachedKeys(appContext, uid)
                    activeKeys = null
                    _accountState.update {
                        it.copy(
                            vaultState = VaultLockState.NEEDS_PASSPHRASE_UNLOCK,
                            status = CloudSyncStatus.LOCKED,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "users/$uid/vault/config")
                _accountState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        errorMessage = e.localizedMessage ?: "Unable to check encrypted vault."
                    )
                }
            }
        }
    }

    suspend fun setupNewPassphrase(passphrase: String): Result<Unit> {
        val uid = activeUid ?: return Result.failure(IllegalStateException("Not signed in."))
        if (passphrase.length < 8) {
            return Result.failure(IllegalArgumentException("Use at least 8 characters for your sync passphrase."))
        }

        _accountState.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }

        return try {
            val saltBase64 = SamikshaVaultCrypto.generateSaltBase64()
            val iterations = SamikshaVaultCrypto.DEFAULT_ITERATIONS
            val keys = withContext(Dispatchers.Default) {
                SamikshaVaultCrypto.deriveKeys(passphrase, saltBase64, iterations)
            }
            val verifier = SamikshaVaultCrypto.encryptUtf8(
                aesKeyBytes = keys.aesKeyBytes,
                plaintext = SamikshaVaultCrypto.VERIFIER_PLAINTEXT
            )
            val config = VaultConfigPayload(
                version = SamikshaVaultCrypto.VAULT_VERSION,
                algorithm = SamikshaVaultCrypto.VAULT_ALGORITHM,
                iterations = iterations,
                saltBase64 = saltBase64,
                verifierIvBase64 = verifier.ivBase64,
                verifierCiphertextBase64 = verifier.ciphertextBase64
            )

            val vaultPath = "users/$uid/vault/config"
            val vaultRef = db.collection("users").document(uid)
                .collection("vault").document("config")
            vaultRef.set(
                mapOf(
                    "version" to config.version,
                    "algorithm" to config.algorithm,
                    "iterations" to config.iterations,
                    "saltBase64" to config.saltBase64,
                    "verifierIvBase64" to config.verifierIvBase64,
                    "verifierCiphertextBase64" to config.verifierCiphertextBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            activeVaultConfig = config
            activeKeys = keys
            SamikshaVaultCrypto.saveCachedKeys(appContext, uid, config.saltBase64, keys)

            activeSyncJob?.cancel()
            activeSyncJob = syncScope.launch {
                try {
                    beginUnlockedSync(uid, keys)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.WRITE, "users/$uid/records")
                    _accountState.update {
                        it.copy(
                            status = CloudSyncStatus.ERROR,
                            errorMessage = e.localizedMessage ?: "Encrypted sync failed."
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/vault/config")
            _accountState.update {
                it.copy(
                    status = CloudSyncStatus.LOCKED,
                    errorMessage = e.localizedMessage ?: "Could not create encrypted vault."
                )
            }
            Result.failure(e)
        }
    }

    suspend fun unlockVaultWithPassphrase(passphrase: String): Result<Unit> {
        val uid = activeUid ?: return Result.failure(IllegalStateException("Not signed in."))
        if (passphrase.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your sync passphrase."))
        }

        _accountState.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }

        return try {
            val config = activeVaultConfig ?: run {
                val doc = db.collection("users").document(uid)
                    .collection("vault").document("config")
                    .get().await()
                parseVaultConfig(doc)
            } ?: return Result.failure(IllegalStateException("Encrypted vault config not found."))

            val keys = withContext(Dispatchers.Default) {
                SamikshaVaultCrypto.deriveKeys(passphrase, config.saltBase64, config.iterations)
            }

            if (!SamikshaVaultCrypto.verifyKeysAgainstConfig(keys, config)) {
                _accountState.update {
                    it.copy(
                        vaultState = VaultLockState.NEEDS_PASSPHRASE_UNLOCK,
                        status = CloudSyncStatus.LOCKED,
                        errorMessage = "Incorrect passphrase. Please try again."
                    )
                }
                return Result.failure(IllegalArgumentException("Incorrect passphrase. Please try again."))
            }

            activeVaultConfig = config
            activeKeys = keys
            SamikshaVaultCrypto.saveCachedKeys(appContext, uid, config.saltBase64, keys)

            activeSyncJob?.cancel()
            activeSyncJob = syncScope.launch {
                try {
                    beginUnlockedSync(uid, keys)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.LIST, "users/$uid/records")
                    _accountState.update {
                        it.copy(
                            status = CloudSyncStatus.ERROR,
                            errorMessage = e.localizedMessage ?: "Encrypted sync failed."
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/vault/config")
            _accountState.update {
                it.copy(
                    status = CloudSyncStatus.LOCKED,
                    errorMessage = e.localizedMessage ?: "Could not unlock encrypted vault."
                )
            }
            Result.failure(e)
        }
    }

    private suspend fun beginUnlockedSync(uid: String, keys: VaultKeys) {
        _accountState.update {
            it.copy(
                vaultState = VaultLockState.UNLOCKED,
                status = CloudSyncStatus.SYNCING,
                errorMessage = null
            )
        }

        // Wipe any legacy unencrypted collections if they ever existed before E2EE was enabled
        wipeLegacyPlaintextCollections(uid)

        // Perform initial full encrypted merge (categories first to satisfy Room FK)
        performFullEncryptedSync(uid, keys)

        // Subscribe to real-time encrypted updates
        observeEncryptedRecords(uid, keys)
    }

    private suspend fun wipeLegacyPlaintextCollections(uid: String) {
        val userDoc = db.collection("users").document(uid)
        val legacyCollections = listOf("categories", "scores", "notes", "preferences")
        for (col in legacyCollections) {
            runCatching {
                val snap = userDoc.collection(col).get().await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            }.onFailure {
                Log.d(SYNC_TAG, "Legacy cleanup skipped for $col: ${it.message}")
            }
        }
    }

    fun triggerManualSync() {
        val uid = activeUid ?: return
        val keys = activeKeys ?: return
        syncScope.launch {
            _accountState.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }
            try {
                performFullEncryptedSync(uid, keys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$uid/records")
                _accountState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        errorMessage = e.localizedMessage ?: "Sync failed."
                    )
                }
            }
        }
    }

    fun stopSync(clearLocalVaultKey: Boolean = true) {
        stopSyncInternal(resetToLocalOnly = true, clearLocalVaultKey = clearLocalVaultKey)
    }

    fun close() {
        auth.removeAuthStateListener(authStateListener)
        stopSyncInternal(resetToLocalOnly = true, clearLocalVaultKey = false)
    }

    private fun stopSyncInternal(resetToLocalOnly: Boolean, clearLocalVaultKey: Boolean) {
        val prevUid = activeUid
        activeSyncJob?.cancel()
        activeSyncJob = null
        activeUid = null
        activeKeys = null
        activeVaultConfig = null
        knownRecordIds.clear()
        recordIndex.clear()
        if (clearLocalVaultKey && prevUid != null) {
            SamikshaVaultCrypto.clearCachedKeys(appContext, prevUid)
        }
        if (resetToLocalOnly) {
            _accountState.value = CloudAccountState(
                isSignedIn = false,
                vaultState = VaultLockState.SIGNED_OUT,
                status = CloudSyncStatus.LOCAL_ONLY
            )
        }
    }

    private suspend fun performFullEncryptedSync(uid: String, keys: VaultKeys) {
        val snap = db.collection("users").document(uid).collection("records").get().await()

        val remoteCats = mutableMapOf<String, CategoryEntity>()
        val remoteScores = mutableMapOf<String, DailyScoreEntity>()
        val remoteNotes = mutableMapOf<String, DailyNoteEntity>()
        var remotePref: DecryptedRecord.Preferences? = null

        for (doc in snap.documents) {
            knownRecordIds.add(doc.id)
            val decoded = decryptRecordDoc(keys, doc) ?: continue
            when (decoded) {
                is DecryptedRecord.Category -> {
                    remoteCats[decoded.entity.id] = decoded.entity
                    recordIndex[doc.id] = LogicalRecordRef.Category(decoded.entity.id, decoded.entity.isCore)
                }
                is DecryptedRecord.Score -> {
                    val logical = scoreLogicalKey(decoded.entity.dateIso, decoded.entity.categoryId)
                    remoteScores[logical] = decoded.entity
                    recordIndex[doc.id] = LogicalRecordRef.Score(decoded.entity.categoryId, decoded.entity.dateIso)
                }
                is DecryptedRecord.Note -> {
                    remoteNotes[decoded.entity.dateIso] = decoded.entity
                    recordIndex[doc.id] = LogicalRecordRef.Note(decoded.entity.dateIso)
                }
                is DecryptedRecord.Preferences -> {
                    remotePref = decoded
                    recordIndex[doc.id] = LogicalRecordRef.Preferences
                }
            }
        }

        // Step A: Categories first (satisfies Room foreign keys for scores)
        val localCatsBefore = dao.getAllCategoriesSnapshot().associateBy { it.id }
        for ((id, remote) in remoteCats) {
            val local = localCatsBefore[id]
            if (local == null || shouldApplyRemoteCategory(local, remote)) {
                dao.upsertCategory(remote)
            }
        }
        val mergedLocalCats = dao.getAllCategoriesSnapshot()
        for (local in mergedLocalCats) {
            val remote = remoteCats[local.id]
            if (remote == null || shouldPushLocalCategory(local, remote)) {
                pushCategoryEncryptedInternal(uid, keys, local)
            }
        }

        // Step B: Scores
        val validCatIds = dao.getAllCategoriesSnapshot().map { it.id }.toSet()
        val localScoresBefore = dao.getAllScoresSnapshot()
            .associateBy { scoreLogicalKey(it.dateIso, it.categoryId) }

        for ((key, remote) in remoteScores) {
            if (remote.categoryId !in validCatIds) continue
            val local = localScoresBefore[key]
            if (local == null || remote.updatedAtMillis > local.updatedAtMillis) {
                dao.upsertScore(remote)
            }
        }
        val mergedLocalScores = dao.getAllScoresSnapshot()
        for (local in mergedLocalScores) {
            val key = scoreLogicalKey(local.dateIso, local.categoryId)
            val remote = remoteScores[key]
            if (remote == null || local.updatedAtMillis > remote.updatedAtMillis) {
                pushScoreEncryptedInternal(uid, keys, local)
            }
        }

        // Step C: Notes
        val localNotesBefore = dao.getAllNotesSnapshot().associateBy { it.dateIso }
        for ((dateIso, remote) in remoteNotes) {
            if (remote.note.isBlank()) continue
            val local = localNotesBefore[dateIso]
            if (local == null || remote.updatedAtMillis > local.updatedAtMillis) {
                dao.upsertNote(remote)
            }
        }
        val mergedLocalNotes = dao.getAllNotesSnapshot()
        for (local in mergedLocalNotes) {
            if (local.note.isBlank()) continue
            val remote = remoteNotes[local.dateIso]
            if (remote == null || local.updatedAtMillis > remote.updatedAtMillis) {
                pushNoteEncryptedInternal(uid, keys, local)
            }
        }

        // Step D: Preferences
        if (remotePref != null) {
            val currentLocal = themePreferencesRepository.isWarmDarkMode.first()
            if (currentLocal != remotePref.warmDarkMode) {
                themePreferencesRepository.setWarmDarkMode(remotePref.warmDarkMode)
            }
        } else {
            val localDark = themePreferencesRepository.isWarmDarkMode.first()
            pushThemeEncryptedInternal(uid, keys, localDark)
        }

        markSynced()
    }

    private suspend fun observeEncryptedRecords(uid: String, keys: VaultKeys) {
        val ref = db.collection("users").document(uid).collection("records")
        ref.snapshots()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                handleFirestoreError(rootError, OperationType.LIST, "users/$uid/records")
                _accountState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        errorMessage = rootError.message ?: "Failed to sync encrypted records."
                    )
                }
            }
            .collect { snapshot ->
                val presentDocIds = mutableSetOf<String>()
                val incomingCats = mutableListOf<CategoryEntity>()
                val incomingScores = mutableListOf<DailyScoreEntity>()
                val incomingNotes = mutableListOf<DailyNoteEntity>()
                var incomingPref: DecryptedRecord.Preferences? = null

                for (doc in snapshot.documents) {
                    presentDocIds.add(doc.id)
                    knownRecordIds.add(doc.id)
                    when (val decoded = decryptRecordDoc(keys, doc)) {
                        is DecryptedRecord.Category -> {
                            recordIndex[doc.id] = LogicalRecordRef.Category(decoded.entity.id, decoded.entity.isCore)
                            incomingCats.add(decoded.entity)
                        }
                        is DecryptedRecord.Score -> {
                            recordIndex[doc.id] = LogicalRecordRef.Score(decoded.entity.categoryId, decoded.entity.dateIso)
                            incomingScores.add(decoded.entity)
                        }
                        is DecryptedRecord.Note -> {
                            recordIndex[doc.id] = LogicalRecordRef.Note(decoded.entity.dateIso)
                            incomingNotes.add(decoded.entity)
                        }
                        is DecryptedRecord.Preferences -> {
                            recordIndex[doc.id] = LogicalRecordRef.Preferences
                            incomingPref = decoded
                        }
                        null -> Unit
                    }
                }

                // Apply categories first
                for (cat in incomingCats) {
                    val local = dao.getCategoryById(cat.id)
                    if (local == null || local != cat) {
                        dao.upsertCategory(cat)
                    }
                }

                // Apply scores
                val localScoresByKey = dao.getAllScoresSnapshot()
                    .associateBy { scoreLogicalKey(it.dateIso, it.categoryId) }
                for (score in incomingScores) {
                    if (dao.getCategoryById(score.categoryId) == null) continue
                    val existing = localScoresByKey[scoreLogicalKey(score.dateIso, score.categoryId)]
                    if (existing == null ||
                        score.updatedAtMillis > existing.updatedAtMillis ||
                        (score.updatedAtMillis == existing.updatedAtMillis && score.score != existing.score)
                    ) {
                        dao.upsertScore(score)
                    }
                }

                // Apply notes
                val localNotesByDate = dao.getAllNotesSnapshot().associateBy { it.dateIso }
                for (note in incomingNotes) {
                    val existing = localNotesByDate[note.dateIso]
                    if (existing == null ||
                        note.updatedAtMillis > existing.updatedAtMillis ||
                        (note.updatedAtMillis == existing.updatedAtMillis && note.note != existing.note)
                    ) {
                        dao.upsertNote(note)
                    }
                }

                // Apply theme preference
                if (incomingPref != null) {
                    val currentLocal = themePreferencesRepository.isWarmDarkMode.first()
                    if (currentLocal != incomingPref.warmDarkMode) {
                        themePreferencesRepository.setWarmDarkMode(incomingPref.warmDarkMode)
                    }
                }

                // Propagate deletions made on another device once server snapshot is settled
                if (!snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()) {
                    val removedIds = recordIndex.keys.filter { it !in presentDocIds }
                    for (removedId in removedIds) {
                        knownRecordIds.remove(removedId)
                        when (val refObj = recordIndex.remove(removedId)) {
                            is LogicalRecordRef.Category -> {
                                if (!refObj.isCore) {
                                    dao.hardDeleteCustomCategory(refObj.id)
                                }
                            }
                            is LogicalRecordRef.Score -> {
                                dao.deleteScore(refObj.categoryId, refObj.dateIso)
                            }
                            is LogicalRecordRef.Note -> {
                                dao.deleteNote(refObj.dateIso)
                            }
                            LogicalRecordRef.Preferences, null -> Unit
                        }
                    }
                }

                markSynced()
            }
    }

    // --- Outbound Encrypted Push Helpers (strictly no-op unless signed in AND vault unlocked) ---

    fun pushCategoryAsync(category: CategoryEntity) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch { pushCategoryEncryptedInternal(uid, keys, category) }
    }

    fun deleteCategoryAsync(categoryId: String, alsoDeleteScoreDates: List<String>) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch {
            for (dateIso in alsoDeleteScoreDates) {
                deleteOpaqueRecordInternal(uid, keys, scoreLogicalKey(dateIso, categoryId))
            }
            deleteOpaqueRecordInternal(uid, keys, categoryLogicalKey(categoryId))
            markSynced()
        }
    }

    fun deleteScoresForCategoryAsync(categoryId: String, dates: List<String>) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch {
            for (dateIso in dates) {
                deleteOpaqueRecordInternal(uid, keys, scoreLogicalKey(dateIso, categoryId))
            }
            markSynced()
        }
    }

    fun pushScoreAsync(score: DailyScoreEntity) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch { pushScoreEncryptedInternal(uid, keys, score) }
    }

    fun deleteScoreAsync(categoryId: String, dateIso: String) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch {
            deleteOpaqueRecordInternal(uid, keys, scoreLogicalKey(dateIso, categoryId))
            markSynced()
        }
    }

    fun pushNoteAsync(note: DailyNoteEntity) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch { pushNoteEncryptedInternal(uid, keys, note) }
    }

    fun deleteNoteAsync(dateIso: String) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch {
            deleteOpaqueRecordInternal(uid, keys, noteLogicalKey(dateIso))
            markSynced()
        }
    }

    fun pushWarmDarkModeAsync(warmDarkMode: Boolean) {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch { pushThemeEncryptedInternal(uid, keys, warmDarkMode) }
    }

    fun pushAllLocalDataAsync() {
        val (uid, keys) = currentUnlockedSession() ?: return
        syncScope.launch {
            try {
                performFullEncryptedSync(uid, keys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Post-merge encrypted sync failed", e)
            }
        }
    }

    private fun currentUnlockedSession(): Pair<String, VaultKeys>? {
        val authUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return null
        if (authUid != activeUid) return null
        val keys = activeKeys ?: return null
        return authUid to keys
    }

    private suspend fun pushCategoryEncryptedInternal(
        uid: String,
        keys: VaultKeys,
        category: CategoryEntity
    ): Result<Unit> {
        val json = JSONObject().apply {
            put("kind", "category")
            put("id", category.id)
            put("name", category.name.trim().take(60).ifEmpty { "Category" })
            put("reflectionCue", category.reflectionCue.trim().take(140))
            put("colorHex", if (COLOR_HEX_REGEX.matches(category.colorHex)) category.colorHex else "#B55D3C")
            put("core", category.isCore)
            put("archived", category.isArchived)
            put("deleted", category.isDeleted)
            val validDel = category.deletedAtDate?.takeIf { ISO_DATE_REGEX.matches(it) }
            if (validDel != null) put("deletedAtDate", validDel)
            put("sortOrder", category.sortOrder.coerceIn(0, 10000))
            put("createdAtMillis", category.createdAtMillis.coerceAtLeast(0L))
        }
        val logical = categoryLogicalKey(category.id)
        return pushEncryptedRecordInternal(
            uid = uid,
            keys = keys,
            logicalKey = logical,
            plaintextJson = json.toString(),
            refMeta = LogicalRecordRef.Category(category.id, category.isCore)
        )
    }

    private suspend fun pushScoreEncryptedInternal(
        uid: String,
        keys: VaultKeys,
        score: DailyScoreEntity
    ): Result<Unit> {
        if (!ISO_DATE_REGEX.matches(score.dateIso)) return Result.success(Unit)
        val json = JSONObject().apply {
            put("kind", "score")
            put("categoryId", score.categoryId)
            put("dateIso", score.dateIso)
            put("score", score.score.coerceIn(1, 10))
            put("updatedAtMillis", score.updatedAtMillis.coerceAtLeast(0L))
        }
        val logical = scoreLogicalKey(score.dateIso, score.categoryId)
        return pushEncryptedRecordInternal(
            uid = uid,
            keys = keys,
            logicalKey = logical,
            plaintextJson = json.toString(),
            refMeta = LogicalRecordRef.Score(score.categoryId, score.dateIso)
        )
    }

    private suspend fun pushNoteEncryptedInternal(
        uid: String,
        keys: VaultKeys,
        note: DailyNoteEntity
    ): Result<Unit> {
        if (!ISO_DATE_REGEX.matches(note.dateIso)) return Result.success(Unit)
        val cleanText = note.note.take(5000)
        if (cleanText.isBlank()) return Result.success(Unit)
        val json = JSONObject().apply {
            put("kind", "note")
            put("dateIso", note.dateIso)
            put("note", cleanText)
            put("updatedAtMillis", note.updatedAtMillis.coerceAtLeast(0L))
        }
        val logical = noteLogicalKey(note.dateIso)
        return pushEncryptedRecordInternal(
            uid = uid,
            keys = keys,
            logicalKey = logical,
            plaintextJson = json.toString(),
            refMeta = LogicalRecordRef.Note(note.dateIso)
        )
    }

    private suspend fun pushThemeEncryptedInternal(
        uid: String,
        keys: VaultKeys,
        warmDarkMode: Boolean
    ): Result<Unit> {
        val json = JSONObject().apply {
            put("kind", "preferences")
            put("warmDarkMode", warmDarkMode)
            put("updatedAtMillis", System.currentTimeMillis())
        }
        return pushEncryptedRecordInternal(
            uid = uid,
            keys = keys,
            logicalKey = PREFS_LOGICAL_KEY,
            plaintextJson = json.toString(),
            refMeta = LogicalRecordRef.Preferences
        )
    }

    private suspend fun pushEncryptedRecordInternal(
        uid: String,
        keys: VaultKeys,
        logicalKey: String,
        plaintextJson: String,
        refMeta: LogicalRecordRef
    ): Result<Unit> {
        val recordId = SamikshaVaultCrypto.deriveOpaqueRecordId(keys.hmacKeyBytes, logicalKey)
        val envelope = SamikshaVaultCrypto.encryptUtf8(keys.aesKeyBytes, plaintextJson)
        val docRef = db.collection("users").document(uid)
            .collection("records").document(recordId)
        val path = "users/$uid/records/$recordId"

        val createMap = mapOf<String, Any>(
            "v" to SamikshaVaultCrypto.VAULT_VERSION,
            "iv" to envelope.ivBase64,
            "ct" to envelope.ciphertextBase64,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val updateMap = mapOf<String, Any>(
            "v" to SamikshaVaultCrypto.VAULT_VERSION,
            "iv" to envelope.ivBase64,
            "ct" to envelope.ciphertextBase64,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return upsertWithImmutableCreatedAt(
            docRef = docRef,
            isKnownExisting = recordId in knownRecordIds,
            createPayload = createMap,
            updatePayload = updateMap,
            path = path,
            onConfirmedExists = {
                knownRecordIds.add(recordId)
                recordIndex[recordId] = refMeta
                markSynced()
            }
        )
    }

    private suspend fun deleteOpaqueRecordInternal(uid: String, keys: VaultKeys, logicalKey: String) {
        val recordId = SamikshaVaultCrypto.deriveOpaqueRecordId(keys.hmacKeyBytes, logicalKey)
        val path = "users/$uid/records/$recordId"
        try {
            db.collection("users").document(uid)
                .collection("records").document(recordId)
                .delete().await()
            knownRecordIds.remove(recordId)
            recordIndex.remove(recordId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    private suspend fun upsertWithImmutableCreatedAt(
        docRef: DocumentReference,
        isKnownExisting: Boolean,
        createPayload: Map<String, Any>,
        updatePayload: Map<String, Any>,
        path: String,
        onConfirmedExists: () -> Unit
    ): Result<Unit> {
        return try {
            if (isKnownExisting) {
                try {
                    docRef.update(updatePayload).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(createPayload).await()
                    } else {
                        throw e
                    }
                }
            } else {
                try {
                    docRef.set(createPayload).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        docRef.update(updatePayload).await()
                    } else {
                        throw e
                    }
                }
            }
            onConfirmedExists()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _accountState.update {
                it.copy(
                    status = CloudSyncStatus.ERROR,
                    errorMessage = e.localizedMessage ?: "Cloud write failed."
                )
            }
            Result.failure(e)
        }
    }

    private fun parseVaultConfig(doc: DocumentSnapshot): VaultConfigPayload? {
        if (!doc.exists()) return null
        val version = (doc.getLong("version") ?: return null).toInt()
        val algorithm = doc.getString("algorithm") ?: return null
        val iterations = (doc.getLong("iterations") ?: return null).toInt()
        val salt = doc.getString("saltBase64") ?: return null
        val vIv = doc.getString("verifierIvBase64") ?: return null
        val vCt = doc.getString("verifierCiphertextBase64") ?: return null
        return VaultConfigPayload(
            version = version,
            algorithm = algorithm,
            iterations = iterations,
            saltBase64 = salt,
            verifierIvBase64 = vIv,
            verifierCiphertextBase64 = vCt
        )
    }

    private fun decryptRecordDoc(keys: VaultKeys, doc: DocumentSnapshot): DecryptedRecord? {
        val iv = doc.getString("iv") ?: return null
        val ct = doc.getString("ct") ?: return null
        val plain = SamikshaVaultCrypto.decryptUtf8(keys.aesKeyBytes, iv, ct) ?: return null
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return null

        return when (obj.optString("kind")) {
            "category" -> {
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
                val deletedAt = if (obj.has("deletedAtDate") && !obj.isNull("deletedAtDate")) {
                    obj.optString("deletedAtDate").takeIf { ISO_DATE_REGEX.matches(it) }
                } else null
                DecryptedRecord.Category(
                    CategoryEntity(
                        id = id,
                        name = name,
                        reflectionCue = obj.optString("reflectionCue", ""),
                        colorHex = obj.optString("colorHex", "#B55D3C")
                            .takeIf { COLOR_HEX_REGEX.matches(it) } ?: "#B55D3C",
                        isCore = obj.optBoolean("core", false),
                        isArchived = obj.optBoolean("archived", false),
                        isDeleted = obj.optBoolean("deleted", false),
                        deletedAtDate = deletedAt,
                        sortOrder = obj.optInt("sortOrder", 0).coerceIn(0, 10000),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L).coerceAtLeast(0L)
                    )
                )
            }
            "score" -> {
                val categoryId = obj.optString("categoryId").takeIf { it.isNotBlank() } ?: return null
                val dateIso = obj.optString("dateIso").takeIf { ISO_DATE_REGEX.matches(it) } ?: return null
                val score = obj.optInt("score", -1)
                if (score !in 1..10) return null
                DecryptedRecord.Score(
                    DailyScoreEntity(
                        categoryId = categoryId,
                        dateIso = dateIso,
                        score = score,
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L).coerceAtLeast(0L)
                    )
                )
            }
            "note" -> {
                val dateIso = obj.optString("dateIso").takeIf { ISO_DATE_REGEX.matches(it) } ?: return null
                val note = obj.optString("note")
                if (note.isBlank()) return null
                DecryptedRecord.Note(
                    DailyNoteEntity(
                        dateIso = dateIso,
                        note = note,
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L).coerceAtLeast(0L)
                    )
                )
            }
            "preferences" -> {
                DecryptedRecord.Preferences(
                    warmDarkMode = obj.optBoolean("warmDarkMode", false),
                    updatedAtMillis = obj.optLong("updatedAtMillis", 0L).coerceAtLeast(0L)
                )
            }
            else -> null
        }
    }

    private fun shouldApplyRemoteCategory(local: CategoryEntity, remote: CategoryEntity): Boolean {
        if (local.isCore) return false
        if (remote.isDeleted && !local.isDeleted) return true
        return remote != local
    }

    private fun shouldPushLocalCategory(local: CategoryEntity, remote: CategoryEntity): Boolean {
        if (local.isDeleted && !remote.isDeleted) return true
        return false
    }

    private fun markSynced() {
        _accountState.update { current ->
            if (!current.isSignedIn || current.vaultState != VaultLockState.UNLOCKED) current
            else current.copy(
                status = CloudSyncStatus.SYNCED,
                lastSyncedAtMillis = System.currentTimeMillis(),
                errorMessage = null
            )
        }
    }

    companion object {
        private val ISO_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
        private val COLOR_HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
        private const val PREFS_LOGICAL_KEY = "pref:settings"

        fun categoryLogicalKey(categoryId: String): String = "cat:$categoryId"
        fun scoreLogicalKey(dateIso: String, categoryId: String): String = "score:${dateIso}__${categoryId}"
        fun noteLogicalKey(dateIso: String): String = "note:$dateIso"
    }
}
