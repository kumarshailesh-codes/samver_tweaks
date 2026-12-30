package com.samver.tweaks;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

public final class StudioViews {

    // Live rolling sparkline chart
    public static final class SparklineView extends View {
        private final float[] values = new float[24];
        private int count = 0;
        private int head = 0;
        private float maxVal = 100f;
        private int lineColor = Ui.BLUE;
        private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path fillPath = new Path();

        public SparklineView(Context c, int color, float max) {
            super(c);
            this.lineColor = color;
            this.maxVal = Math.max(1f, max);
            float d = c.getResources().getDisplayMetrics().density;
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeWidth(2f * d);
            pLine.setStrokeCap(Paint.Cap.ROUND);
            pLine.setStrokeJoin(Paint.Join.ROUND);
            pFill.setStyle(Paint.Style.FILL);
            pGrid.setStyle(Paint.Style.STROKE);
            pGrid.setStrokeWidth(0.7f * d);
            pGrid.setColor(0xFF1F1F26);
        }

        public void setColor(int c) { this.lineColor = c; invalidate(); }

        public void push(float v) {
            values[head] = Math.max(0f, v);
            head = (head + 1) % values.length;
            if (count < values.length) count++;
            if (v > maxVal) maxVal = v * 1.15f;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float pad = 4f;
            cv.drawLine(0, h * 0.5f, w, h * 0.5f, pGrid);
            cv.drawLine(0, h - pad, w, h - pad, pGrid);
            if (count < 2) return;
            int n = count;
            int start = (head - count + values.length) % values.length;
            linePath.reset();
            fillPath.reset();
            for (int i = 0; i < n; i++) {
                float val = values[(start + i) % values.length];
                float x = (w * i) / Math.max(1, values.length - 1);
                float norm = Math.max(0f, Math.min(1f, val / maxVal));
                float y = (h - pad) - norm * (h - pad * 2f);
                if (i == 0) {
                    linePath.moveTo(x, y);
                    fillPath.moveTo(x, h - pad);
                    fillPath.lineTo(x, y);
                } else {
                    linePath.lineTo(x, y);
                    fillPath.lineTo(x, y);
                }
                if (i == n - 1) {
                    fillPath.lineTo(x, h - pad);
                    fillPath.close();
                }
            }
            pFill.setShader(new LinearGradient(0, 0, 0, h,
                    ThemeEngine.withAlpha(lineColor, 72), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            cv.drawPath(fillPath, pFill);
            pLine.setColor(lineColor);
            cv.drawPath(linePath, pLine);
        }
    }

    // Crisp pill progress meter (RAM / ZRAM / Battery)
    public static final class BarMeterView extends View {
        private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private float pct = 0f;
        private int fgColor = Ui.BLUE;

        public BarMeterView(Context c, int color) {
            super(c);
            this.fgColor = color;
            pBg.setColor(Ui.SURFACE_TOP);
        }

        public void setProgress(float frac, int color) {
            this.pct = Math.max(0f, Math.min(1f, frac));
            this.fgColor = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float r = h / 2f;
            rf.set(0, 0, w, h);
            cv.drawRoundRect(rf, r, r, pBg);
            if (pct > 0.01f) {
                pFg.setColor(fgColor);
                rf.set(0, 0, Math.max(h, w * pct), h);
                cv.drawRoundRect(rf, r, r, pFg);
            }
        }
    }

    public static final class RingGaugeView extends View {
        private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pArc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pSub = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private float pct = 0f;
        private String main = "--";
        private String sub = "RAM FREE";

        public RingGaugeView(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            pBg.setStyle(Paint.Style.STROKE);
            pBg.setStrokeWidth(7f * d);
            pBg.setColor(Ui.SURFACE_TOP);
            pBg.setStrokeCap(Paint.Cap.ROUND);
            pArc.setStyle(Paint.Style.STROKE);
            pArc.setStrokeWidth(7f * d);
            pArc.setStrokeCap(Paint.Cap.ROUND);
            pTxt.setColor(Ui.INK);
            pTxt.setTextSize(19f * d);
            pTxt.setTextAlign(Paint.Align.CENTER);
            pTxt.setTypeface(Ui.bold());
            pTxt.setFontFeatureSettings("tnum");
            pSub.setColor(Ui.INK_DIM);
            pSub.setTextSize(9.5f * d);
            pSub.setTextAlign(Paint.Align.CENTER);
            pSub.setTypeface(Ui.bold());
        }

        public void setData(float fraction, String mainText, String subText) {
            pct = Math.max(0f, Math.min(1f, fraction));
            main = mainText;
            sub = subText;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            float sz = Math.min(w, h) - 18f * d;
            float cx = w / 2f, cy = h / 2f;
            oval.set(cx - sz / 2f, cy - sz / 2f, cx + sz / 2f, cy + sz / 2f);
            cv.drawArc(oval, 135f, 270f, false, pBg);
            pArc.setColor(ThemeEngine.accent());
            cv.drawArc(oval, 135f, 270f * pct, false, pArc);
            Paint.FontMetrics fm = pTxt.getFontMetrics();
            float txtY = cy - (fm.ascent + fm.descent) / 2f - 4f * d;
            cv.drawText(main, cx, txtY, pTxt);
            cv.drawText(sub, cx, txtY + 17f * d, pSub);
        }
    }

    public static final class MiniRecentsCard extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final int mode;
        private boolean selected;

        public MiniRecentsCard(Context c, int mode, boolean selected) {
            super(c);
            this.mode = mode;
            this.selected = selected;
        }

        public void setSelectedStyle(boolean sel) { selected = sel; invalidate(); }

        @Override
        protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            int ac = ThemeEngine.accent();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF0A0A0D);
            rf.set(2 * d, 2 * d, w - 2 * d, h - 2 * d);
            cv.drawRoundRect(rf, 14 * d, 14 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth((selected ? 2f : 0.8f) * d);
            p.setColor(selected ? ac : Ui.OUTLINE_STRONG);
            cv.drawRoundRect(rf, 14 * d, 14 * d, p);
            p.setStyle(Paint.Style.FILL);
            float pad = 9 * d;
            if (mode == 0) {
                float cw = (w - pad * 2 - 5 * d) / 2f;
                float ch = (h - pad * 2 - 14 * d) / 2f;
                p.setColor(0xFF282830);
                rf.set(pad, pad + 6 * d, pad + cw, pad + 6 * d + ch);
                cv.drawRoundRect(rf, 5 * d, 5 * d, p);
                p.setColor(0xFF34343E);
                rf.set(pad + cw + 5 * d, pad + 6 * d, w - pad, pad + 6 * d + ch);
                cv.drawRoundRect(rf, 5 * d, 5 * d, p);
                p.setColor(0xFF23232A);
                rf.set(pad, pad + ch + 11 * d, pad + cw, h - pad - 4 * d);
                cv.drawRoundRect(rf, 5 * d, 5 * d, p);
                p.setColor(selected ? ac : 0xFF42424E);
                rf.set(pad + cw + 5 * d, pad + ch + 11 * d, w - pad, h - pad - 4 * d);
                cv.drawRoundRect(rf, 5 * d, 5 * d, p);
            } else if (mode == 1) {
                p.setColor(0xFF23232A);
                rf.set(3 * d, 20 * d, 13 * d, h - 20 * d);
                cv.drawRoundRect(rf, 4 * d, 4 * d, p);
                p.setColor(selected ? ac : 0xFF42424E);
                rf.set(17 * d, 15 * d, w - 17 * d, h - 15 * d);
                cv.drawRoundRect(rf, 7 * d, 7 * d, p);
                p.setColor(0xFF282830);
                rf.set(w - 13 * d, 20 * d, w - 3 * d, h - 20 * d);
                cv.drawRoundRect(rf, 4 * d, 4 * d, p);
            } else {
                p.setColor(0xFF212128);
                rf.set(11 * d, 24 * d, w - 21 * d, h - 22 * d);
                cv.drawRoundRect(rf, 7 * d, 7 * d, p);
                p.setColor(0xFF2E2E38);
                rf.set(16 * d, 19 * d, w - 16 * d, h - 19 * d);
                cv.drawRoundRect(rf, 7 * d, 7 * d, p);
                p.setColor(selected ? ac : 0xFF464652);
                rf.set(22 * d, 14 * d, w - 10 * d, h - 14 * d);
                cv.drawRoundRect(rf, 8 * d, 8 * d, p);
            }
            p.setColor(0x55FFFFFF);
            rf.set(w / 2f - 10 * d, h - 7 * d, w / 2f + 10 * d, h - 5 * d);
            cv.drawRoundRect(rf, 2 * d, 2 * d, p);
        }
    }

