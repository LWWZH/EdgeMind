package com.lwwzh.edgemind.core.inference

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Raw RGB24 pixel block (row-major, no padding), as expected by mtmd bitmaps. */
class DecodedImage(val rgb: ByteArray, val width: Int, val height: Int)

/** Mono PCM F32 samples at [sampleRate]. */
class DecodedAudio(val samples: FloatArray, val sampleRate: Int)

/**
 * Decodes chat media (image/video/audio files) into the raw formats consumed
 * by the native multimodal path. All work happens on [Dispatchers.IO].
 */
object MediaDecoder {

    private const val MAX_AUDIO_SECONDS = 600

    suspend fun decodeImage(file: File, maxEdge: Int = 1024): DecodedImage? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / (sample * 2) >= maxEdge) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return@runCatching null
            bitmapToRgb(bitmap, maxEdge)
        }.getOrNull()
    }

    suspend fun decodeVideoFrames(
        file: File,
        maxFrames: Int = 8,
        maxEdge: Int = 448,
    ): List<DecodedImage> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<DecodedImage>()
        val retriever = MediaMetadataRetriever()
        try {
            runCatching {
                retriever.setDataSource(file.absolutePath)
                val durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L
                val durationUs = durationMs * 1000L
                val timesUs = if (durationUs > 0) {
                    (0 until maxFrames).map { durationUs * it / maxFrames }
                } else {
                    listOf(0L)
                }
                for (timeUs in timesUs) {
                    val frame = retriever.getFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    ) ?: continue
                    bitmapToRgb(frame, maxEdge)?.let { frames += it }
                }
            }
        } finally {
            retriever.release()
        }
        frames
    }

    suspend fun decodeAudio(file: File, targetSampleRate: Int): DecodedAudio? =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = decodeWav(file) ?: decodeWithMediaCodec(file)
                raw ?: return@runCatching null
                val rate = if (targetSampleRate > 0) targetSampleRate else raw.sampleRate
                val resampled = if (rate != raw.sampleRate) {
                    resampleLinear(raw.samples, raw.sampleRate, rate)
                } else {
                    raw.samples
                }
                DecodedAudio(resampled, rate)
            }.getOrNull()
        }

    // ---- helpers ----

    private fun bitmapToRgb(source: Bitmap, maxEdge: Int): DecodedImage? {
        if (source.width <= 0 || source.height <= 0) return null
        val largest = maxOf(source.width, source.height)
        val bitmap = if (largest > maxEdge) {
            val scale = maxEdge.toFloat() / largest
            val w = (source.width * scale).toInt().coerceAtLeast(1)
            val h = (source.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source
        }
        try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val rgb = ByteArray(pixels.size * 3)
            for (i in pixels.indices) {
                val px = pixels[i]
                rgb[i * 3] = ((px shr 16) and 0xFF).toByte()
                rgb[i * 3 + 1] = ((px shr 8) and 0xFF).toByte()
                rgb[i * 3 + 2] = (px and 0xFF).toByte()
            }
            return DecodedImage(rgb, bitmap.width, bitmap.height)
        } finally {
            if (bitmap !== source) {
                source.recycle()
                bitmap.recycle()
            }
        }
    }

    private fun decodeWav(file: File): DecodedAudio? {
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun fourCc(offset: Int) = String(bytes, offset, 4, Charsets.US_ASCII)
        if (fourCc(0) != "RIFF" || fourCc(8) != "WAVE") return null

        var audioFormat = -1
        var channels = 1
        var sampleRate = 16000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataLength = 0

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = fourCc(offset)
            val chunkSize = buf.getInt(offset + 4)
            val chunkStart = offset + 8
            when (chunkId) {
                "fmt " -> {
                    audioFormat = buf.getShort(chunkStart).toInt() and 0xFFFF
                    channels = buf.getShort(chunkStart + 2).toInt().coerceAtLeast(1)
                    sampleRate = buf.getInt(chunkStart + 4)
                    bitsPerSample = buf.getShort(chunkStart + 14).toInt()
                }
                "data" -> {
                    dataOffset = chunkStart
                    dataLength = minOf(chunkSize, bytes.size - chunkStart)
                }
            }
            if (chunkSize <= 0) break
            offset = chunkStart + chunkSize + (chunkSize % 2)
        }
        if (dataOffset < 0 || sampleRate <= 0) return null

        val bytesPerSample = (bitsPerSample + 7) / 8
        if (bytesPerSample <= 0) return null
        val frameCount = dataLength / (bytesPerSample * channels)
        val maxFrames = sampleRate * MAX_AUDIO_SECONDS
        val frames = minOf(frameCount, maxFrames)
        val samples = FloatArray(frames)
        for (i in 0 until frames) {
            var sum = 0f
            for (ch in 0 until channels) {
                val p = dataOffset + (i * channels + ch) * bytesPerSample
                val v = when {
                    audioFormat == 3 && bitsPerSample == 32 ->
                        buf.getFloat(p)
                    bitsPerSample == 16 -> buf.getShort(p) / 32768f
                    bitsPerSample == 8 -> (buf.get(p).toInt() and 0xFF) / 128f - 1f
                    bitsPerSample == 24 -> {
                        val raw = (buf.get(p).toInt() and 0xFF) or
                            ((buf.get(p + 1).toInt() and 0xFF) shl 8) or
                            (buf.get(p + 2).toInt() shl 16)
                        raw / 8388608f
                    }
                    else -> 0f
                }
                sum += v
            }
            samples[i] = sum / channels
        }
        return DecodedAudio(samples, sampleRate)
    }

    private fun decodeWithMediaCodec(file: File): DecodedAudio? {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = f
                break
            }
        }
        val inputFormat = format ?: run {
            extractor.release()
            return null
        }
        val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: run {
            extractor.release()
            return null
        }
        extractor.selectTrack(trackIndex)

        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        val samples = mutableListOf<Float>()
        var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        val maxFrames = sampleRate * MAX_AUDIO_SECONDS
        var inputEos = false
        val info = MediaCodec.BufferInfo()

        try {
            while (true) {
                if (!inputEos) {
                    val inputIndex = decoder.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)
                        val sampleSize = extractor.readSampleData(inputBuffer!!, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = decoder.outputFormat
                        sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    outputIndex >= 0 -> {
                        val outputBuffer = decoder.getOutputBuffer(outputIndex)!!
                        outputBuffer.position(info.offset)
                        outputBuffer.limit(info.offset + info.size)
                        val shorts = ShortArray(info.size / 2)
                        outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        var i = 0
                        while (i + channels <= shorts.size && samples.size < maxFrames) {
                            var sum = 0f
                            for (ch in 0 until channels) {
                                sum += shorts[i + ch] / 32768f
                            }
                            samples += sum / channels
                            i += channels
                        }
                        decoder.releaseOutputBuffer(outputIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            break
                        }
                    }
                    else -> {
                        if (inputEos && samples.isNotEmpty()) break
                    }
                }
                if (samples.size >= maxFrames) break
            }
        } finally {
            runCatching { decoder.stop() }
            decoder.release()
            extractor.release()
        }
        if (samples.isEmpty()) return null
        return DecodedAudio(samples.toFloatArray(), sampleRate)
    }

    private fun resampleLinear(samples: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate || samples.isEmpty()) return samples
        val outLength = (samples.size.toLong() * toRate / fromRate).toInt().coerceAtLeast(1)
        val out = FloatArray(outLength)
        val step = fromRate.toDouble() / toRate
        for (i in 0 until outLength) {
            val pos = i * step
            val idx = pos.toInt().coerceAtMost(samples.size - 1)
            val frac = (pos - idx).toFloat()
            val a = samples[idx]
            val b = samples[(idx + 1).coerceAtMost(samples.size - 1)]
            out[i] = a + (b - a) * frac
        }
        return out
    }
}
