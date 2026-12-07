package org.telegram.syncgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class SyncGramBannerView extends View {

    private static final Paint sharedBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sharedOrbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sharedLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sharedScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sharedBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Path sharedWavePath = new Path();
    private static final Rect sharedSrcRect = new Rect();
    private static final RectF sharedDstRect = new RectF();

    private static Bitmap cachedCustomBitmap;
    private static String cachedCustomPath = "";

    private final Paint glassCardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();

    private String bannerTitle = "SyncGram v2.0";
    private String bannerSubtitle = "Ghost Mode • Anti-Delete • Liquid Glass • 64 Аккаунта";

    public SyncGramBannerView(Context context) {
        super(context);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1f));
        borderPaint.setColor(0x66FFFFFF);

        glassCardPaint.setColor(0x33000000);

        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(AndroidUtilities.dp(20));
        titlePaint.setTypeface(AndroidUtilities.bold());
        titlePaint.setShadowLayer(AndroidUtilities.dpf2(4f), 0, AndroidUtilities.dpf2(1f), 0x80000000);

        subtitlePaint.setColor(0xEEFFFFFF);
        subtitlePaint.setTextSize(AndroidUtilities.dp(12));
        subtitlePaint.setShadowLayer(AndroidUtilities.dpf2(3f), 0, AndroidUtilities.dpf2(1f), 0x80000000);

        badgePaint.setColor(0xCCFFFFFF);
        badgePaint.setTextSize(AndroidUtilities.dp(11));
    }

    public void setBannerText(String title, String subtitle) {
        this.bannerTitle = title;
        this.bannerSubtitle = subtitle;
        invalidate();
    }

    public static void invalidateCustomBannerCache() {
        cachedCustomBitmap = null;
        cachedCustomPath = "";
    }

    public static String copyBannerImageFromUri(Context context, Uri uri) {
        if (context == null || uri == null) {
            return null;
        }
        try {
            File outFile = new File(context.getFilesDir(), "syncgram_custom_banner.jpg");
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(outFile)) {
                if (in == null) {
                    return null;
                }
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                }
            }
            invalidateCustomBannerCache();
            return outFile.getAbsolutePath();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static Bitmap getCustomBannerBitmap() {
        String path = SyncGramConfig.customBannerImagePath;
        if (path == null || path.isEmpty()) {
            return null;
        }
        if (cachedCustomBitmap != null && !cachedCustomBitmap.isRecycled() && path.equals(cachedCustomPath)) {
            return cachedCustomBitmap;
        }
        try {
            File f = new File(path);
            if (!f.exists()) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            int sample = 1;
            while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) {
                sample *= 2;
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            cachedCustomBitmap = BitmapFactory.decodeFile(path, opts);
            cachedCustomPath = path;
            return cachedCustomBitmap;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /**
     * Draws an animated (60 FPS) or custom-photo SyncGram banner with a dark contrast scrim
     * so header text ("Настройки", profile name, status, icons) is always 100% legible.
     */
    public static void drawBannerBackground(Canvas canvas, int width, int height, View hostView) {
        if (width <= 0 || height <= 0) {
            return;
        }
        SyncGramConfig.ensureLoaded();
        final int style = SyncGramConfig.customBannerStyle;
        final boolean animated = SyncGramConfig.isCustomBannerAnimated();
        final float t = animated ? (SystemClock.uptimeMillis() % 60000L) / 1000f : 2.5f;

        if (style == SyncGramConfig.BANNER_STYLE_CUSTOM_IMAGE) {
            Bitmap bmp = getCustomBannerBitmap();
            if (bmp != null && !bmp.isRecycled()) {
                drawCenterCrop(canvas, bmp, width, height);
                drawContrastScrim(canvas, width, height, 0x80000000, 0x33000000, 0x8C000000);
                if (SyncGramConfig.isLiquidGlassEnabled()) {
                    SyncGramGlassHelper.drawLiquidGlassOverlay(canvas, width, height, false, true);
                }
                return;
            }
        }

        switch (style) {
            case SyncGramConfig.BANNER_STYLE_OCEAN:
                drawOceanGlass(canvas, width, height, t);
                break;
            case SyncGramConfig.BANNER_STYLE_SUNSET:
                drawSunsetPulse(canvas, width, height, t);
                break;
            case SyncGramConfig.BANNER_STYLE_CYBER:
                drawCyberMatrix(canvas, width, height, t);
                break;
            case SyncGramConfig.BANNER_STYLE_PLASMA:
                drawLiquidPlasma(canvas, width, height, t);
                break;
            case SyncGramConfig.BANNER_STYLE_MIDNIGHT:
                drawMidnightCarbon(canvas, width, height, t);
                break;
            case SyncGramConfig.BANNER_STYLE_AURORA:
            default:
                drawAuroraNeon(canvas, width, height, t);
                break;
        }

        // Subtle readability scrim so white titles/icons are ALWAYS crystal clear
        drawContrastScrim(canvas, width, height, 0x55000000, 0x18000000, 0x66000000);

        if (SyncGramConfig.isLiquidGlassEnabled()) {
            SyncGramGlassHelper.drawLiquidGlassOverlay(canvas, width, height, false, true);
        }

        if (animated && hostView != null) {
            hostView.postInvalidateOnAnimation();
        }
    }

    public static void drawBannerBackground(Canvas canvas, int width, int height) {
        drawBannerBackground(canvas, width, height, null);
    }

    private static void drawCenterCrop(Canvas canvas, Bitmap bmp, int w, int h) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        float scale = Math.max((float) w / bw, (float) h / bh);
        int srcW = (int) (w / scale);
        int srcH = (int) (h / scale);
        int left = Math.max(0, (bw - srcW) / 2);
        int top = Math.max(0, (bh - srcH) / 2);
        sharedSrcRect.set(left, top, Math.min(bw, left + srcW), Math.min(bh, top + srcH));
        sharedDstRect.set(0, 0, w, h);
        canvas.drawBitmap(bmp, sharedSrcRect, sharedDstRect, sharedBitmapPaint);
    }

    private static void drawContrastScrim(Canvas canvas, int w, int h, int topColor, int midColor, int bottomColor) {
        sharedScrimPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{topColor, midColor, bottomColor},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedScrimPaint);
        sharedScrimPaint.setShader(null);
    }

    private static void drawAuroraNeon(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{0xFF0B0524, 0xFF280B5C, 0xFF093A6E},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        float cx1 = w * (0.25f + 0.22f * (float) Math.sin(t * 0.7f));
        float cy1 = h * (0.35f + 0.20f * (float) Math.cos(t * 0.55f));
        sharedOrbPaint.setShader(new RadialGradient(cx1, cy1, Math.max(w, h) * 0.55f,
                0x8800F5D4, 0x0000F5D4, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, sharedOrbPaint);

        float cx2 = w * (0.78f + 0.18f * (float) Math.cos(t * 0.6f));
        float cy2 = h * (0.65f + 0.22f * (float) Math.sin(t * 0.8f));
        sharedOrbPaint.setShader(new RadialGradient(cx2, cy2, Math.max(w, h) * 0.5f,
                0x889B5DE5, 0x009B5DE5, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, sharedOrbPaint);

        sharedOrbPaint.setShader(null);
        sharedBgPaint.setShader(null);
    }

    private static void drawOceanGlass(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{0xFF041C32, 0xFF04293A, 0xFF006494},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        for (int layer = 0; layer < 2; layer++) {
            sharedWavePath.reset();
            float baseY = h * (0.58f + layer * 0.16f);
            float amp = h * (0.09f + layer * 0.04f);
            sharedWavePath.moveTo(0, h);
            sharedWavePath.lineTo(0, baseY);
            int steps = 16;
            for (int i = 0; i <= steps; i++) {
                float x = (float) w * i / steps;
                float phase = t * (1.2f - layer * 0.35f) + i * 0.55f + layer * 1.4f;
                float y = baseY + (float) Math.sin(phase) * amp;
                sharedWavePath.lineTo(x, y);
            }
            sharedWavePath.lineTo(w, h);
            sharedWavePath.close();
            sharedOrbPaint.setShader(null);
            sharedOrbPaint.setColor(layer == 0 ? 0x3300E5FF : 0x2848CAE4);
            canvas.drawPath(sharedWavePath, sharedOrbPaint);
        }
        sharedBgPaint.setShader(null);
    }

    private static void drawSunsetPulse(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{0xFF1F0B3B, 0xFF7A156B, 0xFFD93860},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        float pulse = 0.42f + 0.12f * (float) Math.sin(t * 1.1f);
        sharedOrbPaint.setShader(new RadialGradient(
                w * (0.72f + 0.08f * (float) Math.cos(t * 0.5f)),
                h * 0.32f,
                Math.max(w, h) * pulse,
                0x88FF9E00, 0x00FF9E00, Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedOrbPaint);

        sharedOrbPaint.setShader(new RadialGradient(
                w * 0.22f,
                h * (0.78f + 0.08f * (float) Math.sin(t * 0.7f)),
                Math.max(w, h) * 0.45f,
                0x66F72585, 0x00F72585, Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedOrbPaint);
        sharedOrbPaint.setShader(null);
        sharedBgPaint.setShader(null);
    }

    private static void drawCyberMatrix(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFF070B19, 0xFF101935, 0xFF1D1148},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        // Subtle animated neon grid lines
        sharedLinePaint.setColor(0x2600F5D4);
        sharedLinePaint.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
        float spacing = AndroidUtilities.dp(26);
        float offsetY = (t * AndroidUtilities.dp(14)) % spacing;
        for (float y = offsetY; y < h; y += spacing) {
            canvas.drawLine(0, y, w, y, sharedLinePaint);
        }
        for (float x = 0; x < w; x += spacing) {
            canvas.drawLine(x, 0, x, h, sharedLinePaint);
        }

        // Glowing drifting particles
        sharedOrbPaint.setShader(null);
        for (int i = 0; i < 8; i++) {
            float px = ((i * 137.5f) % 100f) / 100f * w;
            float py = h - ((t * (18 + i * 5) + i * 41) % (h + 20));
            sharedOrbPaint.setColor(i % 2 == 0 ? 0x6600F5D4 : 0x66B5179E);
            canvas.drawCircle(px, py, AndroidUtilities.dp(2 + (i % 3)), sharedOrbPaint);
        }
        sharedBgPaint.setShader(null);
    }

    private static void drawLiquidPlasma(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setColor(0xFF0E1324);
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        int[] orbColors = {0x994CC9F0, 0x997209B7, 0x88F72585, 0x883A86FF};
        for (int i = 0; i < orbColors.length; i++) {
            float angle = t * (0.55f + i * 0.14f) + i * 1.57f;
            float cx = w * (0.5f + 0.34f * (float) Math.cos(angle));
            float cy = h * (0.5f + 0.30f * (float) Math.sin(angle * 1.25f));
            float r = Math.max(w, h) * (0.42f + 0.08f * (float) Math.sin(t + i));
            sharedOrbPaint.setShader(new RadialGradient(cx, cy, r, orbColors[i], 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, sharedOrbPaint);
        }
        sharedOrbPaint.setShader(null);
    }

    private static void drawMidnightCarbon(Canvas canvas, int w, int h, float t) {
        sharedBgPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{0xFF090C12, 0xFF151C28, 0xFF1F2A3C},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, w, h, sharedBgPaint);

        // Smooth moving metallic glass sheen
        float sweepX = w * ((float) Math.sin(t * 0.55f) * 0.45f + 0.5f);
        sharedOrbPaint.setShader(new RadialGradient(sweepX, h * 0.35f, Math.max(w, h) * 0.55f,
                0x36FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, sharedOrbPaint);
        sharedOrbPaint.setShader(null);
        sharedBgPaint.setShader(null);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(128), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getMeasuredWidth();
        int h = getMeasuredHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        drawBannerBackground(canvas, w, h, this);

        int pad = AndroidUtilities.dp(14);
        cardRect.set(pad, pad, w - pad, h - pad);
        float radius = AndroidUtilities.dp(18);
        canvas.drawRoundRect(cardRect, radius, radius, glassCardPaint);
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint);

        float textX = pad + AndroidUtilities.dp(16);
        canvas.drawText(bannerTitle, textX, pad + AndroidUtilities.dp(34), titlePaint);
        canvas.drawText(bannerSubtitle, textX, pad + AndroidUtilities.dp(56), subtitlePaint);
        String styleLabel = "Баннер: " + SyncGramConfig.getBannerStyleName(SyncGramConfig.customBannerStyle)
                + (SyncGramConfig.customBannerAnimated ? " • Live 60fps" : " • Static");
        canvas.drawText(styleLabel, textX, pad + AndroidUtilities.dp(78), badgePaint);
    }
}
