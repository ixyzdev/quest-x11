package com.termux.x11;

import static android.os.Build.VERSION.SDK_INT;
import static com.termux.x11.CmdEntryPoint.ACTION_START;
import static com.termux.x11.LoriePreferences.ACTION_PREFERENCES_CHANGED;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Build.VERSION_CODES;
import android.os.IBinder;
import android.os.RemoteException;
import android.preference.PreferenceManager;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;

import androidx.core.app.NotificationCompat;

import com.termux.x11.input.TouchInputHandler;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

public class LorieApp extends Application {
    public static final int NOTIFICATION_ID = 7892;

    public final Prefs builtInPrefs = new Prefs();
    public final Prefs secondaryPrefs = new Prefs();
    public NotificationManager notificationManager;
    public final Map<String, IBinder> pendingConnections = new HashMap<>();

    private Notification baseNotification;
    public static final String EXTRA_SCENE_PANEL = "scenePanel";
    public Consumer<Intent> sceneWindowOpener;
    public Consumer<String> scenePreferencesChanged;
    public Consumer<Boolean> sceneExtraKeysVisibility;
    public Runnable sceneKeyboardToggle;
    public SceneSurfaceRequest sceneSurfaceRequest;

    public interface SceneSurfaceRequest {
        void request(String tag, int width, int height);
    }

    public static void sceneFrame() {
        LorieView.sendSceneFrame();
    }

    public static void showOnSceneSurface(String tag, Surface surface) {
        MainActivity desktop = MainActivity.getInstance(tag);
        if (desktop != null)
            desktop.runOnUiThread(() -> desktop.getLorieView().setExternalSurface(surface));
    }

    public static void toggleKeyboard() {
        MainActivity desktop = MainActivity.getFocusedOrAnyInstance();
        if (desktop != null)
            desktop.toggleKeyboardVisibility();
    }

    public static void openWindow(Activity activity, Intent intent) {
        Consumer<Intent> sceneWindowOpener = ((LorieApp) activity.getApplication()).sceneWindowOpener;
        if (sceneWindowOpener != null)
            sceneWindowOpener.accept(intent);
        else
            activity.startActivity(intent);
    }

    public static String tagOf(Intent intent) {
        Uri docData = intent.getData();
        return docData != null && docData.getHost() != null ? docData.getHost()
                : docData != null && docData.getScheme() == null ? docData.toString() : "";
    }

