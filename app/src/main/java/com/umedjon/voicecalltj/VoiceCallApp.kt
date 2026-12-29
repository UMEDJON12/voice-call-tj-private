package com.umedjon.voicecalltj

import android.app.Application
import com.umedjon.voicecalltj.data.PrefsStore
import com.umedjon.voicecalltj.tinyasr.TinyAsrModels
import com.umedjon.voicecalltj.updates.Updates
import com.umedjon.voicecalltj.util.TtsHelper

class VoiceCallApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PrefsStore.init(this)
        TtsHelper.init(this)
        TinyAsrModels.init(this)
        Updates.initialize(this)
    }
}
