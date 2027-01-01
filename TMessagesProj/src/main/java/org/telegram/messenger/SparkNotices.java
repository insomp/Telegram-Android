package org.telegram.messenger;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tgnet.tl.TL_update;
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble;
import org.telegram.ui.NotificationsCustomSettingsActivity;

import java.util.ArrayList;

/**
 * Notifications for new stories and for reactions.
 *
 * Telegram's servers send the text of these through Google. This server only wakes the phone up, and what has happened
 * comes over the app's own connection, so the notification is made here.
 */
public class SparkNotices {

    private static final int DAY = 24 * 60 * 60;

    /** Somebody who looks at the app sees it there. */
    private static boolean away() {
        return ApplicationLoader.mainInterfacePaused || !ApplicationLoader.isScreenOn;
    }

    private static int now(int account) {
        return ConnectionsManager.getInstance(account).getCurrentTime();
    }

    private static void show(int account, MessageObject message) {
        final ArrayList<MessageObject> messages = new ArrayList<>();
        messages.add(message);
        NotificationsController.getInstance(account).processNewMessages(messages, true, true, null);
    }

    public static void story(int account, long dialogId, TL_stories.StoryItem story) {
        if (!(story instanceof TL_stories.TL_storyItem) || story.edited || story.out || dialogId == UserConfig.getInstance(account).getClientUserId()) {
            return;
        }
        final MessagesController controller = MessagesController.getInstance(account);
        final SharedPreferences preferences = MessagesController.getNotificationsSettings(account);
        final String key = "newestStory_" + dialogId;
        if (story.id <= preferences.getInt(key, 0)) {
            return; // the same one again: somebody has reacted to it, or it is on the profile now
        }
        preferences.edit().putInt(key, story.id).apply();
        if (!away() || story.date < now(account) - DAY || story.id <= controller.getStoriesController().dialogIdToMaxReadId.get(dialogId)) {
            return;
        }
        if (!NotificationsCustomSettingsActivity.areStoriesNotMuted(account, dialogId)) {
            return;
        }
        final String name = DialogObject.getName(account, dialogId);
        if (TextUtils.isEmpty(name)) {
            return;
        }
        final TLRPC.User user = dialogId > 0 ? controller.getUser(dialogId) : null;
        if (user != null && user.stories_hidden) {
            return; // in the archive
        }
        final TLRPC.TL_message message = new TLRPC.TL_message();
        message.id = story.id;
        message.date = story.date;
        message.dialog_id = dialogId;
        message.peer_id = controller.getPeer(dialogId);
        message.from_id = message.peer_id;
        message.flags |= 256;
        message.message = LocaleController.getString(R.string.StoryNotificationSingle);
        final MessageObject object = new MessageObject(account, message, message.message, name, name, false, dialogId < 0, false, false);
        object.isStoryPush = true;
        object.isStoryPushHidden = preferences.getBoolean("EnableHideStoriesSenders", false);
        show(account, object);
    }

    private static boolean wants(int account, String key, long from) {
        final SharedPreferences preferences = MessagesController.getNotificationsSettings(account);
        return preferences.getBoolean(key, true) &&
            (!preferences.getBoolean(key + "Contacts", false) || ContactsController.getInstance(account).contactsDict.get(from) != null);
    }

    public static boolean wantsStoryReaction(int account, long from) {
        return away() && wants(account, "EnableReactionsStories", from);
    }

    public static void reaction(int account, long dialogId, TL_update.TL_updateMessageReactions update) {
        if (update.reactions == null) {
            return;
        }
        final long self = UserConfig.getInstance(account).getClientUserId();
        TLRPC.MessagePeerReaction newest = null;
        for (int i = 0; i < update.reactions.recent_reactions.size(); ++i) {
            final TLRPC.MessagePeerReaction r = update.reactions.recent_reactions.get(i);
            if (r.unread && DialogObject.getPeerDialogId(r.peer_id) != self && (newest == null || r.date > newest.date)) {
                newest = r;
            }
        }
        if (newest == null) {
            seen(account, dialogId, update.msg_id); // taken back, or looked at on another device
            return;
        }
        final long from = DialogObject.getPeerDialogId(newest.peer_id);
        final int date = newest.date;
        final String emoji = ReactionsLayoutInBubble.VisibleReaction.fromTL(newest.reaction).emojicon;
        if (!away() || dialogId == self || date < now(account) - DAY || !wants(account, "EnableReactionsMessages", from)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final TLRPC.Message about = MessagesStorage.getInstance(account).getMessage(dialogId, update.msg_id);
            AndroidUtilities.runOnUIThread(() -> react(account, dialogId, update, from, date, emoji, about));
        });
    }

    private static void react(int account, long dialogId, TL_update.TL_updateMessageReactions update, long from, int date, String emoji, TLRPC.Message about) {
        final MessagesController controller = MessagesController.getInstance(account);
        final TLRPC.Chat chat = dialogId < 0 ? controller.getChat(-dialogId) : null;
        final String name = DialogObject.getName(account, from);
        final String title = chat != null ? chat.title : name;
        final String text;
        if (!MessagesController.getNotificationsSettings(account).getBoolean("EnableReactionsPreview", true) || TextUtils.isEmpty(name) || TextUtils.isEmpty(emoji)) {
            text = LocaleController.getString(R.string.PushReactHidden);
        } else {
            String of = about != null && about.message != null ? about.message.replace('\n', ' ').trim() : "";
            if (of.length() > 100) {
                of = of.substring(0, 100) + "…";
            }
            if (chat != null) {
                text = of.length() > 0
                    ? LocaleController.formatString(R.string.PushChatReactText, name, title, emoji, of)
                    : LocaleController.formatString(R.string.PushChatReactNotext, name, title, emoji);
            } else {
                text = of.length() > 0
                    ? LocaleController.formatString(R.string.PushReactText, name, emoji, of)
                    : LocaleController.formatString(R.string.PushReactNoText, name, emoji);
            }
        }
        final boolean group = chat != null && chat.megagroup;
        final TLRPC.TL_message message = new TLRPC.TL_message();
        message.id = update.msg_id;
        message.date = date;
        message.dialog_id = dialogId;
        message.peer_id = controller.getPeer(dialogId);
        message.from_id = controller.getPeer(from);
        message.flags |= 256;
        if (group) {
            message.flags |= 0x80000000;
        }
        message.message = text;
        if (update.top_msg_id != 0) {
            message.reply_to = new TLRPC.TL_messageReplyHeader();
            message.reply_to.forum_topic = true;
            message.reply_to.reply_to_top_id = update.top_msg_id;
        }
        final MessageObject object = new MessageObject(account, message, text, title, name, false, chat != null && !group, group, false);
        object.isReactionPush = true;
        show(account, object);
    }

    /** Takes the notification of a reaction away, or those of a whole chat. */
    public static void seen(int account, long dialogId, int id) {
        NotificationsController.getInstance(account).removeReactions(dialogId, id);
    }
}
