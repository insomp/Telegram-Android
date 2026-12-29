package org.telegram.ui.Cells;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Shared DialogCell measurements and rendering for a two-line row. */
final class DialogRowLayout {
    static final float BADGE_SIZE = 20.666f;
    static final float BADGE_TEXT_PADDING = 6.333f;
    static final float BADGE_TEXT_MIN_WIDTH = 8f;
    static final float BADGE_GAP = 25 - BADGE_TEXT_MIN_WIDTH;
    static final float BADGE_MARGIN = 15.666f;

    static int countWidth(TextPaint paint, String count) {
        return Math.max(dp(BADGE_TEXT_MIN_WIDTH), (int) Math.ceil(paint.measureText(count)));
    }

    static StaticLayout counter(String count, TextPaint paint, int width) {
        return new StaticLayout(count, paint, width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
    }

    static int countLeft(int width, int countWidth) {
        return width - dp(BADGE_MARGIN) - (countWidth + dp(BADGE_TEXT_PADDING * 2));
    }

    static void drawBadge(Canvas canvas, RectF rect, Paint paint) {
        canvas.drawRoundRect(rect, dp(11.5f), dp(11.5f), paint);
    }
}