    public static final class MiniQsPreview extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private boolean smooth = true;
        private boolean island = true;
        private int accent = Ui.BLUE;
        private int blurPct = 65;

        public MiniQsPreview(Context c) { super(c); }

        public void update(boolean smoothCorner, boolean islandOn, int accentColor, int blur) {
            this.smooth = smoothCorner;
            this.island = islandOn;
            this.accent = accentColor;
            this.blurPct = blur;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            float r = smooth ? 16 * d : 5 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF141418);
            rf.set(0, 0, w, h);
            cv.drawRoundRect(rf, 18 * d, 18 * d, p);
            if (island) {
                p.setColor(0xFF000000);
                rf.set(w / 2f - 32 * d, 10 * d, w / 2f + 32 * d, 23 * d);
                cv.drawRoundRect(rf, 8 * d, 8 * d, p);
                p.setColor(accent);
                cv.drawCircle(w / 2f - 21 * d, 16.5f * d, 2.8f * d, p);
            }
            int tile = 0xFF22222A;
            float top = 32 * d;
            p.setColor(accent);
            rf.set(14 * d, top, w / 2f - 5 * d, top + 28 * d);
            cv.drawRoundRect(rf, r, r, p);
            p.setColor(tile);
            rf.set(w / 2f + 5 * d, top, w - 14 * d, top + 28 * d);
            cv.drawRoundRect(rf, r, r, p);
            float row2 = top + 36 * d;
            p.setColor(tile);
            rf.set(14 * d, row2, w * 0.56f, row2 + 44 * d);
            cv.drawRoundRect(rf, r, r, p);
            float sl1 = w * 0.62f;
            float slW = (w - 14 * d - sl1 - 8 * d) / 2f;
            p.setColor(tile);
            rf.set(sl1, row2, sl1 + slW, row2 + 44 * d);
            cv.drawRoundRect(rf, r * 0.65f, r * 0.65f, p);
            p.setColor(0xFFE4E4EA);
            rf.set(sl1, row2 + 22 * d, sl1 + slW, row2 + 44 * d);
            cv.drawRoundRect(rf, r * 0.65f, r * 0.65f, p);
            float sl2 = sl1 + slW + 8 * d;
            p.setColor(tile);
            rf.set(sl2, row2, sl2 + slW, row2 + 44 * d);
            cv.drawRoundRect(rf, r * 0.65f, r * 0.65f, p);
            p.setColor(0xFFE4E4EA);
            rf.set(sl2, row2 + 14 * d, sl2 + slW, row2 + 44 * d);
            cv.drawRoundRect(rf, r * 0.65f, r * 0.65f, p);
            p.setColor(Ui.INK_SUB);
            p.setTextSize(10.5f * d);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Ui.regular());
            cv.drawText((smooth ? "SmoothCorner" : "Sharp") + " \u00B7 " + (island ? "Island ON" : "Island OFF") + " \u00B7 Glass " + blurPct + "%", w / 2f, h - 10 * d, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
    }

    public static final class StatusBarPreview extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private String summary = "Stock icons";

        public StatusBarPreview(Context c) { super(c); }
        public void setSummary(String s) { summary = s; invalidate(); }

        @Override
        protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            p.setColor(0xFF0A0A0D);
            rf.set(0, 0, w, h);
            cv.drawRoundRect(rf, 14 * d, 14 * d, p);
            float cy = 19.5f * d;
            p.setColor(Ui.INK);
            p.setTextSize(12.5f * d);
            p.setTypeface(Ui.bold());
            Paint.FontMetrics fm = p.getFontMetrics();
            cv.drawText("10:24", 14 * d, cy - (fm.ascent + fm.descent) / 2f, p);
            float sx = w - 82 * d;
            for (int i = 0; i < 4; i++) {
                float bh = (4.5f + i * 2.2f) * d;
                rf.set(sx + i * 4.5f * d, cy + 5.5f * d - bh, sx + i * 4.5f * d + 2.8f * d, cy + 5.5f * d);
                cv.drawRoundRect(rf, 1 * d, 1 * d, p);
            }
            cv.drawCircle(w - 52 * d, cy + 3.5f * d, 2f * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            rf.set(w - 58 * d, cy - 3.5f * d, w - 46 * d, cy + 8.5f * d);
            cv.drawArc(rf, 225, 90, false, p);
            rf.set(w - 61 * d, cy - 6.5f * d, w - 43 * d, cy + 11.5f * d);
            cv.drawArc(rf, 225, 90, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.GREEN);
            rf.set(w - 38 * d, cy - 5.2f * d, w - 14 * d, cy + 5.2f * d);
            cv.drawRoundRect(rf, 3.6f * d, 3.6f * d, p);
            p.setColor(Ui.INK_DIM);
            p.setTextSize(10.8f * d);
            p.setTypeface(Ui.regular());
            cv.drawText(summary, 14 * d, h - 10 * d, p);
        }
    }
}
