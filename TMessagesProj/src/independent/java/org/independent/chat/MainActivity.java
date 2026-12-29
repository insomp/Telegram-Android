package org.independent.chat;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

import org.json.*;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.MessageDrawable;
import org.telegram.ui.MainTabsLayout;
import org.telegram.ui.Cells.ChatAvatar;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.telegram.ui.Components.ComposerButton;
import org.telegram.ui.Components.ChatListStyle;
import org.telegram.ui.ActionBar.LaunchWindow;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.RadialProgressBase;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.function.*;
import static org.telegram.messenger.AndroidUtilities.dp;

/** All interactive views are native. The protocol engine has no presentation layer. */
public final class MainActivity extends Activity {
    private static final int MATCH = -1, FIT = -2, BLUE = 0xff258be0, INK = 0xff182b3d,
            MUTED = 0xff708192, LIGHT = 0xffedf4fb, RED = 0xffbc3c3c, WHITE = Color.WHITE;
    private static final int PICK = 8, ALERTS = 9;
    private static final String CHANNEL = "chat";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService photos = Executors.newSingleThreadExecutor();
    private final ArrayList<JSONObject> rooms = new ArrayList<>(), filtered = new ArrayList<>(),
            posts = new ArrayList<>();
    private FrameLayout root, stage;
    private PairEngine engine;
    private ChatWallpaper wallpaper;
    private boolean foreground, ready, signedIn, paired, listing, loading, sending,
            alerts, saved, more, preparing, registration;
    private int session, page, historySeq;
    private long current = -1, pendingOpen = -1, lastLoaded = -1;
    private String warning="";
    private String me="", fingerprint="", approval="", query="", attachment="", filter="";
    private JSONObject room;
    private ListView list;
    private BaseAdapter adapter;
    private TextView status, subtitle, authStatus, preview, previous, submit, transfer;
    private EditText composer;
    private ImageButton send;
    private RadialProgressBase progress;
    private Dialog modal;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!foreground || !signedIn) return;
            refresh();
            handler.postDelayed(this, 4000);
        }
    };

    private static JSONObject obj(Object... pairs) {
        JSONObject json = new JSONObject();
        try {
            for (int i=0; i<pairs.length; i+=2) json.put((String)pairs[i],pairs[i+1]);
        } catch (JSONException impossible) { throw new IllegalArgumentException(impossible); }
        return json;
    }
    private static LinearLayout.LayoutParams size(int w,int h) {
        return new LinearLayout.LayoutParams(w,h);
    }
    private static LinearLayout.LayoutParams grow(int w,int h) {
        return new LinearLayout.LayoutParams(w,h,1);
    }
    private static FrameLayout.LayoutParams pin(int w,int h,int gravity,int x,int y) {
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,h,gravity);
        p.setMargins(dp(x),dp(y),dp(x),dp(y));
        return p;
    }
    private LinearLayout box(boolean row) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if(row) l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private static GradientDrawable shape(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(color);
        return d;
    }
    private static void ripple(View v,int bg,int radius) {
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x2286aaff),
                shape(bg,radius),shape(WHITE,radius)));
    }
    private TextView label(String text,int sp,int color,boolean strong) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(sp);
        if(strong)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private TextView button(String title, boolean primary, Runnable command) {
        TextView b=label(title,16,primary?WHITE:BLUE,true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(15),dp(11),dp(15),dp(11));
        b.setMinHeight(dp(48));
        ripple(b,primary?BLUE:Color.TRANSPARENT,14);
        b.setOnClickListener(v->command.run());
        b.setFocusable(true);
        return b;
    }
    private EditText input(String hint,int max) {
        EditText t=new EditText(this);
        t.setTextColor(INK);
        t.setHint(hint);
        t.setHintTextColor(MUTED);
        t.setTextSize(16);
        t.setBackground(shape(LIGHT,14));
        t.setPadding(dp(15),dp(12),dp(15),dp(12));
        t.setMinHeight(dp(50));
        t.setSingleLine(true);
        t.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        t.setSaveEnabled(false);
        t.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
        return t;
    }
    private ImageButton icon(int res,String desc,Runnable action) {
        ImageButton b=new ImageButton(this);
        b.setImageResource(res);
        b.setColorFilter(BLUE);
        b.setContentDescription(desc);
        b.setPadding(dp(12),dp(12),dp(12),dp(12));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ripple(b,Color.TRANSPARENT,28);
        b.setOnClickListener(v->action.run());
        return b;
    }
    private void icon(LinearLayout parent,ImageButton v) { parent.addView(v,size(dp(48),dp(48))); }
    private Drawable blueIcon(int id) {
        Drawable image=getDrawable(id).mutate();
        image.setTint(BLUE);
        image.setBounds(0,0,dp(24),dp(24));
        return image;
    }
    private ListAdapter actions(String[] names,int... images) {
        return new ArrayAdapter<>(this,android.R.layout.select_dialog_item,names) {
            @Override public View getView(int position,View view,ViewGroup parent) {
                TextView row=(TextView)super.getView(position,view,parent);
                row.setCompoundDrawablesRelative(blueIcon(images[position]),null,null,null);
                row.setCompoundDrawablePadding(dp(19));
                row.setTextColor(INK);
                row.setTextSize(16);
                row.setMinHeight(dp(52));
                return row;
            }
        };
    }
    private void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    private void spaced(LinearLayout l,View v,int gap) {
        LinearLayout.LayoutParams p=size(MATCH,FIT);
        p.topMargin=dp(gap);
        l.addView(v,p);
    }
    private void note(String text) {
        if (!isFinishing() && !isDestroyed()) Toast.makeText(this,text,Toast.LENGTH_LONG).show();
    }
    private void dismiss() {
        if (modal!=null) modal.dismiss();
        modal=null;
    }
    private void dialog(AlertDialog.Builder builder) {
        dismiss();
        if (!isFinishing() && !isDestroyed()) {
            AlertDialog d=builder.create();
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            modal=d;
            d.show();
        }
    }
    private void hideKeys() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
    }
    private void replace(View view) {
        dismiss();
        hideKeys();
        stage.removeAllViews();
        stage.addView(view,new FrameLayout.LayoutParams(MATCH,MATCH));
        view.setAlpha(.6f);
        view.setTranslationY(dp(9));
        view.animate().alpha(1f).translationY(0).setDuration(200)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        org.telegram.messenger.AndroidUtilities.density=getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LaunchWindow.resizeForKeyboard(getWindow());
        root=new FrameLayout(this);
        root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if (Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        stage=new FrameLayout(this);
        root.addView(stage);
        setContentView(root);
        loginScreen(false);
        try {
            engine=new PairEngine(this,()->{
                ready=true;
                authStatus.setText("");
                submit.setEnabled(true);
                submit.setAlpha(1);
                progress.setVisibility(View.GONE);
            },this::expired,()->fatal("The local encryption process stopped. Restart Independent Chat."));
            handler.postDelayed(()->{
                if(!ready && !signedIn) authStatus.setText(R.string.startup_slow);
            },16000);
        } catch(Exception unavailable) {
            fatal(getString(R.string.invalid_configuration));
        }
    }

    private void fatal(String message) {
        signedIn=false;
        ready=false;
        session++;
        handler.removeCallbacks(poll);
        LinearLayout body=box(false);
        pad(body,24,32);
        body.setGravity(Gravity.CENTER);
        body.addView(label(message,17,INK,true));
        spaced(body,button("Restart",true,this::recreate),18);
        replace(body);
    }

    @Override protected void onResume() {
        super.onResume();
        foreground=true;
        handler.removeCallbacks(poll);
        if(signedIn) { poll.run(); readVisible(); }
    }
    @Override protected void onPause() {
        foreground=false;
        handler.removeCallbacks(poll);
        super.onPause();
    }
    @Override protected void onDestroy() {
        session++;
        signedIn=false;
        dismiss();
        handler.removeCallbacksAndMessages(null);
        photos.shutdownNow();
        if(engine!=null)engine.close();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (current>=0 && signedIn) closeRoom();
        else if(signedIn && mainTab!=MainTabsLayout.CHATS) selectTab(MainTabsLayout.CHATS);
        else if(!signedIn && registration && ready && submit.isEnabled()) loginScreen(false);
        else super.onBackPressed();
    }

    private void loginScreen(boolean create) {
        registration=create;
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout form=box(false);
        form.setGravity(Gravity.CENTER_VERTICAL);
        pad(form,26,24);
        scroll.addView(form);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.ic_chat);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        form.addView(logo,size(dp(68),dp(68)));
        spaced(form,label("Independent Chat",31,INK,true),18);
        spaced(form,label(create?"Create an account with your one-time invitation.":"Sign in on the device that holds your conversation keys.",16,MUTED,false),4);
        EditText name=input("Username",24), pass=input("Passphrase",256), code=input("Account invitation",128);
        pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setHint("Passphrase · 15 characters minimum");
        spaced(form,name,26);
        spaced(form,pass,12);
        if(create) spaced(form,code,12);
        EditText last=create?code:pass;
        last.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        authStatus=label(ready?"":"Starting secure messaging…",14,ready?RED:MUTED,false);
        spaced(form,authStatus,10);
        progress=new RadialProgressBase(this);
        progress.setSize(dp(23));
        progress.setVisibility(ready?View.GONE:View.VISIBLE);
        form.addView(progress,size(MATCH,dp(38)));
        TextView toggle=button(create?"Already registered? Sign in":"Create account",false,()->loginScreen(!create));
        submit=button(create?"Create account":"Sign in",true,()->{
            if(!ready||!submit.isEnabled())return;
            String username=name.getText().toString().trim();
            String secret=pass.getText().toString();
            String invitation=code.getText().toString().trim();
            if(!username.matches("[a-z][a-z0-9_]{3,23}")) {
                name.setError("Use 4–24 lowercase letters, numbers or underscores. Start with a letter.");
                return;
            }
            if(secret.codePointCount(0,secret.length())<15||secret.codePointCount(0,secret.length())>128) {
                pass.setError("Use 15–128 characters.");
                return;
            }
            if(create&&!invitation.matches("[A-Za-z0-9_-]{43}")) {
                code.setError("Paste the 43-character account invitation.");
                return;
            }
            hideKeys();
            pass.setText("");
            submit.setEnabled(false);
            toggle.setEnabled(false);
            progress.setVisibility(View.VISIBLE);
            authStatus.setText("");
            engine.call(create?"register":"login",obj("username",username,"passphrase",secret,"invite",invitation),(v,error)->{
                progress.setVisibility(View.GONE);
                submit.setEnabled(true);
                toggle.setEnabled(true);
                if(error!=null) {authStatus.setTextColor(RED);authStatus.setText(error);return;}
                code.setText("");
                me=v.optString("username");
                fingerprint=v.optString("fingerprint");
                signedIn=true;
                session++;
                showHome();
                handler.removeCallbacks(poll);
                poll.run();
            });
        });
        submit.setEnabled(ready);
        submit.setAlpha(ready?1f:.6f);
        spaced(form,submit,12);
        spaced(form,toggle,4);
        last.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            submit.performClick();
            return true;
        });
        replace(scroll);
    }

    private void expired() {
        if(!signedIn)return;
        signOut(false);
        authStatus.setTextColor(RED);
        authStatus.setText(R.string.session_expired);
    }

    private void logout() {signOut(true);}
    private void signOut(boolean explicit) {
        signedIn=false;
        mainTab=MainTabsLayout.CHATS;
        alerts=false;
        handler.removeCallbacks(poll);
        session++;
        page++;
        current=-1;
        pendingOpen=-1;
        me=fingerprint=approval=attachment=filter="";
        paired=listing=loading=sending=preparing=false;
        room=null;
        rooms.clear();
        filtered.clear();
        posts.clear();
        list=null;
        status=subtitle=previous=preview=transfer=null;
        send=null;
        warning="";
        adapter=null;
        composer=null;
        getSystemService(NotificationManager.class).cancel(1);
        if(explicit)engine.call("logout",obj(),(v,e)->{
            if(!signedIn && v!=null && !v.optString("warning").isEmpty())authStatus.setText(v.optString("warning"));
        });
        loginScreen(false);
    }

    private void call(String op, JSONObject args, Consumer<JSONObject> success) {
        int token=page, user=session;
        engine.call(op,args,(result,error)->{
            if(!signedIn||user!=session||token!=page)return;
            if(error!=null)note(error);
            else success.accept(result);
        });
    }

    private LinearLayout toolbar(String title,String detail,boolean canGoBack,Runnable action) {
        LinearLayout bar=box(true);
        bar.setBackgroundColor(WHITE);
        if(canGoBack) {
            ImageButton back=icon(R.drawable.msg_close,"Back",this::closeRoom);
            BackDrawable arrow=new BackDrawable(false);
            arrow.setColor(BLUE);
            arrow.setRotatedColor(BLUE);
            back.setImageDrawable(arrow);
            icon(bar,back);
            ImageView avatar=new ImageView(this);
            avatar.setImageDrawable(new ChatAvatar(title));
            avatar.setContentDescription("View conversation details");
            avatar.setOnClickListener(v->action.run());
            LinearLayout.LayoutParams avatarSize=size(dp(42),dp(42));
            avatarSize.setMarginEnd(dp(10));
            bar.addView(avatar,avatarSize);
        } else bar.setPadding(dp(17),0,dp(6),0);
        LinearLayout names=box(false);
        TextView heading=label(title,canGoBack?18:24,INK,true);
        heading.setSingleLine();
        heading.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(heading,size(MATCH,FIT));
        subtitle=label(detail,13,MUTED,false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(subtitle,size(MATCH,FIT));
        names.setOnClickListener(v->action.run());
        bar.addView(names,grow(0,FIT));
        return bar;
    }
    private int mainTab = MainTabsLayout.CHATS;

    private void showHome() {
        page++;
        historySeq++;
        current=-1;
        query=approval=attachment="";
        room=null;
        loading=saved=more=preparing=sending=false;
        composer=null;
        posts.clear();
        LinearLayout body=box(false);
        boolean contacts = mainTab == MainTabsLayout.CONTACTS;
        boolean settings = mainTab == MainTabsLayout.SETTINGS;
        String title = settings ? "Settings" : contacts ? "Contacts" : "Chats";
        LinearLayout bar=toolbar(title,"@"+me,false,()->selectTab(MainTabsLayout.SETTINGS));
        if (!settings) {
            icon(bar,icon(R.drawable.msg_search, contacts ? "Find a contact" : "Find a chat",()->prompt(
                    contacts ? "Search contacts" : "Search chats","Name or @username",filter,value->{
                        filter=value;
                        filterRooms();
                    })));
        }
        body.addView(bar,size(MATCH,dp(70)));
        status=label("Updating chats…",14,MUTED,false);
        pad(status,16,12);
        status.setOnClickListener(v->{filter="";filterRooms();refresh();});
        body.addView(status,size(MATCH,FIT));
        if (settings) {
            status.setVisibility(View.GONE);
            profile(body);
        } else {
            FrameLayout content=new FrameLayout(this);
            list=new ListView(this);
            list.setDivider(null);
            list.setPadding(0,0,0,dp(88));
            ChatListStyle.dialogs(list);
            adapter=new DialogsAdapter(this, filtered, me, contacts);
            list.setAdapter(adapter);
            list.setOnItemClickListener((p,v,i,id)->{
                if (contacts) contact(filtered.get(i));
                else openRoom(filtered.get(i));
            });
            content.addView(list,new FrameLayout.LayoutParams(MATCH,MATCH));
            if(!contacts) {
                ImageButton start=icon(R.drawable.msg_edit,"New conversation",this::newChat);
                start.setColorFilter(WHITE);
                ripple(start,BLUE,30);
                pad(start,16,16);
                start.setElevation(dp(4));
                content.addView(start,pin(dp(58),dp(58),Gravity.BOTTOM|Gravity.END,18,18));
            }
            body.addView(content,grow(MATCH,0));
            if(!rooms.isEmpty()) filterRooms();
        }
        body.addView(new MainTabsLayout(this,mainTab,this::selectTab),size(MATCH,dp(68)));
        replace(body);
    }

    private String typeName(JSONObject r) {
        return switch(r.optString("kind")){case "channel"->"Channel";case "group"->"Group";default->"Direct";};
    }
    private String memberCount(JSONObject r) {
        return r.optInt("count")+" "+(r.optInt("count")==1?"member":"members");
    }
    private void filterRooms() {
        if(current!=-1||!signedIn)return;
        if(mainTab == MainTabsLayout.SETTINGS) {status.setVisibility(View.GONE);return;}
        filtered.clear();
        for(JSONObject r:rooms)if((mainTab!=MainTabsLayout.CONTACTS || r.optLong("id")==0) && r.optString("title").toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))filtered.add(r);
        adapter.notifyDataSetChanged();
        String message=!paired?"Waiting for your paired contact to register.":
                filter.isEmpty()?warning:(filtered.isEmpty()?"No chats found":"Results for “"+filter+"”")+" · Tap to clear";
        status.setText(message);
        status.setCompoundDrawablesRelative(null,null,null,null);
        status.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
    }

    private JSONObject find(long id) {
        for(JSONObject r:rooms)if(r.optLong("id")==id)return r;
        return null;
    }

    private void refresh() {
        if(listing||!signedIn)return;
        listing=true;
        int user=session;
        engine.call("list",obj(),(value,error)->{
            if(user!=session||!signedIn)return;
            listing=false;
            if(error!=null) {
                status.setText(error);
                status.setCompoundDrawablesRelative(null,null,blueIcon(R.drawable.msg_retry),null);
                status.setVisibility(View.VISIBLE);
                return;
            }
            warning=value.optString("warning","");
            paired=value.optBoolean("paired");
            rooms.clear();
            JSONArray rows=value.optJSONArray("rooms");
            for(int i=0;i<rows.length();i++)rooms.add(rows.optJSONObject(i));
            JSONArray incoming=value.optJSONArray("alerts");
            if(alerts && incoming!=null)for(int i=0;i<incoming.length();i++){
                if(incoming.optJSONObject(i).optLong("id")!=current) {
                    postAlert("New encrypted message");
                    break;
                }
            }
            if(current<0) {
                filterRooms();
                JSONObject added=find(pendingOpen);
                if(added!=null){pendingOpen=-1;openRoom(added);}
            } else {
                JSONObject updated=find(current);
                if(updated==null) {
                    showHome();
                    note("This conversation is no longer available.");
                    return;
                }
                room=updated;
                subtitle.setText(description());
                if (!loading && !saved && query.isEmpty()) {
                    if (room.optLong("last") != lastLoaded) {
                        if (nearBottom()) history(false, true);
                        else {
                            // Keep the reader's older pages in place until they return to the bottom.
                            status.setText(R.string.new_messages);
                            status.setVisibility(View.VISIBLE);
                        }
                    } else readVisible();
                }
            }
        });
    }
    private void prompt(String title,String hint,String initial,Consumer<String> action) {
        EditText field=input(hint,128);
        field.setText(initial);
        field.setSelection(initial.length());
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        LinearLayout content=box(false);
        pad(content,20,12);
        content.addView(field,size(MATCH,FIT));
        dialog(new AlertDialog.Builder(this).setTitle(title).setView(content)
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->action.accept(field.getText().toString().trim())));
        field.requestFocus();
        field.setOnEditorActionListener((v,a,e)->{
            if(a!=EditorInfo.IME_ACTION_DONE)return false;
            dismiss();
            action.accept(field.getText().toString().trim());
            return true;
        });
    }
    private void newChat() {
        if(!paired){note("Wait for your paired contact to register.");return;}
        String[] choices={"Create a group","Create a channel","Join with code"};
        dialog(new AlertDialog.Builder(this).setTitle("New conversation")
                .setAdapter(actions(choices,R.drawable.msg_groups,R.drawable.msg_channel,R.drawable.msg_link),(d,i)->{
            boolean join=i==2;
            prompt(choices[i],join?"Paste invitation code":"Conversation name","",text->{
                if(text.isEmpty())return;
                call(join?"join":"create",join?obj("code",text):obj("kind",i==0?"group":"channel","title",text),v->{
                    pendingOpen=v.optLong("id",-1);
                    filter="";
                    refresh();
                });
            });
        }));
    }
    private void selectTab(int tab) {
        pendingOpen=-1;
        if (tab == mainTab) {
            if (tab != MainTabsLayout.SETTINGS && list != null) list.smoothScrollToPosition(0);
            return;
        }
        mainTab = tab;
        filter = "";
        showHome();
    }

    private void setting(LinearLayout rows, int icon, String name, String detail, Runnable action) {
        LinearLayout row = box(true);
        pad(row, 17, 14);
        ripple(row, WHITE, 0);
        row.setOnClickListener(v -> action.run());
        row.setFocusable(true);
        ImageView image = new ImageView(this);
        image.setImageDrawable(blueIcon(icon));
        row.addView(image, size(dp(26), dp(26)));
        LinearLayout texts = box(false);
        texts.setPadding(dp(17), 0, dp(8), 0);
        texts.addView(label(name, 16, INK, true));
        texts.addView(label(detail, 13, MUTED, false));
        row.addView(texts, grow(0, FIT));
        rows.addView(row, size(MATCH, FIT));
    }

    private void profile(LinearLayout body) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout rows = box(false);
        scroll.addView(rows);
        TextView identity = label("@" + me, 23, INK, true);
        identity.setGravity(Gravity.CENTER);
        pad(identity, 16, 28);
        identity.setBackgroundColor(LIGHT);
        rows.addView(identity, size(MATCH, FIT));
        setting(rows, R.drawable.msg_secret, "Identity fingerprint", "Compare with your contact", () ->
                showText("My fingerprint", fingerprint));
        setting(rows, R.drawable.msg_notifications, "Local alerts", alerts ? "On while connected" : "Off", () -> {
            toggleAlerts();
            if (signedIn && current < 0 && mainTab == MainTabsLayout.SETTINGS) showHome();
        });
        setting(rows, R.drawable.msg_info, "Open source licenses", "Independent Chat 0.5.1", this::licenses);
        setting(rows, R.drawable.msg_leave, "Sign out", "Keep this device’s encrypted history", () ->
                dialog(new AlertDialog.Builder(this).setTitle("Sign out?")
                    .setMessage("Your encrypted history and keys will stay on this device.")
                    .setPositiveButton("Sign out", (a,b) -> logout()).setNegativeButton("Cancel", null)));
        body.addView(scroll, grow(MATCH, 0));
    }

    private void contact(JSONObject peer) {
        String[] choices = {"Send message", "Compare fingerprints"};
        dialog(new AlertDialog.Builder(this).setTitle(peer.optString("title"))
                .setAdapter(actions(choices, R.drawable.msg_discuss, R.drawable.msg_secret), (d, choice) -> {
                    if (choice == 0) openRoom(peer);
                    else call("members", obj("id", 0), response -> {
                        JSONArray people = response.optJSONArray("members");
                        StringBuilder values = new StringBuilder();
                        for (int i = 0; i < people.length(); i++) {
                            JSONObject member = people.optJSONObject(i);
                            values.append('@').append(member.optString("username")).append('\n')
                                    .append(member.optString("fingerprint")).append("\n\n");
                        }
                        showText("Compare fingerprints", values.toString().trim());
                    });
                }));
    }

    private void showText(String title,String text) {
        TextView value=label(text,15,INK,false);
        value.setTypeface(Typeface.MONOSPACE);
        pad(value,22,14);
        ScrollView sc=new ScrollView(this);
        sc.addView(value);
        dialog(new AlertDialog.Builder(this).setTitle(title).setView(sc).setPositiveButton("Close",null));
    }
    private void licenses() {
        String[] docs={"INDEPENDENT.md","LICENSE","SODIUM-LICENSE.txt","WRAPPERS-LICENSE.txt"};
        dialog(new AlertDialog.Builder(this).setTitle("Independent Chat 0.5.1").setItems(docs,(d,i)->{
            try (BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open(docs[i]),java.nio.charset.StandardCharsets.UTF_8))) {
                StringBuilder text=new StringBuilder();
                for(String line;(line=in.readLine())!=null;)text.append(line).append('\n');
                showText(docs[i],text.toString());
            } catch(IOException e){note("Could not load this license.");}
        }));
    }

    private String description() {
        return current==0?"Private conversation":typeName(room)+" · "+memberCount(room)+(room.optBoolean("muted")?" · Muted":"");
    }
    private void closeRoom() {
        if(sending){note("Wait for the current message to finish.");return;}
        if(!attachment.isEmpty() || composer!=null&&composer.length()>0) {
            dialog(new AlertDialog.Builder(this).setTitle("Discard this draft?")
                    .setNegativeButton("Keep editing",null).setPositiveButton("Discard",(d,i)->showHome()));
        } else {showHome();refresh();}
    }
    private void openRoom(JSONObject r) {
        pendingOpen=-1;
        page++;
        room=r;
        current=r.optLong("id");
        lastLoaded=-1;
        readThrough=0;
        posts.clear();
        saved=false;
        query=approval=attachment="";
        LinearLayout content=box(false);
        LinearLayout bar=toolbar(r.optString("title"),description(),true,this::roomMenu);
        icon(bar,icon(R.drawable.msg_search,"Search messages",()->prompt("Search messages","Text to find",query,q->{
            query=q;history(false,true);
        })));
        icon(bar,icon(R.drawable.ic_ab_other,"Conversation details",this::roomMenu));
        content.addView(bar,size(MATCH,dp(62)));
        status=label("Loading messages…",14,MUTED,false);
        pad(status,16,9);
        status.setOnClickListener(v->{saved=false;query="";history(false,true);});
        content.addView(status,size(MATCH,FIT));
        list=new ListView(this);
        list.setDivider(null);
        if (wallpaper==null) wallpaper=new ChatWallpaper(getResources());
        list.setBackground(wallpaper.drawable());
        list.setPadding(dp(7),dp(10),dp(7),dp(10));
        ChatListStyle.messages(list,true);
        list.setStackFromBottom(true);
        previous=button("Load earlier messages",false,()->history(true,false));
        previous.setTextColor(WHITE);
        ripple(previous,0x80406045,22);
        list.addHeaderView(previous,null,false);
        previous.setVisibility(View.GONE);
        adapter=new BaseAdapter() {
            public int getCount(){return posts.size();}
            public JSONObject getItem(int pos){return posts.get(pos);}
            public long getItemId(int pos){return getItem(pos).optLong("id");}
            public View getView(int pos,View recycled,ViewGroup parent){return bubble(pos);}
        };
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView v,int state){if(state==0)readVisible();}
            public void onScroll(AbsListView v,int first,int count,int total){ }
        });
        content.addView(list,grow(MATCH,0));
        preview=button("Photo attached · Remove",false,()->{
            attachment="";
            preview.setVisibility(View.GONE);
            updateSend();
        });
        preview.setVisibility(View.GONE);
        content.addView(preview,size(MATCH,FIT));
        transfer=label("",13,MUTED,false);
        transfer.setGravity(Gravity.END);
        pad(transfer,15,4);
        transfer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        transfer.setVisibility(View.GONE);
        content.addView(transfer,size(MATCH,FIT));
        if(r.optBoolean("canPost")) {
            LinearLayout compose=box(true);
            compose.setPadding(dp(5),dp(6),dp(6),dp(6));
            if(current>0)icon(compose,icon(R.drawable.msg_gallery,"Attach photo",this::choosePhoto));
            composer=input("Message",8192);
            ComposerButton.configure(composer, EditorInfo.IME_FLAG_NO_EXTRACT_UI |
                    EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_NONE);
            composer.setBackground(shape(LIGHT,20));
            composer.setPadding(dp(15),dp(12),dp(15),dp(12));
            compose.addView(composer,grow(0,FIT));
            send=icon(R.drawable.send_plane_24,"Send",this::sendDraft);
            pad(send,9,9);
            composer.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
                public void onTextChanged(CharSequence s,int start,int before,int count){updateSend();}
                public void afterTextChanged(Editable value) { }
            });
            updateSend();
            icon(compose,send);
            content.addView(compose,size(MATCH,FIT));
        } else {
            composer=null;
            TextView locked=label("Only the channel owner can publish.",14,MUTED,false);
            locked.setGravity(Gravity.CENTER);
            pad(locked,16,17);
            content.addView(locked);
        }
        replace(content);
        history(false,true);
    }

    private boolean nearBottom() {return list!=null && list.getLastVisiblePosition()>=list.getCount()-1;}
    private long readThrough;
    private void readVisible() {
        if(!foreground||current<0||posts.isEmpty()||saved||!query.isEmpty()||!nearBottom()||!list.isShown())return;
        long last=posts.get(posts.size()-1).optLong("id");
        if(last<=readThrough)return;
        readThrough=last;
        int token=page;
        engine.call("read",obj("id",current,"through",last),(v,error)->{
            if(token==page&&error!=null)readThrough=0;
        });
    }

    private void history(boolean earlier,boolean bottom) {
        if (current<0 || earlier && (loading||posts.isEmpty()||!more))return;
        long before=earlier?posts.get(0).optLong("id"):0;
        int seq=++historySeq;
        loading=true;
        long captured=room.optLong("last");
        engine.call("history",obj("id",current,"before",before,"query",query,"saved",saved),(data,error)->{
            if(seq!=historySeq || !signedIn || current<0)return;
            loading=false;
            if(!sending && !preparing)transfer.setVisibility(View.GONE);
            if(error!=null){status.setText(getString(R.string.retry,error));status.setVisibility(View.VISIBLE);return;}
            int first=list.getFirstVisiblePosition();
            int offset=list.getChildCount()==0?0:list.getChildAt(0).getTop()-list.getPaddingTop();
            JSONArray values=data.optJSONArray("posts");
            int added=values.length();
            if(!earlier){posts.clear();lastLoaded=captured;}
            for(int i=0;i<added;i++)posts.add(i,values.optJSONObject(i));
            more=data.optBoolean("more");
            previous.setVisibility(more?View.VISIBLE:View.GONE);
            String msg=saved?"Saved messages":"";
            if(!query.isEmpty()) msg+=(saved?" · ":"")+"Results for “"+query+"”";
            if(!msg.isEmpty())msg+=" · Tap to clear";
            else if(posts.isEmpty())msg="No messages yet.";
            status.setText(msg);
            status.setVisibility(msg.isEmpty()?View.GONE:View.VISIBLE);
            adapter.notifyDataSetChanged();
            if(earlier)list.setSelectionFromTop(first+added,offset);
            else if(bottom)list.setSelection(posts.size());
            list.post(()->{if(seq==historySeq)readVisible();});
        });
    }

    private static LocalDate localDate(JSONObject post) {
        return Instant.ofEpochSecond(post.optLong("date")).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private TextView dayLabel(LocalDate date) {
        LocalDate today=LocalDate.now();
        String pattern=date.getYear()==today.getYear()?"MMMMd":"yMMMMd";
        String format=android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(),pattern);
        String title=date.equals(today)?"Today":date.equals(today.minusDays(1))?"Yesterday":
                date.format(DateTimeFormatter.ofPattern(format,Locale.getDefault()));
        TextView chip=label(title,13,WHITE,true);
        chip.setGravity(Gravity.CENTER);
        chip.setIncludeFontPadding(false);
        chip.setBackground(shape(0x80365936,16));
        pad(chip,12,5);
        return chip;
    }

    private boolean grouped(JSONObject post, int index) {
        if(index<0 || index>=posts.size())return false;
        JSONObject other=posts.get(index);
        return post.optString("sender").equals(other.optString("sender"))
                && Math.abs(post.optLong("date")-other.optLong("date"))<300
                && localDate(post).equals(localDate(other));
    }

    private View bubble(int position) {
        JSONObject post=posts.get(position);
        String author=post.optString("sender");
        boolean own=author.equals(me), hasPhoto=post.optBoolean("image"), bookmarked=post.optBoolean("saved");
        boolean adjacent=grouped(post,position-1), followed=grouped(post,position+1);
        LinearLayout wrap=box(false);
        wrap.setGravity(own?Gravity.END:Gravity.START);
        LocalDate day=localDate(post);
        if(position==0 || !day.equals(localDate(posts.get(position-1)))) {
            LinearLayout.LayoutParams centered=size(FIT,FIT);
            centered.gravity=Gravity.CENTER_HORIZONTAL;
            centered.setMargins(0,dp(9),0,dp(8));
            wrap.addView(dayLabel(day),centered);
        }
        LinearLayout body=box(false);
        body.setMinimumWidth(dp(74));
        body.setPadding(dp(own?12:17),dp(8),dp(own?17:12),dp(7));
        MessageDrawable bubble=new MessageDrawable(own,hasPhoto,own?0xffe1ffc7:WHITE);
        bubble.setTopBottomNear(adjacent,followed);
        body.setBackground(bubble);
        if(!own&&current>0&&!adjacent)body.addView(label("@"+author,14,0xff187abb,true));
        if(hasPhoto) {
            TextView photo=button("View photo",false,()->viewPhoto(post));
            photo.setCompoundDrawablesWithIntrinsicBounds(R.drawable.msg_gallery,0,0,0);
            photo.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(BLUE));
            photo.setCompoundDrawablePadding(dp(8));
            body.addView(photo);
        }
        java.util.Date date=new java.util.Date(post.optLong("date")*1000L);
        String stamp=android.text.format.DateFormat.getTimeFormat(this).format(date);
        int color=own?0xff488949:0xff758991;
        TextView time=label((bookmarked?"\u2605  ":"")+stamp,11,color,false);
        time.setGravity(Gravity.END);
        time.setIncludeFontPadding(false);
        // Only positive IDs from authenticated server history reach this adapter.
        // A single check means accepted by the service. No read receipt is inferred.
        if(own && post.optLong("id")>0) {
            Drawable check=getDrawable(R.drawable.msg_check_s).mutate();
            check.setTint(color);
            time.setCompoundDrawablesWithIntrinsicBounds(null,null,check,null);
            time.setCompoundDrawablePadding(dp(3));
            time.setContentDescription(time.getText()+", sent");
        }
        String text=post.optString("text");
        if(text.isEmpty()) {
            body.addView(time,size(MATCH,FIT));
        } else {
            TextView message=label(text,16,0xff121a22,false);
            message.setIncludeFontPadding(false);
            MessageTextLayout textLayout=new MessageTextLayout(this);
            textLayout.setContent(message,time);
            body.addView(textLayout,size(MATCH,FIT));
        }
        if(current>0) {
            body.setOnClickListener(v->dialog(new AlertDialog.Builder(this).setAdapter(actions(new String[]{
                bookmarked?"Remove bookmark":"Save message"
            },R.drawable.msg_fave),(d,i)->call("bookmark",obj("id",current,"post",post.optLong("id"),"saved",!bookmarked),res->{
                if(saved){history(false,true);return;}
                try {post.put("saved",!bookmarked);}catch(JSONException ignored){}
                adapter.notifyDataSetChanged();
            }))));
            body.setOnLongClickListener(v->v.performClick());
        }
        LinearLayout.LayoutParams side=size(FIT,FIT);
        side.setMarginStart(dp(own?40:0));
        side.setMarginEnd(dp(own?0:40));
        side.topMargin=adjacent?0:dp(3);
        wrap.addView(body,side);
        return wrap;
    }

    private void updateSend() {
        if(send==null||composer==null)return;
        boolean active=!sending&&!preparing&&(!composer.getText().toString().trim().isEmpty()||!attachment.isEmpty());
        send.setEnabled(active);
        send.setColorFilter(active?BLUE:0xff8199b0,PorterDuff.Mode.SRC_IN);
    }

    private void sendDraft() {
        if(sending||preparing||composer==null)return;
        String message=composer.getText().toString();
        if(message.trim().isEmpty()&&attachment.isEmpty())return;
        sendRequest(message,attachment);
    }

    private void sendRequest(String message,String image) {
        sending=true;
        updateSend();
        transfer.setText(R.string.sending);
        transfer.setVisibility(View.VISIBLE);
        int token=page;
        engine.call("send",obj("id",current,"text",message,"image",image,"approval",approval),(result,error)->{
            if(page!=token||!signedIn)return;
            sending=false;
            updateSend();
            transfer.setVisibility(View.GONE);
            if(error!=null){note(error);return;}
            if(result.optBoolean("confirm")){
                approval="";
                if (!composer.getText().toString().equals(message) || !attachment.equals(image)) {
                    note("Your draft changed. Review it and tap Send again.");
                    return;
                }
                membersDialog(result,true,()->{
                    if(page==token && signedIn) {
                        if (!composer.getText().toString().equals(message) || !attachment.equals(image)) {
                            note("Your draft changed. Review it and tap Send again.");
                            return;
                        }
                        approval=result.optString("approval");
                        sendRequest(message,image);
                    }
                });
                return;
            }
            if(composer.getText().toString().equals(message))composer.setText("");
            if(attachment.equals(image)){attachment="";preview.setVisibility(View.GONE);}
            updateSend();
            transfer.setText(R.string.sent);
            transfer.setVisibility(View.VISIBLE);
            saved=false;
            query="";
            history(false,true);
            refresh();
        });
    }

    private void roomMenu() {
        ArrayList<String> menu=new ArrayList<>();
        menu.add(current==0?"Identity fingerprints":"Members and fingerprints");
        if(current>0) {
            menu.add(saved?"All messages":"Saved messages");
            menu.add(room.optBoolean("muted")?"Unmute":"Mute");
            menu.add(me.equals(room.optString("owner"))?"Invite member":"Leave "+typeName(room).toLowerCase(Locale.ROOT));
        }
        dialog(new AlertDialog.Builder(this).setTitle(room.optString("title"))
                .setAdapter(actions(menu.toArray(new String[0]),R.drawable.msg_secret,R.drawable.msg_saved,
                        room.optBoolean("muted")?R.drawable.msg_unmute:R.drawable.msg_mute,
                        me.equals(room.optString("owner"))?R.drawable.msg_add:R.drawable.msg_leave),(d,i)->{
            switch(i) {
                case 0 -> call("members",obj("id",current),v->membersDialog(v,false,null));
                case 1 -> {saved=!saved;query="";history(false,true);}
                case 2 -> call("mute",obj("id",current,"muted",!room.optBoolean("muted")),v->{note("Notification setting updated.");refresh();});
                case 3 -> {
                    if(me.equals(room.optString("owner"))) {
                        dialog(new AlertDialog.Builder(this).setIcon(blueIcon(R.drawable.msg_share)).setTitle("Create a one-time invitation?")
                                .setMessage("Share it privately with one person. Check their fingerprint when they join.")
                                .setPositiveButton("Create code",(a,b)->call("invite",obj("id",current),v->invitation(v.optString("code"))))
                                .setNegativeButton("Cancel",null));
                    } else {
                        dialog(new AlertDialog.Builder(this).setTitle("Leave this conversation?")
                                .setMessage("You will need a new invitation to rejoin.")
                                .setPositiveButton("Leave",(a,b)->call("leave",obj("id",current),v->{showHome();refresh();}))
                                .setNegativeButton("Cancel",null));
                    }
                }
            }
        }));
    }

    private void membersDialog(JSONObject response,boolean confirm,Runnable accept) {
        LinearLayout body=box(false);
        pad(body,22,12);
        body.addView(label("Compare these fingerprints over a separate trusted connection.",14,MUTED,false));
        JSONArray members=response.optJSONArray("members");
        String owner=room.optString("owner");
        for(int i=0;i<members.length();i++) {
            JSONObject person=members.optJSONObject(i);
            String name=person.optString("username");
            String role=name.equals(owner)?"Owner":current==0?"Contact":room.optString("kind").equals("channel")?"Subscriber":"Member";
            spaced(body,label("@"+name+(name.equals(me)?" (you)":"")+" · "+role,16,INK,true),16);
            TextView key=label(person.optString("fingerprint"),14,MUTED,false);
            key.setTypeface(Typeface.MONOSPACE);
            spaced(body,key,4);
            if(!confirm && current>0 && me.equals(owner) && !me.equals(name)){
                TextView remove=button("Remove",false,()->dialog(new AlertDialog.Builder(this)
                        .setIcon(blueIcon(R.drawable.msg_delete)).setTitle("Remove @"+name+"?").setMessage("They will no longer receive new messages.")
                        .setPositiveButton("Remove",(d,b)->call("remove",obj("id",current,"username",name),v->{
                            approval="";refresh();note("Member removed.");
                        })).setNegativeButton("Cancel",null)));
                remove.setTextColor(RED);
                body.addView(remove);
            }
        }
        ScrollView sc=new ScrollView(this);
        sc.addView(body);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(confirm?"Confirm recipients":"Identity fingerprints")
                .setView(sc).setNegativeButton(confirm?"Cancel":"Close",null);
        if(confirm)builder.setIcon(blueIcon(R.drawable.msg_check_s)).setPositiveButton("Confirm and send",(d,i)->accept.run());
        dialog(builder);
    }

    private void invitation(String code) {
        dialog(new AlertDialog.Builder(this).setIcon(blueIcon(R.drawable.msg_copy)).setTitle("One-time invitation").setMessage(code)
                .setPositiveButton("Copy code",(d,i)->{
                    if(!code.matches("[A-Za-z0-9_-]{43}"))return;
                    ClipData clip=ClipData.newPlainText("Conversation invitation",code);
                    PersistableBundle extras=new PersistableBundle();
                    extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
                    clip.getDescription().setExtras(extras);
                    try {
                        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
                        note("Invitation copied");
                    } catch(SecurityException denied){note("Clipboard unavailable.");}
                }).setNegativeButton("Close",null));
    }

    private void choosePhoto() {
        if(preparing||current<=0||sending)return;
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try{startActivityForResult(pick,PICK);}catch(ActivityNotFoundException missing){note("Photo picker unavailable.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=PICK||result!=RESULT_OK||data==null||current<=0||!signedIn)return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme()))return;
        preparing=true;
        updateSend();
        transfer.setText(R.string.preparing);
        transfer.setVisibility(View.VISIBLE);
        int token=page;
        photos.execute(()->{
            String encoded=null;
            try {
                ImageDecoder.Source src=ImageDecoder.createSource(getContentResolver(),uri);
                Bitmap bitmap=ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    if(w<=0||h<=0||w>30000||h>30000)throw new IllegalArgumentException();
                    float scale=Math.min(1f,1280f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                for(int quality:new int[]{88,76,64,48,36}) {
                    buffer.reset();
                    if(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,buffer) && buffer.size()<=524288) {
                        encoded=android.util.Base64.encodeToString(buffer.toByteArray(),android.util.Base64.NO_WRAP);
                        break;
                    }
                }
                bitmap.recycle();
            } catch(Exception e){ /* Image unavailable or unsupported. */ }
            String image=encoded;
            runOnUiThread(()->{
                if(!signedIn||token!=page)return;
                preparing=false;
                updateSend();
                transfer.setVisibility(View.GONE);
                if(image==null){note("Choose a smaller photo.");return;}
                attachment=image;
                updateSend();
                preview.setVisibility(View.VISIBLE);
            });
        });
    }
    private void viewPhoto(JSONObject post) {
        call("photo",obj("id",current,"post",post.optLong("id")),v->{
            int token=page;
            photos.execute(()->{
                Bitmap image=null;
                try {
                    byte[] bytes=android.util.Base64.decode(v.optString("image"),android.util.Base64.NO_WRAP);
                    if(bytes.length>524288)throw new IllegalArgumentException();
                    BitmapFactory.Options bounds=new BitmapFactory.Options();
                    bounds.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
                    if(!"image/jpeg".equals(bounds.outMimeType)||bounds.outWidth<1||bounds.outHeight<1)throw new IllegalArgumentException();
                    bounds.inJustDecodeBounds=false;
                    bounds.inSampleSize=1;
                    while(Math.max(bounds.outHeight,bounds.outWidth)/bounds.inSampleSize>1600)bounds.inSampleSize*=2;
                    image=BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
                } catch(Exception ignored) { }
                Bitmap bitmap=image;
                runOnUiThread(()->{
                    if(!signedIn||token!=page)return;
                    if(bitmap==null){note("Photo unavailable.");return;}
                    dismiss();
                    Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
                    d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                    FrameLayout screen=new FrameLayout(this);
                    ImageView viewer=new ImageView(this);
                    viewer.setImageBitmap(bitmap);
                    viewer.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    viewer.setContentDescription("Photo from @"+post.optString("sender"));
                    screen.addView(viewer,new FrameLayout.LayoutParams(MATCH,MATCH));
                    ImageButton close=icon(R.drawable.msg_close,"Close",d::dismiss);
                    ripple(close,0x99000000,25);
                    close.setColorFilter(WHITE);
                    screen.addView(close,pin(dp(48),dp(48),Gravity.END|Gravity.TOP,18,36));
                    d.setOnDismissListener(x->viewer.setImageDrawable(null));
                    d.setContentView(screen);
                    modal=d;
                    d.show();
                });
            });
        });
    }

    private void toggleAlerts() {
        if(alerts) {
            alerts=false;
            getSystemService(NotificationManager.class).cancel(1);
            note("Local alerts off.");
        } else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},ALERTS);
        } else postAlert("Local alerts enabled while connected.");
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if(request!=ALERTS||!signedIn)return;
        if(results.length==1&&results[0]==PackageManager.PERMISSION_GRANTED)postAlert("Local alerts enabled while connected.");
        else note("Allow notifications in Android settings.");
        if (current<0 && mainTab==MainTabsLayout.SETTINGS) showHome();
    }

    private void postAlert(String message) {
        try {
            NotificationManager manager=getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Messages",NotificationManager.IMPORTANCE_DEFAULT));
            NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
            if(!manager.areNotificationsEnabled()||channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE
                    || Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                throw new SecurityException();
            PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
            manager.notify(1,new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_chat)
                    .setVisibility(Notification.VISIBILITY_SECRET).setContentTitle("Independent Chat")
                    .setContentText(message).setContentIntent(open).setAutoCancel(true).build());
            alerts=true;
        } catch(RuntimeException denied) {
            alerts=false;
            note("Allow notifications and the Messages channel in Android settings.");
        }
    }
}
