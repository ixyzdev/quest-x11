package com.termux.x11;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public final class QxDesktopStarter {
    private static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash";
    private static final String START_COMMAND = TERMUX_HOME + "/.questx11/bin/escritorio";
    private static final String VNC_COMMAND = "for attempt in $(seq 30); do pgrep -f xfce4-session >/dev/null && break; sleep 1; done; " + TERMUX_HOME + "/.questx11/bin/vnc";
    private static final String FILE = "desktopStart";
    private static final String START_ON_OPEN = "startOnOpen";
    private static final String SHARE_OVER_VNC = "shareOverVnc";
    private static boolean startedOnOpen;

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

    static void startOnOpenOnce(Activity activity) {
        if (startedOnOpen || !startOnOpen(activity))
            return;
        startedOnOpen = true;
        start(activity);
    }

    static void start(Activity activity) {
        if (ContextCompat.checkSelfPermission(activity, PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(activity, R.string.qx_run_command_denied, Toast.LENGTH_LONG).show();
            ActivityCompat.requestPermissions(activity, new String[] { PERMISSION }, 0);
            return;
        }
        String command = shareOverVnc(activity) ? START_COMMAND + " && " + VNC_COMMAND : START_COMMAND;
        Intent intent = new Intent("com.termux.RUN_COMMAND")
                .setClassName("com.termux", "com.termux.app.RunCommandService")
                .putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
                .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[] { "-c", command })
                .putExtra("com.termux.RUN_COMMAND_WORKDIR", TERMUX_HOME)
                .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
        try {
            activity.startService(intent);
            Toast.makeText(activity, R.string.qx_starting_desktop, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException exception) {
            Toast.makeText(activity, R.string.qx_run_command_failed, Toast.LENGTH_LONG).show();
        }
    }
}
