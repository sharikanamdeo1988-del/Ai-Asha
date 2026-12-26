package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.ExportRecord
import com.example.model.VideoProject
import com.example.model.VideoScene
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun projectsRef(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun scenesRef(uid: String, projectId: String) =
        projectsRef(uid).document(projectId).collection("scenes")

    private fun exportsRef(uid: String) =
        db.collection("users").document(uid).collection("exports")

    fun observeProjects(uid: String): Flow<List<VideoProject>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid/projects"
        emitAll(
            projectsRef(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(uid: String, projectId: String): Flow<List<VideoScene>> = flow {
        require(uid.isNotBlank() && projectId.isNotBlank()) { "IDs must not be blank" }
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            scenesRef(uid, projectId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExports(uid: String): Flow<List<ExportRecord>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid/exports"
        emitAll(
            exportsRef(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExportRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: VideoProject): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val docRef = projectsRef(uid).document()
            docPath = docRef.path
            val safeTitle = project.title.trim().ifBlank { "Untitled Project" }.take(120)
            val safePrompt = project.prompt.trim().ifBlank { "Cinematic 3D story" }.take(2000)
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("title", safeTitle)
                put("prompt", safePrompt)
                put("status", project.status)
                put("aspectRatio", project.aspectRatio)
                put("resolution", project.resolution)
                put("colorGradePreset", project.colorGradePreset)
                put("colorContrast", project.colorContrast.coerceIn(0.5, 2.0))
                put("colorSaturation", project.colorSaturation.coerceIn(0.0, 2.0))
                put("colorWarmth", project.colorWarmth.coerceIn(-1.0, 1.0))
                put("colorExposure", project.colorExposure.coerceIn(-1.0, 1.0))
                put("transitionStyle", project.transitionStyle)
                put("subtitleStyle", project.subtitleStyle)
                put("musicMood", project.musicMood)
                put("musicBpm", project.musicBpm.coerceIn(60L, 180L))
                put("voiceStyle", project.voiceStyle)
                put("narrationScript", project.narrationScript.take(4000))
                put("directorNotes", project.directorNotes.take(2000))
                put("totalDurationSec", project.totalDurationSec.coerceIn(1L, 300L))
                put("scenesCount", project.scenesCount.coerceIn(0L, 30L))
                project.thumbnailUri?.take(500)?.let { put("thumbnailUri", it) }
                project.lastExportUri?.take(500)?.let { put("lastExportUri", it) }
                project.voiceAudioPath?.take(500)?.let { put("voiceAudioPath", it) }
                project.musicAudioPath?.take(500)?.let { put("musicAudioPath", it) }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectFields(
        projectId: String,
        fields: Map<String, Any?>,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = projectsRef(uid).document(projectId)
            docPath = docRef.path
            val sanitized = buildMap<String, Any> {
                fields.forEach { (k, v) ->
                    if (v != null && k != "id" && k != "userId" && k != "createdAt") {
                        put(k, v)
                    }
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val existingScenes = scenesRef(uid, projectId).get().await()
            val batch = db.batch()
            existingScenes.documents.forEach { batch.delete(it.reference) }
            val docRef = projectsRef(uid).document(projectId)
            docPath = docRef.path
            batch.delete(docRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceScenes(
        projectId: String,
        scenes: List<VideoScene>,
    ): Result<List<String>> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val col = scenesRef(uid, projectId)
            val existing = col.get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            val newIds = mutableListOf<String>()
            scenes.take(30).forEachIndexed { idx, scene ->
                val ref = col.document()
                newIds += ref.id
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("projectId", projectId)
                    put("orderIndex", idx.toLong())
                    put("title", scene.title.trim().ifBlank { "Shot ${idx + 1}" }.take(120))
                    put("visualPrompt", scene.visualPrompt.trim().ifBlank { "Cinematic 3D frame" }.take(1500))
                    put("narrationLine", scene.narrationLine.take(1000))
                    put("subtitleText", scene.subtitleText.take(400))
                    put("cameraMotion", scene.cameraMotion)
                    put("transitionOut", scene.transitionOut)
                    put("durationMs", scene.durationMs.coerceIn(500L, 30000L))
                    put("colorAccentHex", scene.colorAccentHex.take(12).ifBlank { "#22D3EE" })
                    put("beatSyncEmphasis", scene.beatSyncEmphasis.coerceIn(0.0, 1.0))
                    scene.localImageUri?.take(500)?.let { put("localImageUri", it) }
                    put("aiEnhanced", scene.aiEnhanced)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(newIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSceneFields(
        projectId: String,
        sceneId: String,
        fields: Map<String, Any?>,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val docRef = scenesRef(uid, projectId).document(sceneId)
            docPath = docRef.path
            val sanitized = buildMap<String, Any> {
                fields.forEach { (k, v) ->
                    if (v != null && k != "id" && k != "userId" && k != "projectId" && k != "createdAt") {
                        put(k, v)
                    }
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordExport(export: ExportRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exports"
        return try {
            val uid = requireUserId()
            val docRef = exportsRef(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to export.projectId.take(128),
                "projectTitle" to export.projectTitle.trim().ifBlank { "Untitled Export" }.take(120),
                "resolution" to export.resolution,
                "width" to export.width.coerceIn(360L, 4096L),
                "height" to export.height.coerceIn(360L, 4096L),
                "fps" to export.fps.coerceIn(24L, 60L),
                "durationSec" to export.durationSec.coerceIn(1L, 300L),
                "fileSizeBytes" to export.fileSizeBytes.coerceIn(0L, 2_000_000_000L),
                "outputUri" to export.outputUri.take(500),
                "codec" to export.codec.take(64).ifBlank { "video/avc" },
                "hasNarration" to export.hasNarration,
                "hasBeatAudio" to export.hasBeatAudio,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExport(exportId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exports/$exportId"
        return try {
            val uid = requireUserId()
            val docRef = exportsRef(uid).document(exportId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
