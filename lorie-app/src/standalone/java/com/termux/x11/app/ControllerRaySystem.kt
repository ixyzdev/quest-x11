package com.termux.x11.app

import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Color4
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Query
import com.meta.spatial.core.SystemBase
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkSystem
import com.meta.spatial.runtime.PointerEvent
import com.meta.spatial.runtime.PointerEventType
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.Box
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.ControllerType
import com.meta.spatial.toolkit.Material
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.TransformParent
import com.meta.spatial.toolkit.Visible

class ControllerRaySystem(var enabled: Boolean) : SystemBase() {
    private val rays = mutableMapOf<Entity, Entity>()
    private val localDirections = mutableMapOf<Entity, Vector3>()
    private val hoverPoints = mutableMapOf<Entity, Vector3>()
    private var observing = false

    override fun execute() {
        observePointer()
        val body = Query.where { has(AvatarBody.id) }
            .eval()
            .firstOrNull { it.isLocal() && it.getComponent<AvatarBody>().isPlayerControlled }
            ?.getComponent<AvatarBody>()
            ?: return
        for (hand in listOf(body.leftHand, body.rightHand)) {
            if (!hand.hasComponent<Transform>()) continue
            val controller = hand.tryGetComponent<Controller>()
            val held = enabled && controller != null && controller.isActive && controller.type == ControllerType.CONTROLLER
            val ray = rays.getOrPut(hand) { createRay(hand) }
            if (ray.getComponent<Visible>().isVisible != held)
                ray.setComponent(Visible(held))
            if (held) aim(ray, hand)
        }
    }

    private fun observePointer() {
        if (observing) return
        val isdk = systemManager.tryFindSystem<IsdkSystem>() ?: return
        isdk.registerObserver(::onPointerEvent)
        observing = true
    }

    private fun onPointerEvent(event: PointerEvent) {
        val source = event.source
        when (event.type) {
            PointerEventType.Hover.id, PointerEventType.Move.id -> {
                val origin = source.tryGetComponent<Transform>()?.transform ?: return
                val hit = event.hitInfo.point
                if ((hit - origin.t).length() < START) return
                if (event.type == PointerEventType.Hover.id && source !in rays) Log.i("QuestX11Ray", "pointer source $source is not a hand")
                hoverPoints[source] = hit
                localDirections[source] = (origin.q.inverse() * (hit - origin.t)).normalize()
            }
            PointerEventType.Unhover.id, PointerEventType.Cancel.id -> hoverPoints.remove(source)
        }
    }

    private fun aim(ray: Entity, hand: Entity) {
        val origin = hand.getComponent<Transform>().transform
        val localDirection = localDirections[hand] ?: FORWARD
        val hoverPoint = hoverPoints[hand]
        val length = if (hoverPoint != null) (hoverPoint - origin.t).length() else length(origin, localDirection)
        ray.setComponent(Transform(Pose(Vector3(0f), rotationFromForward(localDirection))))
        ray.setComponent(Scale(Vector3(1f, 1f, length)))
    }

    private fun rotationFromForward(direction: Vector3): Quaternion {
        val angle = FORWARD.angleBetweenDegrees(direction)
        if (angle < 0.01f) return Quaternion()
        return Quaternion.fromAxisAngle(FORWARD.cross(direction), angle)
    }

    private fun length(origin: Pose, localDirection: Vector3): Float {
        val direction = (origin.q * localDirection).normalize()
        val start = origin.t + direction * START
        val hit = getScene().lineSegmentIntersect(start, origin.t + direction * LENGTH) ?: return LENGTH
        return START + (hit.point - start).length()
    }

    private fun createRay(hand: Entity) = Entity.create(
        listOf(
            Mesh(Uri.parse("mesh://box"), MeshCollision.NoCollision),
            Box(Vector3(-HALF_WIDTH, -HALF_WIDTH, 0f), Vector3(HALF_WIDTH, HALF_WIDTH, 1f)),
            Material().apply {
                baseColor = Color4(0.85f, 0.9f, 1f, 1f)
                unlit = true
            },
            Transform(Pose()),
            Scale(Vector3(1f, 1f, LENGTH)),
            TransformParent(hand),
            Visible(false),
        ),
    )

    private companion object {
        val FORWARD = Vector3(0f, 0f, 1f)
        const val HALF_WIDTH = 0.0008f
        const val START = 0.05f
        const val LENGTH = 3f
    }
}
