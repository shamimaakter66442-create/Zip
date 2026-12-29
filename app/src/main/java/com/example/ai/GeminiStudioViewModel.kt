package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AnalyzedProject
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class AiMessage(
  val id: String,
  val isUser: Boolean,
  val text: String,
  val modelUsed: String? = null,
  val isError: Boolean = false,
)

data class GeminiUiState(
  val messages: List<AiMessage> = emptyList(),
  val isGenerating: Boolean = false,
  val activeModelLabel: String = "gemini-4-hydrogen",
  val lastError: String? = null,
)

class GeminiStudioViewModel : ViewModel() {

  private val systemInstruction: Content = content {
    text(
      """
      You are the built-in Android & Jetpack Compose build specialist inside Zip2Apk Studio.
      Help users:
      1. Diagnose Android Gradle, Kotlin, Compose, Manifest, and APK signing issues.
      2. Configure Google Play-compliant permissions, Firebase Firestore, Auth, and App Check.
      3. Write clean Jetpack Compose animation specs (spring, tween, infiniteTransition, AnimatedVisibility).
      Keep answers concise, practical, and directly usable in Android projects.
      Respond in the same language the user writes in (English, Bangla, or Banglish).
      """.trimIndent()
    )
  }

  private val primaryModel: GenerativeModel by lazy {
    Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig =
        generationConfig {
          temperature = 0.6f
          maxOutputTokens = 2048
          thinkingConfig =
            ThinkingConfig.Builder()
              .setThinkingLevel(ThinkingLevel.LOW)
              .build()
        },
      systemInstruction = systemInstruction,
    )
  }

  private val fallbackModel: GenerativeModel by lazy {
    Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig =
        generationConfig {
          temperature = 0.6f
          maxOutputTokens = 2048
          thinkingConfig =
            ThinkingConfig.Builder()
              .setThinkingLevel(ThinkingLevel.MINIMAL)
              .build()
        },
      systemInstruction = systemInstruction,
    )
  }

  private val _uiState = MutableStateFlow(GeminiUiState())
  val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()

  private var messageSeq = 0L

  fun sendPrompt(prompt: String, activeProject: AnalyzedProject? = null) {
    val clean = prompt.trim()
    if (clean.isEmpty() || _uiState.value.isGenerating) return

    val contextHeader =
      activeProject?.let { p ->
        val checksSummary =
          p.checks.take(6).joinToString("; ") { "${it.title}=${it.severity.name}" }
        """
        [Active ZIP Context]
        Name: ${p.displayName}
        Type: ${p.projectType.displayLabel}
        Package: ${p.metadata.packageId.ifBlank { "not detected" }}
        AppName: ${p.metadata.appName.ifBlank { "not detected" }}
        Files: ${p.fileCount}, Readiness: ${p.readinessScore}/100
        Checks: $checksSummary
        
        """.trimIndent()
      }.orEmpty()

    val fullPrompt = if (contextHeader.isNotEmpty()) "$contextHeader\nUser question: $clean" else clean
    val userId = "u_${++messageSeq}"
    val aiId = "a_${++messageSeq}"

    _uiState.update { state ->
      state.copy(
        messages =
          state.messages +
            AiMessage(id = userId, isUser = true, text = clean) +
            AiMessage(id = aiId, isUser = false, text = "", modelUsed = PRIMARY_MODEL),
        isGenerating = true,
        lastError = null,
      )
    }

    viewModelScope.launch {
      try {
        streamWithFallback(aiId, fullPrompt)
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        Log.e(TAG, "Gemini request failed on both primary and fallback models", e)
        val message =
          e.message?.take(280)
            ?: "Unable to reach Gemini right now. Check internet connection and App Check setup."
        _uiState.update { state ->
          state.copy(
            messages =
              state.messages.map { m ->
                if (m.id == aiId) {
                  m.copy(
                    text = "Error: $message",
                    isError = true,
                  )
                } else {
                  m
                }
              },
            isGenerating = false,
            lastError = message,
          )
        }
      }
    }
  }

  private suspend fun streamWithFallback(aiId: String, fullPrompt: String) {
    try {
      runStream(primaryModel, PRIMARY_MODEL, PRIMARY_TIMEOUT_MS, aiId, fullPrompt)
    } catch (ce: CancellationException) {
      throw ce
    } catch (primaryError: Exception) {
      Log.w(TAG, "Primary model $PRIMARY_MODEL failed, retrying with $FALLBACK_MODEL", primaryError)
      updateAiMessage(aiId, "", FALLBACK_MODEL)
      runStream(fallbackModel, FALLBACK_MODEL, FALLBACK_TIMEOUT_MS, aiId, fullPrompt)
    }
  }

  private suspend fun runStream(
    model: GenerativeModel,
    modelName: String,
    timeoutMs: Long,
    aiId: String,
    prompt: String,
  ) {
    val buffer = StringBuilder()
    var firstChunkReceived = false
    withTimeout(timeoutMs) {
      model
        .generateContentStream(content { text(prompt) })
        .onEach { chunk: GenerateContentResponse ->
          val part = chunk.text.orEmpty()
          if (part.isNotEmpty()) {
            firstChunkReceived = true
            buffer.append(part)
            updateAiMessage(aiId, buffer.toString(), modelName)
          }
        }
        .collect {}
    }
    if (!firstChunkReceived) {
      throw IllegalStateException("Gemini returned an empty response.")
    }
    _uiState.update { it.copy(isGenerating = false, activeModelLabel = modelName) }
  }

  private fun updateAiMessage(id: String, text: String, modelName: String) {
    _uiState.update { state ->
      state.copy(
        activeModelLabel = modelName,
        messages =
          state.messages.map { msg ->
            if (msg.id == id) msg.copy(text = text, modelUsed = modelName, isError = false)
            else msg
          },
      )
    }
  }

  /**
   * Generates a ready-to-paste Jetpack Compose AnimationSpec snippet via Gemini.
   */
  suspend fun generateAnimationSnippet(description: String): Result<String> {
    val prompt =
      """
      Generate a short, clean Jetpack Compose Kotlin animation snippet for: "$description".
      Include only the Kotlin code block (no extra prose), using standard Compose APIs like spring(), tween(), rememberInfiniteTransition(), or graphicsLayer.
      """.trimIndent()
    return try {
      val text =
        try {
          withTimeout(PRIMARY_TIMEOUT_MS) {
            primaryModel.generateContent(prompt).text.orEmpty()
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          Log.w(TAG, "Animation snippet primary failed, trying fallback", e)
          withTimeout(FALLBACK_TIMEOUT_MS) {
            fallbackModel.generateContent(prompt).text.orEmpty()
          }
        }
      val cleaned = text.replace("```kotlin", "").replace("```", "").trim()
      if (cleaned.isBlank()) Result.failure(IllegalStateException("Empty snippet from Gemini."))
      else Result.success(cleaned)
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun clearConversation() {
    _uiState.update { GeminiUiState(activeModelLabel = it.activeModelLabel) }
  }

  companion object {
    private const val TAG = "GeminiStudioVM"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
  }
}
