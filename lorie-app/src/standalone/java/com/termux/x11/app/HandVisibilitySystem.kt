package com.termux.x11.app

import com.meta.spatial.core.Query
import com.meta.spatial.core.SystemBase
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.AvatarSystem
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.ControllerType

class HandVisibilitySystem : SystemBase() {
    override fun execute() {
        val body = Query.where { has(AvatarBody.id) }
            .eval()
            .firstOrNull { it.isLocal() && it.getComponent<AvatarBody>().isPlayerControlled }
            ?.getComponent<AvatarBody>()
            ?: return
        val handsTracked = listOf(body.leftHand, body.rightHand)
            .any { it.tryGetComponent<Controller>()?.type == ControllerType.HAND }
        val avatarSystem = systemManager.tryFindSystem<AvatarSystem>() ?: return
        if (avatarSystem.getShowHands() != handsTracked)
            avatarSystem.setShowHands(handsTracked)
    }
}
