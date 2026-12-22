package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class DocumentImporter(private val context: Context) {

    data class ImportResult(
        val fileEntity: StudyFileEntity,
        val chunks: List<DocumentChunkEntity>
    )

    private fun projectDocsDir(projectId: Long): File {
        val dir = File(context.filesDir, "study_docs/$projectId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "ملف_${System.currentTimeMillis()}"
    }

    private fun detectFileType(uri: Uri, fileName: String): StudyFileType {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val lowerName = fileName.lowercase()
        return when {
            mime == "application/pdf" || lowerName.endsWith(".pdf") -> StudyFileType.PDF
            mime.startsWith("image/") ||
                lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> StudyFileType.IMAGE
            else -> StudyFileType.TEXT
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return if (cleaned.length > 80) cleaned.takeLast(80) else cleaned
    }

    suspend fun importUri(
        projectId: Long,
        uri: Uri,
        granularity: ExtractionGranularity,
        fileIdProvider: suspend (StudyFileEntity) -> Long
    ): ImportResult = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri)
        val fileType = detectFileType(uri, displayName)
        val safeName = "${System.currentTimeMillis()}_${sanitizeFileName(displayName)}"
        val destFile = File(projectDocsDir(projectId), safeName)

        // Stream copy so huge files never overflow RAM
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
            }
        } ?: error("تعذّر قراءة الملف: $displayName")

        when (fileType) {
            StudyFileType.PDF -> importPdfFile(projectId, displayName, destFile, granularity, fileIdProvider)
            StudyFileType.IMAGE -> importImageFile(projectId, displayName, destFile, fileIdProvider)
            StudyFileType.TEXT, StudyFileType.PASTED -> importTextFile(projectId, displayName, destFile, StudyFileType.TEXT, fileIdProvider)
        }
    }

    suspend fun importPastedText(
        projectId: Long,
        title: String,
        text: String,
        fileIdProvider: suspend (StudyFileEntity) -> Long
    ): ImportResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "نص مضاف ${System.currentTimeMillis() % 10000}" }
        val safeName = "${System.currentTimeMillis()}_${sanitizeFileName(cleanTitle)}.txt"
        val destFile = File(projectDocsDir(projectId), safeName)
        destFile.writeText(text.trim(), Charsets.UTF_8)
        importTextFile(projectId, cleanTitle, destFile, StudyFileType.PASTED, fileIdProvider)
    }

    private suspend fun importPdfFile(
        projectId: Long,
        displayName: String,
        destFile: File,
        granularity: ExtractionGranularity,
        fileIdProvider: suspend (StudyFileEntity) -> Long
    ): ImportResult {
        val pageCount = ParcelFileDescriptor.open(destFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.pageCount
            }
        }
        require(pageCount > 0) { "ملف PDF فارغ أو تالف: $displayName" }

        val pagesPerChunk = granularity.pagesPerChunk.coerceAtLeast(1)
        val totalChunks = (pageCount + pagesPerChunk - 1) / pagesPerChunk

        val tempEntity = StudyFileEntity(
            projectId = projectId,
            fileName = displayName,
            fileType = StudyFileType.PDF.code,
            localPath = destFile.absolutePath,
            sizeBytes = destFile.length(),
            pageOrPartCount = pageCount,
            totalChunks = totalChunks
        )
        val fileId = fileIdProvider(tempEntity)
        val savedFile = tempEntity.copy(id = fileId)

        val chunks = buildList(totalChunks) {
            var idx = 0
            var pageStart = 1
            while (pageStart <= pageCount) {
                val pageEnd = min(pageStart + pagesPerChunk - 1, pageCount)
                add(
                    DocumentChunkEntity(
                        projectId = projectId,
                        fileId = fileId,
                        fileName = displayName,
                        fileType = StudyFileType.PDF.code,
                        localPath = destFile.absolutePath,
                        chunkIndex = idx,
                        pageStart = pageStart,
                        pageEnd = pageEnd
                    )
                )
                idx++
                pageStart = pageEnd + 1
            }
        }
        return ImportResult(savedFile, chunks)
    }

    private suspend fun importImageFile(
        projectId: Long,
        displayName: String,
        rawFile: File,
        fileIdProvider: suspend (StudyFileEntity) -> Long
    ): ImportResult {
        val optimized = File(rawFile.parentFile, "opt_${rawFile.nameWithoutExtension}.jpg")
        val decoded = decodeSampledBitmap(rawFile.absolutePath, maxSide = 1600)
        if (decoded != null) {
            FileOutputStream(optimized).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            decoded.recycle()
            if (rawFile.absolutePath != optimized.absolutePath) {
                rawFile.delete()
            }
        }
        val finalFile = if (optimized.exists()) optimized else rawFile

        val tempEntity = StudyFileEntity(
            projectId = projectId,
            fileName = displayName,
            fileType = StudyFileType.IMAGE.code,
            localPath = finalFile.absolutePath,
            sizeBytes = finalFile.length(),
            pageOrPartCount = 1,
            totalChunks = 1
        )
        val fileId = fileIdProvider(tempEntity)
        val savedFile = tempEntity.copy(id = fileId)
        val chunk = DocumentChunkEntity(
            projectId = projectId,
            fileId = fileId,
            fileName = displayName,
            fileType = StudyFileType.IMAGE.code,
            localPath = finalFile.absolutePath,
            chunkIndex = 0,
            pageStart = 1,
            pageEnd = 1
        )
        return ImportResult(savedFile, listOf(chunk))
    }

    private suspend fun importTextFile(
        projectId: Long,
        displayName: String,
        destFile: File,
        type: StudyFileType,
        fileIdProvider: suspend (StudyFileEntity) -> Long
    ): ImportResult {
        val maxChars = 3200
        val overlapChars = 250
        val chunkTexts = mutableListOf<String>()

        BufferedReader(InputStreamReader(destFile.inputStream(), Charsets.UTF_8)).use { reader ->
            val current = StringBuilder()
            while (true) {
                val line = reader.readLine() ?: break
                val trimmedLine = line.trimEnd()
                if (trimmedLine.length > maxChars) {
                    // Split very long single line safely
                    var offset = 0
                    while (offset < trimmedLine.length) {
                        val end = min(offset + maxChars, trimmedLine.length)
                        val piece = trimmedLine.substring(offset, end).trim()
                        if (piece.isNotEmpty()) chunkTexts.add(piece)
                        offset += (maxChars - overlapChars).coerceAtLeast(1)
                    }
                    continue
                }
                if (current.isNotEmpty() && current.length + trimmedLine.length + 1 > maxChars) {
                    val finished = current.toString().trim()
                    if (finished.isNotEmpty()) chunkTexts.add(finished)
                    val tail = if (finished.length > overlapChars) finished.takeLast(overlapChars) else ""
                    current.clear()
                    if (tail.isNotEmpty()) {
                        current.append(tail).append('\n')
                    }
                }
                current.append(trimmedLine).append('\n')
            }
            val remainder = current.toString().trim()
            if (remainder.isNotEmpty()) {
                chunkTexts.add(remainder)
            }
        }

        require(chunkTexts.isNotEmpty()) { "الملف النصي فارغ: $displayName" }

        val tempEntity = StudyFileEntity(
            projectId = projectId,
            fileName = displayName,
            fileType = type.code,
            localPath = destFile.absolutePath,
            sizeBytes = destFile.length(),
            pageOrPartCount = chunkTexts.size,
            totalChunks = chunkTexts.size
        )
        val fileId = fileIdProvider(tempEntity)
        val savedFile = tempEntity.copy(id = fileId)

        val chunks = chunkTexts.mapIndexed { index, text ->
            DocumentChunkEntity(
                projectId = projectId,
                fileId = fileId,
                fileName = displayName,
                fileType = type.code,
                localPath = destFile.absolutePath,
                chunkIndex = index,
                pageStart = index + 1,
                pageEnd = index + 1,
                textContent = text
            )
        }
        return ImportResult(savedFile, chunks)
    }

    /**
     * Renders only the requested PDF page range as lightweight Bitmaps (for Gemini multimodal extraction).
     * Never holds the whole PDF in memory, supporting arbitrarily huge documents.
     */
    suspend fun renderChunkBitmaps(chunk: DocumentChunkEntity): List<Bitmap> = withContext(Dispatchers.IO) {
        when (chunk.fileType) {
            StudyFileType.PDF.code -> {
                val file = File(chunk.localPath)
                if (!file.exists()) error("الملف غير موجود على الجهاز: ${chunk.fileName}")
                val result = mutableListOf<Bitmap>()
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val maxPages = renderer.pageCount
                        val startIdx = (chunk.pageStart - 1).coerceIn(0, (maxPages - 1).coerceAtLeast(0))
                        val endIdx = (chunk.pageEnd - 1).coerceIn(startIdx, (maxPages - 1).coerceAtLeast(0))
                        for (pageIndex in startIdx..endIdx) {
                            renderer.openPage(pageIndex).use { page ->
                                val targetMaxSide = 1400f
                                val scale = min(
                                    targetMaxSide / max(page.width, page.height).toFloat(),
                                    2.0f
                                ).coerceAtLeast(0.75f)
                                val width = (page.width * scale).roundToInt().coerceAtLeast(400)
                                val height = (page.height * scale).roundToInt().coerceAtLeast(400)
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                // Compress & re-decode lightly to guarantee small inline JPEG footprint
                                val out = ByteArrayOutputStream()
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
                                bitmap.recycle()
                                val bytes = out.toByteArray()
                                val compressed = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (compressed != null) {
                                    result.add(compressed)
                                }
                            }
                        }
                    }
                }
                result
            }
            StudyFileType.IMAGE.code -> {
                val file = File(chunk.localPath)
                if (!file.exists()) error("الصورة غير موجودة: ${chunk.fileName}")
                val bmp = decodeSampledBitmap(file.absolutePath, maxSide = 1500)
                    ?: error("تعذّر فتح الصورة: ${chunk.fileName}")
                listOf(bmp)
            }
            else -> emptyList()
        }
    }

    private fun decodeSampledBitmap(path: String, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        val largest = max(bmp.width, bmp.height)
        return if (largest > maxSide) {
            val ratio = maxSide.toFloat() / largest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * ratio).roundToInt().coerceAtLeast(1),
                (bmp.height * ratio).roundToInt().coerceAtLeast(1),
                true
            )
            if (scaled != bmp) bmp.recycle()
            scaled
        } else {
            bmp
        }
    }
}
