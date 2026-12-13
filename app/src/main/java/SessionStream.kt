package com.oleksandrhutsul.audioroute

import android.annotation.SuppressLint
import android.media.*
import android.os.SystemClock
import kotlinx.coroutines.*

/** Owned by RouteService. Lifecycle and observations run on main. Only bounded
 * nonblocking transfers run on IO, serialized against native release. */
class SessionStream(private val engine:Engine, private val scope:CoroutineScope) {
    private var track:AudioTrack?=null
    private var record:AudioRecord?=null
    private var worker:Job?=null
    private val lock=Any()
    private fun status(value:String, input:Port?=null) {
        val s=engine.current
        val media=track?.let { runCatching { it.routedDevice?.port() }.getOrNull() }
        if(s.stream!=value || s.capture!=input || s.media!=media) engine.publish(s.copy(stream=value,capture=input,media=media,
            verifiedAt=if(input!=null && s.capture!=input) System.currentTimeMillis() else s.verifiedAt),"Stream",value)
    }
    @SuppressLint("MissingPermission")
    fun start(strategy:Strategy) {
        if(strategy==Strategy.Passive) return
        val playback=strategy==Strategy.Playback
        val mask=if(playback) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_IN_MONO
        val pcm=AudioFormat.ENCODING_PCM_16BIT
        fun minimum(rate:Int)=if(playback) AudioTrack.getMinBufferSize(rate,mask,pcm)
            else AudioRecord.getMinBufferSize(rate,mask,pcm)
        val rate=listOf(48000,44100,16000).firstOrNull { minimum(it)>0 }
            ?: throw UnsupportedOperationException("No mono PCM16 format")
        val buffer=maxOf(minimum(rate)*2,rate/5)
        val format=AudioFormat.Builder().setChannelMask(mask).setSampleRate(rate).setEncoding(pcm).build()
        if(playback) {
            status("AudioTrack initializing · $rate Hz")
            val t=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(format).setBufferSizeInBytes(buffer).setTransferMode(AudioTrack.MODE_STREAM).build()
            track=t
            check(t.state==AudioTrack.STATE_INITIALIZED)
            t.play()
            check(t.playState==AudioTrack.PLAYSTATE_PLAYING)
            status("AudioTrack playing · ${t.sampleRate} Hz · session ${t.audioSessionId}")
        } else {
            status("AudioRecord initializing · $rate Hz")
            val r=AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(format).setBufferSizeInBytes(buffer).build()
            record=r
            check(r.state==AudioRecord.STATE_INITIALIZED)
            r.startRecording()
            check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING)
            status("AudioRecord recording · ${r.sampleRate} Hz · session ${r.audioSessionId}")
        }
        val t=track
        val r=record
        worker=scope.launch(Dispatchers.IO) {
            val data=ShortArray(rate/25)
            var next=0L
            var lastSample=0L
            var lastFrames=0
            var lastAdvance=SystemClock.elapsedRealtime()
            var lastProgress=SystemClock.elapsedRealtime()
            try {
                while(isActive) {
                    val count=synchronized(lock) {
                        ensureActive()
                        t?.write(data,0,data.size,AudioTrack.WRITE_NON_BLOCKING)
                            ?: r!!.read(data,0,data.size,AudioRecord.READ_NON_BLOCKING)
                    }
                    if(r!=null) data.fill(0)
                    check(count>=0) { "PCM error $count" }
                    val now=SystemClock.elapsedRealtime()
                    if(count>0) lastProgress=now
                    check(now-lastProgress<4000) { "PCM stalled" }
                    if(now>=next) {
                        val sample=now-lastSample>=10000L || lastSample==0L
                        if(sample) lastSample=now
                        next=now+500
                        withContext(Dispatchers.Main) {
                            ensureActive()
                            if(t!=null) {
                                check(t.playState==AudioTrack.PLAYSTATE_PLAYING)
                                val frames=t.playbackHeadPosition
                                if(frames!=lastFrames) { lastFrames=frames; lastAdvance=now }
                                if(sample) engine.log("Playback sample","session=${t.audioSessionId} usage=${t.audioAttributes.usage} frames=${t.playbackHeadPosition} underruns=${t.underrunCount}")
                                status("AudioTrack · ${t.sampleRate} Hz · ${t.routedDevice?.let { kind(it.type) }?:"pending"} · ${if(now-lastAdvance>=2000)"frames stalled" else if(frames!=0)"frames advancing" else "buffering"}")
                            } else if(r!=null) {
                                check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                                val config=r.activeRecordingConfiguration
                                val silenced=config?.isClientSilenced
                                if(sample) engine.log("Capture sample","session=${r.audioSessionId} source=${r.audioSource} silenced=$silenced")
                                status("AudioRecord · ${r.sampleRate} Hz · "+when(silenced) {
                                    true -> "silenced by Android · possible contention"
                                    false -> "recording"
                                    null -> "capture policy unknown"
                                },if(silenced==false) r.routedDevice?.port() else null)
                            }
                        }
                    }
                    delay(20)
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                withContext(Dispatchers.Main) {
                    ensureActive()
                    engine.finish(Phase.StreamFailed,"Communication stream stopped · ${e.javaClass.simpleName}")
                }
            } finally { data.fill(0) }
        }
    }
    fun close():List<String> = buildList {
        worker?.cancel()
        worker=null
        synchronized(lock) {
            track?.let {
                runCatching { it.pause(); it.flush(); it.stop() }.onFailure { add("AudioTrack stop failed") }
                runCatching { it.release() }.onFailure { add("AudioTrack release failed") }
                status("AudioTrack stopped")
            }
            record?.let {
                runCatching { it.stop() }.onFailure { add("AudioRecord stop failed") }
                runCatching { it.release() }.onFailure { add("AudioRecord release failed") }
                status("AudioRecord stopped")
            }
            track=null
            record=null
        }
    }
}
