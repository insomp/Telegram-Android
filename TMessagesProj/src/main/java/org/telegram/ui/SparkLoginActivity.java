package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SRPHelper;
import org.telegram.messenger.SparkNetwork;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.OutlineTextContainerView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;

/**
 * Signing in with a Firo Spark Name. There is no phone number: the server gives a one-time code, the
 * wallet that holds the name signs a message with it, and the server checks the signature. Then it asks for the two-step
 * password, if the owner of the account has set one.
 *
 * <p>The signature can be pasted here, or on the page SparkNetwork.WEB_URL, which is easier when the wallet is on a
 * computer. While the message is on the screen the app asks the server whether the page has received it.
 *
 * <p>The calls are those Telegram has for phone numbers; the server's internal/api/auth.go tells what they carry.
 */
public class SparkLoginActivity extends BaseFragment {

    private static final int STEP_NAME = 0;
    private static final int STEP_SIGN = 1;
    private static final int STEP_PROFILE = 2;
    private static final int STEP_PASSWORD = 3;

    private static final int REQUEST_FLAGS = ConnectionsManager.RequestFlagFailOnServerErrors | ConnectionsManager.RequestFlagWithoutLogin;
    private static final long POLL_INTERVAL = 2500;

    private boolean newAccount;

    private int step = STEP_NAME;
    private String name;
    private String secret;
    private String message;

    private int requestId;
    private int pollId;
    private boolean resumed;
    private boolean finished;
    private final Runnable poll = this::poll;

    private final LinearLayout[] steps = new LinearLayout[4];
    private ScrollView scrollView;
    private EditTextBoldCursor nameField, signatureField, firstNameField, lastNameField, passwordField;
    private OutlineTextContainerView nameOutline, signatureOutline, firstNameOutline, passwordOutline;
    private ButtonWithCounterView nameButton, signButton, profileButton, passwordButton;
    private TextView signTitle, codeView, messageView, passwordHint;
    private final TextView[] errors = new TextView[4];

    public SparkLoginActivity() {
        super();
    }

