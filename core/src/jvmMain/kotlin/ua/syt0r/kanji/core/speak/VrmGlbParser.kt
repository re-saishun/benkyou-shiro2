package ua.syt0r.kanji.core.speak

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ParsedVrmMetadata(
    val title: String,
    val thumbnailBytes: ByteArray?
)

object VrmGlbParser {

    private const val GLB_MAGIC = 0x46546C67 // "glTF" LE
    private const val CHUNK_TYPE_JSON = 0x4E4F534A // "JSON" LE
    private const val CHUNK_TYPE_BIN = 0x004E4942 // "BIN\0" LE
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(file: File): ParsedVrmMetadata? {
        if (!file.exists() || file.length() < 20L) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(12)
                raf.readFully(header)
                val hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val magic = hb.getInt()
                val version = hb.getInt()
                val totalLength = hb.getInt().toLong() and 0xFFFFFFFFL
                if (magic != GLB_MAGIC || version != 2 || totalLength > file.length()) {
                    return@runCatching null
                }

                var jsonBytes: ByteArray? = null
                var binChunkOffset = -1L
                var binChunkLength = 0L

                while (raf.filePointer + 8L <= totalLength) {
                    val ch = ByteArray(8)
                    raf.readFully(ch)
                    val cb = ByteBuffer.wrap(ch).order(ByteOrder.LITTLE_ENDIAN)
                    val chunkLength = cb.getInt().toLong() and 0xFFFFFFFFL
                    val chunkType = cb.getInt()
                    val dataStart = raf.filePointer
                    if (dataStart + chunkLength > totalLength) break

                    when (chunkType) {
                        CHUNK_TYPE_JSON -> {
                            if (chunkLength <= 16L * 1024L * 1024L) {
                                jsonBytes = ByteArray(chunkLength.toInt())
                                raf.readFully(jsonBytes)
                            } else {
                                raf.seek(dataStart + chunkLength)
                            }
                        }
                        CHUNK_TYPE_BIN -> {
                            binChunkOffset = dataStart
                            binChunkLength = chunkLength
                            raf.seek(dataStart + chunkLength)
                        }
                        else -> raf.seek(dataStart + chunkLength)
                    }
                }

                val rootText = jsonBytes?.decodeToString() ?: return@runCatching null
                val root = json.decodeFromString<JsonObject>(rootText)
                val extensions = root["extensions"]?.jsonObject

                val vrm1Meta = extensions?.get("VRMC_vrm")?.jsonObject?.get("meta")?.jsonObject
                val vrm0Meta = extensions?.get("VRM")?.jsonObject?.get("meta")?.jsonObject

                val title = vrm1Meta?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: vrm0Meta?.get("title")?.jsonPrimitive?.contentOrNull
                    ?: ""

                val thumbnailImageIndex = vrm1Meta?.get("thumbnailImage")?.jsonPrimitive?.intOrNull
                    ?: run {
                        val texIdx = vrm0Meta?.get("texture")?.jsonPrimitive?.intOrNull
                        texIdx?.let { idx ->
                            root["textures"]?.jsonArray?.getOrNull(idx)
                                ?.jsonObject?.get("source")?.jsonPrimitive?.intOrNull
                        }
                    }

                var thumbBytes: ByteArray? = null
                if (thumbnailImageIndex != null && binChunkOffset >= 0L) {
                    val imageObj = root["images"]?.jsonArray?.getOrNull(thumbnailImageIndex)?.jsonObject
                    val bvIdx = imageObj?.get("bufferView")?.jsonPrimitive?.intOrNull
                    if (bvIdx != null) {
                        val bv = root["bufferViews"]?.jsonArray?.getOrNull(bvIdx)?.jsonObject
                        val offset = bv?.get("byteOffset")?.jsonPrimitive?.intOrNull?.toLong() ?: 0L
                        val length = bv?.get("byteLength")?.jsonPrimitive?.intOrNull ?: 0
                        if (length in 1..(16 * 1024 * 1024) && offset + length <= binChunkLength) {
                            val bytes = ByteArray(length)
                            raf.seek(binChunkOffset + offset)
                            raf.readFully(bytes)
                            thumbBytes = bytes
                        }
                    }
                }

                ParsedVrmMetadata(
                    title = title,
                    thumbnailBytes = thumbBytes
                )
            }
        }.getOrNull()
    }

}
