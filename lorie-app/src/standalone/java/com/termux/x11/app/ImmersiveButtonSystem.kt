package com.termux.x11.app

import com.meta.spatial.core.Query
import com.meta.spatial.core.SystemBase
import com.meta.spatial.runtime.ButtonBits
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.Controller

class ImmersiveButtonSystem(private val onButton: (String, Boolean) -> Unit) : SystemBase() {
    private val leftButtons = mapOf(
        ButtonBits.ButtonX to "X",
        ButtonBits.ButtonY to "Y",
        ButtonBits.ButtonThumbLU to "Left stick up",
        ButtonBits.ButtonThumbLD to "Left stick down",
        ButtonBits.ButtonThumbLL to "Left stick left",
        ButtonBits.ButtonThumbLR to "Left stick right",
        ButtonBits.ButtonThumbLClick to "Left stick press",
        ButtonBits.ButtonSqueezeL to "Left grip",
    )
    private val rightButtons = mapOf(
        ButtonBits.ButtonA to "A",
        ButtonBits.ButtonB to "B",
        ButtonBits.ButtonThumbRU to "Right stick up",
        ButtonBits.ButtonThumbRD to "Right stick down",
        ButtonBits.ButtonThumbRL to "Right stick left",
        ButtonBits.ButtonThumbRR to "Right stick right",
        ButtonBits.ButtonThumbRClick to "Right stick press",
        ButtonBits.ButtonSqueezeR to "Right grip",
    )

    override fun execute() {
        val avatar = Query.where { has(AvatarBody.id) }
            .eval()
            .firstOrNull { it.isLocal() && it.getComponent<AvatarBody>().isPlayerControlled }
            ?: return
        val body = avatar.getComponent<AvatarBody>()
        body.leftHand.tryGetComponent<Controller>()?.let { read(it, leftButtons) }
        body.rightHand.tryGetComponent<Controller>()?.let { read(it, rightButtons) }
    }

    private fun read(controller: Controller, buttons: Map<Int, String>) {
        for ((bit, button) in buttons)
            if ((controller.changedButtons and bit) != 0)
                onButton(button, (controller.buttonState and bit) != 0)
    }
}
