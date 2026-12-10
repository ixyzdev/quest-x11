package com.termux.x11.app

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.CompoundButton
import com.meta.spatial.core.Color4
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkPanelResize
import com.meta.spatial.isdk.ResizeMode
import com.meta.spatial.runtime.LayerConfig
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.AvatarSystem
import com.meta.spatial.toolkit.DpDisplayOptions
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.Hittable
import com.meta.spatial.toolkit.IntentPanelRegistration
import com.meta.spatial.toolkit.LayoutXMLPanelRegistration
import com.meta.spatial.toolkit.Material
import com.meta.spatial.toolkit.MediaPanelRenderOptions
import com.meta.spatial.toolkit.MediaPanelSettings
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Panel
import com.meta.spatial.toolkit.PanelRegistration
import com.meta.spatial.toolkit.PanelSettings
import com.meta.spatial.toolkit.PixelDisplayOptions
import com.meta.spatial.toolkit.QuadShapeOptions
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.TransformParent
import com.meta.spatial.toolkit.UIPanelSettings
import com.meta.spatial.toolkit.VideoSurfacePanelRegistration
import com.meta.spatial.toolkit.Visible
import com.meta.spatial.vr.LocomotionSystem
import com.meta.spatial.vr.VRFeature
import com.termux.x11.LorieApp
import com.termux.x11.MainActivity
import com.termux.x11.QxDesktopStarter
import com.termux.x11.input.ControllerButtons
import com.termux.x11.utils.SceneExtraKeys
import com.termux.x11.utils.SceneKeyboard
import java.util.function.Consumer

