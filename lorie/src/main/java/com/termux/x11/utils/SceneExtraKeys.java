package com.termux.x11.utils;

import android.view.View;

import com.termux.x11.MainActivity;
import com.termux.x11.extrakeys.ExtraKeysView;

public class SceneExtraKeys {
    private static TermuxX11ExtraKeys extraKeys;

    public static void bind(View root) {
        ExtraKeysView extraKeysView = (ExtraKeysView) root;
        extraKeys = new TermuxX11ExtraKeys((view, keyCode, event) -> false, root.getContext(), extraKeysView, MainActivity::getFocusedOrAnyInstance);
        extraKeysView.reload();
    }

    public static void reload() {
        if (extraKeys != null)
            extraKeys.reload();
    }
}
