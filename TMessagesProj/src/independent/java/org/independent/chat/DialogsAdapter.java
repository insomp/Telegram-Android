package org.independent.chat;

import android.content.Context;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;

import org.json.JSONObject;
import org.telegram.ui.Cells.DialogCell;
import java.util.Date;
import java.util.List;

/** Room summaries already authenticated and decrypted by the local protocol engine. */
final class DialogsAdapter extends BaseAdapter {
    private final Context context;
    private final List<JSONObject> rows;
    private final String self;
    private final boolean contacts;

    DialogsAdapter(Context context, List<JSONObject> rows, String self, boolean contacts) {
        this.context = context;
        this.rows = rows;
        this.self = self;
        this.contacts = contacts;
    }

    public int getCount() { return rows.size(); }
    public JSONObject getItem(int position) { return rows.get(position); }
    public long getItemId(int position) { return getItem(position).optLong("id"); }

    public View getView(int i, View recycled, ViewGroup parent) {
        JSONObject r = getItem(i);
        DialogCell cell = recycled instanceof DialogCell c ? c : new DialogCell(context);
        String kind = r.optString("kind");
        String type = switch (kind) {
            case "channel" -> "Channel";
            case "group" -> "Group";
            default -> "Direct";
        };
        if (contacts) {
            cell.setDialog(r.optString("title"), "Paired contact", "Message", 0, false);
            return cell;
        }
        String preview = r.optString("preview", "");
        String sender = r.optString("sender", "");
        if (preview.isEmpty()) {
            preview = r.optLong("id") == 0 ? "Private conversation" : type + " · " + r.optInt("count") + " members";
        } else if (kind.equals("group") && !sender.isEmpty()) {
            preview = (sender.equals(self) ? "You" : "@" + sender) + ": " + preview;
        }
        if (r.optBoolean("muted")) preview = "Muted · " + preview;
        long date = r.optLong("date", 0);
        String when = type;
        if (date > 0 && date < Long.MAX_VALUE / 1000) {
            Date d = new Date(date * 1000);
            when = (DateUtils.isToday(d.getTime()) ? DateFormat.getTimeFormat(context)
                    : DateFormat.getDateFormat(context)).format(d);
        }
        cell.setDialog(r.optString("title"),preview,when,r.optInt("unread"),r.optBoolean("muted"));
        return cell;
    }
}
