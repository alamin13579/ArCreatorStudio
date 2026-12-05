package com.alaminitbd.onecreatorsoft.ui.lyrics

import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.data.LyricsDao
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionWithLines
import com.alaminitbd.onecreatorsoft.data.LyricsSyncStatus
import com.alaminitbd.onecreatorsoft.data.VocalCueEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class CloudLyricsPayload(
    val documentId: String,
    val ownerUid: String,
    val title: String,
    val artistAuthor: String,
    val language: String,
    val category: String,
    val isNasheed: Boolean,
    val description: String,
    val lyricsContent: String,
    val songKey: String,
    val originalKey: String,
    val capo: Int,
    val status: String,
    val isFavorite: Boolean,
    val structuredJson: String,
    val contentHash: String,
    val cloudVersion: Long,
    val updatedAt: Long,
    val createdAt: Long
)

enum class CloudSyncErrorCode {
    UNAUTHENTICATED,
    PERMISSION_DENIED,
    OFFLINE_OR_UNAVAILABLE,
    DUPLICATE_IN_FLIGHT,
    CONFLICT_DETECTED,
    OWNERSHIP_MISMATCH,
    UNKNOWN
}

sealed class CloudSyncOutcome {
    data class Success(
        val documentId: String,
        val cloudVersion: Long,
        val syncedAt: Long
    ) : CloudSyncOutcome()

    data class Conflict(
        val documentId: String,
        val localUpdatedAt: Long,
        val remotePayload: CloudLyricsPayload
    ) : CloudSyncOutcome()

    data class Failure(
        val code: CloudSyncErrorCode,
        val message: String,
        val permissionRuleBlocked: Boolean = false
    ) : CloudSyncOutcome()
}

enum class ConflictResolutionStrategy {
    KEEP_LOCAL_OVERWRITE_CLOUD,
    KEEP_CLOUD_OVERWRITE_LOCAL
}

interface CloudLyricsRemoteGateway {
    fun currentAuthenticatedUid(): String?
    suspend fun fetchDocument(uid: String, docId: String): CloudLyricsPayload?
    suspend fun upsertDocument(uid: String, payload: CloudLyricsPayload): Result<Long>
    suspend fun listDocuments(uid: String): Result<List<CloudLyricsPayload>>
    suspend fun deleteDocument(uid: String, docId: String): Result<Unit>
}

class FirestoreLyricsRemoteGateway : CloudLyricsRemoteGateway {
    override fun currentAuthenticatedUid(): String? = AuthGateManager.requireAuthenticatedUid().getOrNull()

    override suspend fun fetchDocument(uid: String, docId: String): CloudLyricsPayload? {
        val db = FirebaseRepository.firestore ?: return null
        val snap = db.collection("users").document(uid).collection("lyrics").document(docId).get().await()
        if (!snap.exists()) return null
        return CloudLyricsPayload(
            documentId = snap.getString("documentId") ?: docId,
            ownerUid = snap.getString("ownerUid") ?: uid,
            title = snap.getString("title") ?: "",
            artistAuthor = snap.getString("artistAuthor") ?: "",
            language = snap.getString("language") ?: "bn",
            category = snap.getString("category") ?: "Song",
            isNasheed = snap.getBoolean("isNasheed") ?: false,
            description = snap.getString("description") ?: "",
            lyricsContent = snap.getString("lyricsContent") ?: "",
            songKey = snap.getString("songKey") ?: "C",
            originalKey = snap.getString("originalKey") ?: "C",
            capo = (snap.getLong("capo") ?: 0L).toInt(),
            status = snap.getString("status") ?: "DRAFT",
            isFavorite = snap.getBoolean("isFavorite") ?: false,
            structuredJson = snap.getString("structuredJson") ?: "{}",
            contentHash = snap.getString("contentHash") ?: "",
            cloudVersion = snap.getLong("cloudVersion") ?: 1L,
            updatedAt = snap.getLong("updatedAt") ?: 0L,
            createdAt = snap.getLong("createdAt") ?: 0L
        )
    }

