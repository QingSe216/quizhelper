package com.example.quizhelper.perception

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.example.quizhelper.service.QuizAccessibilityService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

data class OcrEnrichResult(
    val snapshot: ScreenSnapshot,
    val addedCount: Int,
    val letterOnlyRows: Int,
    val error: String? = null,
)

/**
 * 网页/自绘界面兜底：无障碍节点树只有选项字母或几乎没有文字时，
 * 对当前屏幕截图做端侧中文 OCR，把识别出的文字作为“合成文本元素”挂到所在的可点击选项行下，
 * 后续解题与决策仍走原有文本模型流程。
 */
object OcrFallback {
    private const val TAG = "OcrFallback"
    private const val MAX_OCR_ELEMENTS = 80
    private const val SPARSE_TEXT_THRESHOLD = 15
    private val optionLetterRegex = Regex("^[A-H]$")

    private data class OcrLine(val text: String, val rect: Rect)

    /** 可点击行自身/子节点文字合起来只有单个选项字母（A~H）的行。 */
    fun optionLetterRows(elements: List<ScreenElement>): List<ScreenElement> {
        val rows = ArrayList<ScreenElement>()
        for (el in elements) {
            if (!el.clickable) continue
            if (optionLetterRegex.matches(rowCombinedText(el, elements))) rows.add(el)
        }
        return rows
    }

    fun hasLetterOnlyOptionRows(elements: List<ScreenElement>): Boolean = optionLetterRows(elements).size >= 2

    /** 是否需要截图 OCR 兜底：选项文字只有字母，或节点树几乎没有任何文字。 */
    fun needsFallback(elements: List<ScreenElement>): Boolean {
        if (hasLetterOnlyOptionRows(elements)) return true
        val totalText = elements.sumOf { it.displayText.length }
        return elements.isNotEmpty() && totalText < SPARSE_TEXT_THRESHOLD
    }

