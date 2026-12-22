package com.example.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth: FirebaseAuth?
        get() = runCatching { Firebase.auth }.getOrNull()

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Sync.")
    }

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeTracks(userId: String): Flow<List<CloudTrack>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/tracks"
        emitAll(
            db.collection("users").document(userId).collection("tracks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePlaylists(userId: String): Flow<List<CloudPlaylist>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/playlists"
        emitAll(
            db.collection("users").document(userId).collection("playlists")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudPlaylist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeBookmarks(userId: String): Flow<List<CloudBookmark>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/bookmarks"
        emitAll(
            db.collection("users").document(userId).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudBookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(profile: CloudUserProfile): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeFirestoreId(uid)
            val ref = db.collection("users").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(profile.toUpdateMap()).await()
            } else {
                ref.set(profile.toCreateMap(safeId)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertTrack(trackId: String, track: CloudTrack): Result<Unit> {
        val safeId = sanitizeFirestoreId(trackId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/tracks/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("tracks").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(track.toUpdateMap()).await()
            } else {
                ref.set(track.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertPlaylist(playlistId: String, playlist: CloudPlaylist): Result<Unit> {
        val safeId = sanitizeFirestoreId(playlistId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/playlists/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("playlists").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(playlist.toUpdateMap()).await()
            } else {
                ref.set(playlist.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertBookmark(bookmarkId: String, bookmark: CloudBookmark): Result<Unit> {
        val safeId = sanitizeFirestoreId(bookmarkId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bookmarks/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("bookmarks").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(bookmark.toUpdateMap()).await()
            } else {
                ref.set(bookmark.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTrack(trackId: String): Result<Unit> {
        val safeId = sanitizeFirestoreId(trackId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/tracks/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("tracks").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> {
        val safeId = sanitizeFirestoreId(playlistId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/playlists/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("playlists").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun listCovers(userId: String): Result<List<CloudCoverThumbnail>> {
        val path = "users/$userId/covers"
        return try {
            requireUserId()
            val snap = db.collection("users").document(userId).collection("covers").get().await()
            val items = snap.toObjects(
                CloudCoverThumbnail::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCover(trackSyncId: String, cover: CloudCoverThumbnail): Result<Unit> {
        val safeId = sanitizeFirestoreId(trackSyncId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/covers/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("covers").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(cover.toUpdateMap()).await()
            } else {
                ref.set(cover.copy(trackSyncId = safeId).toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCover(trackSyncId: String): Result<Unit> {
        val safeId = sanitizeFirestoreId(trackSyncId)
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/covers/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("covers").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth?.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
