package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CloudProjectRecord(
  @DocumentId val id: String = "",
  val displayName: String = "",
  val appName: String = "",
  val packageId: String = "",
  val projectTypeLabel: String = "",
  val readinessScore: Long = 0L,
  val fileCount: Long = 0L,
  val folderCount: Long = 0L,
  val totalSizeBytes: Long = 0L,
  val lastAction: String = "Synced",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
)

enum class AnimationPresetType(val label: String, val firestoreValue: String) {
  SPRING_BOUNCE("Spring Bounce", "SPRING_BOUNCE"),
  SMOOTH_TWEEN("Smooth Tween", "SMOOTH_TWEEN"),
  PULSE_GLOW("Pulse Glow", "PULSE_GLOW"),
  SLIDE_REVEAL("Slide Reveal", "SLIDE_REVEAL"),
  ROTATE_FLIP("Rotate Flip", "ROTATE_FLIP"),
  CUSTOM_AI("AI Custom", "CUSTOM_AI");

  companion object {
    fun fromFirestore(value: String): AnimationPresetType =
      entries.firstOrNull { it.firestoreValue == value } ?: SPRING_BOUNCE
  }
}

@Keep
@IgnoreExtraProperties
data class AnimationPresetRecord(
  @DocumentId val id: String = "",
  val name: String = "",
  val presetType: String = AnimationPresetType.SPRING_BOUNCE.firestoreValue,
  val durationMs: Long = 600L,
  val dampingRatio: Double = 0.55,
  val stiffness: Double = 380.0,
  val kotlinCode: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
)
