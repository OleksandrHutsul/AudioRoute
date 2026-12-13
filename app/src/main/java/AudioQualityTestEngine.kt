package com.oleksandrhutsul.audioroute

import android.Manifest.permission.RECORD_AUDIO
import android.annotation.SuppressLint
import android.media.*
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlin.math.*

const val RATE=48000
fun sample(trial:Trial,frame:Int,channel:Int):Short {
    val t=frame.toDouble()/RATE
    val enabled=when(trial) {
        Trial.Left -> channel==0
        Trial.Right -> channel==1
        Trial.Stereo,Trial.Duplex -> channel==t.toInt()%2
        Trial.Sweep -> true
        else -> false
    }
    if(!enabled) return 0
    val ramp=min(1.0,min(t%1,1-t%1)*80)
    val cycles=if(trial==Trial.Sweep) 200*t+975*t*t else 440*t
    return (1400*ramp*sin(2*PI*cycles)).toInt().toShort()
}

// Foreground-only probe. The service and other apps own their own streams.
class AudioQualityTestEngine(private val engine:Engine) {
    private var job:Job?=null
    private var track:AudioTrack?=null
    private var record:AudioRecord?=null
    private var memory=ShortArray(0)
    private var began=0L
    private val state get()=engine.current
    fun stop(reason:String="Stopped") {
        if(!state.probing) return
        job?.cancel()
        job=null
        releaseMic()
        track?.let { runCatching { it.pause(); it.flush() }; runCatching { it.release() } }
        track=null
        memory.fill(0)
        memory=ShortArray(0)
        val message="$reason · ${SystemClock.elapsedRealtime()-began} ms · ${state.lab}"
        engine.publish(state.copy(probing=false,probeIn=null,probeOut=null,lab=message),"Lab result",message)
    }
    private fun releaseMic() {
        record?.let { runCatching { it.stop() }; runCatching { it.release() } }
        record=null
    }
    @SuppressLint("MissingPermission")
    fun start(plan:Plan,trial:Trial,second:Port?=null) {
        if(state.probing) return
        val error=plan.problem(trial.mic)
        if(error!=null) return engine.problem(error)
        if(state.testing || (trial.mic && state.service && state.strategy==Strategy.Recording))
            return engine.problem("Stop other AudioRoute capture first")
        if(trial.mic && !engine.app.granted(RECORD_AUDIO)) return engine.problem("Microphone permission denied")
        var out=plan.output?:return
        if(trial==Trial.Switch && (second==null || second.id==out.id)) return engine.problem("Select a different second port")
        began=SystemClock.elapsedRealtime()
        val label="${trial.title} · ${plan.describe()}"
        engine.publish(state.copy(probing=true,lab=label,protocol=plan.protocol.name),"Lab request",label)
        job=engine.app.scope.launch {
            try {
                val manager=engine.audio
                val devices=manager.getDevices(AudioManager.GET_DEVICES_ALL)
                fun endpoint(p:Port)=devices.singleOrNull { it.id==p.id }?:error("Port disconnected")
                val voice=plan.protocol==Protocol.Voice
                val t=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(if(voice) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                    .setContentType(if(voice) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(maxOf(19200,AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT)*2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                track=t
                check(t.setPreferredDevice(endpoint(out))) { "Output request rejected" }
                if(trial.mic) {
                    val r=AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()).build()
                    record=r
                    check(r.setPreferredDevice(endpoint(checkNotNull(plan.input)))) { "Input request rejected" }
                    r.startRecording()
                    check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING) { "Capture did not start" }
                    memory=ShortArray(if(trial==Trial.Replay) RATE*3 else 4800)
                }
                t.play()
                val block=ShortArray(1920)
                var frames=0
                var stored=0
                var ready=false
                var prior=""
                var nextUpdate=0L
                var changed=0
                var lastProgress=began
                var captured=0
                var lastHead=0
                var lastCapture=began
                val length=when(trial) { Trial.Stability->60; Trial.Duplex->10; Trial.Replay->3; else->4 }
                var drainUntil=0L
                var deadline=began+2000
                var switched=false
                while(isActive) {
                    val now=SystemClock.elapsedRealtime()
                    if(trial==Trial.Switch && !switched && frames>=2*RATE) {
                        out=checkNotNull(second)
                        check(t.setPreferredDevice(endpoint(out))) { "Second output rejected" }
                        engine.log("Lab switch request",kind(out.type))
                        switched=true
                        ready=false
                        deadline=now+2000
                    }
                    val r=record
                    val actual=t.routedDevice?.port()
                    val input=r?.routedDevice?.port()
                    val muted=r?.activeRecordingConfiguration?.isClientSilenced
                    val matches=actual?.id==out.id && (r==null || input?.id==plan.input?.id && input!=null && muted==false)
                    val route="out ${actual?.let { kind(it.type) }?:"?"} ${verifyPort(out.id,actual?.id)}"+
                        if(r!=null) " · in ${input?.let { kind(it.type) }?:"?"} ${verifyPort(plan.input!!.id,input?.id)} · silenced $muted" else ""
                    if(route!=prior || now>=nextUpdate) {
                        nextUpdate=now+500
                        if(prior!="" && route!=prior) changed++
                        val detail="$label\n$route\nPCM16 · ${t.sampleRate} Hz × ${t.channelCount}"+
                            (if(trial.mic) " · mic $RATE Hz × 1" else "")+
                            "\nUnderruns ${t.underrunCount} · changes $changed · elapsed ${now-began} ms"
                        engine.publish(state.copy(probeOut=actual,probeIn=if(muted==false) input else null,lab=detail),
                            if(route!=prior)"Lab route" else "",route)
                        prior=route
                    }
                    if(muted==true) error("Microphone silenced")
                    if(!matches && (ready || now>deadline)) error("Requested routes not verified. No fallback")
                    if(matches) ready=true
                    check(t.playState==AudioTrack.PLAYSTATE_PLAYING) { "Playback interrupted" }
                    if(t.playbackHeadPosition!=lastHead) { lastHead=t.playbackHeadPosition; lastProgress=now }
                    check(now-lastProgress<2500) { "Playback stalled" }
                    check(now-began<(length+10)*1000L) { "Probe timeout" }
                    if(r!=null) {
                        val pos=if(trial==Trial.Replay && matches) stored else 0
                        val n=r.read(memory,pos,memory.size-pos,AudioRecord.READ_NON_BLOCKING)
                        check(n>=0) { "Read failed $n" }
                        if(matches && n>0) { captured+=n; lastCapture=now }
                        check(now-lastCapture<3000) { "Capture stalled" }
                        if(trial==Trial.Replay && matches) {
                            stored+=n
                            if(stored==memory.size) { releaseMic(); prior="" }
                        } else memory.fill(0)
                    }
                    if(frames>=RATE*length) {
                        if(drainUntil==0L) drainUntil=now+250
                        if(now>=drainUntil) {
                            check(!trial.mic || captured>0) { "No microphone samples" }
                            stop("Completed · own stream")
                            return@launch
                        }
                    } else {
                        val audible=matches && (trial!=Trial.Replay || record==null)
                        for(i in block.indices) {
                            val frame=frames+i/2
                            block[i]=when {
                                !audible || frame>=length*RATE -> 0
                                trial==Trial.Replay -> (memory[frame]/2).toShort()
                                else -> sample(trial,frame,i%2)
                            }
                        }
                        val n=t.write(block,0,block.size,AudioTrack.WRITE_NON_BLOCKING)
                        check(n>=0) { "Write failed $n" }
                        if(audible) frames+=n/2
                    }
                    delay(12)
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                val reason=if(e is IllegalStateException && e.stackTrace.firstOrNull()?.className?.startsWith(javaClass.name)==true)
                    e.message.orEmpty() else e.javaClass.simpleName
                stop("Interrupted · $reason")
            }
        }
    }
}
