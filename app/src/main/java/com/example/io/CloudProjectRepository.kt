package com.example.io

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import android.util.Base64

@Keep
@IgnoreExtraProperties
data class CloudProjectRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val projectName: String = "",
  val objectCount: Int = 0,
  val totalFaces: Int = 0,
  val sceneJson: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  companion object {
    const val MAX_SCENE_BYTES = 880_000
  }
}

/**
 * Firestore repository syncing full IN3D Studio projects to `/users/{userId}/projects/{projectId}`
 * on the provisioned named database.
 */
object CloudProjectRepository {

  private fun getDb(context: Context): FirebaseFirestore {
    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      FirebaseApp.initializeApp(appCtx)
    }
    val dbId = runCatching {
      appCtx.getString(R.string.firestore_database_id).trim()
    }.getOrNull()?.takeIf { it.isNotEmpty() }
      ?: throw IllegalStateException("Firestore database ID is not configured in firebase_applet_config.xml")
    return FirebaseFirestore.getInstance(dbId)
  }

  fun projectDocumentId(projectName: String): String =
    ProjectRepository.getProjectSlug(projectName)
      .take(96)
      .ifBlank { "untitled_scene" }

  fun encodeScenePayloadForCloud(rawJson: String): Result<String> {
    val rawBytes = rawJson.toByteArray(Charsets.UTF_8)
    if (rawBytes.size <= CloudProjectRecord.MAX_SCENE_BYTES) {
      return Result.success(rawJson)
    }
    val baos = ByteArrayOutputStream()
    GZIPOutputStream(baos).use { it.write(rawBytes) }
    val compressed = "GZ1:" + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    val compressedBytes = compressed.toByteArray(Charsets.UTF_8)
    return if (compressedBytes.size <= CloudProjectRecord.MAX_SCENE_BYTES) {
      Result.success(compressed)
    } else {
      Result.failure(
        IllegalArgumentException(
          "Scene payload (${compressedBytes.size / 1024}KB compressed) exceeds the 880KB cloud document limit. Simplify dense meshes or save locally."
        )
      )
    }
  }

  fun decodeScenePayloadFromCloud(payload: String): String {
    if (!payload.startsWith("GZ1:")) return payload
    val rawBytes = Base64.decode(payload.removePrefix("GZ1:"), Base64.NO_WRAP)
    return GZIPInputStream(ByteArrayInputStream(rawBytes)).bufferedReader(Charsets.UTF_8).use {
      it.readText()
    }
  }

  fun observeUserProjects(context: Context, uid: String): Flow<List<CloudProjectRecord>> = callbackFlow {
    val path = "users/$uid/projects"
    val db = try {
      getDb(context)
    } catch (t: Throwable) {
      close(t)
      return@callbackFlow
    }
    val registration = db.collection("users")
      .document(uid)
      .collection("projects")
      .orderBy("updatedAt", Query.Direction.DESCENDING)
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          handleFirestoreError(error, OperationType.LIST, path)
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list = snapshot?.documents?.mapNotNull { doc ->
          doc.toObject(
            CloudProjectRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
        }.orEmpty()
        trySend(list)
      }
    awaitClose { registration.remove() }
  }

  suspend fun saveCloudProject(
    context: Context,
    uid: String,
    projectName: String,
    objectCount: Int,
    totalFaces: Int,
    rawSceneJson: String
  ): Result<CloudProjectRecord> = withContext(Dispatchers.IO) {
    val cleanName = projectName.trim().ifBlank { "New Project" }.take(120)
    val docId = projectDocumentId(cleanName)
    val path = "users/$uid/projects/$docId"
    try {
      val payload = encodeScenePayloadForCloud(rawSceneJson).getOrElse { return@withContext Result.failure(it) }
      val db = getDb(context)
      val ref = db.collection("users").document(uid).collection("projects").document(docId)
      val existing = ref.get().await()
      if (existing.exists()) {
        ref.update(
          mapOf(
            "projectName" to cleanName,
            "objectCount" to objectCount.coerceAtLeast(0),
            "totalFaces" to totalFaces.coerceAtLeast(0),
            "sceneJson" to payload,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "id" to docId,
            "userId" to uid,
            "projectName" to cleanName,
            "objectCount" to objectCount.coerceAtLeast(0),
            "totalFaces" to totalFaces.coerceAtLeast(0),
            "sceneJson" to payload,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      val snap = ref.get().await()
      val record = snap.toObject(
        CloudProjectRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
      ) ?: CloudProjectRecord(
        id = docId,
        userId = uid,
        projectName = cleanName,
        objectCount = objectCount.coerceAtLeast(0),
        totalFaces = totalFaces.coerceAtLeast(0),
        sceneJson = payload
      )
      Result.success(record)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(Exception("Cloud save permission/network error: ${e.localizedMessage ?: e.code.name}"))
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  suspend fun deleteCloudProject(
    context: Context,
    uid: String,
    projectId: String
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val path = "users/$uid/projects/$projectId"
    try {
      val db = getDb(context)
      db.collection("users")
        .document(uid)
        .collection("projects")
        .document(projectId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(Exception("Cloud delete failed: ${e.localizedMessage ?: e.code.name}"))
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }
}
