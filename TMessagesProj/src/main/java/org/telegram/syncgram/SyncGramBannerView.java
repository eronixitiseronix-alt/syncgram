package org.telegram.syncgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

public class SyncGramBannerView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassCardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();

    private String bannerTitle = "SyncGram";
    private String bannerSubtitle = "Ghost Mode • Anti-Delete • Liquid Glass";

    public SyncGramBannerView(Context context) {
        super(context);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1f));
        borderPaint.setColor(0x55FFFFFF);

        glassCardPaint.setColor(0x28FFFFFF);

        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(AndroidUtilities.dp(20));
        titlePaint.setTypeface(AndroidUtilities.bold());

        subtitlePaint.setColor(0xD8FFFFFF);
        subtitlePaint.setTextSize(AndroidUtilities.dp(12));
    }

    public void setBannerText(String title, String subtitle) {
        this.bannerTitle = title;
        this.bannerSubtitle = subtitle;
        invalidate();
    }

    public static int[] getBannerColors(int style) {
        switch (style) {
            case SyncGramConfig.BANNER_STYLE_OCEAN:
                return new int[]{0xFF0A2540, 0xFF0077B6, 0xFF00B4D8};
            case SyncGramConfig.BANNER_STYLE_SUNSET:
                return new int[]{0xFF2B1055, 0xFFB5179E, 0xFFF72585};
            case SyncGramConfig.BANNER_STYLE_MIDNIGHT:
                return new int[]{0xFF0B0E14, 0xFF1B2332, 0xFF2C3E50};
            case SyncGramConfig.BANNER_STYLE_AURORA:
            default:
                return new int[]{0xFF10002B, 0xFF3C096C, 0xFF00BBF9};
        }
    }

    public static void drawBannerBackground(Canvas canvas, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int[] colors = getBannerColors(SyncGramConfig.customBannerStyle);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, width, height, colors, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, p);

        // Soft glowing orbs for depth
        Paint orb = new Paint(Paint.ANTI_ALIAS_FLAG);
        orb.setShader(new RadialGradient(width * 0.82f, height * 0.25f, Math.max(width, height) * 0.45f,
                0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, orb);

        orb.setShader(new RadialGradient(width * 0.18f, height * 0.85f, Math.max(width, height) * 0.4f,
                0x4400F5D4, 0x0000F5D4, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, orb);

        if (SyncGramConfig.isLiquidGlassEnabled()) {
            SyncGramGlassHelper.drawLiquidGlassOverlay(canvas, width, height, false, true);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(116), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getMeasuredWidth();
        int h = getMeasuredHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        drawBannerBackground(canvas, w, h);

        int pad = AndroidUtilities.dp(14);
        cardRect.set(pad, pad, w - pad, h - pad);
        float radius = AndroidUtilities.dp(18);
        canvas.drawRoundRect(cardRect, radius, radius, glassCardPaint);
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint);

        float textX = pad + AndroidUtilities.dp(16);
        canvas.drawText(bannerTitle, textX, pad + AndroidUtilities.dp(38), titlePaint);
        canvas.drawText(bannerSubtitle, textX, pad + AndroidUtilities.dp(62), subtitlePaint);
    }
}
