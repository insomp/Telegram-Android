package org.telegram.ui.Components;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import static org.telegram.messenger.AndroidUtilities.dp;

/** The common Telegram message-entry field and IME policy, without account dependencies. */
public final class ComposerButton {
    private ComposerButton() {}
    public static int configure(EditText messageEditText, int flags) {
        messageEditText.setIncludeFontPadding(false);
        messageEditText.setImeOptions(flags);
        messageEditText.setInputType((messageEditText.getInputType() | EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES | EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE));
        messageEditText.setSingleLine(false);
        messageEditText.setMaxLines(6);
        messageEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        messageEditText.setGravity(Gravity.BOTTOM);
        messageEditText.setPadding(0, dp(9), 0, dp(10));
        messageEditText.setBackgroundDrawable(null);
        return messageEditText.getInputType();
    }
}
