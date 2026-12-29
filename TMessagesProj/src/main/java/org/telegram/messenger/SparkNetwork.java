package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import java.util.regex.Pattern;

/**
 * The network this app belongs to, where accounts are Firo Spark Names. The constants are written by
 * Tools/spark/configure_network.py; the address and key of the server are in jni/tgnet/SparkNetwork.h.
 */
public final class SparkNetwork {

    public static final String APP_NAME = "SparkChat";
    public static final String DOMAIN = "chat.example.org";
    public static final String WEB_URL = "https://chat.example.org";

    /** Length of the signature that Firo Core makes for a Spark address, in hex. */
    public static final int SIGNATURE_LENGTH = 260;

    // Firo's rule for names: 1 to 20 letters, digits, hyphens and dots.
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9.-]{1,20}");
    private static final Pattern CODE = Pattern.compile("[A-Z2-9]{5}-[A-Z2-9]{5}");
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{" + SIGNATURE_LENGTH + "}");

    private SparkNetwork() {}

    /** Whether a link with this host leads to people and chats of this network, as t.me does for Telegram's. */
    public static boolean isLinkHost(String host) {
        return DOMAIN.equalsIgnoreCase(host);
    }

    /** The name in what somebody typed, or null when it cannot be a Spark Name. */
    public static String parseName(CharSequence typed) {
        if (typed == null) return null;
        String name = typed.toString().trim();
        if (name.startsWith("@")) name = name.substring(1);
        return NAME.matcher(name).matches() ? name : null;
    }

    /** The code of a sign-in, from the link to the page where it can be approved; null when the link is not ours. */
    public static String parseCode(String url) {
        if (TextUtils.isEmpty(url) || !url.startsWith(WEB_URL + "/")) return null;
        final String code = Uri.parse(url).getQueryParameter("c");
        return code != null && CODE.matcher(code).matches() ? code : null;
    }

    /**
     * The message whose signature signs somebody in. The app makes it by itself, so that no server can put another
     * text before the person who signs. It must be the same as SignMessage in the server's internal/api/auth.go.
     */
    public static String signMessage(String name, String code) {
        return APP_NAME + " sign-in: server=" + DOMAIN + " name=@" + name + " code=" + code;
    }

    /** A signature as it was pasted, without the spaces and line breaks of the paste; null when it is not one. */
    public static String parseSignature(CharSequence pasted) {
        if (pasted == null) return null;
        final String hex = pasted.toString().replaceAll("\\s+", "").toLowerCase(java.util.Locale.US);
        return HEX.matcher(hex).matches() ? hex : null;
    }
}
