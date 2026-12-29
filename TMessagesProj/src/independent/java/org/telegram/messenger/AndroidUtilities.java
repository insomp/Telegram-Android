package org.telegram.messenger;

/** Local density and interpolation helpers for the embedded views. */
public final class AndroidUtilities {
    public static float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
    public static int dp(float value) { return (int) Math.ceil(density * value); }
    public static float lerp(float start, float end, float t) { return start + t * (end - start); }
}
