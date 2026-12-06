package com.termux.x11;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

public class QxDisplaysActivity extends AppCompatActivity {
    static final String EXTRA_TAG = "com.termux.x11.EXTRA_TAG";
    private static final String SELECTED = "selected";

    private String currentTag;
    private String selectedTag;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.qx_displays);
        String tag = getIntent().getStringExtra(EXTRA_TAG);
        currentTag = tag != null ? tag : "";
        selectedTag = savedInstanceState != null ? savedInstanceState.getString(SELECTED, currentTag) : currentTag;
        findViewById(R.id.qx_displays_back).setOnClickListener(view -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(SELECTED, selectedTag);
    }

    private List<String> tags() {
        List<String> tags = new ArrayList<>();
        tags.add("");
        tags.addAll(((LorieApp) getApplication()).getDisplayTags());
        return tags;
    }

    private void render() {
        List<String> tags = tags();
        if (!tags.contains(selectedTag))
            selectedTag = currentTag;
        LinearLayout cards = findViewById(R.id.qx_displays_cards);
        cards.removeAllViews();
        for (String tag : tags)
            cards.addView(card(tag));
        renderSide();
    }

    private View card(String tag) {
        MainActivity window = MainActivity.getInstance(tag);
        boolean connected = window != null && window.getLorieView().connected();
        LinearLayout card = new LinearLayout(this);
        card.setBackgroundResource(R.drawable.qx_choice_card);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(104));
        card.setPadding(dp(20), dp(16), dp(20), dp(16));
        card.setSelected(tag.equals(selectedTag));
        card.setOnClickListener(view -> {
            selectedTag = tag;
            render();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        card.setLayoutParams(params);

        TextView tile = new TextView(this);
        tile.setText(QxDisplayLabels.number(tag));
        tile.setGravity(Gravity.CENTER);
        tile.setTextSize(22);
        tile.setTextColor(ContextCompat.getColor(this, R.color.qx_bg));
        tile.setBackgroundResource(R.drawable.qx_icon_tile);
        tile.setBackgroundTintList(ColorStateList.valueOf(QxDisplayLabels.color(this, tag)));
        tile.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(64)));
        card.addView(tile);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(20), 0, dp(16), 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        texts.addView(text(QxDisplayLabels.name(this, tag), R.style.Qx_Text_RowTitle));
        texts.addView(text(getString(status(tag, window, connected)), R.style.Qx_Text_Description));
        card.addView(texts);

        card.addView(action(R.string.qx_display_rename, R.style.Qx_Pill_Quiet, () -> rename(tag)));
        if (tag.equals(currentTag))
            card.addView(action(R.string.qx_display_this_window, R.style.Qx_Pill_Outlined, null));
        else if (window != null)
            card.addView(action(R.string.qx_display_bring_to_front, R.style.Qx_Pill_Outlined, () -> open(tag)));
        else
            card.addView(action(R.string.qx_display_open_window, R.style.Qx_Pill_Primary, () -> open(tag)));
        return card;
    }

    private int status(String tag, MainActivity window, boolean connected) {
        if (window == null)
            return R.string.qx_display_running;
        if (tag.equals(currentTag))
            return connected ? R.string.qx_display_connected : R.string.qx_display_waiting;
        return connected ? R.string.qx_display_connected_elsewhere : R.string.qx_display_open_elsewhere;
    }

    private TextView action(int label, int style, Runnable run) {
        TextView pill = text(getString(label), style);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56));
        params.leftMargin = dp(12);
        pill.setLayoutParams(params);
        if (run == null)
            pill.setEnabled(false);
        else
            pill.setOnClickListener(view -> run.run());
        return pill;
    }

    private void renderSide() {
        LinearLayout side = findViewById(R.id.qx_displays_side);
        side.removeAllViews();

        LinearLayout colors = panel(side, getString(R.string.qx_display_color, QxDisplayLabels.name(this, selectedTag)));
        QxFlowLayout swatches = new QxFlowLayout(this);
        swatches.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int selectedColor = QxDisplayLabels.colorIndex(this, selectedTag);
        for (int index = 0; index < QxDisplayLabels.COLORS.length; index++) {
            int colorIndex = index;
            FrameLayout ring = new FrameLayout(this);
            ring.setBackgroundResource(R.drawable.qx_choice_card);
            ring.setSelected(index == selectedColor);
            ring.setPadding(dp(6), dp(6), dp(6), dp(6));
            ring.setLayoutParams(new ViewGroup.LayoutParams(dp(60), dp(60)));
            View swatch = new View(this);
            swatch.setBackgroundResource(R.drawable.qx_dot);
            swatch.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, QxDisplayLabels.COLORS[index])));
            swatch.setLayoutParams(new FrameLayout.LayoutParams(dp(48), dp(48)));
            ring.addView(swatch);
            ring.setOnClickListener(view -> {
                QxDisplayLabels.setColorIndex(this, selectedTag, colorIndex);
                QxDisplayLabels.refreshCornerLabels();
                render();
            });
            swatches.addView(ring);
        }
        colors.addView(swatches);

        LinearLayout label = panel(side, null);
        LinearLayout row = new LinearLayout(this, null, 0, R.style.Qx_SwitchRow);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        texts.addView(text(getString(R.string.qx_display_corner_label), R.style.Qx_Text_RowTitle));
        texts.addView(text(getString(R.string.qx_display_corner_label_summary), R.style.Qx_Text_Description));
        row.addView(texts);
        boolean cornerLabel = QxDisplayLabels.cornerLabel(this);
        SwitchCompat control = new SwitchCompat(this);
        control.setChecked(cornerLabel);
        control.setClickable(false);
        control.setFocusable(false);
        row.addView(control);
        row.setOnClickListener(view -> {
            QxDisplayLabels.setCornerLabel(this, !cornerLabel);
            QxDisplayLabels.refreshCornerLabels();
            render();
        });
        label.addView(row);
    }

    private LinearLayout panel(LinearLayout parent, CharSequence title) {
        LinearLayout panel = new LinearLayout(this, null, 0, R.style.Qx_Panel);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        panel.setLayoutParams(params);
        if (title != null) {
            TextView heading = text(title, R.style.Qx_Text_PanelTitle);
            heading.setPadding(0, 0, 0, dp(16));
            panel.addView(heading);
        }
        parent.addView(panel);
        return panel;
    }

    private void rename(String tag) {
        EditText field = new EditText(this);
        field.setText(QxDisplayLabels.name(this, tag));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.selectAll();
        FrameLayout container = new FrameLayout(this);
        container.setPadding(dp(24), dp(8), dp(24), 0);
        container.addView(field);
        new AlertDialog.Builder(this)
                .setTitle(R.string.qx_display_rename_title)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    QxDisplayLabels.setName(this, tag, field.getText().toString().trim());
                    QxDisplayLabels.refreshCornerLabels();
                    render();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void open(String tag) {
        if (tag.isEmpty()) {
            LorieApp.openWindow(this, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            MainActivity host = MainActivity.getFocusedOrAnyInstance();
            Intent intent = new Intent().setData(Uri.parse(tag));
            if (host != null)
                host.startTaggedActivity(intent);
            else
                LorieApp.openWindow(this, intent.setClass(this, MainActivity.MainActivityTagged.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
    }

    private TextView text(CharSequence value, int style) {
        TextView text = new TextView(this, null, 0, style);
        text.setText(value);
        return text;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
