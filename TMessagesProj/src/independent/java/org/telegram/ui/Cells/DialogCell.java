/*
 * Independent two-line adaptation of Telegram Android's DialogCell.java
 * TelegramMessenger/Telegram-Android @ 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * GPL-2.0. See LICENSE and INDEPENDENT.md. Original avatar, title, message and
 * count layout adapted to local room data and platform fonts and paints.
 */
package org.telegram.ui.Cells;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.View;
import java.util.Locale;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class DialogCell extends View {
    private static final float BADGE_SIZE = DialogRowLayout.BADGE_SIZE;
    private static final float BADGE_TEXT_PADDING = DialogRowLayout.BADGE_TEXT_PADDING;
    private static final float BADGE_TEXT_MIN_WIDTH = DialogRowLayout.BADGE_TEXT_MIN_WIDTH;
    private static final float BADGE_GAP = DialogRowLayout.BADGE_GAP;
    private static final float BADGE_MARGIN = DialogRowLayout.BADGE_MARGIN;
    private static final int avatarStart = 11, messagePaddingStart = 72;
    private static final int[] TOP = {0xff63b9ff,0xffac96ff,0xff6bdaa5,0xfff5ad66,0xffe986be,0xff72ccd7};
    private static final int[] BOTTOM = {0xff3982da,0xff7561d6,0xff2cac82,0xffe3744c,0xffca598b,0xff3399ab};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final TextPaint namePaint = type(17,0xff182735,true);
    private final TextPaint currentMessagePaint = type(14,0xff708395,false);
    private final TextPaint countTextPaint = type(12, Color.WHITE,true);
    private final TextPaint avatarPaint = type(21,Color.WHITE,true);
    private final TextPaint detailPaint = type(12,0xff7890a4,false);
    private int countLeft,countWidth,messageLeft,avatarLeft,avatarTop,countTop;
    private StaticLayout countLayout, nameLayout, messageLayout;
    private String name="", message="", badge="", detail="", initials="";
    private boolean muted, rtl;
    private Shader gradient;

    public DialogCell(Context context) {
        super(context);
        avatarPaint.setTextAlign(Paint.Align.CENTER);
    }

    private TextPaint type(int size,int color,boolean medium) {
        TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(size*getResources().getDisplayMetrics().scaledDensity);
        tp.setColor(color);
        if (medium) tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tp;
    }

    public void setDialog(String title,String preview,String kind,int unread,boolean quiet) {
        name=title;
        message=preview;
        detail=kind;
        muted=quiet;
        badge=unread==0 ? "" : unread>999 ? "999+" : String.valueOf(unread);
        countLayout=null;
        if (!badge.isEmpty()) {
            countWidth=DialogRowLayout.countWidth(countTextPaint,badge);
            countLayout=DialogRowLayout.counter(badge,countTextPaint,countWidth);
        }
        String label=title.replaceFirst("^@","").trim();
        initials=label.isEmpty() ? "?" : label.substring(0,label.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT);
        int color=Math.floorMod(title.hashCode(),TOP.length);
        gradient=new LinearGradient(0,dp(9),0,dp(61),TOP[color],BOTTOM[color],Shader.TileMode.CLAMP);
        setContentDescription(title+", "+kind+", "+preview+(unread>0 ? ", "+unread+" unread" : "")+(quiet ? ", muted":""));
        requestLayout();
        invalidate();
    }

    @Override protected void onMeasure(int w,int h) {
        setMeasuredDimension(MeasureSpec.getSize(w),dp(72)+1);
        rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
        avatarTop=dp(9);
        countTop=dp(38f);
        if (rtl) {
            messageLeft=dp(22);
            avatarLeft=getMeasuredWidth()-dp(52+avatarStart);
        } else {
            messageLeft=dp(messagePaddingStart+4);
            avatarLeft=dp(avatarStart);
        }
        int messageWidth=getMeasuredWidth()-dp(messagePaddingStart+20);
        int nameWidth=messageWidth-(int)Math.ceil(detailPaint.measureText(detail))-dp(12);
        if (!badge.isEmpty()) {
            int occupied=countWidth+dp(BADGE_GAP);
            messageWidth-=occupied;
            if (!rtl) {
                countLeft=DialogRowLayout.countLeft(getMeasuredWidth(),countWidth);
            } else {
                countLeft=dp(BADGE_MARGIN);
                messageLeft+=occupied;
            }
        }
        nameLayout=oneLine(name,namePaint,nameWidth);
        messageLayout=oneLine(message,currentMessagePaint,messageWidth);
    }

    private StaticLayout oneLine(String text, TextPaint tp, int width) {
        return StaticLayout.Builder.obtain(text,0,text.length(),tp,Math.max(1,width))
                .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false)
                .setTextDirection(rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR).build();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setShader(gradient);
        canvas.drawCircle(avatarLeft+dp(26),avatarTop+dp(26),dp(26),paint);
        paint.setShader(null);
        canvas.drawText(initials,avatarLeft+dp(26),avatarTop+dp(26)-(avatarPaint.ascent()+avatarPaint.descent())/2,avatarPaint);
        canvas.save();
        canvas.translate(rtl ? avatarLeft-dp(13)-nameLayout.getWidth() : dp(messagePaddingStart+4),dp(14));
        nameLayout.draw(canvas);
        canvas.restore();
        canvas.save();
        canvas.translate(messageLeft,dp(39));
        messageLayout.draw(canvas);
        canvas.restore();
        detailPaint.setTextAlign(rtl ? Paint.Align.LEFT : Paint.Align.RIGHT);
        canvas.drawText(detail,rtl ? dp(16) : getWidth()-dp(16),dp(28),detailPaint);
        if (countLayout!=null) {
            paint.setColor(muted ? 0xffa9b5bd : 0xff439fe6);
            rect.set(countLeft,countTop,countLeft+countWidth+dp(BADGE_TEXT_PADDING*2),countTop+dp(BADGE_SIZE));
            DialogRowLayout.drawBadge(canvas,rect,paint);
            canvas.save();
            canvas.translate(countLeft+dp(BADGE_TEXT_PADDING),countTop+dp(3));
            countLayout.draw(canvas);
            canvas.restore();
        }
        paint.setColor(0xffe7edf1);
        canvas.drawRect(rtl ? 0 : dp(76),getHeight()-1,rtl ? getWidth()-dp(76) : getWidth(),getHeight(),paint);
    }
}
