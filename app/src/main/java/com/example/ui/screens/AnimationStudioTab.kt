package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.AnimationPresetRecord
import com.example.data.AnimationPresetType
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun AnimationStudioTab(
  savedPresets: List<AnimationPresetRecord>,
  isSyncing: Boolean,
  onSavePreset: (String, AnimationPresetType, Int, Float, Float, String) -> Unit,
  onDeletePreset: (String) -> Unit,
  onGenerateWithGemini: suspend (String) -> Result<String>,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var presetName by remember { mutableStateOf("Hero Bounce") }
  var selectedType by remember { mutableStateOf(AnimationPresetType.SPRING_BOUNCE) }
  var durationMs by remember { mutableFloatStateOf(650f) }
  var dampingRatio by remember { mutableFloatStateOf(0.55f) }
  var stiffness by remember { mutableFloatStateOf(380f) }
  var replayCounter by remember { mutableIntStateOf(0) }
  var aiPrompt by remember { mutableStateOf("") }
  var isGeneratingAi by remember { mutableStateOf(false) }
  var customCode by remember { mutableStateOf("") }

  val generatedCode =
    remember(selectedType, durationMs, dampingRatio, stiffness, customCode) {
      if (selectedType == AnimationPresetType.CUSTOM_AI && customCode.isNotBlank()) {
        customCode
      } else {
        buildPresetCode(selectedType, durationMs.roundToInt(), dampingRatio, stiffness)
      }
    }

  val progress = remember { Animatable(0f) }
  LaunchedEffect(replayCounter, selectedType, durationMs, dampingRatio, stiffness) {
    progress.snapTo(0f)
    when (selectedType) {
      AnimationPresetType.SPRING_BOUNCE,
      AnimationPresetType.CUSTOM_AI -> {
        progress.animateTo(
          targetValue = 1f,
          animationSpec =
            spring(
              dampingRatio = dampingRatio.coerceIn(0.2f, 1.5f),
              stiffness = stiffness.coerceIn(50f, 1500f),
            ),
        )
      }
      AnimationPresetType.SMOOTH_TWEEN,
      AnimationPresetType.SLIDE_REVEAL,
      AnimationPresetType.ROTATE_FLIP -> {
        progress.animateTo(
          targetValue = 1f,
          animationSpec =
            tween(
              durationMillis = durationMs.roundToInt().coerceIn(150, 4000),
              easing = FastOutSlowInEasing,
            ),
        )
      }
      AnimationPresetType.PULSE_GLOW -> {
        progress.snapTo(1f)
      }
    }
  }

  val infinite = rememberInfiniteTransition(label = "pulse_glow")
  val pulseScale by
    infinite.animateFloat(
      initialValue = 0.92f,
      targetValue = 1.12f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMs.roundToInt().coerceIn(250, 3000), easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse_scale",
    )

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text(
                text = "Live Motion Stage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = selectedType.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            OutlinedButton(
              onClick = { replayCounter++ },
              modifier = Modifier.testTag("anim_replay_button"),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "Replay animation")
              Spacer(Modifier.width(4.dp))
              Text("Replay")
            }
          }

          Spacer(Modifier.height(14.dp))

          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                  Brush.radialGradient(
                    colors =
                      listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.background,
                      )
                  )
                ),
          ) {
            val p = progress.value
            val previewModifier =
              when (selectedType) {
                AnimationPresetType.SPRING_BOUNCE,
                AnimationPresetType.CUSTOM_AI ->
                  Modifier.graphicsLayer {
                    val s = 0.55f + 0.45f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                  }
                AnimationPresetType.SMOOTH_TWEEN ->
                  Modifier.graphicsLayer {
                    alpha = 0.2f + 0.8f * p
                    scaleX = 0.78f + 0.22f * p
                    scaleY = 0.78f + 0.22f * p
                  }
                AnimationPresetType.PULSE_GLOW ->
                  Modifier.graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                  }
                AnimationPresetType.SLIDE_REVEAL ->
                  Modifier.offset { IntOffset(((1f - p) * -140f).roundToInt(), 0) }
                    .graphicsLayer { alpha = p.coerceIn(0.15f, 1f) }
                AnimationPresetType.ROTATE_FLIP ->
                  Modifier.graphicsLayer {
                    rotationY = (1f - p) * 180f
                    cameraDistance = 12f * density
                  }
              }

            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
              modifier = previewModifier.size(74.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.RocketLaunch,
                  contentDescription = "Animated preview icon",
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(34.dp),
                )
              }
            }
          }

          Spacer(Modifier.height(14.dp))

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AnimationPresetType.entries.forEach { preset ->
              FilterChip(
                selected = selectedType == preset,
                onClick = {
                  selectedType = preset
                  replayCounter++
                },
                label = { Text(preset.label) },
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          OutlinedTextField(
            value = presetName,
            onValueChange = { presetName = it },
            label = { Text("Preset Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(Modifier.height(10.dp))

          Text(
            text = "Duration: ${durationMs.roundToInt()} ms",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Slider(
            value = durationMs,
            onValueChange = { durationMs = it },
            valueRange = 150f..2500f,
          )

          if (
            selectedType == AnimationPresetType.SPRING_BOUNCE ||
              selectedType == AnimationPresetType.CUSTOM_AI
          ) {
            Text(
              text = "Damping Ratio: ${"%.2f".format(dampingRatio)}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
              value = dampingRatio,
              onValueChange = { dampingRatio = it },
              valueRange = 0.25f..1.2f,
            )
            Text(
              text = "Stiffness: ${stiffness.roundToInt()}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
              value = stiffness,
              onValueChange = { stiffness = it },
              valueRange = 80f..1200f,
            )
          }

          Spacer(Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              enabled = !isSyncing,
              onClick = {
                onSavePreset(
                  presetName.trim().ifBlank { selectedType.label },
                  selectedType,
                  durationMs.roundToInt(),
                  dampingRatio,
                  stiffness,
                  generatedCode,
                )
              },
              modifier = Modifier.weight(1f).testTag("save_anim_preset_button"),
            ) {
              Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (isSyncing) "Saving…" else "Save to Cloud")
            }
            OutlinedButton(
              onClick = {
                copyText(context, "Compose Animation", generatedCode)
                onNotify("Kotlin animation code copied!")
              },
              modifier = Modifier.testTag("copy_anim_code_button"),
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Copy")
            }
          }
        }
      }
    }

    item {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Generate Animation with Gemini AI",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          OutlinedTextField(
            value = aiPrompt,
            onValueChange = { aiPrompt = it },
            placeholder = { Text("e.g. Elastic splash card entrance with fade & lift") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
          Button(
            enabled = aiPrompt.isNotBlank() && !isGeneratingAi,
            onClick = {
              scope.launch {
                isGeneratingAi = true
                onGenerateWithGemini(aiPrompt)
                  .onSuccess { snippet ->
                    customCode = snippet
                    selectedType = AnimationPresetType.CUSTOM_AI
                    replayCounter++
                    onNotify("Gemini generated Compose animation code!")
                  }
                  .onFailure { ex ->
                    onNotify("Gemini error: ${ex.message?.take(120) ?: "failed"}")
                  }
                isGeneratingAi = false
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("gemini_anim_button"),
          ) {
            if (isGeneratingAi) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(if (isGeneratingAi) "Generating Code…" else "Generate Compose Code")
          }

          Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = generatedCode,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }

    if (savedPresets.isNotEmpty()) {
      item {
        Text(
          text = "Cloud Saved Presets (${savedPresets.size})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      items(savedPresets, key = { it.id }) { item ->
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier =
            Modifier.fillMaxWidth().clickable {
              presetName = item.name
              selectedType = AnimationPresetType.fromFirestore(item.presetType)
              durationMs = item.durationMs.toFloat()
              dampingRatio = item.dampingRatio.toFloat()
              stiffness = item.stiffness.toFloat()
              customCode = item.kotlinCode
              replayCounter++
            },
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${AnimationPresetType.fromFirestore(item.presetType).label} • ${item.durationMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = { onDeletePreset(item.id) }) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete preset",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

private fun buildPresetCode(
  type: AnimationPresetType,
  durationMs: Int,
  dampingRatio: Float,
  stiffness: Float,
): String =
  when (type) {
    AnimationPresetType.SPRING_BOUNCE,
    AnimationPresetType.CUSTOM_AI ->
      """
      val spec = spring<Float>(
          dampingRatio = ${"%.2f".format(dampingRatio)}f,
          stiffness = ${stiffness.roundToInt()}f
      )
      """.trimIndent()
    AnimationPresetType.SMOOTH_TWEEN ->
      """
      val spec = tween<Float>(
          durationMillis = $durationMs,
          easing = FastOutSlowInEasing
      )
      """.trimIndent()
    AnimationPresetType.PULSE_GLOW ->
      """
      val pulse = rememberInfiniteTransition().animateFloat(
          initialValue = 0.92f,
          targetValue = 1.12f,
          animationSpec = infiniteRepeatable(
              animation = tween($durationMs, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse
          )
      )
      """.trimIndent()
    AnimationPresetType.SLIDE_REVEAL ->
      """
      AnimatedVisibility(
          visible = visible,
          enter = slideInHorizontally(tween($durationMs)) + fadeIn(tween($durationMs))
      ) { /* Content */ }
      """.trimIndent()
    AnimationPresetType.ROTATE_FLIP ->
      """
      val angle by animateFloatAsState(
          targetValue = if (flipped) 180f else 0f,
          animationSpec = tween($durationMs, easing = FastOutSlowInEasing)
      )
      Box(Modifier.graphicsLayer { rotationY = angle; cameraDistance = 12f * density })
      """.trimIndent()
  }

private fun copyText(context: Context, label: String, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