    override suspend fun upsertDocument(uid: String, payload: CloudLyricsPayload): Result<Long> {
        val db = FirebaseRepository.firestore
            ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val map = hashMapOf(
                "documentId" to payload.documentId,
                "ownerUid" to uid,
                "title" to payload.title,
                "artistAuthor" to payload.artistAuthor,
                "language" to payload.language,
                "category" to payload.category,
                "isNasheed" to payload.isNasheed,
                "description" to payload.description,
                "lyricsContent" to payload.lyricsContent,
                "songKey" to payload.songKey,
                "originalKey" to payload.originalKey,
                "capo" to payload.capo,
                "status" to payload.status,
                "isFavorite" to payload.isFavorite,
                "structuredJson" to payload.structuredJson,
                "contentHash" to payload.contentHash,
                "cloudVersion" to payload.cloudVersion,
                "updatedAt" to payload.updatedAt,
                "createdAt" to payload.createdAt
            )
            db.collection("users").document(uid)
                .collection("lyrics").document(payload.documentId)
                .set(map)
                .await()
            Result.success(payload.cloudVersion)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun listDocuments(uid: String): Result<List<CloudLyricsPayload>> {
        val db = FirebaseRepository.firestore
            ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = db.collection("users").document(uid).collection("lyrics").get().await()
            val items = snap.documents.map { doc ->
                CloudLyricsPayload(
                    documentId = doc.getString("documentId") ?: doc.id,
                    ownerUid = doc.getString("ownerUid") ?: uid,
                    title = doc.getString("title") ?: "",
                    artistAuthor = doc.getString("artistAuthor") ?: "",
                    language = doc.getString("language") ?: "bn",
                    category = doc.getString("category") ?: "Song",
                    isNasheed = doc.getBoolean("isNasheed") ?: false,
                    description = doc.getString("description") ?: "",
                    lyricsContent = doc.getString("lyricsContent") ?: "",
                    songKey = doc.getString("songKey") ?: "C",
                    originalKey = doc.getString("originalKey") ?: "C",
                    capo = (doc.getLong("capo") ?: 0L).toInt(),
                    status = doc.getString("status") ?: "DRAFT",
                    isFavorite = doc.getBoolean("isFavorite") ?: false,
                    structuredJson = doc.getString("structuredJson") ?: "{}",
                    contentHash = doc.getString("contentHash") ?: "",
                    cloudVersion = doc.getLong("cloudVersion") ?: 1L,
                    updatedAt = doc.getLong("updatedAt") ?: 0L,
                    createdAt = doc.getLong("createdAt") ?: 0L
                )
            }
            Result.success(items)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun deleteDocument(uid: String, docId: String): Result<Unit> {
        val db = FirebaseRepository.firestore
            ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            db.collection("users").document(uid).collection("lyrics").document(docId).delete().await()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}

class LyricsCloudSyncAdapter(
    private val lyricsDao: LyricsDao,
    private val remoteGateway: CloudLyricsRemoteGateway = FirestoreLyricsRemoteGateway(),
    private val isOnlineProvider: () -> Boolean = { true }
) {
    private val inFlightIds = ConcurrentHashMap.newKeySet<String>()

    fun isSignedIn(): Boolean = !remoteGateway.currentAuthenticatedUid().isNullOrBlank()
    fun currentUid(): String? = remoteGateway.currentAuthenticatedUid()

    suspend fun syncDocument(
        documentId: String,
        forceOverwriteRemote: Boolean = false
    ): CloudSyncOutcome {
        val uid = remoteGateway.currentAuthenticatedUid()
            ?: return CloudSyncOutcome.Failure(
                code = CloudSyncErrorCode.UNAUTHENTICATED,
                message = "Sign in with Google or email to sync lyrics to Cloud Library."
            )

        if (!isOnlineProvider()) {
            lyricsDao.updateCloudSyncMetadata(
                id = documentId,
                syncStatus = LyricsSyncStatus.PENDING_SYNC.code,
                lastSyncedAt = null,
                cloudVersion = lyricsDao.getDocumentById(documentId)?.cloudVersion ?: 0L,
                errorMessage = "Offline — queued for cloud sync",
                ownerUid = uid
            )
            return CloudSyncOutcome.Failure(
                code = CloudSyncErrorCode.OFFLINE_OR_UNAVAILABLE,
                message = "Device offline. Saved locally and queued for sync."
            )
        }

        if (!inFlightIds.add(documentId)) {
            return CloudSyncOutcome.Failure(
                code = CloudSyncErrorCode.DUPLICATE_IN_FLIGHT,
                message = "Sync already running for this document."
            )
        }

        try {
            val aggregate = lyricsDao.getDocumentAggregate(documentId)
                ?: return CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.UNKNOWN,
                    message = "Document not found locally."
                )

            val doc = aggregate.document
            if (!doc.ownerUid.isNullOrBlank() && doc.ownerUid != uid) {
                return CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.OWNERSHIP_MISMATCH,
                    message = "This local document belongs to a different account."
                )
            }

            val localPayload = buildPayload(uid, aggregate, doc.cloudVersion + 1L)

            val remoteExisting = try {
                remoteGateway.fetchDocument(uid, documentId)
            } catch (t: Throwable) {
                val mapped = mapThrowable(t)
                lyricsDao.updateCloudSyncMetadata(
                    id = documentId,
                    syncStatus = LyricsSyncStatus.SYNC_ERROR.code,
                    lastSyncedAt = doc.lastSyncedAt,
                    cloudVersion = doc.cloudVersion,
                    errorMessage = mapped.message,
                    ownerUid = uid
                )
                return mapped
            }

            if (remoteExisting != null && !forceOverwriteRemote) {
                val sameHash = remoteExisting.contentHash.isNotBlank() &&
                    remoteExisting.contentHash == localPayload.contentHash
                if (sameHash && doc.cloudSyncStatus == LyricsSyncStatus.SYNCED.code) {
                    val now = System.currentTimeMillis()
                    lyricsDao.updateCloudSyncMetadata(
                        id = documentId,
                        syncStatus = LyricsSyncStatus.SYNCED.code,
                        lastSyncedAt = now,
                        cloudVersion = remoteExisting.cloudVersion,
                        errorMessage = null,
                        ownerUid = uid
                    )
                    return CloudSyncOutcome.Success(documentId, remoteExisting.cloudVersion, now)
                }

                // Conflict if remote advanced beyond local known cloudVersion and hashes diverge
                if (remoteExisting.cloudVersion > doc.cloudVersion &&
                    remoteExisting.contentHash != localPayload.contentHash
                ) {
                    lyricsDao.updateCloudSyncMetadata(
                        id = documentId,
                        syncStatus = LyricsSyncStatus.CONFLICT.code,
                        lastSyncedAt = doc.lastSyncedAt,
                        cloudVersion = doc.cloudVersion,
                        errorMessage = "Cloud version (${remoteExisting.cloudVersion}) differs from local edits.",
                        ownerUid = uid
                    )
                    return CloudSyncOutcome.Conflict(
                        documentId = documentId,
                        localUpdatedAt = doc.updatedAt,
                        remotePayload = remoteExisting
                    )
                }
            }

            val nextVersion = maxOf(
                doc.cloudVersion + 1L,
                (remoteExisting?.cloudVersion ?: 0L) + 1L
            )
            val uploadPayload = localPayload.copy(cloudVersion = nextVersion)
            val upsertRes = remoteGateway.upsertDocument(uid, uploadPayload)
            return upsertRes.fold(
                onSuccess = { committedVersion ->
                    val syncedAt = System.currentTimeMillis()
                    lyricsDao.updateCloudSyncMetadata(
                        id = documentId,
                        syncStatus = LyricsSyncStatus.SYNCED.code,
                        lastSyncedAt = syncedAt,
                        cloudVersion = committedVersion,
                        errorMessage = null,
                        ownerUid = uid
                    )
                    CloudSyncOutcome.Success(documentId, committedVersion, syncedAt)
                },
                onFailure = { throwable ->
                    val failure = mapThrowable(throwable)
                    lyricsDao.updateCloudSyncMetadata(
                        id = documentId,
                        syncStatus = LyricsSyncStatus.SYNC_ERROR.code,
                        lastSyncedAt = doc.lastSyncedAt,
                        cloudVersion = doc.cloudVersion,
                        errorMessage = failure.message,
                        ownerUid = uid
                    )
                    failure
                }
            )
        } finally {
            inFlightIds.remove(documentId)
        }
    }

    suspend fun resolveConflict(
        documentId: String,
        strategy: ConflictResolutionStrategy
    ): CloudSyncOutcome {
        val uid = remoteGateway.currentAuthenticatedUid()
            ?: return CloudSyncOutcome.Failure(
                code = CloudSyncErrorCode.UNAUTHENTICATED,
                message = "Authentication required to resolve cloud conflict."
            )

        return when (strategy) {
            ConflictResolutionStrategy.KEEP_LOCAL_OVERWRITE_CLOUD -> {
                syncDocument(documentId, forceOverwriteRemote = true)
            }
            ConflictResolutionStrategy.KEEP_CLOUD_OVERWRITE_LOCAL -> {
                val remote = try {
                    remoteGateway.fetchDocument(uid, documentId)
                } catch (t: Throwable) {
                    return mapThrowable(t)
                } ?: return CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.UNKNOWN,
                    message = "Remote document no longer exists."
                )
                val restoredAggregate = restoreAggregateFromPayload(remote)
                lyricsDao.saveDocumentAggregate(restoredAggregate)
                CloudSyncOutcome.Success(
                    documentId = documentId,
                    cloudVersion = remote.cloudVersion,
                    syncedAt = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun pullCloudLibrary(): Result<Int> {
        val uid = remoteGateway.currentAuthenticatedUid()
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        if (!isOnlineProvider()) {
            return Result.failure(IllegalStateException("Offline"))
        }
        val listResult = remoteGateway.listDocuments(uid)
        val items = listResult.getOrElse { return Result.failure(it) }
        var importedOrUpdated = 0
        for (remote in items) {
            val local = lyricsDao.getDocumentById(remote.documentId)
            if (local == null) {
                lyricsDao.saveDocumentAggregate(restoreAggregateFromPayload(remote))
                importedOrUpdated++
            } else if (remote.cloudVersion > local.cloudVersion &&
                local.cloudSyncStatus == LyricsSyncStatus.SYNCED.code
            ) {
                lyricsDao.saveDocumentAggregate(restoreAggregateFromPayload(remote))
                importedOrUpdated++
            } else if (remote.cloudVersion > local.cloudVersion &&
                local.cloudSyncStatus != LyricsSyncStatus.SYNCED.code
            ) {
                lyricsDao.updateCloudSyncMetadata(
                    id = local.id,
                    syncStatus = LyricsSyncStatus.CONFLICT.code,
                    lastSyncedAt = local.lastSyncedAt,
                    cloudVersion = local.cloudVersion,
                    errorMessage = "Cloud has newer version v${remote.cloudVersion}",
                    ownerUid = uid
                )
            }
        }
        return Result.success(importedOrUpdated)
    }

    suspend fun retryFailedAndPending(): List<CloudSyncOutcome> {
        val pending = lyricsDao.getDocumentsPendingSync()
        val outcomes = mutableListOf<CloudSyncOutcome>()
        for (doc in pending) {
            outcomes.add(syncDocument(doc.id))
        }
        return outcomes
    }

    fun buildPayload(uid: String, aggregate: LyricsDocumentAggregate, nextVersion: Long): CloudLyricsPayload {
        val doc = aggregate.document
        val structuredJson = serializeStructureJson(aggregate)
        val hashInput = "${doc.title}|${doc.artistAuthor}|${doc.language}|${doc.category}|${doc.songKey}|${doc.capo}|${doc.lyricsContent}|$structuredJson"
        val hash = sha256Hex(hashInput)
        return CloudLyricsPayload(
            documentId = doc.id,
            ownerUid = uid,
            title = doc.title,
            artistAuthor = doc.artistAuthor,
            language = doc.language,
            category = doc.category,
            isNasheed = doc.isNasheed,
            description = doc.description,
            lyricsContent = doc.lyricsContent,
            songKey = doc.songKey,
            originalKey = doc.originalKey,
            capo = doc.capo,
            status = doc.status,
            isFavorite = doc.isFavorite,
            structuredJson = structuredJson,
            contentHash = hash,
            cloudVersion = nextVersion,
            updatedAt = doc.updatedAt,
            createdAt = doc.createdAt
        )
    }

    private fun restoreAggregateFromPayload(payload: CloudLyricsPayload): LyricsDocumentAggregate {
        val doc = LyricsDocumentEntity(
            id = payload.documentId,
            title = payload.title,
            artistAuthor = payload.artistAuthor,
            language = payload.language,
            category = payload.category,
            isNasheed = payload.isNasheed,
            description = payload.description,
            lyricsContent = payload.lyricsContent,
            songKey = payload.songKey,
            originalKey = payload.originalKey,
            capo = payload.capo,
            status = payload.status,
            isFavorite = payload.isFavorite,
            ownerUid = payload.ownerUid,
            cloudSyncStatus = LyricsSyncStatus.SYNCED.code,
            lastSyncedAt = System.currentTimeMillis(),
            cloudVersion = payload.cloudVersion,
            syncErrorMessage = null,
            isDeleted = false,
            createdAt = payload.createdAt,
            updatedAt = payload.updatedAt
        )
        val (sections, cues) = deserializeStructureJson(payload.documentId, payload.structuredJson)
        return LyricsDocumentAggregate(
            document = doc,
            sections = sections,
            vocalCues = cues
        )
    }

    private fun mapThrowable(t: Throwable): CloudSyncOutcome.Failure {
        val ffe = t as? FirebaseFirestoreException
        val msg = t.message.orEmpty()
        return when {
            ffe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                msg.contains("PERMISSION_DENIED", ignoreCase = true) -> {
                CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.PERMISSION_DENIED,
                    message = "Cloud sync blocked by Firestore security rules for /users/{uid}/lyrics. Local data stays safe offline; deploy the proposed rules block in Firebase Console.",
                    permissionRuleBlocked = true
                )
            }
            ffe?.code == FirebaseFirestoreException.Code.UNAVAILABLE -> {
                CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.OFFLINE_OR_UNAVAILABLE,
                    message = "Cloud Firestore is currently unavailable. Local copy preserved."
                )
            }
            else -> {
                CloudSyncOutcome.Failure(
                    code = CloudSyncErrorCode.UNKNOWN,
                    message = t.localizedMessage ?: "Cloud sync failed"
                )
            }
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val PROPOSED_FIRESTORE_RULES_SNIPPET = """
match /users/{uid}/lyrics/{docId} {
  allow read, write: if request.auth != null
    && request.auth.uid == uid
    && request.resource.data.ownerUid == request.auth.uid;
  allow delete: if request.auth != null && request.auth.uid == uid;
}
"""

        fun serializeStructureJson(aggregate: LyricsDocumentAggregate): String {
            val root = JSONObject()
            val secArray = JSONArray()
            aggregate.sections.forEach { swl ->
                val secObj = JSONObject().apply {
                    put("id", swl.section.id)
                    put("sectionType", swl.section.sectionType)
                    put("title", swl.section.title)
                    put("sortOrder", swl.section.sortOrder)
                    put("translation", swl.section.translation)
                    put("transliteration", swl.section.transliteration)
                    put("vocalNote", swl.section.vocalNote)
                    put("transitionInstruction", swl.section.transitionInstruction)
                    val linesArr = JSONArray()
                    swl.lines.forEach { line ->
                        linesArr.put(
                            JSONObject().apply {
                                put("id", line.id)
                                put("sortOrder", line.sortOrder)
                                put("text", line.text)
                                put("translation", line.translation)
                                put("transliteration", line.transliteration)
                                put("chordsJson", line.chordsJson)
                            }
                        )
                    }
                    put("lines", linesArr)
                }
                secArray.put(secObj)
            }
            root.put("sections", secArray)

            val cueArray = JSONArray()
            aggregate.vocalCues.forEach { cue ->
                cueArray.put(
                    JSONObject().apply {
                        put("id", cue.id)
                        put("sectionId", cue.sectionId)
                        put("lineId", cue.lineId)
                        put("cueType", cue.cueType)
                        put("label", cue.label)
                        put("sortOrder", cue.sortOrder)
                    }
                )
            }
            root.put("vocalCues", cueArray)
            return root.toString()
        }

        fun deserializeStructureJson(
            documentId: String,
            json: String
        ): Pair<List<LyricsSectionWithLines>, List<VocalCueEntity>> {
            if (json.isBlank() || json == "{}") return emptyList<LyricsSectionWithLines>() to emptyList()
            return try {
                val root = JSONObject(json)
                val secArr = root.optJSONArray("sections") ?: JSONArray()
                val sections = buildList {
                    for (i in 0 until secArr.length()) {
                        val s = secArr.optJSONObject(i) ?: continue
                        val secId = s.optString("id")
                        val secEntity = LyricsSectionEntity(
                            id = secId,
                            documentId = documentId,
                            sectionType = s.optString("sectionType", "VERSE"),
                            title = s.optString("title", "Verse"),
                            sortOrder = s.optInt("sortOrder", i),
                            translation = s.optString("translation", ""),
                            transliteration = s.optString("transliteration", ""),
                            vocalNote = s.optString("vocalNote", ""),
                            transitionInstruction = s.optString("transitionInstruction", "")
                        )
                        val lineArr = s.optJSONArray("lines") ?: JSONArray()
                        val lines = buildList {
                            for (j in 0 until lineArr.length()) {
                                val l = lineArr.optJSONObject(j) ?: continue
                                add(
                                    LyricsLineEntity(
                                        id = l.optString("id"),
                                        documentId = documentId,
                                        sectionId = secId,
                                        sortOrder = l.optInt("sortOrder", j),
                                        text = l.optString("text", ""),
                                        translation = l.optString("translation", ""),
                                        transliteration = l.optString("transliteration", ""),
                                        chordsJson = l.optString("chordsJson", "[]")
                                    )
                                )
                            }
                        }
                        add(LyricsSectionWithLines(secEntity, lines))
                    }
                }
                val cueArr = root.optJSONArray("vocalCues") ?: JSONArray()
                val cues = buildList {
                    for (i in 0 until cueArr.length()) {
                        val c = cueArr.optJSONObject(i) ?: continue
                        add(
                            VocalCueEntity(
                                id = c.optString("id"),
                                documentId = documentId,
                                sectionId = c.optString("sectionId").takeIf { it.isNotBlank() && it != "null" },
                                lineId = c.optString("lineId").takeIf { it.isNotBlank() && it != "null" },
                                cueType = c.optString("cueType", "CUSTOM"),
                                label = c.optString("label", ""),
                                sortOrder = c.optInt("sortOrder", i)
                            )
                        )
                    }
                }
                sections to cues
            } catch (_: Throwable) {
                emptyList<LyricsSectionWithLines>() to emptyList()
            }
        }
    }
}
