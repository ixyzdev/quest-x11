package com.termux.x11.app

import com.meta.spatial.core.SystemBase
import com.termux.x11.LorieApp

class SceneFrameSystem : SystemBase() {
    override fun execute() {
        LorieApp.sceneFrame()
    }
}
