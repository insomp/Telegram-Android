package org.independent.chat;

import android.content.Context;
import android.text.Layout;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Keep the timestamp at the bottom right, sharing the last line when it fits. */
final class MessageTextLayout extends FrameLayout {
    private TextView message, timestamp;

    public MessageTextLayout(Context context) {
        super(context);
    }

    void setContent(TextView message, TextView timestamp) {
        removeAllViews();
        this.message = message;
        this.timestamp = timestamp;
        addView(message, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        addView(timestamp, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (message == null) return;
        Layout layout = message.getLayout();
        int last = layout.getLineCount() - 1;
        int width = getMeasuredWidth();
        int max = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(widthSpec);
        int height = message.getMeasuredHeight();
        int required = timestamp.getMeasuredWidth() + dp(7);
        // Preserve bidirectional text placement. Use a separate line whenever
        // the text is right-aligned or there's no space for the full receipt.
        if (last < 0 || getLayoutDirection() == LAYOUT_DIRECTION_RTL || layout.getParagraphDirection(last) < 0 ||
                layout.getLineRight(last) + required > max) {
            height += timestamp.getMeasuredHeight();
        } else {
            width = Math.max(width, (int)Math.ceil(layout.getLineRight(last)) + required);
            height = Math.max(height, timestamp.getMeasuredHeight()) + dp(2);
        }
        setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(height, heightSpec));
    }
}
