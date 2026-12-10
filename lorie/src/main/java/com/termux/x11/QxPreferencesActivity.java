package com.termux.x11;

import static android.Manifest.permission.POST_NOTIFICATIONS;
import static android.Manifest.permission.WRITE_SECURE_SETTINGS;
import static android.content.pm.PackageManager.PERMISSION_DENIED;
import static android.content.pm.PackageManager.PERMISSION_GRANTED;
import static android.os.Build.VERSION.SDK_INT;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.termux.x11.LoriePreferences.PrefsProto;
import com.termux.x11.utils.KeyInterceptor;
import com.termux.x11.utils.SamsungDexUtils;
import com.termux.x11.utils.TermuxX11ExtraKeys;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class QxPreferencesActivity extends AppCompatActivity {
    private static final int DISPLAY = 0;
    private static final int POINTER = 1;
    private static final int KEYBOARD = 2;
    private static final int SHORTCUTS = 3;
    private static final int OTHER_DEVICES = 4;
    private static final String SECTION = "section";
    private static final int[] SCALES = {50, 75, 100, 125, 150, 200};
    private static final int[] POINTER_SPEEDS = {50, 100, 150, 200, 300};
    private static final int[] OPACITIES = {50, 70, 85, 100};
    private static final int[] GRIP_SCROLL_SPEEDS = {100, 200, 300, 400};
    private static final String[] SHORTCUT_KEYS = {
            "backButtonAction", "volumeUpAction", "volumeDownAction", "mediaKeysAction", "swipeUpAction",
            "swipeDownAction", "notificationTapAction", "notificationButton0Action", "notificationButton1Action",
    };
    private static final String[] ADDABLE_KEYS = {
            "ESC", "TAB", "CTRL", "ALT", "SHIFT", "META", "FN", "HOME", "END", "PGUP", "PGDN", "INS", "DEL", "BKSP",
            "ENTER", "SPACE", "UP", "DOWN", "LEFT", "RIGHT", "/", "-", "|", "~", "F1", "F2", "F3", "F4", "F5", "F6",
            "F7", "F8", "F9", "F10", "F11", "F12", "KEYBOARD", "PREFERENCES", "PASTE", "MOUSE_HELPER", "EXIT",
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent.getBooleanExtra("fromBroadcast", false))
                render();
        }
    };

    private Prefs prefs;
    private LinearLayout content;
    private int section = DISPLAY;
    private String expanded;
    private int selectedRow = -1;
    private int selectedKey = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = ((LorieApp) getApplication()).getPrefs(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.qx_preferences);
        if (savedInstanceState != null)
            section = savedInstanceState.getInt(SECTION, DISPLAY);
        if (Integer.parseInt(prefs.touchMode.get()) - 1 > 3)
            prefs.touchMode.put("1");

        content = findViewById(R.id.qx_preferences_content);
        findViewById(R.id.qx_preferences_back).setOnClickListener(view -> finish());
        View immersive = findViewById(R.id.qx_preferences_immersive);
        boolean immersiveAvailable = immersiveDesktopIntent().resolveActivity(getPackageManager()) != null;
        boolean insideImmersiveScene = ((LorieApp) getApplication()).sceneWindowOpener != null;
        immersive.setVisibility(immersiveAvailable && !insideImmersiveScene ? View.VISIBLE : View.GONE);
        immersive.setOnClickListener(view -> openImmersiveDesktop());

        ScrollView scroll = findViewById(R.id.qx_preferences_scroll);
        scroll.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(right - left, dp(944));
            ViewGroup.LayoutParams params = content.getLayoutParams();
            if (params.width != width) {
                params.width = width;
                content.post(() -> content.setLayoutParams(params));
            }
        });
    }

    @SuppressLint({"WrongConstant", "UnspecifiedRegisterReceiverFlag"})
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(LoriePreferences.ACTION_PREFERENCES_CHANGED);
        if (SDK_INT >= Build.VERSION_CODES.O)
            registerReceiver(receiver, filter, SDK_INT >= Build.VERSION_CODES.TIRAMISU ? RECEIVER_NOT_EXPORTED : 0);
        else
            registerReceiver(receiver, filter);
        render();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(receiver);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(SECTION, section);
    }

    private void render() {
        renderNavigation();
        content.removeAllViews();
        switch (section) {
            case POINTER: renderPointer(); break;
            case KEYBOARD: renderKeyboard(); break;
            case SHORTCUTS: renderShortcuts(); break;
            case OTHER_DEVICES: renderOtherDevices(); break;
            default: renderDisplay(); break;
        }
    }

    private void open(int target) {
        section = target;
        expanded = null;
        selectedRow = selectedKey = -1;
        render();
        ((ScrollView) findViewById(R.id.qx_preferences_scroll)).scrollTo(0, 0);
    }

    private void renderNavigation() {
        LinearLayout navigation = findViewById(R.id.qx_preferences_nav);
        navigation.removeAllViews();
        navigationLink(navigation, R.string.qx_pref_display, DISPLAY);
        navigationLink(navigation, R.string.qx_pref_pointer, POINTER);
        navigationLink(navigation, R.string.qx_pref_keyboard, KEYBOARD);
        navigationLink(navigation, R.string.qx_pref_controller_buttons, -1)
                .setOnClickListener(view -> startActivity(new Intent(this, ControllerButtonsActivity.class)));
        navigationLink(navigation, R.string.qx_pref_shortcuts, SHORTCUTS);
        TextView more = text(getString(R.string.qx_pref_more), R.style.Qx_Text_Heading);
        more.setPadding(dp(20), dp(24), dp(20), dp(8));
        navigation.addView(more);
        navigationLink(navigation, R.string.qx_pref_other_devices, OTHER_DEVICES);
    }

    private TextView navigationLink(LinearLayout navigation, int title, int target) {
        TextView link = text(getString(title), R.style.Qx_NavLink);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(4);
        link.setLayoutParams(params);
        link.setSelected(section == target);
        link.setOnClickListener(view -> open(target));
        navigation.addView(link);
        return link;
    }

    private void renderDisplay() {
        String mode = prefs.displayResolutionMode.get();
        LinearLayout resolution = panel(R.string.qx_pref_resolution);
        cards(resolution, "displayResolutionMode", prefs.displayResolutionMode.getValues(),
                strings(R.string.qx_pref_mode_native, R.string.qx_pref_mode_scaled, R.string.qx_pref_mode_exact, R.string.qx_pref_mode_custom),
                strings(R.string.qx_pref_mode_native_summary, R.string.qx_pref_mode_scaled_summary, R.string.qx_pref_mode_exact_summary, R.string.qx_pref_mode_custom_summary));

        if ("scaled".equals(mode)) {
            heading(resolution, getString(R.string.qx_pref_scale));
            intPills(resolution, "displayScale", SCALES, percentages(SCALES));
        } else if ("exact".equals(mode)) {
            heading(resolution, getString(R.string.qx_pref_size));
            String[] sizes = prefs.displayResolutionExact.getValues();
            QxFlowLayout pills = pills(resolution, sizes, sizes, prefs.displayResolutionExact.get(), value -> put("displayResolutionExact", value));
            TextView other = pill(getString(R.string.qx_pref_other_size), R.style.Qx_Pill_Dashed, false);
            other.setOnClickListener(view -> put("displayResolutionMode", "custom"));
            pills.addView(other);
        } else if ("custom".equals(mode)) {
            heading(resolution, getString(R.string.qx_pref_size));
            String[] sizes = prefs.displayResolutionExact.getValues();
            pills(resolution, sizes, sizes, prefs.displayResolutionCustom.get(), value -> put("displayResolutionCustom", value));
            customResolution(resolution);
        }

        boolean exactOrCustom = "exact".equals(mode) || "custom".equals(mode);
        boolean smooth = "bilinear".equals(prefs.displayFilteringMode.get());
        LinearLayout screen = panel(R.string.qx_pref_screen);
        switchRow(screen, "fullscreen");
        switchRow(screen, "displayStretch", exactOrCustom, R.string.lorie_pref_summary_requiresExactOrCustom);
        switchRow(screen, getString(R.string.qx_pref_smooth_scaling), getString(R.string.qx_pref_smooth_scaling_summary), smooth, true,
                () -> put("displayFilteringMode", smooth ? "nearest" : "bilinear"));
        switchRow(screen, "PIP");

        LinearLayout refreshRate = panel(R.string.lorie_pref_displayRefreshRate);
        String[] rates = prefs.displayRefreshRate.getValues();
        String[] hertz = new String[rates.length];
        for (int index = 0; index < rates.length; index++)
            hertz[index] = rates[index] + " Hz";
        listPills(refreshRate, "displayRefreshRate", hertz);
        switchRow(refreshRate, "directDesktopRendering");

        LinearLayout idle = panel(R.string.lorie_pref_screenIdleTimeout);
        long systemTimeout = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 0);
        String[] labels = prefs.screenIdleTimeout.getEntries();
        for (int index = 0; index < labels.length; index++)
            if ("System".equals(labels[index]))
                labels[index] = getString(R.string.lorie_pref_screenIdleTimeoutSystem, formatTimeout(systemTimeout));
        listPills(idle, "screenIdleTimeout", labels);
        String timeout = prefs.screenIdleTimeout.get();
        if (!"never".equals(timeout) && !"system".equals(timeout) && systemTimeout > Long.parseLong(timeout) * 60_000L) {
            TextView warning = text(getString(R.string.lorie_pref_summary_screenIdleTimeoutConflict, formatTimeout(systemTimeout)), R.style.Qx_Text_Description);
            warning.setTextColor(ContextCompat.getColor(this, R.color.qx_warning_text));
            warning.setPadding(0, dp(16), 0, 0);
            idle.addView(warning);
        }
    }

    private void customResolution(LinearLayout panel) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(16), 0, 0);
        EditText field = new EditText(this);
        field.setText(prefs.displayResolutionCustom.get());
        field.setHint(R.string.qx_pref_custom_hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setTextColor(ContextCompat.getColor(this, R.color.qx_text));
        field.setHintTextColor(ContextCompat.getColor(this, R.color.qx_text_3));
        field.setTextSize(16);
        field.setBackgroundResource(R.drawable.qx_value_pill);
        field.setPadding(dp(18), 0, dp(18), 0);
        field.setLayoutParams(new LinearLayout.LayoutParams(dp(240), dp(56)));
        field.setOnEditorActionListener((view, action, event) -> {
            put("displayResolutionCustom", field.getText().toString().trim());
            return true;
        });
        row.addView(field);
        TextView apply = pill(getString(R.string.qx_pref_apply), R.style.Qx_Pill_Primary, false);
        ((LinearLayout.LayoutParams) apply.getLayoutParams()).leftMargin = dp(12);
        apply.setOnClickListener(view -> put("displayResolutionCustom", field.getText().toString().trim()));
        row.addView(apply);
        panel.addView(row);
    }

    private void renderPointer() {
        String touchMode = prefs.touchMode.get();
        String[] values = prefs.touchMode.getValues();
        String[] descriptions = new String[values.length];
        for (int index = 0; index < values.length; index++)
            if ("4".equals(values[index]))
                descriptions[index] = getString(R.string.qx_pref_quest);
        cards(panel(R.string.qx_pref_pointer_mode), "touchMode", values, prefs.touchMode.getEntries(), descriptions);

        LinearLayout behaviour = panel(0);
        switchRow(behaviour, "tapToMove");
        switchRow(behaviour, "invertScrolling");
        switchRow(behaviour, "gripScroll");
        switchRow(behaviour, "showMouseHelper", "1".equals(touchMode), 0);
        switchRow(behaviour, "zoomFollowsCursor");

        if (SDK_INT >= Build.VERSION_CODES.O) {
            String[] labels = {"0.5×", "1×", "1.5×", "2×", "3×"};
            intPills(panel(R.string.qx_pref_pointer_speed), "capturedPointerSpeedFactor", POINTER_SPEEDS, labels);
        }
        if (prefs.gripScroll.get())
            intPills(panel(R.string.lorie_pref_gripScrollSpeed), "gripScrollSpeed", GRIP_SCROLL_SPEEDS, new String[] {"1×", "2×", "3×", "4×"});
        String[] rayDescriptions = {getString(R.string.qx_pref_ray_always), getString(R.string.qx_pref_ray_meta)};
        cards(panel(R.string.lorie_pref_controllerRay), "controllerRay", prefs.controllerRay.getValues(), prefs.controllerRay.getEntries(), rayDescriptions);
    }

    private void renderKeyboard() {
        LinearLayout bar = panel(R.string.qx_pref_bar);
        switchRow(bar, "showAdditionalKbd");
        boolean visible = prefs.additionalKbdVisible.get();
        switchRow(bar, getString(R.string.qx_pref_bar_visible), getString(R.string.qx_pref_bar_visible_summary), visible, true,
                () -> put("additionalKbdVisible", !visible));
        heading(bar, getString(R.string.qx_pref_bar_position));
        listPills(bar, "ekbarPosition", capitalized(prefs.ekbarPosition.getEntries()));
        heading(bar, getString(R.string.qx_pref_bar_opacity));
        String[] opacities = percentages(OPACITIES);
        opacities[opacities.length - 1] = getString(R.string.qx_pref_solid);
        intPills(bar, "opacityEKBar", OPACITIES, opacities);
        renderExtraKeysEditor(panel(R.string.qx_pref_bar_keys));

        switchRow(panel(0), "clipboardEnable");
    }

    private void renderExtraKeysEditor(LinearLayout panel) {
        List<List<Object>> rows;
        try {
            rows = extraKeyRows();
        } catch (JSONException exception) {
            TextView invalid = text(getString(R.string.qx_pref_keys_invalid), R.style.Qx_Text_Description);
            invalid.setTextColor(ContextCompat.getColor(this, R.color.qx_error_text));
            invalid.setPadding(dp(16), 0, dp(16), dp(8));
            panel.addView(invalid);
            actionRow(panel, getString(R.string.qx_pref_edit_json), getString(R.string.qx_pref_edit_json_summary), this::editExtraKeysAsJson);
            return;
        }
        if (selectedRow >= rows.size() || (selectedRow >= 0 && selectedKey >= rows.get(selectedRow).size()))
            selectedRow = selectedKey = -1;

        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<Object> row = rows.get(rowIndex);
            String[] indexes = new String[row.size()];
            String[] labels = new String[row.size()];
            for (int keyIndex = 0; keyIndex < row.size(); keyIndex++) {
                indexes[keyIndex] = String.valueOf(keyIndex);
                labels[keyIndex] = keyLabel(row.get(keyIndex));
            }
            int currentRow = rowIndex;
            heading(panel, getString(R.string.qx_pref_keys_row, rowIndex + 1));
            pills(panel, indexes, labels, rowIndex == selectedRow ? String.valueOf(selectedKey) : null,
                    value -> selectKey(currentRow, Integer.parseInt(value)));
        }

        if (selectedRow >= 0) {
            List<Object> row = rows.get(selectedRow);
            QxFlowLayout actions = pills(panel, new String[0], new String[0], null, value -> {});
            actions.setPadding(dp(16), dp(16), dp(16), 0);
            if (selectedKey > 0)
                actions.addView(keyAction(R.string.qx_pref_move_left, () -> moveKey(rows, -1)));
            if (selectedKey < row.size() - 1)
                actions.addView(keyAction(R.string.qx_pref_move_right, () -> moveKey(rows, 1)));
            actions.addView(keyAction(R.string.qx_pref_remove, () -> removeKey(rows)));
        }

        heading(panel, getString(R.string.qx_pref_add_key));
        pills(panel, ADDABLE_KEYS, ADDABLE_KEYS, null, key -> addKey(rows, key));
        TextView spacer = new TextView(this);
        spacer.setHeight(dp(16));
        panel.addView(spacer);
        actionRow(panel, getString(R.string.qx_pref_edit_json), getString(R.string.qx_pref_edit_json_summary), this::editExtraKeysAsJson);
    }

    private TextView keyAction(int label, Runnable action) {
        TextView pill = pill(getString(label), R.style.Qx_Pill_Outlined, false);
        pill.setOnClickListener(view -> action.run());
        return pill;
    }

    private void selectKey(int row, int key) {
        boolean same = row == selectedRow && key == selectedKey;
        selectedRow = same ? -1 : row;
        selectedKey = same ? -1 : key;
        render();
    }

    private void moveKey(List<List<Object>> rows, int offset) {
        Collections.swap(rows.get(selectedRow), selectedKey, selectedKey + offset);
        selectedKey += offset;
        saveExtraKeyRows(rows);
    }

    private void removeKey(List<List<Object>> rows) {
        rows.get(selectedRow).remove(selectedKey);
        if (rows.get(selectedRow).isEmpty())
            rows.remove(selectedRow);
        selectedRow = selectedKey = -1;
        saveExtraKeyRows(rows);
    }

    private void addKey(List<List<Object>> rows, String key) {
        if (rows.isEmpty())
            rows.add(new ArrayList<>());
        if (selectedRow < 0) {
            selectedRow = rows.size() - 1;
            selectedKey = rows.get(selectedRow).size() - 1;
        }
        selectedKey++;
        rows.get(selectedRow).add(selectedKey, key);
        saveExtraKeyRows(rows);
    }

    private List<List<Object>> extraKeyRows() throws JSONException {
        JSONArray array = new JSONArray(prefs.extra_keys_config.get());
        List<List<Object>> rows = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < array.length(); rowIndex++) {
            JSONArray row = array.getJSONArray(rowIndex);
            List<Object> keys = new ArrayList<>();
            for (int keyIndex = 0; keyIndex < row.length(); keyIndex++)
                keys.add(row.get(keyIndex));
            rows.add(keys);
        }
        return rows;
    }

    private void saveExtraKeyRows(List<List<Object>> rows) {
        JSONArray array = new JSONArray();
        for (List<Object> row : rows)
            array.put(new JSONArray(row));
        put("extra_keys_config", array.toString());
    }

    private static String keyLabel(Object key) {
        if (!(key instanceof JSONObject))
            return String.valueOf(key);
        JSONObject object = (JSONObject) key;
        Object popup = object.opt("popup");
        String label = object.optString("display", object.optString("key"));
        return popup == null ? label : label + " · " + (popup instanceof JSONObject ? ((JSONObject) popup).optString("key") : popup);
    }

    private void renderShortcuts() {
        LinearLayout panel = panel(0);
        for (String key : SHORTCUT_KEYS) {
            PrefsProto.ListPreference list = Objects.requireNonNull(prefs.keys.get(key)).asList();
            String[] labels = actionLabels(key, list.getEntries());
            int current = Arrays.asList(list.getValues()).indexOf(list.get());
            actionRow(panel, title(key), current >= 0 ? labels[current] : list.get(), () -> toggle(key));
            if (key.equals(expanded)) {
                QxFlowLayout pills = listPills(panel, key, labels);
                pills.setPadding(dp(16), dp(4), dp(16), dp(16));
            }
        }
    }

    private void renderOtherDevices() {
        boolean intercepting = prefs.enableAccessibilityServiceAutomatically.get() || KeyInterceptor.isLaunched();
        group(R.string.qx_pref_group_keyboard, panel -> {
            switchRow(panel, "showIMEWhileExternalConnected");
            switchRow(panel, "preferScancodes");
            switchRow(panel, "hardwareKbdScancodesWorkaround");
            switchRow(panel, "pauseKeyInterceptingWithEsc", prefs.dexMetaKeyCapture.get() || intercepting, R.string.lorie_pref_summary_requiresIntercepting);
            switchRow(panel, "filterOutWinkey", intercepting, 0);
            switchRow(panel, "enforceCharBasedInput");
        });

        boolean stylusAvailable = Arrays.stream(InputDevice.getDeviceIds())
                .mapToObj(InputDevice::getDevice)
                .filter(Objects::nonNull)
                .anyMatch(device -> device.supportsSource(InputDevice.SOURCE_STYLUS));
        if (stylusAvailable)
            group(R.string.qx_pref_group_stylus, panel -> {
                switchRow(panel, "stylusIsMouse");
                switchRow(panel, "showStylusClickOverride");
                switchRow(panel, "stylusButtonContactModifierMode");
            });

        group(R.string.qx_pref_group_capture, panel -> {
            switchRow(panel, "scaleTouchpad", "1".equals(prefs.touchMode.get()) && !"native".equals(prefs.displayResolutionMode.get()),
                    R.string.lorie_pref_summary_requiresTrackpadAndNative);
            if (SDK_INT >= Build.VERSION_CODES.O) {
                switchRow(panel, "pointerCapture");
                heading(panel, title("transformCapturedPointer"));
                listPills(panel, "transformCapturedPointer", prefs.transformCapturedPointer.getEntries());
            }
            switchRow(panel, "ignoreGamepadEvents");
        });

        group(R.string.qx_pref_group_phone, panel -> {
            if (SDK_INT >= Build.VERSION_CODES.P)
                switchRow(panel, "hideCutout");
            String mode = prefs.displayResolutionMode.get();
            switchRow(panel, "adjustResolution", "exact".equals(mode) || "custom".equals(mode), R.string.lorie_pref_summary_requiresExactOrCustom);
            switchRow(panel, "Reseed");
            heading(panel, title("forceOrientation"));
            listPills(panel, "forceOrientation", capitalized(prefs.forceOrientation.getEntries()));
        });

        group(R.string.qx_pref_group_extra_keys, panel -> {
            switchRow(panel, "adjustHeightForEK");
            switchRow(panel, "useTermuxEKBarBehaviour");
            switchRow(panel, "ekbarPositionIgnoreOrientation");
        });

        group(R.string.qx_pref_group_accessibility, panel -> {
            actionRow(panel, title("enableAccessibilityService"), summary("enableAccessibilityService"),
                    () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            switchRow(panel, "enableAccessibilityServiceAutomatically", intercepting, 0);
        });

        if (SamsungDexUtils.available())
            group(R.string.qx_pref_group_dex, panel ->
                    switchRow(panel, "dexMetaKeyCapture", !prefs.enableAccessibilityServiceAutomatically.get(), 0));

        group(R.string.qx_pref_group_app, panel -> {
            if (SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(this, POST_NOTIFICATIONS) == PERMISSION_DENIED)
                actionRow(panel, title("requestNotificationPermission"), null,
                        () -> ActivityCompat.requestPermissions(this, new String[]{POST_NOTIFICATIONS}, 101));
            actionRow(panel, title("configureResponseToUserActions"), null, () -> open(SHORTCUTS));
            switchRow(panel, "storeSecondaryDisplayPreferencesSeparately");
        });

        LinearLayout about = panel(0);
        actionRow(about, getString(R.string.qx_pref_about), BuildConfig.VERSION_NAME, () -> {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText(BuildConfig.VERSION_NAME, BuildConfig.VERSION_NAME));
            Toast.makeText(this, R.string.qx_pref_copied, Toast.LENGTH_SHORT).show();
        });
        actionRow(about, getString(R.string.qx_pref_classic), getString(R.string.qx_pref_classic_summary),
                () -> startActivity(new Intent(this, LoriePreferences.class).putExtra(LoriePreferences.EXTRA_CLASSIC, true)));
    }

    private void group(int title, Consumer<LinearLayout> rows) {
        String key = getString(title);
        LinearLayout panel = panel(0);
        actionRow(panel, key, null, () -> toggle(key));
        if (key.equals(expanded))
            rows.accept(panel);
    }

    private void toggle(String key) {
        expanded = key.equals(expanded) ? null : key;
        render();
    }

    private boolean accept(String key, Object value) {
        if ("displayResolutionCustom".equals(key)) {
            String[] resolution = ((String) value).split("x");
            try {
                if (resolution.length != 2 || Integer.parseInt(resolution[0]) <= 0 || Integer.parseInt(resolution[1]) <= 0)
                    throw new NumberFormatException();
            } catch (NumberFormatException ignored) {
                Toast.makeText(this, R.string.qx_pref_wrong_resolution, Toast.LENGTH_SHORT).show();
                return false;
            }
        }

        if ("showAdditionalKbd".equals(key) && (Boolean) value)
            prefs.additionalKbdVisible.put(true);

        if ("enableAccessibilityServiceAutomatically".equals(key)) {
            if (!((Boolean) value))
                KeyInterceptor.shutdown(false);
            if (checkSelfPermission(WRITE_SECURE_SETTINGS) != PERMISSION_GRANTED) {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.qx_pref_permission_denied)
                        .setMessage(getString(R.string.qx_pref_permission_secure_settings, getPackageName()))
                        .setNegativeButton(android.R.string.ok, null)
                        .show();
                return false;
            }
        }
        return true;
    }

    private void put(String key, Object value) {
        if (!accept(key, value)) {
            render();
            return;
        }
        if (value instanceof Boolean)
            prefs.putBoolean(key, (Boolean) value);
        else if (value instanceof Integer)
            prefs.putInt(key, (Integer) value);
        else
            prefs.putString(key, (String) value);
        sendBroadcast(new Intent(LoriePreferences.ACTION_PREFERENCES_CHANGED)
                .putExtra("key", key)
                .putExtra("fromBroadcast", true)
                .setPackage(getPackageName()));
        render();
    }

    private void editExtraKeysAsJson() {
        @SuppressLint("InflateParams")
        View view = getLayoutInflater().inflate(R.layout.extra_keys_config, null, false);
        EditText config = view.findViewById(R.id.extra_keys_config);
        config.setTypeface(Typeface.MONOSPACE);
        config.setText(prefs.extra_keys_config.get());
        TextView description = view.findViewById(R.id.extra_keys_config_description);
        description.setMovementMethod(LinkMovementMethod.getInstance());
        new AlertDialog.Builder(this)
                .setView(view)
                .setTitle(R.string.lorie_pref_extra_keys_config)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String text = config.getText().toString();
                    put("extra_keys_config", !text.isEmpty() ? text : TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS);
                })
                .setNeutralButton(R.string.qx_pref_reset, (dialog, which) -> put("extra_keys_config", TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private Intent immersiveDesktopIntent() {
        return new Intent(Intent.ACTION_MAIN)
                .setClassName(this, "com.termux.x11.app.ImmersiveActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private void openImmersiveDesktop() {
        Intent immersiveDesktop = immersiveDesktopIntent();
        startActivity(immersiveDesktop);
        for (ActivityManager.AppTask task : getSystemService(ActivityManager.class).getAppTasks())
            if (!Objects.equals(immersiveDesktop.getComponent(), task.getTaskInfo().baseActivity))
                task.finishAndRemoveTask();
    }

    private LinearLayout panel(int title) {
        LinearLayout panel = new LinearLayout(this, null, 0, R.style.Qx_Panel);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(24);
        panel.setLayoutParams(params);
        if (title != 0) {
            TextView heading = text(getString(title), R.style.Qx_Text_PanelTitle);
            heading.setPadding(dp(16), 0, dp(16), dp(12));
            panel.addView(heading);
        }
        content.addView(panel);
        return panel;
    }

    private void heading(LinearLayout panel, CharSequence title) {
        TextView heading = text(title, R.style.Qx_Text_Heading);
        heading.setPadding(dp(16), dp(20), dp(16), dp(12));
        panel.addView(heading);
    }

    private void switchRow(LinearLayout panel, String key) {
        switchRow(panel, key, true, 0);
    }

    private void switchRow(LinearLayout panel, String key, boolean enabled, int disabledReason) {
        boolean checked = Objects.requireNonNull(prefs.keys.get(key)).asBoolean().get();
        CharSequence description = !enabled && disabledReason != 0 ? getString(disabledReason) : summary(key);
        switchRow(panel, title(key), description, checked, enabled, () -> put(key, !checked));
    }

    private void switchRow(LinearLayout panel, CharSequence title, CharSequence description, boolean checked, boolean enabled, Runnable toggle) {
        LinearLayout row = row(panel, title, description, enabled);
        SwitchCompat control = new SwitchCompat(this);
        control.setChecked(checked);
        control.setEnabled(enabled);
        control.setClickable(false);
        control.setFocusable(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(16);
        control.setLayoutParams(params);
        row.addView(control);
        row.setOnClickListener(view -> toggle.run());
    }

    private void actionRow(LinearLayout panel, CharSequence title, CharSequence description, Runnable action) {
        LinearLayout row = row(panel, title, description, true);
        TextView chevron = text("›", R.style.Qx_Text_PanelTitle);
        chevron.setTextColor(ContextCompat.getColor(this, R.color.qx_text_2));
        chevron.setPadding(dp(16), 0, 0, 0);
        row.addView(chevron);
        row.setOnClickListener(view -> action.run());
    }

    private LinearLayout row(LinearLayout panel, CharSequence title, CharSequence description, boolean enabled) {
        LinearLayout row = new LinearLayout(this, null, 0, R.style.Qx_SwitchRow);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setEnabled(enabled);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        texts.setAlpha(enabled ? 1f : 0.5f);
        texts.addView(text(title, R.style.Qx_Text_RowTitle));
        if (description != null && description.length() > 0)
            texts.addView(text(description, R.style.Qx_Text_Description));
        row.addView(texts);
        panel.addView(row);
        return row;
    }

    private void cards(LinearLayout panel, String key, String[] values, String[] titles, String[] descriptions) {
        String current = Objects.requireNonNull(prefs.keys.get(key)).asList().get();
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int index = 0; index < values.length; index++) {
            String value = values[index];
            LinearLayout card = new LinearLayout(this, null, 0, R.style.Qx_ChoiceCard);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (index > 0)
                params.leftMargin = dp(12);
            card.setLayoutParams(params);
            card.addView(text(titles[index], R.style.Qx_Text_RowTitle));
            if (descriptions[index] != null)
                card.addView(text(descriptions[index], R.style.Qx_Text_Description));
            card.setSelected(value.equals(current));
            card.setOnClickListener(view -> put(key, value));
            row.addView(card);
        }
        panel.addView(row);
    }

    private QxFlowLayout listPills(LinearLayout panel, String key, String[] labels) {
        PrefsProto.ListPreference list = Objects.requireNonNull(prefs.keys.get(key)).asList();
        return pills(panel, list.getValues(), labels, list.get(), value -> put(key, value));
    }

    private void intPills(LinearLayout panel, String key, int[] values, String[] labels) {
        String[] texts = new String[values.length];
        for (int index = 0; index < values.length; index++)
            texts[index] = String.valueOf(values[index]);
        String current = String.valueOf(Objects.requireNonNull(prefs.keys.get(key)).asInt().get());
        pills(panel, texts, labels, current, value -> put(key, Integer.parseInt(value)));
    }

    private QxFlowLayout pills(LinearLayout panel, String[] values, String[] labels, String current, Consumer<String> pick) {
        QxFlowLayout flow = new QxFlowLayout(this);
        flow.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        flow.setPadding(dp(16), 0, dp(16), 0);
        for (int index = 0; index < values.length; index++) {
            String value = values[index];
            TextView pill = pill(labels[index], R.style.Qx_ValuePill, value.equals(current));
            pill.setOnClickListener(view -> pick.accept(value));
            flow.addView(pill);
        }
        panel.addView(flow);
        return flow;
    }

    private TextView pill(CharSequence label, int style, boolean selected) {
        TextView pill = text(label, style);
        pill.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)));
        pill.setSelected(selected);
        return pill;
    }

    private TextView text(CharSequence value, int style) {
        TextView text = new TextView(this, null, 0, style);
        text.setText(value);
        return text;
    }

    @SuppressLint("DiscouragedApi")
    private String title(String key) {
        int id = getResources().getIdentifier("lorie_pref_" + key, "string", getPackageName());
        return id != 0 ? getString(id) : key;
    }

    @SuppressLint("DiscouragedApi")
    private String summary(String key) {
        int id = getResources().getIdentifier("lorie_pref_" + key + "_summary", "string", getPackageName());
        return id != 0 ? getString(id) : null;
    }

    private String[] actionLabels(String key, String[] entries) {
        String[] labels = capitalized(entries);
        String fallback = "volumeUpAction".equals(key) || "volumeDownAction".equals(key) ? getString(R.string.qx_pref_android_volume)
                : "mediaKeysAction".equals(key) ? getString(R.string.qx_pref_android_media) : null;
        for (int index = 0; index < entries.length; index++)
            if (fallback != null && "no action".equals(entries[index]))
                labels[index] = getString(R.string.qx_pref_no_action_with, fallback);
        return labels;
    }

    private String[] strings(int... ids) {
        String[] values = new String[ids.length];
        for (int index = 0; index < ids.length; index++)
            values[index] = getString(ids[index]);
        return values;
    }

    private static String[] capitalized(String[] values) {
        String[] result = new String[values.length];
        for (int index = 0; index < values.length; index++)
            result[index] = values[index].isEmpty() ? values[index] : Character.toUpperCase(values[index].charAt(0)) + values[index].substring(1);
        return result;
    }

    private static String[] percentages(int[] values) {
        String[] labels = new String[values.length];
        for (int index = 0; index < values.length; index++)
            labels[index] = values[index] + " %";
        return labels;
    }

    private static String formatTimeout(long timeoutMs) {
        return timeoutMs < 60_000 ? (timeoutMs / 1_000) + " sec" : (timeoutMs / 60_000) + " min";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
