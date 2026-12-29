package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AnalyzedProject
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(context: Context) {

  private val db: FirebaseFirestore =
    FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

  private fun requireUserId(): String =
    Firebase.auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google to access cloud storage.")

  private fun projectsCol(uid: String) =
    db.collection("users").document(uid).collection("projects")

  private fun animationsCol(uid: String) =
    db.collection("users").document(uid).collection("animations")

  fun observeProjects(uid: String): Flow<List<CloudProjectRecord>> {
    val path = "users/$uid/projects"
    return projectsCol(uid)
      .orderBy("updatedAt", Query.Direction.DESCENDING)
      .limit(50)
      .snapshots()
      .map { snapshot ->
        snapshot.documents.mapNotNull { doc ->
          doc.toCloudProject()
        }
      }
      .catch { error ->
        Log.e("CloudRepo", "Error listening to $path", error)
        emit(emptyList())
      }
  }

  fun observeAnimations(uid: String): Flow<List<AnimationPresetRecord>> {
    val path = "users/$uid/animations"
    return animationsCol(uid)
      .orderBy("updatedAt", Query.Direction.DESCENDING)
      .limit(50)
      .snapshots()
      .map { snapshot ->
        snapshot.documents.mapNotNull { doc ->
          doc.toAnimationPreset()
        }
      }
      .catch { error ->
        Log.e("CloudRepo", "Error listening to $path", error)
        emit(emptyList())
      }
  }

  suspend fun syncProject(
    project: AnalyzedProject,
    lastAction: String = "Synced to Cloud",
  ): Result<Unit> = runCatching {
    val uid = requireUserId()
    val safeName = project.displayName.trim().ifBlank { "project.zip" }.take(200)
    val docId =
      safeName
        .lowercase()
        .replace(Regex("[^a-z0-9_-]+"), "-")
        .trim('-')
        .take(64)
        .ifBlank { "project" }
    val path = "users/$uid/projects/$docId"
    try {
      val docRef = projectsCol(uid).document(docId)
      val existing = docRef.get().await()
      val basePayload =
        mapOf<String, Any>(
          "displayName" to safeName,
          "appName" to project.metadata.appName.take(100),
          "packageId" to project.metadata.packageId.take(160),
          "projectTypeLabel" to project.projectType.displayLabel.take(60).ifBlank { "ZIP Archive" },
          "readinessScore" to project.readinessScore.coerceIn(0, 100),
          "fileCount" to project.fileCount.coerceIn(0, 500_000),
          "folderCount" to project.folderCount.coerceIn(0, 100_000),
          "totalSizeBytes" to project.totalUncompressedBytes.coerceAtLeast(0L),
          "lastAction" to lastAction.trim().take(120).ifBlank { "Synced" },
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      if (existing.exists()) {
        docRef.update(basePayload).await()
      } else {
        docRef
          .set(basePayload + ("createdAt" to FieldValue.serverTimestamp()))
          .await()
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
    }
  }

  suspend fun deleteCloudProject(projectId: String): Result<Unit> = runCatching {
    val uid = requireUserId()
    val path = "users/$uid/projects/$projectId"
    try {
      projectsCol(uid).document(projectId).delete().await()
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
    }
  }

  suspend fun saveAnimationPreset(
    name: String,
    presetType: AnimationPresetType,
    durationMs: Int,
    dampingRatio: Float,
    stiffness: Float,
    kotlinCode: String,
  ): Result<Unit> = runCatching {
    val uid = requireUserId()
    val docRef = animationsCol(uid).document()
    val path = "users/$uid/animations/${docRef.id}"
    try {
      val payload =
        mapOf<String, Any>(
          "name" to name.trim().ifBlank { "Custom Preset" }.take(80),
          "presetType" to presetType.firestoreValue,
          "durationMs" to durationMs.coerceIn(100, 5000),
          "dampingRatio" to dampingRatio.toDouble().coerceIn(0.1, 2.0),
          "stiffness" to stiffness.toDouble().coerceIn(20.0, 2000.0),
          "kotlinCode" to kotlinCode.take(8000),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
    }
  }

  suspend fun deleteAnimationPreset(presetId: String): Result<Unit> = runCatching {
    val uid = requireUserId()
    val path = "users/$uid/animations/$presetId"
    try {
      animationsCol(uid).document(presetId).delete().await()
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
    }
  }

  private fun DocumentSnapshot.toCloudProject(): CloudProjectRecord? {
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    return CloudProjectRecord(
      id = id,
      displayName = data["displayName"] as? String ?: return null,
      appName = data["appName"] as? String ?: "",
      packageId = data["packageId"] as? String ?: "",
      projectTypeLabel = data["projectTypeLabel"] as? String ?: "Archive",
      readinessScore = (data["readinessScore"] as? Number)?.toLong() ?: 0L,
      fileCount = (data["fileCount"] as? Number)?.toLong() ?: 0L,
      folderCount = (data["folderCount"] as? Number)?.toLong() ?: 0L,
      totalSizeBytes = (data["totalSizeBytes"] as? Number)?.toLong() ?: 0L,
      lastAction = data["lastAction"] as? String ?: "Synced",
      createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
      updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
    )
  }

  private fun DocumentSnapshot.toAnimationPreset(): AnimationPresetRecord? {
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    return AnimationPresetRecord(
      id = id,
      name = data["name"] as? String ?: return null,
      presetType = data["presetType"] as? String ?: AnimationPresetType.SPRING_BOUNCE.firestoreValue,
      durationMs = (data["durationMs"] as? Number)?.toLong() ?: 600L,
      dampingRatio = (data["dampingRatio"] as? Number)?.toDouble() ?: 0.55,
      stiffness = (data["stiffness"] as? Number)?.toDouble() ?: 380.0,
      kotlinCode = data["kotlinCode"] as? String ?: "",
      createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
      updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
    )
  }
}
