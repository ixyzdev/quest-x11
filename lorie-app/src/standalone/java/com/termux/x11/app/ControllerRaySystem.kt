package com.termux.x11.app

import android.net.Uri
import com.meta.spatial.core.Color4
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Query
import com.meta.spatial.core.SystemBase
import com.meta.spatial.core.Vector3
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.Box
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.ControllerType
import com.meta.spatial.toolkit.Material
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.TransformParent
import com.meta.spatial.toolkit.Visible

class ControllerRaySystem : SystemBase() {
    private val rays = mutableMapOf<Entity, Entity>()

    override fun execute() {
        val body = Query.where { has(AvatarBody.id) }
            .eval()
            .firstOrNull { it.isLocal() && it.getComponent<AvatarBody>().isPlayerControlled }
            ?.getComponent<AvatarBody>()
            ?: return
        for (hand in listOf(body.leftHand, body.rightHand)) {
            if (!hand.hasComponent<Transform>()) continue
            val controller = hand.tryGetComponent<Controller>()
            val held = controller != null && controller.isActive && controller.type == ControllerType.CONTROLLER
            val ray = rays.getOrPut(hand) { createRay(hand) }
            if (ray.getComponent<Visible>().isVisible != held)
                ray.setComponent(Visible(held))
        }
    }

    private fun createRay(hand: Entity) = Entity.create(
        listOf(
            Mesh(Uri.parse("mesh://box"), MeshCollision.NoCollision),
            Box(Vector3(-HALF_WIDTH, -HALF_WIDTH, 0f), Vector3(HALF_WIDTH, HALF_WIDTH, LENGTH)),
            Material().apply {
                baseColor = Color4(0.85f, 0.9f, 1f, 1f)
                unlit = true
            },
            Transform(Pose()),
            TransformParent(hand),
            Visible(false),
        ),
    )

    private companion object {
        const val HALF_WIDTH = 0.0008f
        const val LENGTH = 3f
    }
}