    suspend fun enrich(service: QuizAccessibilityService, snapshot: ScreenSnapshot, debugLog: Boolean = false): OcrEnrichResult {
        val letterRows = optionLetterRows(snapshot.elements)
        val bitmap = service.captureScreenshotBitmap()
            ?: return OcrEnrichResult(snapshot, 0, letterRows.size, "截图失败（系统未返回屏幕画面）")
        try {
            val lines = recognize(bitmap)
            if (debugLog) {
                Log.d(TAG, "raw OCR lines(" + lines.size + "): " + lines.joinToString(" | ") { "\"" + it.text + "\"@[" + it.rect.left + "," + it.rect.top + "][" + it.rect.right + "," + it.rect.bottom + "]" })
                Log.d(TAG, "letter rows: " + letterRows.joinToString(" | ") { "#" + it.id + "@[" + it.bounds.left + "," + it.bounds.top + "][" + it.bounds.right + "," + it.bounds.bottom + "]" })
            }
            var enriched = snapshot
            var added = 0
            if (lines.isNotEmpty()) {
                val (merged, mergedCount) = merge(snapshot, lines, letterRows)
                enriched = merged
                added = mergedCount
            }
            // 整屏 OCR 偶尔会漏掉整行选项文字（生僻词/排版等）：对没补到文字的选项行按行裁剪放大后再单独识别一次。
            if (letterRows.isNotEmpty()) {
                var nextId = (enriched.elements.maxOfOrNull { it.id } ?: -1) + 1
                val extra = ArrayList<ScreenElement>()
                for (row in letterRows) {
                    val hasText = enriched.elements.any { it.synthetic && it.clickableAncestorId == row.id }
                    if (hasText) continue
                    val letter = rowLetter(row, snapshot.elements)
                    val body = recognizeRowCrop(bitmap, row, letter, debugLog)
                    if (body.isNotBlank()) {
                        val display = if (letter != null) "$letter $body" else body
                        extra += syntheticElement(nextId++, snapshot, toRect(row.bounds), display, row.id)
                    }
                }
                if (extra.isNotEmpty()) {
                    enriched = enriched.copy(elements = enriched.elements + extra)
                    added += extra.size
                }
            }
            val error = if (added == 0 && lines.isEmpty()) "OCR 未识别到屏幕文字" else null
            return OcrEnrichResult(enriched, added, letterRows.size, error)
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private fun rowCombinedText(row: ScreenElement, elements: List<ScreenElement>): String {
        val own = row.displayText.trim()
        val childTexts = elements.filter { it.clickableAncestorId == row.id && it.id != row.id }
            .map { it.displayText.trim() }
            .filter { it.isNotEmpty() }
        return (listOf(own) + childTexts).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun merge(
        snapshot: ScreenSnapshot,
        lines: List<OcrLine>,
        letterRows: List<ScreenElement>,
    ): Pair<ScreenSnapshot, Int> {
        val existing = snapshot.elements
        var nextId = (existing.maxOfOrNull { it.id } ?: -1) + 1
        val synthetic = ArrayList<ScreenElement>()
        val addedKeys = HashSet<String>()

        if (letterRows.isNotEmpty()) {
            for (row in letterRows) {
                if (synthetic.size >= MAX_OCR_ELEMENTS) break
                val rowRect = toRect(row.bounds)
                val rowChildren = existing.filter { it.clickableAncestorId == row.id && it.id != row.id }
                val rowTexts = rowChildren.map { it.displayText.trim() }.filter { it.isNotEmpty() }.toMutableSet()
                val letter = rowTexts.firstOrNull { optionLetterRegex.matches(it) }
                val inside = lines
                    .filter { rowRect.contains(it.rect.centerX(), it.rect.centerY()) }
                    .sortedWith(compareBy({ it.rect.top }, { it.rect.left }))
                for (line in inside) {
                    if (synthetic.size >= MAX_OCR_ELEMENTS) break
                    val text = line.text.trim()
                    if (text.isEmpty() || text in rowTexts) continue
                    val body = stripOptionLetter(text, letter)
                    if (body.isEmpty()) continue
                    val display = if (letter != null) "$letter $body" else body
                    val key = "${row.id}:${normalize(body)}"
                    if (!addedKeys.add(key)) continue
                    synthetic += syntheticElement(nextId++, snapshot, line.rect, display, row.id)
                }
            }
        } else {
            // 几乎无文字的页面：把 OCR 行补充为文本元素，落在可点击区域内则挂到该可点击元素。
            val textRects = existing.filter { it.displayText.isNotBlank() }.map { toRect(it.bounds) }
            val normalizedExisting = existing.map { normalize(it.displayText) }.filter { it.isNotEmpty() }.toHashSet()
            val sorted = lines.sortedWith(compareBy({ it.rect.top }, { it.rect.left }))
            for (line in sorted) {
                if (synthetic.size >= MAX_OCR_ELEMENTS) break
                val text = line.text.trim()
                if (text.isEmpty()) continue
                val norm = normalize(text)
                if (norm.isEmpty() || norm in normalizedExisting || synthetic.any { normalize(it.text) == norm }) continue
                val cx = line.rect.centerX()
                val cy = line.rect.centerY()
                if (textRects.any { it.contains(cx, cy) }) continue
                val clickable = existing
                    .filter { it.clickable && toRect(it.bounds).contains(cx, cy) }
                    .minByOrNull { it.bounds.width.toLong() * it.bounds.height }
                synthetic += syntheticElement(nextId++, snapshot, line.rect, text, clickable?.id)
            }
        }

        if (synthetic.isEmpty()) return snapshot to 0
        return snapshot.copy(elements = existing + synthetic) to synthetic.size
    }

    /** 选项行自带的字母（A~H），行自身文字或子节点文字中查找。 */
    private fun rowLetter(row: ScreenElement, elements: List<ScreenElement>): String? {
        val own = row.displayText.trim()
        if (optionLetterRegex.matches(own)) return own
        return elements.filter { it.clickableAncestorId == row.id && it.id != row.id }
            .map { it.displayText.trim() }
            .firstOrNull { optionLetterRegex.matches(it) }
    }

    /** 去掉 OCR 把选项字母徽标一起识别进正文的前缀（如 "c常思已过" → "常思已过"、"B 躬行实践" → "躬行实践"）。 */
    private fun stripOptionLetter(raw: String, letter: String?): String {
        val trimmed = raw.trim()
        val initial = letter?.firstOrNull() ?: return trimmed
        val first = trimmed.firstOrNull() ?: return trimmed
        if (!first.equals(initial, ignoreCase = true)) return trimmed
        val rest = trimmed.drop(1).trimStart(' ', '.', '、', ':', '：', '）', ')')
        val restFirst = rest.firstOrNull() ?: return ""
        if (restFirst in 'A'..'Z' || restFirst in 'a'..'z') return trimmed
        return rest
    }

    /** 裁剪单个选项行并放大 2 倍后单独 OCR（整屏识别漏掉整行文字时兜底），返回去掉选项字母后的正文。 */
    private suspend fun recognizeRowCrop(bitmap: Bitmap, row: ScreenElement, letter: String?, debugLog: Boolean = false): String {
        val pad = 12
        val left = (row.bounds.left - pad).coerceIn(0, bitmap.width - 1)
        val top = (row.bounds.top - pad).coerceIn(0, bitmap.height - 1)
        val right = (row.bounds.right + pad).coerceIn(left + 1, bitmap.width)
        val bottom = (row.bounds.bottom + pad).coerceIn(top + 1, bitmap.height)
        if (right - left < 8 || bottom - top < 8) return ""
        val crop = runCatching { Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top) }.getOrNull() ?: return ""
        val scaled = runCatching { Bitmap.createScaledBitmap(crop, crop.width * 2, crop.height * 2, true) }.getOrNull()
        return try {
            val lines = recognize(scaled ?: crop)
            if (debugLog) Log.d(TAG, "row #" + row.id + " crop OCR: " + lines.joinToString(" | ") { it.text })
            val body = lines.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString(" ").trim()
            stripOptionLetter(body, letter)
        } finally {
            if (scaled != null && scaled !== crop) runCatching { scaled.recycle() }
            runCatching { crop.recycle() }
        }
    }

    private fun syntheticElement(
        id: Int,
        snapshot: ScreenSnapshot,
        rect: Rect,
        text: String,
        clickableAncestorId: Int?,
    ): ScreenElement = ScreenElement(
        id = id,
        text = text,
        description = "",
        hintText = "",
        className = "android.widget.TextView",
        packageName = snapshot.packageName,
        viewId = "",
        bounds = ElementBounds(rect.left, rect.top, rect.right, rect.bottom),
        clickable = false,
        editable = false,
        checkable = false,
        checked = false,
        selected = false,
        focusable = false,
        focused = false,
        scrollable = false,
        enabled = true,
        visibleToUser = true,
        depth = 99,
        clickableAncestorId = clickableAncestorId,
        synthetic = true,
    )

    private suspend fun recognize(bitmap: Bitmap): List<OcrLine> = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val lines = ArrayList<OcrLine>()
                for (block in result.textBlocks) {
                    for (line in block.lines) {
                        val box = line.boundingBox ?: continue
                        val text = line.text?.trim().orEmpty()
                        if (text.isNotEmpty()) lines.add(OcrLine(text, box))
                    }
                }
                runCatching { recognizer.close() }
                if (cont.isActive) cont.resume(lines)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "OCR failed: ${e.message}")
                runCatching { recognizer.close() }
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    private fun toRect(bounds: ElementBounds): Rect = Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
}
