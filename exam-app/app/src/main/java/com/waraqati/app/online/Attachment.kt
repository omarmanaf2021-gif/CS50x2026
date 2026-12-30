package com.waraqati.app.online

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.waraqati.app.photo.Photos
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** A file the teacher hands to the assistant. [id] is the number the conversation calls it by. */
class Attachment(val id: Int, val name: String, val kind: Kind, val data: ByteArray = ByteArray(0), val text: String = "") {
    enum class Kind { IMAGE, PDF, TEXT }
    val weight get() = data.size * 4L / 3 + text.length * 2L

    companion object {
        const val LIMIT = 10 * 1024 * 1024
        val TYPES = arrayOf("image/*", "application/pdf", "text/*", DOCX)
        private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

        /** Reads and shrinks the file; what cannot be used becomes a [AiReader.Failure] that says why. */
        fun load(resolver: ContentResolver, uri: Uri, id: Int, scratch: File): Attachment {
            val name = (runCatching { resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment ?: "ملف").substringAfterLast('/').replace(Regex("""[<>\p{Cntrl}]"""), " ").take(80)
            val type = resolver.getType(uri).orEmpty(); val ext = name.substringAfterLast('.', "").lowercase()
            val image = type.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "bmp", "gif")
            val bytes = try { resolver.openInputStream(uri)?.use { it.upTo(if (image) 40 * 1024 * 1024 else LIMIT) } } catch (e: java.io.IOException) { null } catch (e: SecurityException) { null } ?: throw AiReader.Failure("تعذّر فتح «$name» أو أنه أكبر من 10 ميغابايت.")
            return when {
                image -> { scratch.writeBytes(bytes); try { Attachment(id, name, Kind.IMAGE, Photos.shrink(scratch, 1500)) } catch (e: Exception) { throw AiReader.Failure("تعذّر فتح الصورة «$name».") } finally { scratch.delete() } }
                bytes.size > 4 && String(bytes, 0, 5, Charsets.ISO_8859_1) == "%PDF-" -> Attachment(id, name, Kind.PDF, bytes)
                type == DOCX || ext == "docx" -> Attachment(id, name, Kind.TEXT, text = word(bytes).ifBlank { throw AiReader.Failure("لا يوجد نص في «$name». أرسله بصيغة PDF.") }.take(TEXT))
                type.startsWith("text/") || ext in setOf("txt", "csv", "md") -> Attachment(id, name, Kind.TEXT, text = plain(bytes).take(TEXT))
                else -> throw AiReader.Failure("نوع «$name» غير مدعوم. أرفق صورة أو PDF أو Word (docx) أو ملفًا نصيًا.")
            }
        }

        private const val TEXT = 200_000
        /** Everything, or null when there is more than [max] bytes. */
        private fun InputStream.upTo(max: Int): ByteArray? { val out = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024); while (true) { val n = read(b); if (n < 0) return out.toByteArray(); if (out.size() + n > max) return null; out.write(b, 0, n) } }
        /** UTF-8, or the old Arabic Windows encoding when it is not valid UTF-8. */
        private fun plain(b: ByteArray) = try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF") } catch (e: java.nio.charset.CharacterCodingException) { String(b, charset("windows-1256")) }

        fun word(b: ByteArray): String = ZipInputStream(b.inputStream()).use { z ->
            while (true) { val e = z.nextEntry ?: return ""; if (e.name == "word/document.xml") break }
            val xml = String(z.upTo(20 * 1024 * 1024) ?: return "", Charsets.UTF_8)
            Regex("""<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:tab/>|<w:br[ /]|</w:tc>|</w:p>""").findAll(xml).joinToString("") { m ->
                when { m.value.startsWith("<w:t>") || m.value.startsWith("<w:t ") -> m.groupValues[1]; m.value == "<w:tab/>" -> "\t"; m.value == "</w:tc>" -> " | "; else -> "\n" }
            }.replace("\n | ", " | ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&").trim()
        }
    }
}
