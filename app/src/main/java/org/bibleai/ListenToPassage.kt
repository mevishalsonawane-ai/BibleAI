package org.bibleai

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

@Composable
fun ListenToPassage(edition: Edition, rows: List<Passage>, selected: Passage) {
    val context=LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Checking installed reading voices…") }
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(edition.languageTag) {
        val handler=android.os.Handler(context.mainLooper)
        var active=true
        var reader:TextToSpeech?=null
        reader=TextToSpeech(context.applicationContext) { result ->
            handler.post {
                if(active) {
                    val tts=reader
                    val voice=if(result==TextToSpeech.SUCCESS) tts?.voices.orEmpty().filter {
                        it.locale.language==Locale.forLanguageTag(edition.languageTag).language &&
                        !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                    }.maxByOrNull { it.quality } else null
                    ready=voice!=null && tts?.setVoice(voice)==TextToSpeech.SUCCESS
                    status=if(ready) t("Read aloud in {0}", edition.language) else t("No installed offline voice for {0}.", edition.language)
                }
            }
        }
        reader.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(id:String) {}
            override fun onDone(id:String) { if(id=="last") handler.post { if(active) playing=false } }
            @Deprecated("Android callback") override fun onError(id:String) { handler.post { if(active) {playing=false;status=t("This voice could not read the passage.")} } }
        })
        engine=reader
        onDispose { active=false; reader.stop();reader.shutdown() }
    }
    Text(status)
    fun speak(passages:List<Passage>) {
        val tts=engine ?: return
        val texts=passages.flatMap { it.text.chunked(TextToSpeech.getMaxSpeechInputLength()) }
        playing=texts.isNotEmpty()
        for((index,text) in texts.withIndex()) {
            val id=if(index==texts.lastIndex) "last" else index.toString()
            if(tts.speak(text,if(index==0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.ERROR) {
                tts.stop();playing=false;status=t("This voice could not read the passage.");break
            }
        }
    }
    if(ready) {
        if(playing) Button(onClick={engine?.stop();playing=false}){Text(t("Stop reading"))}
        else {
            Button(onClick={speak(listOf(selected))}){Text(t("Read selected verse"))}
            TextButton(onClick={speak(rows.dropWhile { it.key!=selected.key })}){Text(t("Read to end of chapter"))}
        }
    }
}
