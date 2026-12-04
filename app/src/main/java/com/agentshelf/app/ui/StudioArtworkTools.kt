package com.agentshelf.app.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

private sealed interface ArtworkUiState {
    data object Idle : ArtworkUiState
    data object Generating : ArtworkUiState
    data class Error(val message: String) : ArtworkUiState
}

@Composable
fun StudioArtworkTools(
    appId: String,
    controlId: String,
    sourceId: String,
    description: String,
) {
    val context = LocalContext.current
    val cache = remember(context, appId, controlId) { StudioArtworkCache(context, appId, controlId) }
    val generator = remember { StudioArtworkGenerator() }
    val scope = rememberCoroutineScope()
    var cached by remember(cache, sourceId, description) {
        mutableStateOf(cache.read(sourceId, description))
    }
    var showArtwork by remember(cache, sourceId, description) {
        mutableStateOf(cached != null && cache.isVisible(sourceId, description))
    }
    var uiState by remember(cache, sourceId, description) { mutableStateOf<ArtworkUiState>(ArtworkUiState.Idle) }
    var generationJob by remember(cache, sourceId, description) { mutableStateOf<Job?>(null) }
    val modelName = selectedStudioModel(context)

    fun cancelGeneration() {
        generator.cancel()
        generationJob?.cancel()
        generationJob = null
        uiState = ArtworkUiState.Idle
    }

    fun generateArtwork() {
        if (generationJob?.isActive == true) return
        uiState = ArtworkUiState.Generating
        generationJob = scope.launch {
            try {
                val generated = withContext(Dispatchers.IO) {
                    generator.generate(
                        modelName = selectedStudioModel(context),
                        sourceId = sourceId,
                        description = description,
                    )
                }
                cache.write(sourceId, description, generated)
                cached = CachedStudioArtwork(generated.raw, generated.scene)
                showArtwork = true
                uiState = ArtworkUiState.Idle
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (!isActive) return@launch
                uiState = ArtworkUiState.Error(
                    error.message ?: "The local model could not create an illustration. Retry.",
                )
            } finally {
                generationJob = null
            }
        }
    }

    DisposableEffect(generator) {
        onDispose {
            generator.cancel()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Artwork", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Local vector illustration",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (cached != null && !showArtwork) {
                TextButton(onClick = {
                    cache.setVisible(sourceId, description, true)
                    showArtwork = true
                }) {
                    Text("Show illustration")
                }
            }
        }

        val artwork = cached
        if (showArtwork && artwork != null) {
            StudioPoster(
                scene = artwork.scene,
                description = description,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Saved on this device",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    cache.setVisible(sourceId, description, false)
                    showArtwork = false
                }) {
                    Text("Restore original")
                }
                TextButton(
                    onClick = { generateArtwork() },
                    enabled = uiState != ArtworkUiState.Generating,
                ) {
                    Text("Regenerate")
                }
            }
        } else {
            StudioImage(
                sourceId = sourceId,
                description = description,
                modifier = Modifier.fillMaxWidth().aspectRatio(1.8f).clip(MaterialTheme.shapes.large),
            )
            Button(
                onClick = { generateArtwork() },
                enabled = uiState != ArtworkUiState.Generating,
            ) {
                Text(if (cached == null) "Generate illustration" else "Generate another")
            }
        }

        when (val state = uiState) {
            ArtworkUiState.Idle -> Unit
            ArtworkUiState.Generating -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (modelName.isBlank()) "Drawing with the local model…" else "Drawing with $modelName…",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { cancelGeneration() }) {
                        Text("Cancel")
                    }
                }
            }

            is ArtworkUiState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(state.message, style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { generateArtwork() }) { Text("Retry") }
                            TextButton(onClick = { uiState = ArtworkUiState.Idle }) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        Text(
            "Only this image’s source and description are sent to your local Ollama service. Notes stay on this device.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StudioPoster(
    scene: PosterScene,
    description: String,
    modifier: Modifier = Modifier,
) {
    val title = description.trim().ifBlank { "Local illustration" }.take(96)
    Box(
        modifier = modifier
            .aspectRatio(1.45f)
            .clip(RoundedCornerShape(14.dp))
            .background(posterColor(scene.background)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = posterColor(scene.background))
            val shortest = min(size.width, size.height)
            scene.shapes.forEach { shape ->
                when (shape) {
                    is PosterShape.Rectangle -> drawRoundRect(
                        color = posterColor(shape.color, shape.opacity),
                        topLeft = Offset(shape.x * size.width, shape.y * size.height),
                        size = Size(shape.width * size.width, shape.height * size.height),
                        cornerRadius = CornerRadius(shape.radius * shortest),
                    )

                    is PosterShape.Circle -> drawCircle(
                        color = posterColor(shape.color, shape.opacity),
                        radius = shape.radius * shortest,
                        center = Offset(shape.centerX * size.width, shape.centerY * size.height),
                    )

                    is PosterShape.Polygon -> drawPath(
                        path = shape.points.toClosedPath(size),
                        color = posterColor(shape.color, shape.opacity),
                    )

                    is PosterShape.Stroke -> drawPath(
                        path = shape.points.toOpenPath(size),
                        color = posterColor(shape.color, shape.opacity),
                        style = Stroke(
                            width = shape.width * shortest,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                    startY = size.height * 0.4f,
                    endY = size.height,
                ),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                "LOCAL ILLUSTRATION",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun posterColor(hex: String, opacity: Float = 1f): Color {
    return Color(AndroidColor.parseColor(hex)).copy(alpha = opacity.coerceIn(0f, 1f))
}

private fun List<PosterPoint>.toClosedPath(size: Size): Path {
    val path = Path()
    if (isEmpty()) return path
    path.moveTo(first().x * size.width, first().y * size.height)
    drop(1).forEach { path.lineTo(it.x * size.width, it.y * size.height) }
    path.close()
    return path
}

private fun List<PosterPoint>.toOpenPath(size: Size): Path {
    val path = Path()
    if (isEmpty()) return path
    path.moveTo(first().x * size.width, first().y * size.height)
    drop(1).forEach { path.lineTo(it.x * size.width, it.y * size.height) }
    return path
}
