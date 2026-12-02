package com.peta.workspace

import android.app.Application
import com.peta.workspace.agent.AgentService
import com.peta.workspace.core.PetaPaths

class PetaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        AgentService.ensureChannel(this)
        PetaPaths.appRoot(this)
        PetaPaths.defaultWorkspace(this)
    }

    companion object {
        @Volatile lateinit var instance: PetaApp
            private set
    }
}
