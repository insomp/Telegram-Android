/* Telegram Android DialogCell avatar, shared with the chat header. GPL-2.0. */
package org.telegram.ui.Cells;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.Locale;

public final class ChatAvatar extends Drawable {
    private static final int[] TOP = {0xff63b9ff,0xffac96ff,0xff6bdaa5,0xfff5ad66,0xffe986be,0xff72ccd7};
    private static final int[] BOTTOM = {0xff3982da,0xff7561d6,0xff2cac82,0xffe3744c,0xffca598b,0xff3399ab};
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String initials;
    private final int color;

    public ChatAvatar(String title) {
        String label = title.replaceFirst("^@", "").trim();
        initials = label.isEmpty() ? "?" : label.substring(0, label.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        color = Math.floorMod(title.hashCode(), TOP.length);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    @Override protected void onBoundsChange(Rect r) {
        fill.setShader(new LinearGradient(0, r.top, 0, r.bottom, TOP[color], BOTTOM[color], Shader.TileMode.CLAMP));
        text.setTextSize(Math.min(r.width(), r.height()) * 0.41f);
    }

    @Override public void draw(Canvas canvas) {
        Rect r = getBounds();
        float x = r.exactCenterX(), y = r.exactCenterY();
        canvas.drawCircle(x, y, Math.min(r.width(), r.height()) / 2f, fill);
        canvas.drawText(initials, x, y - (text.ascent() + text.descent()) / 2, text);
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); text.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) {
        fill.setColorFilter(filter);
        text.setColorFilter(filter);
        invalidateSelf();
    }
}
