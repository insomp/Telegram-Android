/*
 * Default wallpaper from Telegram Android 4a0740dc, GPL-2.0.
 * Theme.createDefaultWallpaper and the initial phase of jni/image.cpp's
 * generateGradient, ported to Java so Telegram's JNI loader is unnecessary.
 */
package org.independent.chat;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Static default gradient and original bundled pattern, shared across conversations. */
final class ChatWallpaper {
    private final Bitmap gradient = firstFrame();
    private final Bitmap mask;

    ChatWallpaper(Resources resources) {
        Bitmap source = BitmapFactory.decodeResource(resources, R.drawable.default_pattern);
        mask = source.extractAlpha();
        source.recycle();
    }

    Drawable drawable() {
        return new Drawable() {
            final Paint base = new Paint(Paint.FILTER_BITMAP_FLAG);
            final Paint pattern = new Paint(Paint.FILTER_BITMAP_FLAG);
            final RectF cover = new RectF();
            {
                pattern.setColor(Color.BLACK);
                pattern.setBlendMode(BlendMode.SOFT_LIGHT);
                setAlpha(255);
            }
            @Override protected void onBoundsChange(Rect b) {
                float scale = Math.max((float)b.width() / mask.getWidth(), (float)b.height() / mask.getHeight());
                float w = mask.getWidth() * scale / 2, h = mask.getHeight() * scale / 2;
                cover.set(b.exactCenterX() - w, b.exactCenterY() - h, b.exactCenterX() + w, b.exactCenterY() + h);
            }
            @Override public void draw(Canvas canvas) {
                canvas.save();
                canvas.clipRect(getBounds());
                canvas.drawBitmap(gradient, null, getBounds(), base);
                canvas.drawBitmap(mask, null, cover, pattern);
                canvas.restore();
            }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            @Override public void setAlpha(int alpha) {
                base.setAlpha(alpha);
                pattern.setAlpha(Math.round(alpha * 0.34f));
                invalidateSelf();
            }
            @Override public void setColorFilter(ColorFilter filter) {
                base.setColorFilter(filter);
                invalidateSelf();
            }
        };
    }

    private static Bitmap firstFrame() {
        // MotionBackgroundDrawable uses a 60 x 80 mesh. At phase zero the four
        // stops use even numbered positions with the vertical axis reversed.
        final int width = 60, height = 80;
        int[] colors = {0xffdbddbb, 0xff6ba587, 0xffd5d88d, 0xff88b884};
        double[] px = {.80, .35, .20, .65}, py = {.90, .75, .10, .25};
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double dx = x / (double)width - .5, dy = y / (double)height - .5;
                double angle = .35 * .35 * (dx * dx + dy * dy) * .8 * 8;
                double cos = Math.cos(angle), sin = Math.sin(angle);
                double u = Math.max(0, Math.min(1, .5 + dx * cos - dy * sin));
                double v = Math.max(0, Math.min(1, .5 + dx * sin + dy * cos));
                double r = 0, g = 0, b = 0, sum = 0;
                for (int i = 0; i < colors.length; i++) {
                    double d = Math.max(0, .9 - Math.hypot(u - px[i], v - py[i]));
                    double weight = d * d * d * d;
                    sum += weight;
                    r += weight * Color.red(colors[i]);
                    g += weight * Color.green(colors[i]);
                    b += weight * Color.blue(colors[i]);
                }
                pixels[y * width + x] = Color.rgb((int)(r / sum), (int)(g / sum), (int)(b / sum));
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }
}
