package org.telegram.ui.ActionBar;

import android.view.Window;
import android.view.WindowManager;

public final class LaunchWindow {
    private LaunchWindow() {}
    public static void resizeForKeyboard(Window window) {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
}
