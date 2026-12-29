package org.telegram.ui.Components;

import android.view.View;
import android.view.ViewGroup;

public final class ChatListStyle {
    private ChatListStyle() {}
    public static void dialogs(ViewGroup list) {
        list.setClipToPadding(false);
        list.setPivotY(0);
        list.setVerticalScrollBarEnabled(true);
    }

    public static void messages(ViewGroup list, boolean showScrollBar) {
        list.setNestedScrollingEnabled(false);
        list.setVerticalScrollBarEnabled(showScrollBar);
        list.setClipToPadding(false);
        list.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
    }
}
