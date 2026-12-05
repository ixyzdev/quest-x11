package com.termux.x11;

import static android.os.Build.VERSION.SDK_INT;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.util.AttributeSet;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

public class NotConnectedView extends LinearLayout {
    private static final String TERMUX_PACKAGE = "com.termux";
    private static final long START_ON_OPEN_DELAY_MS = 2000;
    private TextView startButton;
    private TextView status;
    private final BroadcastReceiver resultReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            showResult(intent);
        }
    };

    public NotConnectedView(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        findViewById(R.id.open_termux_button).setOnClickListener(view -> openTermux());
        TextView display = findViewById(R.id.not_connected_display);
        String tag = getContext() instanceof MainActivity ? ((MainActivity) getContext()).getTag() : "";
        display.setText(QxDisplayLabels.name(getContext(), tag));
        startButton = findViewById(R.id.start_desktop_button);
        status = findViewById(R.id.start_desktop_status);
        if (!tag.isEmpty() || !(getContext() instanceof Activity)) {
            startButton.setVisibility(GONE);
            findViewById(R.id.desktop_start_options).setVisibility(GONE);
            return;
        }
        Activity activity = (Activity) getContext();
        startButton.setOnClickListener(view -> startDesktop());
        CompoundButton startOnOpen = findViewById(R.id.start_on_open_switch);
        CompoundButton shareOverVnc = findViewById(R.id.share_over_vnc_switch);
        startOnOpen.setChecked(QxDesktopStarter.startOnOpen(activity));
        shareOverVnc.setChecked(QxDesktopStarter.shareOverVnc(activity));
        findViewById(R.id.start_on_open_row).setOnClickListener(view -> {
            startOnOpen.toggle();
            QxDesktopStarter.setStartOnOpen(activity, startOnOpen.isChecked());
        });
        findViewById(R.id.share_over_vnc_row).setOnClickListener(view -> {
            shareOverVnc.toggle();
            QxDesktopStarter.setShareOverVnc(activity, shareOverVnc.isChecked());
        });
        postDelayed(() -> {
            if (getVisibility() == VISIBLE && QxDesktopStarter.shouldStartOnOpen(activity))
                startDesktop();
        }, START_ON_OPEN_DELAY_MS);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter(QxDesktopStarter.ACTION_RESULT);
        if (SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            getContext().registerReceiver(resultReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else
            getContext().registerReceiver(resultReceiver, filter);
    }

    @Override
    protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(resultReceiver);
        super.onDetachedFromWindow();
    }

    private void startDesktop() {
        switch (QxDesktopStarter.start((Activity) getContext())) {
            case SENT:
                startButton.setEnabled(false);
                startButton.setText(R.string.qx_starting_desktop);
                showStatus(getContext().getString(R.string.qx_starting_desktop_status), R.color.qx_text_2);
                break;
            case NO_PERMISSION:
                showStatus(getContext().getString(R.string.qx_run_command_denied), R.color.qx_warning_text);
                break;
            case NO_TERMUX:
                showStatus(getContext().getString(R.string.qx_termux_missing), R.color.qx_error_text);
                break;
        }
    }

    private void showResult(Intent intent) {
        startButton.setEnabled(true);
        startButton.setText(R.string.qx_start_desktop);
        if (QxDesktopStarter.succeeded(intent)) {
            status.setVisibility(GONE);
            return;
        }
        if (QxDesktopStarter.blockedByTermux(intent)) {
            showStatus(getContext().getString(R.string.qx_allow_external_apps), R.color.qx_warning_text);
            status.setOnClickListener(view -> copyAllowExternalAppsFix());
            return;
        }
        showStatus(getContext().getString(R.string.qx_start_failed, QxDesktopStarter.failure(intent)), R.color.qx_error_text);
    }

    private void showStatus(String text, int color) {
        status.setText(text);
        status.setTextColor(ContextCompat.getColor(getContext(), color));
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setVisibility(VISIBLE);
    }

    private void copyAllowExternalAppsFix() {
        ((ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("termux", QxDesktopStarter.ALLOW_EXTERNAL_APPS_FIX));
        Toast.makeText(getContext(), R.string.qx_fix_copied, Toast.LENGTH_LONG).show();
        openTermux();
    }

    private void openTermux() {
        Intent launch = getContext().getPackageManager().getLaunchIntentForPackage(TERMUX_PACKAGE);
        if (launch == null) {
            Toast.makeText(getContext(), R.string.qx_termux_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        getContext().startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
