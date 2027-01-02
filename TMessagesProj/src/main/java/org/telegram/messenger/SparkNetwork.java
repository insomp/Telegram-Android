package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.regex.Pattern;

/**
 * The network this app belongs to, where accounts are Firo Spark Names. The constants are written by
 * Tools/spark/configure_network.py; the address and key of the server are in jni/tgnet/SparkNetwork.h.
 */
public final class SparkNetwork {

    public static final String APP_NAME = "Sidelane";
    public static final String DOMAIN = "chat.example.org";
    public static final String WEB_URL = "https://chat.example.org";
    /** Whether folders of chats can be shared with a link; the server has no such links. */
    public static final boolean FOLDER_LINKS = false;

    /** Whether polls can have pictures, and answers that voters add; the server has only plain ones. */
    public static final boolean POLL_EXTRAS = false;
    /** Whether planned messages can repeat, and live locations can warn when somebody is near. */
    public static final boolean REPEATS = false, PROXIMITY = false;
    /** Privacy settings for what this network does not have: phone numbers, birthdays, gifts, music, paid messages. */
    public static final boolean PRIVACY_EXTRAS = false;
    /**
     * Other things that Telegram's servers have and this one does not: help with texts from an AI, live stories,
     * accounts that delete themselves, notes when a contact joins.
     */
    public static final boolean EXTRAS = false;
    /**
     * What makes people, groups and chats look and sound different: colors, backgrounds of single chats, tags of members,
     * own notification sounds, birthdays, music and channels on profiles; also the filter for spam, and notifications
     * of stories and reactions. What Telegram sells of it is for everybody here.
     */
    public static final boolean PERSONAL = true;
    /**
     * Emoji that are pictures of their own: in messages, as a reaction, next to a name, or as a pattern behind it. They
     * are for everybody here, see {@link UserConfig#canUseEmoji}.
     */
    public static final boolean CUSTOM_EMOJI = true;
    /**
     * What Telegram has for stories only with Premium and this server for everybody: how long they are shown, links on
     * them, and several stories from one long video.
     */
    public static final boolean STORIES_FOR_ALL = true;
    /** Klipy, where the server finds GIFs, asks for these words in the search field. */
    public static final String GIF_SEARCH_HINT = "Search KLIPY";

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

    // Channels and groups have names of their own, which are not Spark Names. The server puts one of these in front of
    // them, so that they are never taken for the person of the same name, and links become DOMAIN/channel/name and
    // DOMAIN/group/name.
    private static final String CHANNEL = "channel/", GROUP = "group/";
    private static final Pattern CHANNEL_NAME = Pattern.compile("(?=.*[A-Za-z])[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?");
    public static final int CHANNEL_NAME_MIN = 3;
    public static final int CHANNEL_NAME_MAX = 32;

    /** How long the part before the name of a channel or group is, 0 if this is another username. */
    private static int prefixLength(String username) {
        if (username != null) {
            for (String prefix : new String[] {CHANNEL, GROUP}) {
                if (username.length() > prefix.length() && username.regionMatches(true, 0, prefix, 0, prefix.length())) {
                    return prefix.length();
                }
            }
        }
        return 0;
    }

    /** Whether a username is that of a channel or a group. */
    public static boolean isChannelName(String username) {
        return prefixLength(username) > 0;
    }

    /** The name of a channel or group as people type it. */
    public static String shortChannelName(String username) {
        return isChannelName(username) ? username.substring(prefixLength(username)) : username;
    }

    /** The username of the channel, or group, that has this name. */
    public static String fullChannelName(String name, boolean group) {
        return TextUtils.isEmpty(name) || isChannelName(name) ? name : (group ? GROUP : CHANNEL) + name;
    }

    /** How a username is shown: with an @ if it is a person's. */
    public static String shownName(String username) {
        return isChannelName(username) ? username : "@" + username;
    }

    // Contacts that are passed on have the Spark Name, with its @, where Telegram has the phone number.

    /** What stands for a person in a contact that is passed on, or null when they have no name. */
    public static String contactOf(TLRPC.User user) {
        final String name = UserObject.getPublicUsername(user);
        return TextUtils.isEmpty(name) ? null : "@" + name;
    }

    /** The person as they go into a contact, with the Spark Name in place of a phone number. */
    public static TLRPC.User contact(TLRPC.User user) {
        final TLRPC.User contact = new TLRPC.TL_userContact_old2();
        contact.id = user.id;
        contact.access_hash = user.access_hash;
        contact.photo = user.photo;
        contact.status = user.status;
        contact.first_name = user.first_name;
        contact.last_name = user.last_name;
        contact.phone = contactOf(user);
        return contact;
    }

    public static boolean isContactName(String phone) {
        return phone != null && phone.startsWith("@");
    }

    /** What comes before the name of a channel, or group, where it is typed. */
    public static String channelLinkPrefix(boolean group) {
        return DOMAIN + "/" + (group ? GROUP : CHANNEL);
    }

    /** Whether a name is made of the right letters for a channel. Its length is another matter. */
    public static boolean isChannelNameText(String name) {
        return CHANNEL_NAME.matcher(name).matches();
    }

    /** The parts of a link's path, with the name of a channel or group as one of them. */
    public static ArrayList<String> pathOf(Uri link) {
        final ArrayList<String> parts = new ArrayList<>(link.getPathSegments());
        if (parts.size() > 1 && isChannelName(parts.get(0) + "/" + parts.get(1))) {
            final String name = parts.remove(1);
            parts.set(0, parts.get(0) + "/" + name);
        }
        return parts;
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
