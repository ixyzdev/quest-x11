package com.termux.x11.utils;

import android.view.View;

import com.termux.x11.MainActivity;
import com.termux.x11.extrakeys.ExtraKeysConstants;
import com.termux.x11.extrakeys.ExtraKeysInfo;
import com.termux.x11.extrakeys.ExtraKeysView;

import org.json.JSONException;

public class SceneKeyboard {
    private static final String LAYOUT = "["
            + "[\"ESC\",\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\",\"0\",\"BKSP\"],"
            + "[\"TAB\",\"q\",\"w\",\"e\",\"r\",\"t\",\"y\",\"u\",\"i\",\"o\",\"p\",\"DEL\"],"
            + "[\"CTRL\",\"a\",\"s\",\"d\",\"f\",\"g\",\"h\",\"j\",\"k\",\"l\",\";\",\"ENTER\"],"
            + "[\"SHIFT\",\"z\",\"x\",\"c\",\"v\",\"b\",\"n\",\"m\",\",\",\".\",\"/\",\"UP\"],"
            + "[\"ALT\",\"KEYBOARD\",\"-\",\"=\",\"[\",\"]\",\"'\",\"\\\\\",\"SPACE\",\"LEFT\",\"DOWN\",\"RIGHT\"]"
            + "]";

    public static void bind(View root) {
        ExtraKeysView keyboardView = (ExtraKeysView) root;
        ExtraKeysInfo layout;
        try {
            layout = new ExtraKeysInfo(LAYOUT, "default", ExtraKeysConstants.CONTROL_CHARS_ALIASES);
        } catch (JSONException exception) {
            throw new IllegalStateException(exception);
        }
        new TermuxX11ExtraKeys((view, keyCode, event) -> false, root.getContext(), keyboardView, MainActivity::getFocusedOrAnyInstance) {
            @Override
            public void setExtraKeys() {}

            @Override
            public ExtraKeysInfo getExtraKeysInfo() {
                return layout;
            }
        };
        keyboardView.reload();
    }
}
