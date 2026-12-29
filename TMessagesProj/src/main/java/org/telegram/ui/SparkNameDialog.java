package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SparkNetwork;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

/** Finds a person by Spark Name and opens the chat. It stands where Telegram asks for a phone number. */
public final class SparkNameDialog {

    private SparkNameDialog() {}

    public static void show(BaseFragment fragment) {
        final Context context = fragment == null ? null : fragment.getParentActivity();
        if (context == null) return;

        final FrameLayout layout = new FrameLayout(context);
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        field.setHint(getString(R.string.SparkName));
        field.setContentDescription(getString(R.string.SparkName));
        field.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setCursorSize(dp(20));
        field.setCursorWidth(1.5f);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setMaxLines(1);
        layout.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP, 24, 0, 24, 0));

        final TextView problem = new TextView(context);
        problem.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
        problem.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        problem.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        layout.addView(problem, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 52, 24, 0));

        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(getString(R.string.NewContact))
                .setMessage(getString(R.string.SparkFindInfo))
                .setView(layout)
                .setPositiveButton(getString(R.string.Next), null)
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();

        final Runnable[] search = new Runnable[1];
        final boolean[] closed = new boolean[1];
        final Runnable find = () -> {
            if (search[0] != null) return;
            // A link to the person's page does as well.
            final String link = Browser.extractUsername(field.getText().toString().trim());
            final String name = SparkNetwork.parseName(TextUtils.isEmpty(link) ? field.getText() : link);
            if (name == null) {
                problem.setText(getString(R.string.SparkErrorNameInvalid));
                AndroidUtilities.shakeViewSpring(field, 4);
                return;
            }
            problem.setText("");
            final boolean[] answered = new boolean[1];
            final Runnable cancel = MessagesController.getInstance(fragment.getCurrentAccount()).getUserNameResolver().resolve(name, id -> {
                answered[0] = true;
                search[0] = null;
                if (closed[0]) return;
                if (id == null || id <= 0 || id == Long.MAX_VALUE) {
                    problem.setText(getString(R.string.NoUsernameFound));
                    AndroidUtilities.shakeViewSpring(field, 4);
                    return;
                }
                dialog.dismiss();
                final Bundle args = new Bundle();
                args.putLong("user_id", id);
                if (fragment.getMessagesController().checkCanOpenChat(args, fragment)) {
                    fragment.presentFragment(new ChatActivity(args));
                }
            });
            if (!answered[0]) {
                search[0] = cancel != null ? cancel : () -> {};
            }
        };
        field.setOnEditorActionListener((v, action, event) -> {
            find.run();
            return true;
        });
        dialog.setOnShowListener(d -> {
            // Set here and not in the builder, whose buttons always close the dialog.
            final TextView button = (TextView) dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (button != null) button.setOnClickListener(v -> find.run());
            field.requestFocus();
            AndroidUtilities.showKeyboard(field);
        });
        fragment.showDialog(dialog, d -> {
            closed[0] = true;
            if (search[0] != null) search[0].run();
            AndroidUtilities.hideKeyboard(field);
        });
    }
}
