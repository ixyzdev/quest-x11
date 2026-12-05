package com.termux.x11;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.Objects;

public final class QxDisplayLabels {
    static final int[] COLORS = {
            R.color.qx_display_blue, R.color.qx_display_amber, R.color.qx_display_green, R.color.qx_display_violet, R.color.qx_display_rose,
    };
    private static final String FILE = "displayLabels";
    private static final String CORNER_LABEL = "cornerLabel";

    private QxDisplayLabels() {}

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String name(Context context, String tag) {
        return store(context).getString("name:" + tag, tag.isEmpty() ? context.getString(R.string.qx_main_desktop) : tag);
    }

    static void setName(Context context, String tag, String name) {
        if (name.isEmpty())
            store(context).edit().remove("name:" + tag).apply();
        else
            store(context).edit().putString("name:" + tag, name).apply();
    }

    static int colorIndex(Context context, String tag) {
        return store(context).getInt("color:" + tag, Math.floorMod(tag.hashCode(), COLORS.length));
    }

    static void setColorIndex(Context context, String tag, int index) {
        store(context).edit().putInt("color:" + tag, index).apply();
    }

    static int color(Context context, String tag) {
        return ContextCompat.getColor(context, COLORS[colorIndex(context, tag)]);
    }

    static boolean cornerLabel(Context context) {
        return store(context).getBoolean(CORNER_LABEL, true);
    }

    static void setCornerLabel(Context context, boolean visible) {
        store(context).edit().putBoolean(CORNER_LABEL, visible).apply();
    }

    static String number(String tag) {
        String digits = tag.replaceAll("\\D", "");
        return digits.isEmpty() ? (tag.isEmpty() ? "0" : tag.substring(0, 1).toUpperCase()) : digits;
    }

    static void refreshCornerLabels() {
        for (MainActivity activity : MainActivity.getInstances())
            showCornerLabel(activity);
    }

    private static void showCornerLabel(MainActivity activity) {
        TextView label = activity.findViewById(R.id.display_label);
        if (label == null)
            return;
        boolean visible = cornerLabel(activity) && MainActivity.getInstances().size() > 1;
        label.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible)
            return;
        String tag = activity.getTag();
        String name = name(activity, tag);
        label.setText(tag.isEmpty() || tag.equals(name) ? name : tag + " · " + name);
        Drawable dot = Objects.requireNonNull(ContextCompat.getDrawable(activity, R.drawable.qx_dot)).mutate();
        dot.setTint(color(activity, tag));
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
    }
}
