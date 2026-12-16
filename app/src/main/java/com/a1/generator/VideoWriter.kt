package com.a1.generator

import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Video-only MP4: draw frames on a Canvas, H.264 hardware encoder. */
class VideoWriter(private val file: File) {
    private lateinit var codec: MediaCodec
    private lateinit var surface: Surface
    private lateinit var muxer: MediaMuxer
    private var track = -1
    private var started = false
    private var outCount = 0L
    private val info = MediaCodec.BufferInfo()

    fun start() {
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VW, VH)
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
        fmt.setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
        fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = codec.createInputSurface()
        codec.start()
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun drawFrame(block: (Canvas) -> Unit) {
        val c = surface.lockCanvas(null)
        try {
            block(c)
        } finally {
            surface.unlockCanvasAndPost(c)
        }
        drain(false)
    }

    private fun drain(end: Boolean) {
        if (end) codec.signalEndOfInputStream()
        var idleTries = 0
        while (true) {
            val idx = codec.dequeueOutputBuffer(info, if (end) 10_000L else 0L)
            if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end) return
                idleTries++
                if (idleTries > 1000) return
            } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                started = true
            } else if (idx >= 0) {
                val buf = codec.getOutputBuffer(idx)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && started) {
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    // Canvas surfaces give wall-clock timestamps; use exact frame time instead.
                    info.presentationTimeUs = outCount * 1_000_000L / FPS
                    muxer.writeSampleData(track, buf, info)
                    outCount++
                }
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(idx, false)
                if (eos) return
            }
        }
    }

    fun finish() {
        drain(true)
        codec.stop()
        codec.release()
        if (started) muxer.stop()
        muxer.release()
        surface.release()
    }
}

object AudioWriter {
    /** Mono 16-bit PCM at SAMPLE_RATE -> AAC in an MP4 (audio only). */
    fun write(pcm: ShortArray, file: File) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 64000)
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var started = false
        val info = MediaCodec.BufferInfo()

        val bytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(pcm)
        val raw = bytes.array()

        var inPos = 0
        var inputDone = false
        var outDone = false
        while (!outDone) {
            if (!inputDone) {
                val ii = codec.dequeueInputBuffer(10_000)
                if (ii >= 0) {
                    val ib = codec.getInputBuffer(ii)!!
                    ib.clear()
                    val remaining = raw.size - inPos
                    val pts = (inPos / 2L) * 1_000_000L / SAMPLE_RATE
                    if (remaining <= 0) {
                        codec.queueInputBuffer(ii, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val n = minOf(ib.capacity(), remaining, 8192)
                        ib.put(raw, inPos, n)
                        codec.queueInputBuffer(ii, 0, n, pts, 0)
                        inPos += n
                    }
                }
            }
            val oi = codec.dequeueOutputBuffer(info, 10_000)
            if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                started = true
            } else if (oi >= 0) {
                val ob = codec.getOutputBuffer(oi)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && started) {
                    ob.position(info.offset)
                    ob.limit(info.offset + info.size)
                    muxer.writeSampleData(track, ob, info)
                }
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(oi, false)
                if (eos) outDone = true
            }
        }
        codec.stop()
        codec.release()
        if (started) muxer.stop()
        muxer.release()
    }
}

object Mux {
    /** Joins the video-only and audio-only MP4 files into one final MP4. */
    fun merge(video: File, audio: File, out: File) {
        val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val vx = MediaExtractor()
        vx.setDataSource(video.absolutePath)
        val ax = MediaExtractor()
        ax.setDataSource(audio.absolutePath)
        vx.selectTrack(0)
        ax.selectTrack(0)
        val vt = m.addTrack(vx.getTrackFormat(0))
        val at = m.addTrack(ax.getTrackFormat(0))
        m.start()
        val buf = ByteBuffer.allocate(1 shl 20)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val vTime = vx.sampleTime
            val aTime = ax.sampleTime
            if (vTime < 0 && aTime < 0) break
            val useV = aTime < 0 || (vTime in 0..aTime)
            val ex = if (useV) vx else ax
            val tr = if (useV) vt else at
            buf.clear()
            val size = ex.readSampleData(buf, 0)
            if (size < 0) break
            val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            info.set(0, size, ex.sampleTime, flags)
            m.writeSampleData(tr, buf, info)
            ex.advance()
        }
        m.stop()
        m.release()
        vx.release()
        ax.release()
    }
}
