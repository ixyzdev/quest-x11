package com.termux.x11;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public final class QxDesktopStarter {
    static final String ACTION_RESULT = "com.termux.x11.ACTION_DESKTOP_START_RESULT";
    static final String ALLOW_EXTERNAL_APPS_FIX = "echo allow-external-apps=true >> ~/.termux/termux.properties && termux-reload-settings";
    private static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash";
    private static final String START_COMMAND = TERMUX_HOME + "/.questx11/bin/escritorio";
    private static final String STOP_COMMAND = TERMUX_HOME + "/.questx11/bin/apagar; am startservice --user 0 -a com.termux.service_stop -n com.termux/.app.TermuxService";
    private static final String POP_OUT_COMMAND = TERMUX_HOME + "/.questx11/bin/sacar ";
    private static final String DESKTOP_TAG_PREFIX = "escritorio-";
    private static final String VNC_COMMAND = "for attempt in $(seq 30); do pgrep -f xfce4-session >/dev/null && break; sleep 1; done; " + TERMUX_HOME + "/.questx11/bin/vnc";
    private static final String FILE = "desktopStart";
    private static final String START_ON_OPEN = "startOnOpen";
    private static final String SHARE_OVER_VNC = "shareOverVnc";
    private static final int TERMUX_SUCCESS = -1;
    private static boolean startedOnOpen;

    enum Outcome { SENT, NO_PERMISSION, NO_TERMUX }

    private QxDesktopStarter() {}

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean startOnOpen(Context context) {
        return store(context).getBoolean(START_ON_OPEN, false);
    }

    static void setStartOnOpen(Context context, boolean enabled) {
        store(context).edit().putBoolean(START_ON_OPEN, enabled).apply();
    }

    static boolean shareOverVnc(Context context) {
        return store(context).getBoolean(SHARE_OVER_VNC, false);
    }

    static void setShareOverVnc(Context context, boolean enabled) {
        store(context).edit().putBoolean(SHARE_OVER_VNC, enabled).apply();
    }

    static boolean shouldStartOnOpen(Context context) {
        if (startedOnOpen || !startOnOpen(context))
            return false;
        startedOnOpen = true;
        return true;
    }

    static Outcome start(Activity activity) {
        return run(activity, shareOverVnc(activity) ? START_COMMAND + " && " + VNC_COMMAND : START_COMMAND);
    }

    public static boolean stopEverything(Activity activity) {
        if (run(activity, STOP_COMMAND) == Outcome.NO_PERMISSION)
            return false;
        for (MainActivity desktop : MainActivity.getInstances())
            desktop.finishAffinity();
        return true;
    }

    public static void popOut(Activity activity) {
        MainActivity desktop = MainActivity.getFocusedOrAnyInstance();
        if (desktop == null)
            return;
        String tag = desktop.getTag();
        if (tag.isEmpty())
            run(activity, POP_OUT_COMMAND + 1, false);
        else if (tag.startsWith(DESKTOP_TAG_PREFIX))
            run(activity, POP_OUT_COMMAND + tag.substring(DESKTOP_TAG_PREFIX.length()), false);
    }

    private static Outcome run(Activity activity, String command) {
        return run(activity, command, true);
    }

    private static Outcome run(Activity activity, String command, boolean reportResult) {
        if (ContextCompat.checkSelfPermission(activity, PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, new String[] { PERMISSION }, 0);
            return Outcome.NO_PERMISSION;
        }
        Intent intent = new Intent("com.termux.RUN_COMMAND")
                .setClassName("com.termux", "com.termux.app.RunCommandService")
                .putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
                .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[] { "-c", command })
                .putExtra("com.termux.RUN_COMMAND_WORKDIR", TERMUX_HOME)
                .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
        if (reportResult) {
            Intent result = new Intent(ACTION_RESULT).setPackage(activity.getPackageName());
            int mutable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0;
            intent.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT",
                    PendingIntent.getBroadcast(activity, 0, result, PendingIntent.FLAG_UPDATE_CURRENT | mutable));
        }
        try {
            activity.startService(intent);
            return Outcome.SENT;
        } catch (RuntimeException exception) {
            return Outcome.NO_TERMUX;
        }
    }

    static boolean succeeded(Intent intent) {
        Bundle result = intent.getBundleExtra("result");
        return result != null && result.getInt("err", TERMUX_SUCCESS) == TERMUX_SUCCESS && result.getInt("exitCode", 0) == 0;
    }

    static boolean blockedByTermux(Intent intent) {
        Bundle result = intent.getBundleExtra("result");
        return result != null && result.getString("errmsg", "").contains("allow-external-apps");
    }

    static String failure(Intent intent) {
        Bundle result = intent.getBundleExtra("result");
        if (result == null)
            return "";
        if (result.getInt("err", TERMUX_SUCCESS) != TERMUX_SUCCESS)
            return result.getString("errmsg", "");
        String output = (result.getString("stdout", "") + "\n" + result.getString("stderr", "")).trim()
                .replaceAll("\u001B\\[[0-9;]*m", "");
        String[] lines = output.split("\n");
        return "exit " + result.getInt("exitCode", 0) + (output.isEmpty() ? "" : ": " + lines[lines.length - 1].trim());
    }
}
