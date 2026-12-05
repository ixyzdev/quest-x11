package com.termux.x11;

import android.content.Context;
import android.content.Intent;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class NotConnectedView extends LinearLayout {
    private static final String TERMUX_PACKAGE = "com.termux";

    public NotConnectedView(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        findViewById(R.id.open_termux_button).setOnClickListener(view -> openTermux());
        TextView display = findViewById(R.id.not_connected_display);
        String tag = getContext() instanceof MainActivity ? ((MainActivity) getContext()).getTag() : "";
        display.setText(tag.isEmpty() ? getContext().getString(R.string.qx_main_desktop) : tag);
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
