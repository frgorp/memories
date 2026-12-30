package com.frgorp.memories.data.audio

import com.frgorp.memories.model.GeminiModels
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.Locale

/**
 * Decoded, playable audio payload produced by [PcmWavCodec].
 */
data class DecodedAudio(
    val audioBytes: ByteArray,
    val mimeType: String,
    val sampleRateHz: Int,
    val isWavEncoded: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedAudio) return false
        return audioBytes.contentEquals(other.audioBytes) &&
            mimeType == other.mimeType &&
            sampleRateHz == other.sampleRateHz &&
            isWavEncoded == other.isWavEncoded
    }

    override fun hashCode(): Int {
        var result = audioBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + isWavEncoded.hashCode()
        return result
    }
}

/**
 * Decodes Gemini TTS base64 `inlineData` payloads into directly playable audio bytes.
 *
 * - Passes through `audio/wav` (or already RIFF/WAVE-framed bytes) untouched.
 * - Passes through `audio/mpeg` / `audio/mp3` untouched.
 * - Wraps raw signed 16-bit LE mono PCM (`audio/L16;codec=pcm;rate=24000`, `audio/pcm`, etc.)
 *   in a standards-compliant 44-byte RIFF/WAVE header.
 */
object PcmWavCodec {
    const val WAV_HEADER_SIZE_BYTES: Int = 44
    const val DEFAULT_CHANNELS: Int = 1
    const val DEFAULT_BITS_PER_SAMPLE: Int = 16

    private val RATE_REGEX = Regex("(?i)\\brate\\s*=\\s*(\\d+)")

    fun decodeBase64(base64Data: String): ByteArray {
        val trimmed = base64Data.trim()
        require(trimmed.isNotEmpty()) { "Base64 audio payload cannot be blank." }
        return Base64.getMimeDecoder().decode(trimmed)
    }

    fun parseSampleRateHz(
        mimeType: String,
        defaultRateHz: Int = GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ,
    ): Int {
        val match = RATE_REGEX.find(mimeType) ?: return defaultRateHz
        val parsed = match.groupValues[1].toIntOrNull() ?: return defaultRateHz
        return if (parsed in 8_000..192_000) parsed else defaultRateHz
    }

    fun isWavHeader(bytes: ByteArray): Boolean {
        if (bytes.size < WAV_HEADER_SIZE_BYTES) return false
        return bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
    }

    fun parseWavSampleRateHz(wavBytes: ByteArray): Int? {
        if (!isWavHeader(wavBytes)) return null
        val rate = ByteBuffer.wrap(wavBytes, 24, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
        return rate.takeIf { it in 8_000..192_000 }
    }

    fun isRawPcmMimeType(mimeType: String): Boolean {
        val lower = mimeType.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return true
        if (lower.contains("wav") || lower.contains("mpeg") || lower.contains("mp3")) return false
        return lower.contains("pcm") || lower.contains("l16") || lower.contains("raw")
    }

    /**
     * Wraps signed 16-bit little-endian mono PCM samples in a valid 44-byte RIFF/WAVE header.
     */
    fun wrapPcmAsWav(
        pcmBytes: ByteArray,
        sampleRateHz: Int = GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ,
        channels: Int = DEFAULT_CHANNELS,
        bitsPerSample: Int = DEFAULT_BITS_PER_SAMPLE,
    ): ByteArray = wrapPcm16MonoAsWav(
        pcmBytes = pcmBytes,
        sampleRateHz = sampleRateHz,
        channels = channels,
        bitsPerSample = bitsPerSample,
    )

    /**
     * Wraps signed 16-bit little-endian mono PCM samples in a valid 44-byte RIFF/WAVE header.
     */
    fun wrapPcm16MonoAsWav(
        pcmBytes: ByteArray,
        sampleRateHz: Int = GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ,
        channels: Int = DEFAULT_CHANNELS,
        bitsPerSample: Int = DEFAULT_BITS_PER_SAMPLE,
    ): ByteArray {
        require(sampleRateHz > 0) { "sampleRateHz must be positive." }
        require(channels in 1..2) { "channels must be 1 or 2." }
        require(bitsPerSample == 8 || bitsPerSample == 16) { "bitsPerSample must be 8 or 16." }

        val dataSize = pcmBytes.size
        val chunkSize = 36 + dataSize
        val byteRate = sampleRateHz * channels * (bitsPerSample / 8)
        val blockAlign = (channels * (bitsPerSample / 8)).toShort()

        val buffer = ByteBuffer.allocate(WAV_HEADER_SIZE_BYTES + dataSize)
            .order(ByteOrder.LITTLE_ENDIAN)

        // RIFF chunk descriptor
        buffer.put('R'.code.toByte())
        buffer.put('I'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.putInt(chunkSize)
        buffer.put('W'.code.toByte())
        buffer.put('A'.code.toByte())
        buffer.put('V'.code.toByte())
        buffer.put('E'.code.toByte())

        // fmt sub-chunk
        buffer.put('f'.code.toByte())
        buffer.put('m'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put(' '.code.toByte())
        buffer.putInt(16) // Subchunk1Size for PCM
        buffer.putShort(1) // AudioFormat 1 = PCM
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRateHz)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())

        // data sub-chunk
        buffer.put('d'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.putInt(dataSize)
        buffer.put(pcmBytes)

        return buffer.array()
    }

    fun decodeToPlayableAudio(
        base64Data: String,
        mimeType: String,
    ): DecodedAudio {
        val rawBytes = decodeBase64(base64Data)
        require(rawBytes.isNotEmpty()) { "Decoded audio payload is empty." }

        val normalizedMime = mimeType.trim().lowercase(Locale.US)
        val baseMime = normalizedMime.substringBefore(';').trim()

        // 1. Pass through WAV untouched.
        if (normalizedMime.contains("wav") || isWavHeader(rawBytes)) {
            val headerRate = parseWavSampleRateHz(rawBytes)
                ?: parseSampleRateHz(mimeType, GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ)
            return DecodedAudio(
                audioBytes = rawBytes,
                mimeType = "audio/wav",
                sampleRateHz = headerRate,
                isWavEncoded = true,
            )
        }

        // 2. Pass through MP3 / MPEG untouched.
        if (normalizedMime.contains("mpeg") || normalizedMime.contains("mp3")) {
            return DecodedAudio(
                audioBytes = rawBytes,
                mimeType = if (baseMime.isNotEmpty()) baseMime else "audio/mpeg",
                sampleRateHz = parseSampleRateHz(mimeType, GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ),
                isWavEncoded = false,
            )
        }

        // 3. Wrap raw PCM (e.g. audio/L16;codec=pcm;rate=24000 or audio/pcm) in 44-byte RIFF/WAVE header.
        val sampleRateHz = parseSampleRateHz(mimeType, GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ)
        val wavBytes = wrapPcm16MonoAsWav(rawBytes, sampleRateHz)
        return DecodedAudio(
            audioBytes = wavBytes,
            mimeType = "audio/wav",
            sampleRateHz = sampleRateHz,
            isWavEncoded = true,
        )
    }
}