    /** To add an account next to the ones that are signed in. */
    public SparkLoginActivity(int account) {
        super();
        currentAccount = account;
        newAccount = true;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        actionBar.setItemsColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), false);
        actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_listSelector), false);
        actionBar.setCastShadows(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1 && onBackPressed(true)) {
                    finishFragment();
                }
            }
        });

        scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        final FrameLayout content = new FrameLayout(context);
        scrollView.addView(content, new ScrollView.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        for (int i = 0; i < steps.length; i++) {
            steps[i] = new LinearLayout(context);
            steps[i].setOrientation(LinearLayout.VERTICAL);
            steps[i].setPadding(dp(24), dp(16), dp(24), dp(24));
            content.addView(steps[i], LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        }
        createNameStep(context, steps[STEP_NAME]);
        createSignStep(context, steps[STEP_SIGN]);
        createProfileStep(context, steps[STEP_PROFILE]);
        createPasswordStep(context, steps[STEP_PASSWORD]);
        fragmentView = scrollView;
        show(step);
        return fragmentView;
    }

    private void createNameStep(Context context, LinearLayout layout) {
        final ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.spark_logo);
        layout.addView(logo, LayoutHelper.createLinear(88, 88, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 24));
        addTitle(context, layout, SparkNetwork.APP_NAME);
        addText(context, layout, getString(R.string.SparkLoginAbout), true);

        nameField = createField(context, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 21);
        nameField.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        nameField.setOnEditorActionListener((v, action, event) -> {
            requestCode();
            return true;
        });
        nameOutline = addField(context, layout, nameField, getString(R.string.SparkName));
        errors[STEP_NAME] = addError(context, layout);
        nameButton = addButton(context, layout, getString(R.string.Continue), v -> requestCode());
        addText(context, layout, getString(R.string.SparkLoginNoName), true);
    }

    private void createSignStep(Context context, LinearLayout layout) {
        signTitle = addTitle(context, layout, "");
        addHeader(context, layout, getString(R.string.SparkLoginOnComputer));
        addText(context, layout, formatString(R.string.SparkLoginOnComputerInfo, SparkNetwork.WEB_URL.replaceFirst("^https://", "")), false);
        codeView = addCopyable(context, layout, 24, true, () -> SparkNetwork.WEB_URL + "/sign?c=" + codeView.getText(), R.string.LinkCopied);
        codeView.setGravity(Gravity.CENTER);

        addHeader(context, layout, getString(R.string.SparkLoginHere));
        addText(context, layout, getString(R.string.SparkLoginHereInfo), false);
        messageView = addCopyable(context, layout, 14, false, () -> message, R.string.TextCopied);
        signatureField = createField(context, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 1000);
        signatureField.setSingleLine(false);
        signatureField.setMaxLines(4);
        signatureField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        signatureField.setTypeface(Typeface.MONOSPACE);
        signatureOutline = addField(context, layout, signatureField, getString(R.string.SparkSignature));
        // A long signature scrolls. The space around it is outside of the field, as the text would be drawn over the frame and the label otherwise.
        signatureField.setPadding(dp(16), dp(2), dp(16), dp(2));
        signatureField.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, 14, 0, 14));
        signatureOutline.setOnClickListener(v -> {
            signatureField.requestFocus();
            AndroidUtilities.showKeyboard(signatureField);
        });
        errors[STEP_SIGN] = addError(context, layout);
        signButton = addButton(context, layout, getString(R.string.SparkLoginButton), v -> sendSignature());
    }

    private void createProfileStep(Context context, LinearLayout layout) {
        addTitle(context, layout, getString(R.string.SparkLoginProfile));
        addText(context, layout, getString(R.string.SparkLoginProfileInfo), true);
        firstNameField = createField(context, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, 64);
        firstNameField.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        firstNameOutline = addField(context, layout, firstNameField, getString(R.string.FirstName));
        lastNameField = createField(context, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, 64);
        lastNameField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        lastNameField.setOnEditorActionListener((v, action, event) -> {
            signUp();
            return true;
        });
        addField(context, layout, lastNameField, getString(R.string.LastName));
        errors[STEP_PROFILE] = addError(context, layout);
        profileButton = addButton(context, layout, getString(R.string.SparkLoginStart), v -> signUp());
    }

    private void createPasswordStep(Context context, LinearLayout layout) {
        addTitle(context, layout, getString(R.string.YourPassword));
        addText(context, layout, getString(R.string.SparkLoginPasswordInfo), true);
        passwordField = createField(context, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 256);
        passwordField.setTransformationMethod(PasswordTransformationMethod.getInstance());
        passwordField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        passwordField.setOnEditorActionListener((v, action, event) -> {
            checkPassword();
            return true;
        });
        passwordOutline = addField(context, layout, passwordField, getString(R.string.LoginPassword));
        errors[STEP_PASSWORD] = addError(context, layout);
        passwordHint = addText(context, layout, "", false);
        passwordButton = addButton(context, layout, getString(R.string.SparkLoginButton), v -> checkPassword());
        final TextView forgot = addText(context, layout, getString(R.string.ForgotPassword), true);
        forgot.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        forgot.setPadding(dp(12), dp(8), dp(12), dp(8));
        forgot.setOnClickListener(v -> forgotPassword());
    }

    // --- pieces of the screen

    private TextView addTitle(Context context, LinearLayout layout, String text) {
        final TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        view.setTypeface(AndroidUtilities.bold());
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 8f));
        return view;
    }

    private void addHeader(Context context, LinearLayout layout, String text) {
        final TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        view.setTypeface(AndroidUtilities.bold());
        layout.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 20f, 0f, 4f));
    }

    private TextView addText(Context context, LinearLayout layout, String text, boolean center) {
        final TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        view.setLineSpacing(dp(2), 1f);
        view.setGravity(center ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        layout.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 12f));
        return view;
    }

    private interface Text {
        String get();
    }

    private TextView addCopyable(Context context, LinearLayout layout, int size, boolean bold, Text text, int copied) {
        final TextView view = new TextView(context);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setPadding(dp(14), dp(12), dp(14), dp(12));
        view.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(8), Theme.getColor(Theme.key_windowBackgroundGray), Theme.getColor(Theme.key_listSelector)));
        view.setOnClickListener(v -> {
            if (AndroidUtilities.addToClipboard(text.get())) {
                BulletinFactory.of(this).createCopyBulletin(getString(copied)).show();
            }
        });
        layout.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 12f));
        return view;
    }

    private EditTextBoldCursor createField(Context context, int inputType, int maxLength) {
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated));
        field.setCursorSize(dp(20));
        field.setCursorWidth(1.5f);
        field.setBackground(null);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setPadding(dp(16), dp(16), dp(16), dp(16));
        field.setMaxLines(1);
        field.setInputType(inputType);
        field.setTypeface(Typeface.DEFAULT);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        return field;
    }

    private OutlineTextContainerView addField(Context context, LinearLayout layout, EditTextBoldCursor field, String label) {
        final OutlineTextContainerView outline = new OutlineTextContainerView(context);
        outline.setText(label);
        outline.attachEditText(field);
        field.setContentDescription(label);
        field.setOnFocusChangeListener((v, hasFocus) -> outline.animateSelection(hasFocus ? 1f : 0f));
        outline.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        layout.addView(outline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 8f, 0f, 8f));
        return outline;
    }

    private TextView addError(Context context, LinearLayout layout) {
        final TextView view = new TextView(context);
        view.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        view.setVisibility(View.GONE);
        layout.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 8f));
        return view;
    }

    private ButtonWithCounterView addButton(Context context, LinearLayout layout, String text, View.OnClickListener onClick) {
        final ButtonWithCounterView button = new ButtonWithCounterView(context, getResourceProvider());
        button.setText(text, false);
        button.setOnClickListener(onClick);
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0f, 8f, 0f, 20f));
        return button;
    }

    private void show(int step) {
        this.step = step;
        for (int i = 0; i < steps.length; i++) {
            steps[i].setVisibility(i == step ? View.VISIBLE : View.GONE);
        }
        scrollView.scrollTo(0, 0);
        setError(null, null);
        if (step == STEP_SIGN) {
            signTitle.setText("@" + name);
            messageView.setText(message);
            AndroidUtilities.hideKeyboard(scrollView);
        }
        schedulePoll();
    }

    private void setError(String text, OutlineTextContainerView outline) {
        final TextView view = errors[step];
        view.setText(text);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null && outline != null) {
            outline.animateError(1f);
            AndroidUtilities.runOnUIThread(() -> outline.animateError(0f), 2000);
            AndroidUtilities.shakeViewSpring(outline, 4);
        }
    }

    private void showError(TLRPC.TL_error error, OutlineTextContainerView outline) {
        setError(errorText(error), outline);
    }

    private static String errorText(TLRPC.TL_error error) {
        final String text = error == null || error.text == null ? "" : error.text;
        if (text.startsWith("FLOOD_WAIT_")) {
            return getString(R.string.SparkErrorFlood);
        }
        switch (text) {
            case "SPARK_NAME_INVALID":
                return getString(R.string.SparkErrorNameInvalid);
            case "SPARK_NAME_NOT_FOUND":
                return getString(R.string.SparkErrorNameNotFound);
            case "SPARK_LOOKUP_FAILED":
                return getString(R.string.SparkErrorLookup);
            case "SPARK_SIGNATURE_INVALID":
                return getString(R.string.SparkErrorSignature);
            case "SPARK_JOIN_CLOSED":
                return getString(R.string.SparkErrorJoinClosed);
            case "SPARK_BANNED":
                return getString(R.string.SparkErrorBanned);
            case "PASSWORD_HASH_INVALID":
                return getString(R.string.CheckPasswordWrong);
            case "PHONE_CODE_EXPIRED":
                return getString(R.string.SparkErrorExpired);
            default:
                return getString(R.string.SparkErrorConnection) + (TextUtils.isEmpty(text) ? "" : " (" + text + ")");
        }
    }

    // --- signing in

    private void requestCode() {
        if (requestId != 0) return;
        final String typed = SparkNetwork.parseName(nameField.getText());
        if (typed == null) {
            setError(getString(R.string.SparkErrorNameInvalid), nameOutline);
            return;
        }
        setError(null, null);
        nameButton.setLoading(true);
        // As LoginActivity: nothing of an earlier session may remain.
        ConnectionsManager.getInstance(currentAccount).cleanup(false);
        final TLRPC.TL_auth_sendCode req = new TLRPC.TL_auth_sendCode();
        req.api_id = BuildVars.APP_ID;
        req.api_hash = BuildVars.APP_HASH;
        req.phone_number = "@" + typed;
        req.settings = new TLRPC.TL_codeSettings();
        requestId = getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            requestId = 0;
            if (finished) return;
            nameButton.setLoading(false);
            if (!(response instanceof TLRPC.TL_auth_sentCode)) {
                showError(error, nameOutline);
                return;
            }
            final TLRPC.TL_auth_sentCode sent = (TLRPC.TL_auth_sentCode) response;
            final String code = sent.type == null ? null : SparkNetwork.parseCode(sent.type.url);
            if (code == null) {
                // Another server than the one the app was built for.
                FileLog.e("spark login: unexpected link");
                showError(null, nameOutline);
                return;
            }
            name = typed;
            secret = sent.phone_code_hash;
            message = SparkNetwork.signMessage(typed, code);
            codeView.setText(code);
            signatureField.setText("");
            show(STEP_SIGN);
        }), REQUEST_FLAGS);
    }

    private void sendSignature() {
        if (requestId != 0) return;
        final String signature = SparkNetwork.parseSignature(signatureField.getText());
        if (signature == null) {
            setError(getString(R.string.SparkErrorSignatureFormat), signatureOutline);
            return;
        }
        setError(null, null);
        signButton.setLoading(true);
        requestId = signIn(signature, (response, error) -> {
            requestId = 0;
            signButton.setLoading(false);
            onSignInAnswer(response, error, false);
        });
    }

    private void schedulePoll() {
        AndroidUtilities.cancelRunOnUIThread(poll);
        if (step == STEP_SIGN && resumed && !finished) {
            AndroidUtilities.runOnUIThread(poll, POLL_INTERVAL);
        }
    }

    /** Asks whether the page has received the signature. */
    private void poll() {
        if (step != STEP_SIGN || finished) return;
        if (requestId != 0 || pollId != 0) {
            schedulePoll();
            return;
        }
        pollId = signIn("", (response, error) -> {
            pollId = 0;
            onSignInAnswer(response, error, true);
        });
    }

    private interface Answer {
        void run(TLObject response, TLRPC.TL_error error);
    }

    private int signIn(String signature, Answer answer) {
        final String askedWith = secret;
        final TLRPC.TL_auth_signIn req = new TLRPC.TL_auth_signIn();
        req.flags |= 1;
        req.phone_number = "@" + name;
        req.phone_code_hash = secret;
        req.phone_code = signature;
        return getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (finished || !TextUtils.equals(askedWith, secret)) {
                // An answer about an attempt that has been left.
                if (!finished && TextUtils.isEmpty(signature)) pollId = 0;
                return;
            }
            answer.run(response, error);
        }), REQUEST_FLAGS);
    }

    private void onSignInAnswer(TLObject response, TLRPC.TL_error error, boolean polled) {
        if (step != STEP_SIGN) return;
        if (response instanceof TLRPC.TL_auth_authorization) {
            onAuthorized((TLRPC.TL_auth_authorization) response, false);
        } else if (response instanceof TLRPC.TL_auth_authorizationSignUpRequired) {
            firstNameField.setText(name);
            firstNameField.setSelection(firstNameField.length());
            show(STEP_PROFILE);
            AndroidUtilities.showKeyboard(firstNameField);
        } else if (error != null && error.text != null && error.text.contains("SESSION_PASSWORD_NEEDED")) {
            askPassword();
        } else if (error != null && "PHONE_CODE_EXPIRED".equals(error.text)) {
            leaveAttempt(false);
            show(STEP_NAME);
            showError(error, null);
        } else if (!polled) {
            showError(error, signatureOutline);
            schedulePoll();
        } else {
            // Not yet, or no connection now.
            if (error != null && ("SPARK_JOIN_CLOSED".equals(error.text) || "SPARK_NAME_NOT_FOUND".equals(error.text) || "SPARK_BANNED".equals(error.text))) {
                showError(error, null);
            }
            schedulePoll();
        }
    }

    // --- the two-step password

    private interface OnPassword {
        void run(TL_account.Password password);
    }

    private void askPassword() {
        AndroidUtilities.cancelRunOnUIThread(poll);
        passwordField.setText("");
        passwordHint.setVisibility(View.GONE);
        show(STEP_PASSWORD);
        AndroidUtilities.showKeyboard(passwordField);
        loadPassword(password -> {
            if (!TextUtils.isEmpty(password.hint)) {
                passwordHint.setText(formatString(R.string.SparkPasswordHint, password.hint));
                passwordHint.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Every try needs a new question from the server. */
    private void loadPassword(OnPassword done) {
        requestId = sendForPassword(new TL_account.getPassword(), (response, error) -> {
            requestId = 0;
            if (response instanceof TL_account.Password) {
                done.run((TL_account.Password) response);
            } else {
                onPasswordError(error);
            }
        });
    }

    private int sendForPassword(TLObject req, Answer answer) {
        final String askedWith = secret;
        return getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (finished || step != STEP_PASSWORD || !TextUtils.equals(askedWith, secret)) return;
            answer.run(response, error);
        }), REQUEST_FLAGS);
    }

    private void onPasswordError(TLRPC.TL_error error) {
        passwordButton.setLoading(false);
        if (error != null && "PHONE_CODE_EXPIRED".equals(error.text)) {
            leaveAttempt(false);
            show(STEP_NAME);
            showError(error, null);
        } else {
            showError(error, passwordOutline);
        }
    }

    private void checkPassword() {
        if (requestId != 0 || passwordButton.isLoading()) return;
        final String typed = passwordField.getText().toString();
        if (typed.isEmpty()) {
            setError(null, null);
            AndroidUtilities.shakeViewSpring(passwordOutline, 4);
            return;
        }
        setError(null, null);
        passwordButton.setLoading(true);
        final String askedWith = secret;
        loadPassword(password -> {
            if (!(password.current_algo instanceof TLRPC.TL_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow)) {
                // Removed in the meantime, or of a kind that this app does not know.
                final TLRPC.TL_error error = new TLRPC.TL_error();
                error.text = "PHONE_CODE_EXPIRED";
                onPasswordError(error);
                return;
            }
            final TLRPC.TL_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow algo = (TLRPC.TL_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow) password.current_algo;
            Utilities.globalQueue.postRunnable(() -> {
                final TLRPC.TL_auth_checkPassword req = new TLRPC.TL_auth_checkPassword();
                req.password = SRPHelper.startCheck(SRPHelper.getX(AndroidUtilities.getStringBytes(typed), algo), password.srp_id, password.srp_B, algo);
                AndroidUtilities.runOnUIThread(() -> {
                    if (finished || step != STEP_PASSWORD || !TextUtils.equals(askedWith, secret)) return;
                    if (req.password == null) {
                        onPasswordError(null);
                        return;
                    }
                    requestId = sendForPassword(req, (response, error) -> {
                        requestId = 0;
                        if (response instanceof TLRPC.TL_auth_authorization) {
                            passwordButton.setLoading(false);
                            passwordField.setText("");
                            AndroidUtilities.hideKeyboard(scrollView);
                            onAuthorized((TLRPC.TL_auth_authorization) response, false);
                        } else {
                            onPasswordError(error);
                        }
                    });
                });
            });
        });
    }

    private void forgotPassword() {
        if (getParentActivity() == null) return;
        showDialog(new AlertDialog.Builder(getParentActivity())
            .setTitle(getString(R.string.ResetPassword))
            .setMessage(getString(R.string.RestorePasswordNoEmailText2))
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.Reset), (dialog, which) -> removePassword())
            .create());
    }

    private void removePassword() {
        if (requestId != 0 || step != STEP_PASSWORD) return;
        setError(null, null);
        requestId = sendForPassword(new TL_account.resetPassword(), (response, error) -> {
            requestId = 0;
            if (response instanceof TL_account.resetPasswordRequestedWait) {
                final int left = ((TL_account.resetPasswordRequestedWait) response).until_date - getConnectionsManager().getCurrentTime();
                final String time = left >= 24 * 60 * 60 ? LocaleController.formatPluralString("Days", Math.round(left / (24f * 60 * 60))) : LocaleController.formatPluralString("Hours", Math.max(1, left / (60 * 60)));
                if (getParentActivity() == null) return;
                showDialog(new AlertDialog.Builder(getParentActivity())
                    .setTitle(getString(R.string.ResetPassword))
                    .setMessage(formatString(R.string.SparkPasswordGoes, time))
                    .setPositiveButton(getString(R.string.OK), null)
                    .create());
            } else if (response instanceof TL_account.resetPasswordOk) {
                // It is gone. The signature is all that is needed now.
                leaveAttempt(true);
                show(STEP_NAME);
            } else {
                onPasswordError(error);
            }
        });
    }

    private void signUp() {
        if (requestId != 0) return;
        final String first = firstNameField.getText().toString().trim();
        if (first.isEmpty()) {
            setError(getString(R.string.SparkErrorFirstName), firstNameOutline);
            return;
        }
        setError(null, null);
        profileButton.setLoading(true);
        final TLRPC.TL_auth_signUp req = new TLRPC.TL_auth_signUp();
        req.phone_number = "@" + name;
        req.phone_code_hash = secret;
        req.first_name = first;
        req.last_name = lastNameField.getText().toString().trim();
        requestId = getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            requestId = 0;
            if (finished) return;
            profileButton.setLoading(false);
            if (response instanceof TLRPC.TL_auth_authorization) {
                AndroidUtilities.hideKeyboard(scrollView);
                onAuthorized((TLRPC.TL_auth_authorization) response, true);
            } else if (error != null && "PHONE_CODE_EXPIRED".equals(error.text)) {
                leaveAttempt(false);
                show(STEP_NAME);
                showError(error, null);
            } else {
                showError(error, null);
            }
        }), REQUEST_FLAGS);
    }

    /** Forgets the current attempt and, when it was given up here, has the server forget it too. */
    private void leaveAttempt(boolean cancel) {
        AndroidUtilities.cancelRunOnUIThread(poll);
        if (requestId != 0) {
            getConnectionsManager().cancelRequest(requestId, true);
            requestId = 0;
        }
        if (pollId != 0) {
            getConnectionsManager().cancelRequest(pollId, true);
            pollId = 0;
        }
        if (cancel && secret != null) {
            final TLRPC.TL_auth_cancelCode req = new TLRPC.TL_auth_cancelCode();
            req.phone_number = "@" + name;
            req.phone_code_hash = secret;
            getConnectionsManager().sendRequest(req, (response, error) -> {}, REQUEST_FLAGS);
        }
        secret = null;
        message = null;
        signButton.setLoading(false);
        profileButton.setLoading(false);
        passwordButton.setLoading(false);
        passwordField.setText("");
    }

    // As LoginActivity.onAuthSuccess and needFinishActivity, without what belongs to phone numbers.
    private void onAuthorized(TLRPC.TL_auth_authorization res, boolean afterSignup) {
        finished = true;
        AndroidUtilities.cancelRunOnUIThread(poll);
        secret = null;
        message = null;

        getMessagesController().cleanup();
        getConnectionsManager().setUserId(res.user.id);
        getUserConfig().clearConfig();
        getMessagesController().cleanup();
        getUserConfig().syncContacts = false; // the network has no use for the phone's address book
        getUserConfig().setCurrentUser(res.user);
        getUserConfig().saveConfig(true);
        MessagesStorage.getInstance(currentAccount).cleanup(true);
        final ArrayList<TLRPC.User> users = new ArrayList<>();
        users.add(res.user);
        MessagesStorage.getInstance(currentAccount).putUsersAndChats(users, null, true, true);
        getMessagesController().putUser(res.user, false);
        ContactsController.getInstance(currentAccount).checkAppAccount();
        getConnectionsManager().updateDcSettings();
        getMessagesController().loadAppConfig();
        if (afterSignup) {
            getMessagesController().putDialogsEndReachedAfterRegistration();
        }

        if (getParentActivity() instanceof LaunchActivity) {
            if (newAccount) {
                keepConnected(false); // switching does that from here on
                newAccount = false;
                ((LaunchActivity) getParentActivity()).switchToAccount(currentAccount, true, obj -> createMain(afterSignup));
                finishFragment();
            } else {
                presentFragment(createMain(afterSignup), true);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.mainUserInfoChanged);
            }
        } else if (getParentActivity() instanceof ExternalActionActivity) {
            ((ExternalActionActivity) getParentActivity()).onFinishLogin();
        }
    }

    private static MainTabsActivity createMain(boolean afterSignup) {
        final Bundle args = new Bundle();
        args.putBoolean("afterSignup", afterSignup);
        final MainTabsActivity fragment = new MainTabsActivity();
        fragment.prepareDialogsActivity(args);
        return fragment;
    }

    // --- the fragment

    private boolean connected;

    /**
     * Only the account that is shown has a connection that stays. That of an account which is being added is cut after
     * ten seconds, as if the app was in the background, and what was sent just then never gets an answer.
     */
    private void keepConnected(boolean value) {
        if (!newAccount || connected == value) return;
        connected = value;
        getConnectionsManager().setAppPaused(!value, false);
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        keepConnected(true);
        AndroidUtilities.requestAdjustResize(getParentActivity(), classGuid);
        schedulePoll();
    }

    @Override
    public void onPause() {
        super.onPause();
        resumed = false;
        keepConnected(false);
        AndroidUtilities.cancelRunOnUIThread(poll);
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (step == STEP_NAME) {
            return super.onBackPressed(invoked);
        }
        if (invoked) {
            leaveAttempt(true);
            show(STEP_NAME);
        }
        return false;
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        return step == STEP_NAME;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (!finished && scrollView != null) {
            leaveAttempt(true);
        }
        finished = true;
    }

    @Override
    public boolean isLightStatusBar() {
        return AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite)) > 0.7f;
    }
}
