package com.samver.tweaks;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;

public final class Ui {
    // M3 Expressive OLED Tonal Surface Tokens
    public static final int BG = 0xFF000000;
    public static final int SURFACE_LOW = 0xFF101014;
    public static final int SURFACE = 0xFF16161B;
    public static final int SURFACE_HIGH = 0xFF1F1F26;
    public static final int SURFACE_TOP = 0xFF282832;
    public static final int CARD = SURFACE_LOW;
    public static final int CARD_ELEV = SURFACE_HIGH;
    public static final int OUTLINE = 0xFF1F1F26;
    public static final int OUTLINE_STRONG = 0xFF2C2C36;
    public static final int STROKE = OUTLINE;
    public static final int DIVIDER = 0xFF1B1B22;

    public static final int INK = 0xFFF4F4F6;
    public static final int INK_SUB = 0xFF9494A0;
    public static final int INK_DIM = 0xFF60606B;

    public static final int BLUE = 0xFF3B82F6;
    public static final int GREEN = 0xFF30D158;
    public static final int AMBER = 0xFFFF9F0A;
    public static final int RED = 0xFFFF453A;

    private static Typeface sRegular;
    private static Typeface sBold;
    private static Typeface sMono;
    private static String sCustomFontPath = "/system/fonts/MiSansLatinVF.ttf";

    public static void setFontPath(String path) {
        sCustomFontPath = (path == null || path.isEmpty()) ? "/system/fonts/MiSansLatinVF.ttf" : path;
        sRegular = null;
        sBold = null;
        initFonts();
    }

    public static String getFontPath() { return sCustomFontPath; }

    public static void initFonts() {
        if (sRegular != null) return;
        sMono = Typeface.create("monospace", Typeface.NORMAL);
        try {
            File f = new File(sCustomFontPath);
            if (!f.exists()) f = new File("/system/fonts/MiSansLatinVF.ttf");
            if (f.exists()) {
                sRegular = Typeface.createFromFile(f);
                sBold = Typeface.create(sRegular, Typeface.BOLD);
                return;
            }
        } catch (Throwable ignored) {}
        sRegular = Typeface.create("sans-serif", Typeface.NORMAL);
        sBold = Typeface.create("sans-serif-medium", Typeface.BOLD);
    }

    public static Typeface regular() { initFonts(); return sRegular; }
    public static Typeface bold() { initFonts(); return sBold; }
    public static Typeface mono() { initFonts(); return sMono; }

    public static int dp(Context c, float dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(int fill, int stroke, int strokePx, float rPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(rPx);
        if (strokePx > 0) g.setStroke(strokePx, stroke);
        return g;
    }

    // Translucent tonal glass container over the active backdrop
    public static GradientDrawable cardBg(Context c, float rDp, boolean elevated) {
        int bg = elevated ? ThemeEngine.elevatedSurface() : ThemeEngine.cardSurface();
        int st = ThemeEngine.outlineColor();
        return round(bg, st, Math.max(1, dp(c, 0.8f)), dp(c, rDp));
    }

    public static GradientDrawable glassBg(Context c, float rDp, boolean glow, int tint) {
        int bg = tint != 0 ? tint : (glow ? ThemeEngine.elevatedSurface() : ThemeEngine.cardSurface());
        int st = ThemeEngine.outlineColor();
        return round(bg, st, Math.max(1, dp(c, 0.8f)), dp(c, rDp));
    }

    public static RippleDrawable ripple(Context c, int fill, float rDp) {
        return new RippleDrawable(
                ColorStateList.valueOf(0x1EFFFFFF),
                round(fill, 0, 0, dp(c, rDp)),
                round(0xFFFFFFFF, 0, 0, dp(c, rDp)));
    }

    public static void addPressSpring(View v) {
        v.setOnTouchListener((view, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start();
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        });
    }

    public static LinearLayout groupCard(Context c) {
        LinearLayout ll = new LinearLayout(c);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(cardBg(c, 22, false));
        ll.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 12);
        ll.setLayoutParams(lp);
        return ll;
    }

