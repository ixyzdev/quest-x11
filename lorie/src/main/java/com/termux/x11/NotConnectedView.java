package com.termux.x11;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.util.AttributeSet;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class NotConnectedView extends LinearLayout {
    private static final String TERMUX_PACKAGE = "com.termux";
    private static final long START_ON_OPEN_DELAY_MS = 2000;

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
        if (!tag.isEmpty() || !(getContext() instanceof Activity)) {
            findViewById(R.id.start_desktop_button).setVisibility(GONE);
            findViewById(R.id.desktop_start_options).setVisibility(GONE);
            return;
        }
        Activity activity = (Activity) getContext();
        findViewById(R.id.start_desktop_button).setOnClickListener(view -> QxDesktopStarter.start(activity));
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
            if (getVisibility() == VISIBLE)
                QxDesktopStarter.startOnOpenOnce(activity);
        }, START_ON_OPEN_DELAY_MS);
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
