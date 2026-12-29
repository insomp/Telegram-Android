/* Adapted for Pair Chat from Telegram Android 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Retained generatePath. Replaced theme, gradients and caching with solid fills. GPL-2.0, see LICENSE and INDEPENDENT.md. */
package org.telegram.ui.ActionBar;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Telegram's full text and media bubble paths with solid colors, no cache or theme service. */
public final class MessageDrawable extends Drawable {
    public static final int TYPE_TEXT = 0, TYPE_MEDIA = 1, TYPE_PREVIEW = 2;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final boolean isOut;
    private final int currentType;
    private boolean isTopNear, isBottomNear;
    private final boolean botButtonsBottom = false, drawFullBubble = true;
    private final int topY = 0;
    private int currentBackgroundHeight;
    public MessageDrawable(boolean outgoing, boolean media, int color) {
        isOut = outgoing;
        currentType = media ? TYPE_MEDIA : TYPE_TEXT;
        paint.setColor(color);
    }

    public void setTopBottomNear(boolean topNear, boolean bottomNear) {
        isTopNear = topNear;
        isBottomNear = bottomNear;
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        currentBackgroundHeight = bounds.height();
        path.rewind();
        generatePath(path, bounds, dp(2), dp(14), dp(6), dp(6), bounds.top, true, true, true);
        canvas.drawPath(path, paint);
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }

    private void generatePath(Path path, Rect bounds, int padding, int rad, int smallRad, int nearRad, int top, boolean drawFullBottom, boolean drawFullTop, boolean customPaint) {
        MessageBubblePath.generate(path, rect, bounds, padding, rad, smallRad, nearRad, top, drawFullBottom, drawFullTop,
                customPaint, isOut, currentType, drawFullBubble, botButtonsBottom, isTopNear, isBottomNear, topY, currentBackgroundHeight);
    }

}
