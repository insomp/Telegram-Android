package org.telegram.ui.ActionBar;

import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import org.telegram.messenger.AndroidUtilities;
import static org.telegram.ui.ActionBar.MessageDrawable.TYPE_MEDIA;
import static org.telegram.ui.ActionBar.MessageDrawable.TYPE_PREVIEW;

/** Original message contour shared by both renderers. All input is per-draw. */
public final class MessageBubblePath {
    private MessageBubblePath() {}
    private static int dp(int currentType, float value) {
        return currentType == TYPE_PREVIEW ? (int) Math.ceil(3 * value) : AndroidUtilities.dp(value);
    }

    public static void generate(Path path, RectF rect, Rect bounds, int padding, int rad, int smallRad, int nearRad, int top,
            boolean drawFullBottom, boolean drawFullTop, boolean customPaint, boolean isOut, int currentType,
            boolean drawFullBubble, boolean botButtonsBottom, boolean isTopNear, boolean isBottomNear,
            int topY, int currentBackgroundHeight) {
        path.rewind();
        int heightHalf = (bounds.height() - padding) >> 1;
        if (rad > heightHalf) {
            rad = heightHalf;
        }
        if (isOut) {
            // LEFT-BOTTOM <- RIGHT-BOTTOM
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                int radToUse = botButtonsBottom ? nearRad : rad;
                if (currentType == TYPE_MEDIA) {
                    path.moveTo(bounds.right - dp(currentType, 8) - radToUse, bounds.bottom - padding);
                } else {
                    path.moveTo(bounds.right - dp(currentType, 2.6f), bounds.bottom - padding);
                }
                path.lineTo(bounds.left + padding + radToUse, bounds.bottom - padding);
                rect.set(bounds.left + padding, bounds.bottom - padding - radToUse * 2, bounds.left + padding + radToUse * 2, bounds.bottom - padding);
                path.arcTo(rect, 90, 90, false);
            } else {
                path.moveTo(bounds.right - dp(currentType, 8), top - topY + currentBackgroundHeight);
                path.lineTo(bounds.left + padding, top - topY + currentBackgroundHeight);
            }
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullTop) {
                // LEFT-BOTTOM -> LEFT-TOP
                path.lineTo(bounds.left + padding, bounds.top + padding + rad);
                rect.set(bounds.left + padding, bounds.top + padding, bounds.left + padding + rad * 2, bounds.top + padding + rad * 2);
                path.arcTo(rect, 180, 90, false);

                // LEFT-TOP -> RIGHT-TOP
                int radToUse = isTopNear ? nearRad : rad;
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.right - padding - radToUse, bounds.top + padding);
                    rect.set(bounds.right - padding - radToUse * 2, bounds.top + padding, bounds.right - padding, bounds.top + padding + radToUse * 2);
                } else {
                    path.lineTo(bounds.right - dp(currentType, 8) - radToUse, bounds.top + padding);
                    rect.set(bounds.right - dp(currentType, 8) - radToUse * 2, bounds.top + padding, bounds.right - dp(currentType, 8), bounds.top + padding + radToUse * 2);
                }
                path.arcTo(rect, 270, 90, false);
            } else {
                // LEFT-BOTTOM -> LEFT-TOP
                path.lineTo(bounds.left + padding, top - topY - dp(currentType, 2));

                // LEFT-TOP -> RIGHT-TOP
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.right - padding, top - topY - dp(currentType, 2));
                } else {
                    path.lineTo(bounds.right - dp(currentType, 8), top - topY - dp(currentType, 2));
                }
            }
            // RIGHT-TOP -> RIGHT-BOTTOM
            if (currentType == TYPE_MEDIA) {
                if (customPaint || drawFullBottom) {
                    int radToUse = isBottomNear ? nearRad : rad;

                    path.lineTo(bounds.right - padding, bounds.bottom - padding - radToUse);
                    rect.set(bounds.right - padding - radToUse * 2, bounds.bottom - padding - radToUse * 2, bounds.right - padding, bounds.bottom - padding);
                    path.arcTo(rect, 0, 90, false);
                } else {
                    path.lineTo(bounds.right - padding, top - topY + currentBackgroundHeight);
                }
            } else {
                if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                    path.lineTo(bounds.right - dp(currentType, 8), bounds.bottom - padding - smallRad - dp(currentType, 3));
                    rect.set(bounds.right - dp(currentType, 8), bounds.bottom - padding - smallRad * 2 - dp(currentType, 9), bounds.right - dp(currentType, 7) + smallRad * 2, bounds.bottom - padding - dp(currentType, 1));
                    path.arcTo(rect, 180, -83, false);
                } else {
                    path.lineTo(bounds.right - dp(currentType, 8), top - topY + currentBackgroundHeight);
                }
            }
        } else {
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                int radToUse = botButtonsBottom ? nearRad : rad;

                if (currentType == TYPE_MEDIA) {
                    path.moveTo(bounds.left + dp(currentType, 8) + radToUse, bounds.bottom - padding);
                } else {
                    path.moveTo(bounds.left + dp(currentType, 2.6f), bounds.bottom - padding);
                }
                path.lineTo(bounds.right - padding - radToUse, bounds.bottom - padding);
                rect.set(bounds.right - padding - radToUse * 2, bounds.bottom - padding - radToUse * 2, bounds.right - padding, bounds.bottom - padding);
                path.arcTo(rect, 90, -90, false);
            } else {
                path.moveTo(bounds.left + dp(currentType, 8), top - topY + currentBackgroundHeight);
                path.lineTo(bounds.right - padding, top - topY + currentBackgroundHeight);
            }
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullTop) {
                path.lineTo(bounds.right - padding, bounds.top + padding + rad);
                rect.set(bounds.right - padding - rad * 2, bounds.top + padding, bounds.right - padding, bounds.top + padding + rad * 2);
                path.arcTo(rect, 0, -90, false);

                int radToUse = isTopNear ? nearRad : rad;
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.left + padding + radToUse, bounds.top + padding);
                    rect.set(bounds.left + padding, bounds.top + padding, bounds.left + padding + radToUse * 2, bounds.top + padding + radToUse * 2);
                } else {
                    path.lineTo(bounds.left + dp(currentType, 8) + radToUse, bounds.top + padding);
                    rect.set(bounds.left + dp(currentType, 8), bounds.top + padding, bounds.left + dp(currentType, 8) + radToUse * 2, bounds.top + padding + radToUse * 2);
                }
                path.arcTo(rect, 270, -90, false);
            } else {
                path.lineTo(bounds.right - padding, top - topY - dp(currentType, 2));
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.left + padding, top - topY - dp(currentType, 2));
                } else {
                    path.lineTo(bounds.left + dp(currentType, 8), top - topY - dp(currentType, 2));
                }
            }
            if (currentType == TYPE_MEDIA) {
                if (customPaint || drawFullBottom) {
                    int radToUse = isBottomNear || botButtonsBottom ? nearRad : rad;

                    path.lineTo(bounds.left + padding, bounds.bottom - padding - radToUse);
                    rect.set(bounds.left + padding, bounds.bottom - padding - radToUse * 2, bounds.left + padding + radToUse * 2, bounds.bottom - padding);
                    path.arcTo(rect, 180, -90, false);
                } else {
                    path.lineTo(bounds.left + padding, top - topY + currentBackgroundHeight);
                }
            } else {
                if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                    path.lineTo(bounds.left + dp(currentType, 8), bounds.bottom - padding - smallRad - dp(currentType, 3));
                    rect.set(bounds.left + dp(currentType, 7) - smallRad * 2, bounds.bottom - padding - smallRad * 2 - dp(currentType, 9), bounds.left + dp(currentType, 8), bounds.bottom - padding - dp(currentType, 1));
                    path.arcTo(rect, 0, 83, false);
                } else {
                    path.lineTo(bounds.left + dp(currentType, 8), top - topY + currentBackgroundHeight);
                }
            }
        }
        path.close();
    }

}
