package com.oleksandrhutsul.audioroute

import android.media.*
import android.annotation.SuppressLint
import android.Manifest.permission.RECORD_AUDIO
import kotlinx.coroutines.*
import kotlin.math.*

class Mic(private val engine:Engine) {
    private var task:Job?=null
    private var recorder:AudioRecord?=null
    private val state get()=engine.current
    @SuppressLint("MissingPermission")
    fun start(port:Port?) {
        if(state.testing) return
        if(state.probing) return engine.problem("Stop the Protocol Lab test first")
        if(state.service && state.strategy==Strategy.Recording) return engine.problem("Stop recording-assisted routing first")
        if(!engine.app.granted(RECORD_AUDIO)) return engine.problem("Microphone permission required")
        engine.log("Test AudioRecord initializing")
        engine.publish(state.copy(testing=true,actual=null,preferred=port?.label?:"System",
            format="Initializing",error=""),"Test started")
        task=engine.app.scope.launch {
            try {
                val r=AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .build()
                recorder=r
                check(r.state==AudioRecord.STATE_INITIALIZED) { "Recorder unavailable" }
                if(port!=null) {
                    val d=engine.audio.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id==port.id }
                    check(d!=null && r.setPreferredDevice(d)) { "Input preference rejected or disconnected" }
                }
                r.startRecording()
                check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING) { "Capture did not start" }
                engine.log("Test AudioRecord recording")
                val samples=ShortArray(2400)
                val format="${r.sampleRate} Hz · ${r.channelCount} channel · PCM16"
                while(isActive) {
                    val count=withContext(Dispatchers.IO){ r.read(samples,0,samples.size,AudioRecord.READ_NON_BLOCKING) }
                    check(count>=0) { "Audio read error $count" }
                    val silenced=r.activeRecordingConfiguration?.isClientSilenced==true
                    val input=if(silenced) null else r.routedDevice?.port()
                    val changed=input!=state.actual
                    val peak=(0 until count).maxOfOrNull { abs(samples[it].toInt()) }?:0
                    val level=((20*log10(max(1,peak)/32768.0)+60)/60).coerceIn(0.0,1.0).toFloat()
                    val next=state.copy(actual=input,level=level,format=format+if(silenced)" · silenced by Android" else "",
                        verifiedAt=if(input!=null && changed) System.currentTimeMillis() else state.verifiedAt)
                    engine.publish(next,when {
                        !changed -> ""
                        input==null -> "Recording route lost"
                        else -> Phase.Verified.name
                    },if(port==null) "system" else if(input?.id==port.id) "matched" else "different or unavailable")
                    delay(45)
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                engine.problem(if(e is IllegalStateException && e.message?.startsWith("Audio read")==true)
                    e.message!! else "Capture failed · ${e.javaClass.simpleName}. Check input and microphone privacy.")
                stop()
            }
        }
    }
    fun stop() {
        if(!state.testing) return
        task?.cancel()
        recorder?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }.onFailure { engine.problem("Recorder release failed") }
        }
        recorder=null
        engine.publish(state.copy(actual=null,level=0f,testing=false,format=""),"Test AudioRecord stopped")
    }
}