    public static TextView sectionLabel(Context c, String label) {
        TextView tv = text(c, label.toUpperCase(java.util.Locale.ROOT), 10.5f, INK_DIM, true);
        tv.setLetterSpacing(0.09f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(c, 10);
        lp.bottomMargin = dp(c, 7);
        lp.topMargin = dp(c, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView header(Context c, String label) {
        return sectionLabel(c, label);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean isBold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(isBold ? bold() : regular());
        return tv;
    }

    public static TextView numText(Context c, String s, float sp, int color, boolean isBold) {
        TextView tv = text(c, s, sp, color, isBold);
        tv.setFontFeatureSettings("tnum");
        return tv;
    }

    // Minimal tonal monochrome icon chip (no rainbow boxes!)
    public static ImageView iconTile(Context c, int resId, int bgColor, int fgColor) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(resId);
        iv.setColorFilter(fgColor);
        int pad = dp(c, 7);
        iv.setPadding(pad, pad, pad, pad);
        iv.setBackground(round(bgColor, 0, 0, dp(c, 11)));
        int sz = dp(c, 34);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.rightMargin = dp(c, 13);
        iv.setLayoutParams(lp);
        return iv;
    }

    public static View insetDivider(Context c, float leftDp) {
        View v = new View(c);
        v.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f)));
        lp.leftMargin = dp(c, leftDp);
        lp.rightMargin = dp(c, 14);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout actionRow(Context c, int iconRes, int tileBg, String title, String value, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 14), dp(c, 13), dp(c, 14), dp(c, 13));
        row.setBackground(ripple(c, Color.TRANSPARENT, 0));
        row.setClickable(true);
        if (iconRes != 0) row.addView(iconTile(c, iconRes, ThemeEngine.withAlpha(SURFACE_HIGH, 185), tileBg == 0 ? INK : tileBg));
        LinearLayout info = new LinearLayout(c);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        info.addView(text(c, title, 14.5f, INK, false));
        row.addView(info);
        if (value != null && !value.isEmpty()) {
            TextView vt = text(c, value, 11.5f, INK_SUB, false);
            vt.setFontFeatureSettings("tnum");
            vt.setPadding(dp(c, 8), 0, dp(c, 4), 0);
            row.addView(vt);
        }
        ImageView chev = new ImageView(c);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(INK_DIM);
        chev.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)));
        row.addView(chev);
        row.setOnClickListener(click);
        return row;
    }

    public interface BoolCb { void call(boolean v); }
    public interface IdxCb { void call(int i); }
    public interface IntCb { void call(int v); }

    public static LinearLayout switchRow(Context c, int iconRes, int iconTint, String title, String sub, boolean init, BoolCb cb) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        row.setBackground(ripple(c, Color.TRANSPARENT, 0));
        if (iconRes != 0) row.addView(iconTile(c, iconRes, ThemeEngine.withAlpha(SURFACE_HIGH, 185), init ? ThemeEngine.accent() : (iconTint == 0 ? INK_SUB : iconTint)));
        LinearLayout info = new LinearLayout(c);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        info.addView(text(c, title, 14.5f, INK, false));
        if (sub != null && !sub.isEmpty()) {
            TextView st = text(c, sub, 11.2f, INK_SUB, false);
            st.setPadding(0, dp(c, 2), dp(c, 10), 0);
            info.addView(st);
        }
        row.addView(info);
        Switch sw = new Switch(c);
        sw.setChecked(init);
        sw.setShowText(false);
        sw.setSplitTrack(false);
        StateListDrawable thumb = new StateListDrawable();
        GradientDrawable tOn = new GradientDrawable();
        tOn.setShape(GradientDrawable.OVAL);
        tOn.setSize(dp(c, 22), dp(c, 22));
        tOn.setColor(Color.WHITE);
        tOn.setStroke(dp(c, 3), Color.TRANSPARENT);
        GradientDrawable tOff = new GradientDrawable();
        tOff.setShape(GradientDrawable.OVAL);
        tOff.setSize(dp(c, 22), dp(c, 22));
        tOff.setColor(0xFF9E9EAA);
        tOff.setStroke(dp(c, 5), Color.TRANSPARENT);
        thumb.addState(new int[]{android.R.attr.state_checked}, tOn);
        thumb.addState(new int[]{}, tOff);
        StateListDrawable track = new StateListDrawable();
        GradientDrawable trOn = round(ThemeEngine.accent(), 0, 0, dp(c, 15));
        trOn.setSize(dp(c, 48), dp(c, 28));
        GradientDrawable trOff = round(SURFACE_TOP, OUTLINE_STRONG, Math.max(1, dp(c, 1f)), dp(c, 15));
        trOff.setSize(dp(c, 48), dp(c, 28));
        track.addState(new int[]{android.R.attr.state_checked}, trOn);
        track.addState(new int[]{}, trOff);
        sw.setThumbDrawable(thumb);
        sw.setTrackDrawable(track);
        sw.setOnCheckedChangeListener((b, val) -> {
            if (iconRes != 0 && row.getChildAt(0) instanceof ImageView) {
                ((ImageView) row.getChildAt(0)).setColorFilter(val ? ThemeEngine.accent() : INK_SUB);
            }
            cb.call(val);
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    public static LinearLayout sliderRow(Context c, String title, int initPct, IntCb onChange, IntCb onStop) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = text(c, title, 14f, INK, false);
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = numText(c, initPct + "%", 12f, ThemeEngine.accent(), true);
        top.addView(lbl);
        top.addView(val);
        wrap.addView(top);
        SeekBar sb = new SeekBar(c);
        sb.setMax(100);
        sb.setProgress(initPct);
        sb.setProgressTintList(ColorStateList.valueOf(ThemeEngine.accent()));
        sb.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(SURFACE_TOP));
        sb.setPadding(0, dp(c, 8), 0, dp(c, 2));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                val.setText(p + "%");
                if (fromUser && onChange != null) onChange.call(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { if (onStop != null) onStop.call(s.getProgress()); }
        });
        wrap.addView(sb);
        return wrap;
    }

    public static LinearLayout segmented(Context c, String[] items, int active, IdxCb cb) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(round(ThemeEngine.elevatedSurface(), ThemeEngine.outlineColor(), Math.max(1, dp(c, 0.7f)), dp(c, 14)));
        int pad = dp(c, 3);
        bar.setPadding(pad, pad, pad, pad);
        TextView[] tvs = new TextView[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean act = i == active;
            TextView tv = text(c, items[i], 11.8f, act ? Color.WHITE : INK_SUB, act);
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tv.setBackground(act ? round(ThemeEngine.accent(), 0, 0, dp(c, 11)) : new ColorDrawable(Color.TRANSPARENT));
            tv.setOnClickListener(v -> {
                for (int j = 0; j < tvs.length; j++) {
                    boolean a = j == idx;
                    tvs[j].setBackground(a ? round(ThemeEngine.accent(), 0, 0, dp(c, 11)) : new ColorDrawable(Color.TRANSPARENT));
                    tvs[j].setTextColor(a ? Color.WHITE : INK_SUB);
                    tvs[j].setTypeface(a ? bold() : regular());
                }
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60).withEndAction(() ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
                cb.call(idx);
            });
            tvs[i] = tv;
            bar.addView(tv);
        }
        return bar;
    }

    public static TextView button(Context c, String label, int bg, int fg, View.OnClickListener click) {
        TextView tv = text(c, label, 13f, fg, true);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11));
        tv.setBackground(ripple(c, bg, 14));
        tv.setClickable(true);
        tv.setOnClickListener(click);
        addPressSpring(tv);
        return tv;
    }

    public static TextView badge(Context c, String label, int fg, int bg) {
        TextView tv = text(c, label, 10.5f, fg, true);
        tv.setFontFeatureSettings("tnum");
        tv.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        tv.setBackground(round(bg, 0, 0, dp(c, 9)));
        tv.setSingleLine(true);
        return tv;
    }

    public static void sheetDialog(Context c, String title, String body, String posText, int posBg, Runnable onPos) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(round(SURFACE, OUTLINE_STRONG, Math.max(1, dp(c, 0.8f)), dp(c, 26)));
        int p = dp(c, 22);
        box.setPadding(p, p, p, p);
        box.addView(text(c, title, 18f, INK, true));
        TextView m = text(c, body, 13f, INK_SUB, false);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(c, 8);
        mlp.bottomMargin = dp(c, 18);
        m.setLayoutParams(mlp);
        box.addView(m);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        AlertDialog dlg = new AlertDialog.Builder(c).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        if (onPos != null) {
            TextView cancel = button(c, "Cancel", SURFACE_TOP, INK, v -> dlg.dismiss());
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = dp(c, 10);
            cancel.setLayoutParams(clp);
            TextView ok = button(c, posText, posBg, Color.WHITE, v -> { dlg.dismiss(); onPos.run(); });
            ok.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(cancel);
            row.addView(ok);
        } else {
            TextView close = button(c, "Done", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
            close.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(close);
        }
        box.addView(row);
        dlg.show();
    }
}