    /** Tags of every "-tag" X server this process knows about, with or without a window open. */
    public Set<String> getDisplayTags() {
        Set<String> tags = new TreeSet<>();
        for (MainActivity activity : MainActivity.getInstances())
            if (!activity.getTag().isEmpty())
                tags.add(activity.getTag());
        for (String pendingTag : pendingConnections.keySet())
            if (!pendingTag.isEmpty())
                tags.add(pendingTag);
        return tags;
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener preferencesChangedListener = (__, key) -> {
        for (MainActivity activity : MainActivity.getInstances())
            activity.onPreferencesChanged(key);
    };

    @Override
    @SuppressLint("ObsoleteSdkInt")
    public void onCreate() {
        super.onCreate();

        // A platform-supplied Context can identify as the host app's package in sharedUid builds.
        Context prefsCtx = this;
        if (!BuildConfig.APPLICATION_ID.equals(getPackageName())) {
            try {
                prefsCtx = createPackageContext(BuildConfig.APPLICATION_ID, 0);
            } catch (PackageManager.NameNotFoundException e) {
                throw new RuntimeException(e);
            }
        }

        builtInPrefs.attach(prefsCtx, PreferenceManager.getDefaultSharedPreferences(prefsCtx));
        secondaryPrefs.attach(prefsCtx, prefsCtx.getSharedPreferences("secondary", Context.MODE_PRIVATE));

        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        builtInPrefs.get().registerOnSharedPreferenceChangeListener(preferencesChangedListener);
        secondaryPrefs.get().registerOnSharedPreferenceChangeListener(preferencesChangedListener);

        String channelId = getResources().getString(R.string.lorie_app_name);
        if (SDK_INT >= VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId, channelId, NotificationManager.IMPORTANCE_HIGH);
            channel.setImportance(NotificationManager.IMPORTANCE_HIGH);
            channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            if (SDK_INT >= VERSION_CODES.Q)
                channel.setAllowBubbles(false);
            notificationManager.createNotificationChannel(channel);
        }

        // The parts of the notification that don't depend on preferences, built once and reused as a template.
        baseNotification = new NotificationCompat.Builder(this, channelId)
                .setContentTitle("Termux:X11")
                .setSmallIcon(R.drawable.ic_x11_icon)
                .setContentText(getResources().getText(R.string.lorie_notification_content_text))
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MAX)
                .setSilent(true)
                .setShowWhen(false)
                .setColor(0xFF607D8B)
                .build();
    }

    /** Picks builtInPrefs or secondaryPrefs depending on which display ctx's window is on. */
    public Prefs getPrefs(Context ctx) {
        boolean isSecondaryDisplay = ((WindowManager) ctx.getSystemService(WINDOW_SERVICE))
                .getDefaultDisplay().getDisplayId() != Display.DEFAULT_DISPLAY;
        return (isSecondaryDisplay && builtInPrefs.storeSecondaryDisplayPreferencesSeparately.get())
                ? secondaryPrefs : builtInPrefs;
    }

    public float sceneRefreshRate(Context ctx) {
        return Float.parseFloat(getPrefs(ctx).displayRefreshRate.get());
    }

    public boolean alwaysShowControllerRay(Context ctx) {
        return "always".equals(getPrefs(ctx).controllerRay.get());
    }

    public boolean directDesktopRendering(Context ctx) {
        return getPrefs(ctx).directDesktopRendering.get();
    }

    public void onActivityResumed(MainActivity activity) {
        notificationManager.notify(NOTIFICATION_ID, buildNotification(activity));
    }

    public void onActivityPaused() {
        notificationManager.cancel(NOTIFICATION_ID);
    }

    void refreshNotificationIfShown() {
        MainActivity activity = MainActivity.getFocusedOrAnyInstance();
        if (activity == null)
            return;
        for (StatusBarNotification notification : notificationManager.getActiveNotifications())
            if (notification.getId() == NOTIFICATION_ID) {
                notificationManager.notify(NOTIFICATION_ID, buildNotification(activity));
                return;
            }
    }

    private Notification buildNotification(MainActivity activity) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, baseNotification).setSilent(true);
        return TouchInputHandler.setupNotification(activity, activity.prefs, builder).build();
    }

    public void onBroadcastReceive(Intent intent) {
        String action = intent.getAction();
        String extraTag = ACTION_START.equals(action) || MainActivity.ACTION_STOP.equals(action) || MainActivity.ACTION_CUSTOM.equals(action)
                ? intent.getStringExtra(CmdEntryPoint.EXTRA_DOCUMENT_TAG) : null;
        String tag = extraTag == null ? "" : extraTag;
        MainActivity activity = MainActivity.getInstance(tag);
        if (activity != null)
            activity.prefs = getPrefs(activity);

        switch (action == null ? "" : action) {
            case ACTION_START: {
                Bundle bundle = intent.getBundleExtra(null);
                IBinder binder = bundle == null ? null : bundle.getBinder(null);
                if (binder == null)
                    break;

                IBinder activeService = activity != null && activity.service != null ? activity.service.asBinder() : null;
                IBinder pendingConnection = pendingConnections.get(tag);
                boolean sameConnection = binder.equals(activeService) || binder.equals(pendingConnection);
                if (!sameConnection && ((activeService != null && activeService.isBinderAlive()) || (pendingConnection != null && pendingConnection.isBinderAlive()))) {
                    try {
                        ICmdEntryInterface.Stub.asInterface(binder).reportFatalError("Termux:X11 already has an active X server connection.");
                    } catch (RemoteException ignored) {}
                    break;
                }

                try {
                    if (!sameConnection) {
                        WeakReference<IBinder> binderRef = new WeakReference<>(binder);
                        binder.linkToDeath(() -> {
                            IBinder deadBinder = binderRef.get();
                            if (deadBinder != null)
                                onConnectionDied(tag, deadBinder);
                        }, 0);
                    }
                } catch (RemoteException ignored) {}

                if (activity != null) {
                    try {
                        Log.v("LorieApp", "Got new ACTION_START intent");
                        activity.connectToService(binder);
                    } catch (Exception e) {
                        Log.e("LorieApp", "Something went wrong while we extracted connection details from binder.", e);
                    }
                } else {
                    pendingConnections.put(tag, binder);
                }
                break;
            }
            case MainActivity.ACTION_STOP:
                if (activity != null)
                    activity.finishAffinity();
                break;
            case ACTION_PREFERENCES_CHANGED:
                for (MainActivity a : MainActivity.getInstances()) {
                    a.prefs = getPrefs(a);
                    a.onPreferencesChanged(intent.getStringExtra("key"));
                }
                if (scenePreferencesChanged != null)
                    scenePreferencesChanged.accept(intent.getStringExtra("key"));
                break;
            case MainActivity.ACTION_CUSTOM:
                Log.d("ACTION_CUSTOM", "action " + intent.getStringExtra("what"));
                if (activity != null)
                    activity.mInputHandler.extractUserActionFromPreferences(activity.prefs, intent.getStringExtra("what")).accept(0, true);
                break;
        }

        if (activity == null && !ACTION_START.equals(action) && !ACTION_PREFERENCES_CHANGED.equals(action))
            Log.w("LorieApp", "Got " + action + " but no MainActivity instance in this process");
    }

    private void onConnectionDied(String tag, IBinder binder) {
        pendingConnections.remove(tag, binder);

        MainActivity activity = MainActivity.getInstance(tag);
        if (activity != null && activity.service != null && activity.service.asBinder() == binder)
            activity.disconnectService();
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            ((LorieApp) context.getApplicationContext()).onBroadcastReceive(intent);
        }
    }
}