class ImmersiveActivity : AppSystemActivity() {
    private val desktops = linkedMapOf<String, Entity>()
    private val desktopSurfaces = mutableMapOf<String, Entity>()
    private var menu: Entity? = null
    private var skybox: Entity? = null
    private var menuVisible = false
    private val viewerReady = ViewerReadySystem(::placeInFrontOf)
    private var placedWhileWorn = false
    private var menuRows: View? = null
    private var shutDownConfirmation: View? = null
    private var extraKeys: Entity? = null
    private var extraKeysVisible = false
    private var keyboard: Entity? = null
    private var keyboardVisible = false
    private var settingsPanel: Entity? = null
    private var settingsComponent: ComponentName? = null
    private var settingsTaskId: Int? = null
    private val settingsActivities = mutableListOf<Activity>()
    private val panelLifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (settingsTaskId == null && activity.componentName == settingsComponent) settingsTaskId = activity.taskId
            if (activity.taskId == settingsTaskId) settingsActivities += activity
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (settingsActivities.remove(activity) && settingsActivities.isEmpty()) closeSettings()
            if (activity.isFinishing && activity.componentName.className == TAGGED_DESKTOP) {
                desktops.remove(LorieApp.tagOf(activity.intent))?.destroy()
            }
            if (activity.isFinishing && activity.componentName.className in setOf(TAGGED_DESKTOP, MainActivity::class.java.name)) {
                desktopSurfaces.remove(LorieApp.tagOf(activity.intent))?.destroy()
            }
        }

        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    }

    override fun registerFeatures(): List<SpatialFeature> = listOf(VRFeature(this))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        application.registerActivityLifecycleCallbacks(panelLifecycle)
        (application as LorieApp).sceneWindowOpener = Consumer { openWindow(it) }
        (application as LorieApp).sceneExtraKeysVisibility = Consumer { showExtraKeys(it) }
        val controllerRay = ControllerRaySystem((application as LorieApp).alwaysShowControllerRay(this))
        (application as LorieApp).scenePreferencesChanged = Consumer {
            when (it) {
                "displayRefreshRate" -> applyRefreshRate()
                "controllerRay" -> controllerRay.enabled = (application as LorieApp).alwaysShowControllerRay(this)
            }
        }
        (application as LorieApp).sceneKeyboardToggle = Runnable { toggleKeyboard() }
        (application as LorieApp).sceneSurfaceRequest =
            LorieApp.SceneSurfaceRequest { tag, width, height -> showDesktopSurface(tag, width, height) }
        systemManager.registerSystem(MenuButtonSystem(::toggleMenu))
        systemManager.registerSystem(SceneFrameSystem())
        systemManager.registerSystem(HandVisibilitySystem())
        systemManager.registerSystem(controllerRay)
        systemManager.registerSystem(ImmersiveButtonSystem { button, down ->
            ControllerButtons.pressImmersive(applicationContext, button, down)
        })
    }

    override fun registerPanels(): List<PanelRegistration> = listOf(
        IntentPanelRegistration(
            R.id.desktop_panel,
            { Intent(this, MainActivity::class.java).putExtra(LorieApp.EXTRA_SCENE_PANEL, true) },
            { desktopPanelSettings() },
        ),
        LayoutXMLPanelRegistration(
            R.id.menu_panel,
            layoutIdCreator = { _ -> R.layout.immersive_menu },
            settingsCreator = { _ ->
                val menuSettings = UIPanelSettings(
                    shape = QuadShapeOptions(width = 0.5f, height = 0.63f),
                    display = DpDisplayOptions(width = 500f, height = 630f),
                )
                object : PanelSettings {
                    override fun toPanelConfigOptions() = menuSettings.toPanelConfigOptions().apply {
                        layerConfig = (layerConfig ?: LayerConfig()).apply { zIndex = MENU_Z_INDEX }
                    }
                }
            },
            panelSetupWithRootView = { rootView, _, _ ->
                val roomSwitch = rootView.findViewById<CompoundButton>(R.id.passthrough_switch)
                roomSwitch?.setOnCheckedChangeListener { _, checked -> showRoom(checked) }
                rootView.findViewById<View>(R.id.room_row)?.setOnClickListener { roomSwitch?.toggle() }
                rootView.findViewById<View>(R.id.settings_button)?.setOnClickListener { openPreferences() }
                rootView.findViewById<View>(R.id.displays_button)?.setOnClickListener { openDisplays() }
                rootView.findViewById<View>(R.id.keyboard_button)?.setOnClickListener { LorieApp.toggleKeyboard() }
                rootView.findViewById<View>(R.id.pop_out_button)?.setOnClickListener { QxDesktopStarter.popOut(this@ImmersiveActivity) }
                rootView.findViewById<View>(R.id.controller_buttons_button)
                    ?.setOnClickListener { openControllerButtons() }
                menuRows = rootView.findViewById(R.id.menu_rows)
                shutDownConfirmation = rootView.findViewById(R.id.shut_down_confirmation)
                rootView.findViewById<View>(R.id.shut_down_button)?.setOnClickListener { confirmShutDown(true) }
                rootView.findViewById<View>(R.id.shut_down_cancel)?.setOnClickListener { confirmShutDown(false) }
                rootView.findViewById<View>(R.id.shut_down_confirm)?.setOnClickListener { shutDownEverything() }
            },
        ),
        LayoutXMLPanelRegistration(
            R.id.extra_keys_panel,
            layoutIdCreator = { _ -> com.termux.x11.R.layout.lorie_view_terminal_toolbar_extra_keys },
            settingsCreator = { _ ->
                UIPanelSettings(
                    shape = QuadShapeOptions(width = 1.2f, height = 0.12f),
                    display = DpDisplayOptions(width = 1280f, height = 128f),
                )
            },
            panelSetupWithRootView = { rootView, _, _ -> SceneExtraKeys.bind(rootView) },
        ),
        LayoutXMLPanelRegistration(
            R.id.keyboard_panel,
            layoutIdCreator = { _ -> com.termux.x11.R.layout.lorie_view_terminal_toolbar_extra_keys },
            settingsCreator = { _ ->
                UIPanelSettings(
                    shape = QuadShapeOptions(width = 1.2f, height = 0.45f),
                    display = DpDisplayOptions(width = 1200f, height = 450f),
                )
            },
            panelSetupWithRootView = { rootView, _, _ -> SceneKeyboard.bind(rootView) },
        ),
    )

    override fun onSceneReady() {
        super.onSceneReady()
        scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
        applyRefreshRate()
        skybox = Entity.create(
            listOf(
                Mesh(Uri.parse("mesh://skybox"), MeshCollision.NoCollision),
                Material().apply {
                    baseColor = Color4(0.05f, 0.07f, 0.12f, 1f)
                    unlit = true
                },
                Transform(Pose()),
            ),
        )
        showRoom(true)
        systemManager.tryFindSystem<LocomotionSystem>()?.enableLocomotion(false)
        systemManager.tryFindSystem<AvatarSystem>()?.setShowControllers(false)
        desktops[""] = createDesktop(R.id.desktop_panel)
        for (tag in (application as LorieApp).displayTags + LorieApp.tagOf(intent) - "") {
            desktops[tag] = createDesktop(registerDesktopPanel(tag))
        }
        menu = Entity.create(
            listOf(
                Panel(R.id.menu_panel),
                Transform(Pose(Vector3(0f, 0.7f, 1.2f))),
                Grabbable(),
                Visible(false),
            ),
        )
        extraKeys = Entity.create(
            listOf(
                Panel(R.id.extra_keys_panel),
                Transform(Pose(Vector3(0f, 0.5f, 1.2f))),
                Grabbable(),
                Visible(extraKeysVisible),
            ),
        )
        keyboard = Entity.create(
            listOf(
                Panel(R.id.keyboard_panel),
                Transform(Pose(Vector3(0f, 0.6f, 1f))),
                Grabbable(),
                Visible(false),
            ),
        )
        systemManager.registerSystem(viewerReady)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (desktops.isNotEmpty()) openDesktop(LorieApp.tagOf(intent))
    }

    override fun onDestroy() {
        (application as LorieApp).sceneWindowOpener = null
        (application as LorieApp).sceneExtraKeysVisibility = null
        (application as LorieApp).scenePreferencesChanged = null
        (application as LorieApp).sceneKeyboardToggle = null
        (application as LorieApp).sceneSurfaceRequest = null
        application.unregisterActivityLifecycleCallbacks(panelLifecycle)
        super.onDestroy()
    }

    private fun desktopPanelSettings() = UIPanelSettings(
        shape = QuadShapeOptions(width = 1.6f, height = 0.96f),
        display = DpDisplayOptions(width = 1280f, height = 768f),
    )

    private fun registerDesktopPanel(tag: String): Int {
        val panelId = View.generateViewId()
        registerPanel(
            IntentPanelRegistration(
                panelId,
                { Intent().setClassName(this, TAGGED_DESKTOP).setData(Uri.parse(tag)).putExtra(LorieApp.EXTRA_SCENE_PANEL, true) },
                { desktopPanelSettings() },
            ),
        )
        return panelId
    }

    private fun openDesktop(tag: String) {
        if (tag.isEmpty() || tag in desktops) return
        val viewerFacing = scene.getViewerPose().removePitchAndRoll()
        val desktopPosition = viewerFacing.t + viewerFacing.forward() * 1.3f
        desktops[tag] = createDesktop(registerDesktopPanel(tag)).apply {
            setComponent(Transform(Pose(desktopPosition, viewerFacing.q)))
        }
    }

    private fun createDesktop(panelId: Int) = Entity.create(
        listOfNotNull(
            Panel(panelId),
            Transform(Pose(Vector3(0f, 1.3f, 1.5f))),
            Grabbable(),
            IsdkPanelResize(
                resizeMode = if ((application as LorieApp).directDesktopRendering(this)) ResizeMode.Simple else ResizeMode.Relayout,
            ),
        ),
    )

    private fun showDesktopSurface(tag: String, width: Int, height: Int) {
        desktopSurfaces.remove(tag)?.destroy()
        val desktop = desktops[tag] ?: return
        if (width <= 0 || height <= 0) return
        val panelId = View.generateViewId()
        registerPanel(
            VideoSurfacePanelRegistration(
                panelId,
                surfaceConsumer = { _, surface -> LorieApp.showOnSceneSurface(tag, surface) },
                settingsCreator = {
                    MediaPanelSettings(
                        shape = QuadShapeOptions(width = 1.6f, height = 0.96f),
                        display = PixelDisplayOptions(width = width, height = height),
                        rendering = MediaPanelRenderOptions(),
                    )
                },
            ),
        )
        desktopSurfaces[tag] = Entity.create(
            listOf(
                Panel(panelId),
                Hittable(MeshCollision.NoCollision),
                Transform(Pose(Vector3(0f, 0f, -0.01f))),
                TransformParent(desktop),
            ),
        )
    }

    private fun placeInFrontOf(viewerPose: Pose) {
        val viewerFacing = viewerPose.removePitchAndRoll()
        desktops.values.forEachIndexed { index, desktop ->
            val yaw = (index - (desktops.size - 1) / 2f) * 60f
            val desktopFacing = Pose(viewerFacing.t, viewerFacing.q * Quaternion(0f, yaw, 0f))
            val desktopPosition = desktopFacing.t + desktopFacing.forward() * 1.5f
            desktop.setComponent(Transform(Pose(desktopPosition, desktopFacing.q)))
        }
        val extraKeysPosition = viewerFacing.t + viewerFacing.forward() * 1.2f + Vector3(0f, -0.8f, 0f)
        extraKeys?.setComponent(Transform(Pose(extraKeysPosition, viewerFacing.q)))
    }

    override fun onHMDMounted() {
        super.onHMDMounted()
        Log.i("QuestX11Scene", "headset worn, placed while worn $placedWhileWorn")
        if (placedWhileWorn) return
        placedWhileWorn = true
        viewerReady.placeAgain()
    }

    override fun onRecenter(isUserInitiated: Boolean) {
        super.onRecenter(isUserInitiated)
        Log.i("QuestX11Scene", "recentered, user initiated $isUserInitiated")
        viewerReady.placeAgain()
    }

    override fun onVRReady() {
        super.onVRReady()
        applyRefreshRate()
    }

    private fun applyRefreshRate() {
        val requestedRate = (application as LorieApp).sceneRefreshRate(this)
        val exactApplied = scene.requestExactDisplayRate(requestedRate)
        val applied = exactApplied || scene.setPreferredDisplayRate(requestedRate)
        Log.i("QuestX11Scene", "refresh rate $requestedRate requested, exact $exactApplied, applied $applied, confirmed ${scene.getConfirmedFrameRate()}")
    }

    private fun showRoom(roomVisible: Boolean) {
        scene.enablePassthrough(roomVisible)
        skybox?.setComponent(Visible(!roomVisible))
    }

    private fun toggleMenu() {
        menuVisible = !menuVisible
        if (menuVisible) {
            val viewerFacing = scene.getViewerPose().removePitchAndRoll()
            val menuPosition = viewerFacing.t + viewerFacing.forward() * 0.7f + Vector3(0f, -0.15f, 0f)
            menu?.setComponent(Transform(Pose(menuPosition, viewerFacing.q)))
        }
        menu?.setComponent(Visible(menuVisible))
        runOnUiThread { confirmShutDown(false) }
    }

    private fun confirmShutDown(confirming: Boolean) {
        menuRows?.visibility = if (confirming) View.GONE else View.VISIBLE
        shutDownConfirmation?.visibility = if (confirming) View.VISIBLE else View.GONE
    }

    private fun shutDownEverything() {
        if (QxDesktopStarter.stopEverything(this)) finishAndRemoveTask()
    }

    private fun showExtraKeys(visible: Boolean) {
        extraKeysVisible = visible
        extraKeys?.setComponent(Visible(visible))
    }

    private fun openPreferences() {
        openSettings(Intent().setClassName(this, "com.termux.x11.QxPreferencesActivity").setAction(Intent.ACTION_MAIN))
    }

    private fun openDisplays() {
        openSettings(Intent().setClassName(this, "com.termux.x11.QxDisplaysActivity"))
    }

    private fun toggleKeyboard() {
        keyboardVisible = !keyboardVisible
        if (keyboardVisible) {
            val viewerFacing = scene.getViewerPose().removePitchAndRoll()
            val keyboardPosition = viewerFacing.t + viewerFacing.forward() * 0.8f + Vector3(0f, -0.45f, 0f)
            keyboard?.setComponent(Transform(Pose(keyboardPosition, viewerFacing.q)))
        }
        keyboard?.setComponent(Visible(keyboardVisible))
    }

    private fun openControllerButtons() {
        openSettings(Intent().setClassName(this, "com.termux.x11.ControllerButtonsActivity").putExtra("immersive", true))
    }

    private fun openWindow(intent: Intent) {
        when (intent.component?.className) {
            MainActivity::class.java.name -> Unit
            TAGGED_DESKTOP -> openDesktop(LorieApp.tagOf(intent))
            else -> openSettings(intent)
        }
    }

    private fun openSettings(intent: Intent) {
        closeSettings()
        settingsComponent = intent.component
        val panelId = View.generateViewId()
        registerPanel(
            IntentPanelRegistration(
                panelId,
                { intent },
                {
                    UIPanelSettings(
                        shape = QuadShapeOptions(width = 1.0f, height = 0.625f),
                        display = DpDisplayOptions(width = 1024f, height = 640f),
                    )
                },
            ),
        )
        val viewerFacing = scene.getViewerPose().removePitchAndRoll()
        val settingsFacing = Pose(viewerFacing.t, viewerFacing.q * Quaternion(0f, SETTINGS_YAW, 0f))
        val settingsPosition = settingsFacing.t + settingsFacing.forward() * 1.1f
        settingsPanel = Entity.create(
            listOf(
                Panel(panelId),
                Transform(Pose(settingsPosition, settingsFacing.q)),
                Grabbable(),
            ),
        )
    }

    private fun closeSettings() {
        settingsPanel?.destroy()
        settingsPanel = null
        settingsComponent = null
        settingsTaskId = null
        settingsActivities.clear()
    }

    private companion object {
        const val TAGGED_DESKTOP = "com.termux.x11.MainActivity\$MainActivityTagged"
        const val MENU_Z_INDEX = 100
        const val SETTINGS_YAW = 40f
    }
}
