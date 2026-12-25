package app.privatepdf.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.SignatureMark
import app.privatepdf.data.model.SignaturePoint
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.decodeImage
import kotlinx.coroutines.CancellationException

enum class PageEditMode {
    SIGNATURE,
    REDACTION,
}

@Composable
fun EditablePageCanvas(
    pageBytes: ByteArray?,
    pageIndex: Int,
    mode: PageEditMode,
    signatures: List<SignatureMark>,
    redactions: List<RedactionBox>,
    onAddSignature: (SignatureMark) -> Unit,
    onAddRedaction: (RedactionBox) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(pageBytes) { pageBytes?.let { decodeImage(it) } }
    if (bitmap == null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .size(320.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    var currentStroke by remember { mutableStateOf<List<SignaturePoint>>(emptyList()) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }
    val currentSignatureCallback by rememberUpdatedState(onAddSignature)
    val currentRedactionCallback by rememberUpdatedState(onAddRedaction)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
            .background(Color.Black),
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "Page ${pageIndex + 1}",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(mode, pageIndex) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragStart = offset
                            dragCurrent = offset
                            currentStroke = listOf(offset.normalized(size))
                        },
                        onDrag = { change, _ ->
                            val position = change.position
                            dragCurrent = position
                            if (mode == PageEditMode.SIGNATURE) {
                                currentStroke = currentStroke + position.normalized(size)
                            }
                            change.consume()
                        },
                        onDragEnd = {
                            val start = dragStart
                            val end = dragCurrent
                            if (mode == PageEditMode.SIGNATURE && currentStroke.size >= 2) {
                                currentSignatureCallback(SignatureMark(pageIndex, listOf(currentStroke)))
                            } else if (mode == PageEditMode.REDACTION && start != null && end != null) {
                                val left = (minOf(start.x, end.x) / size.width).coerceIn(0f, 1f)
                                val top = (minOf(start.y, end.y) / size.height).coerceIn(0f, 1f)
                                val right = (maxOf(start.x, end.x) / size.width).coerceIn(0f, 1f)
                                val bottom = (maxOf(start.y, end.y) / size.height).coerceIn(0f, 1f)
                                if (right - left > 0.005f && bottom - top > 0.005f) {
                                    currentRedactionCallback(
                                        RedactionBox(
                                            pageIndex = pageIndex,
                                            x = left,
                                            y = top,
                                            width = right - left,
                                            height = bottom - top,
                                        ),
                                    )
                                }
                            }
                            currentStroke = emptyList()
                            dragStart = null
                            dragCurrent = null
                        },
                        onDragCancel = {
                            currentStroke = emptyList()
                            dragStart = null
                            dragCurrent = null
                        },
                    )
                },
        ) {
            signatures.filter { it.pageIndex == pageIndex }.forEach { signature ->
                signature.strokes.forEach { stroke ->
                    if (stroke.size >= 2) {
                        val path = Path()
                        val first = stroke.first()
                        path.moveTo(first.x * size.width, first.y * size.height)
                        stroke.drop(1).forEach { point ->
                            path.lineTo(point.x * size.width, point.y * size.height)
                        }
                        drawPath(path, Color(20, 45, 110), style = Stroke(width = 4f))
                    }
                }
            }
            if (mode == PageEditMode.SIGNATURE && currentStroke.size >= 2) {
                val path = Path()
                val first = currentStroke.first()
                path.moveTo(first.x * size.width, first.y * size.height)
                currentStroke.drop(1).forEach { point ->
                    path.lineTo(point.x * size.width, point.y * size.height)
                }
                drawPath(path, Color(20, 45, 110), style = Stroke(width = 4f))
            }
            redactions.filter { it.pageIndex == pageIndex }.forEach { box ->
                drawRect(
                    color = Color.Black.copy(alpha = 0.88f),
                    topLeft = Offset(box.x * size.width, box.y * size.height),
                    size = Size(box.width * size.width, box.height * size.height),
                )
            }
            if (mode == PageEditMode.REDACTION) {
                val start = dragStart
                val end = dragCurrent
                if (start != null && end != null) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.55f),
                        topLeft = Offset(minOf(start.x, end.x), minOf(start.y, end.y)),
                        size = Size(
                            kotlin.math.abs(end.x - start.x),
                            kotlin.math.abs(end.y - start.y),
                        ),
                    )
                }
            }
        }
    }
}

private fun Offset.normalized(size: IntSize): SignaturePoint = SignaturePoint(
    x = (x / size.width).coerceIn(0f, 1f),
    y = (y / size.height).coerceIn(0f, 1f),
)

class PagePreviewState {
    var pageIndex by mutableStateOf(0)
    var bytes by mutableStateOf<ByteArray?>(null)
    var errorMessage by mutableStateOf<String?>(null)
}

@Composable
fun rememberPagePreview(
    repository: PdfRepository,
    document: PdfDocument?,
    password: String? = null,
): PagePreviewState {
    val state = remember(repository, document?.id) { PagePreviewState() }
    LaunchedEffect(document?.id) {
        state.pageIndex = 0
        state.bytes = null
        state.errorMessage = null
    }
    LaunchedEffect(document?.id, password, state.pageIndex) {
        val current = document ?: return@LaunchedEffect
        if (state.pageIndex !in 0 until current.pageCount) {
            state.pageIndex = 0
            return@LaunchedEffect
        }
        state.bytes = null
        state.errorMessage = null
        try {
            state.bytes = repository.renderPage(current.id, state.pageIndex, password)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            state.errorMessage = error.message ?: "Unable to render this page"
        }
    }
    return state
}

@Composable
fun PageNavigator(
    state: PagePreviewState,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { state.pageIndex = (state.pageIndex - 1).coerceAtLeast(0) },
            enabled = state.pageIndex > 0,
        ) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page")
        }
        Text("Page ${state.pageIndex + 1} of $pageCount")
        IconButton(
            onClick = { state.pageIndex = (state.pageIndex + 1).coerceAtMost(pageCount - 1) },
            enabled = state.pageIndex < pageCount - 1,
        ) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page")
        }
    }
}
