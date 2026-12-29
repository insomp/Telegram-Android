package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.function.IntConsumer;
import org.independent.chat.R;
import org.telegram.ui.Components.ConversationTabs;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Independent host for the same adaptive tab sizing used by Telegram's glass bar. */
@android.annotation.SuppressLint("ViewConstructor") // Programmatically constructed with its navigation callback.
public final class MainTabsLayout extends ViewGroup {
    public static final int CONTACTS = 0, CHATS = 1, SETTINGS = 2;
    private final ConversationTabs sizing = new ConversationTabs(this, child -> child.getVisibility() == VISIBLE);

    public MainTabsLayout(Context context, int selected, IntConsumer navigate) {
        super(context);
        setBackgroundColor(0xffffffff);
        setPadding(dp(6), dp(6), dp(6), dp(6));
        setElevation(dp(6));
        String[] names = {"Contacts", "Chats", "Settings"};
        int[] icons = {R.drawable.msg_contacts, R.drawable.msg_discuss, R.drawable.msg_settings};
        for (int i = 0; i < names.length; i++) {
            int index = i;
            Tab tab = new Tab(context, names[i], icons[i], selected == i);
            tab.setOnClickListener(v -> navigate.accept(index));
            addView(tab);
        }
    }

    @Override protected void onMeasure(int width, int height) {
        sizing.measure(width, height, 0);
        setMeasuredDimension(MeasureSpec.getSize(width), MeasureSpec.getSize(height));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int start = (getWidth() - sizing.measuredWidth) / 2 + getPaddingLeft();
        for (int i = 0; i < getChildCount(); i++) {
            int x = start + sizing.tabsLeftPos[i];
            int w = sizing.tabsWidth[i];
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = getWidth() - x - w;
            getChildAt(i).layout(x, getPaddingTop(), x + w, getHeight() - getPaddingBottom());
        }
    }

    private static final class Tab extends TextView implements ConversationTabs.Tab {
        Tab(Context context, String name, int image, boolean selected) {
            super(context);
            setText(name);
            setGravity(Gravity.CENTER);
            setSingleLine(true);
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            setIncludeFontPadding(false);
            int color = selected ? 0xff167bd0 : 0xff607486;
            setTextColor(color);
            Drawable icon = getResources().getDrawable(image, context.getTheme()).mutate();
            icon.setTint(color);
            icon.setBounds(0, 0, dp(24), dp(24));
            setCompoundDrawables(null, icon, null, null);
            setCompoundDrawablePadding(dp(3));
            setSelected(selected);
            setFocusable(true);
            if (selected) {
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(0xffe5f3ff);
                shape.setCornerRadius(dp(28));
                setBackground(shape);
            }
        }
        @Override public float measureTextWidth() {
            return getPaint().measureText(getText().toString());
        }
        @Override public float measureTextWidth(float size) {
            float previous = getPaint().getTextSize();
            getPaint().setTextSize(dp(size));
            float measured = measureTextWidth();
            getPaint().setTextSize(previous);
            return measured;
        }
        @Override public void setTextSizeDp(float size) {
            if (getTextSize() != dp(size)) setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(size));
        }
    }
}
