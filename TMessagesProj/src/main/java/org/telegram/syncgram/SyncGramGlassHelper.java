package org.telegram.syncgram;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public final class SyncGramGlassHelper {

    private static final Paint glassFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint glassHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint glassBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint pillRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF sharedPillRect = new RectF();
    private static final RectF sharedRimRect = new RectF();

    static {
        pillRimPaint.setStyle(Paint.Style.STROKE);
    }

    private SyncGramGlassHelper() {
    }

    public static int applyGlassAlpha(int solidColor) {
        if (!SyncGramConfig.isLiquidGlassActionBarEnabled()) {
            return solidColor;
        }
        int origAlpha = Color.alpha(solidColor);
        if (origAlpha == 0) {
            return solidColor;
        }
        int intensity = Math.max(20, Math.min(95, SyncGramConfig.liquidGlassIntensity));
        double lum = ColorUtils.calculateLuminance(solidColor);
        int minAlpha = lum > 0.5 ? 226 : 206;
        int maxAlpha = lum > 0.5 ? 248 : 242;
        int alpha = maxAlpha - (int) ((maxAlpha - minAlpha) * (intensity / 100f));
        return ColorUtils.setAlphaComponent(solidColor, Math.min(origAlpha, alpha));
    }

    /**
     * Draws Liquid Glass strictly inside a floating rounded pill (such as ChatInputViewsContainer
     * and ActionBar glassMode islands) with zero rectangular overflow outside rounded corners.
     */
    public static void drawLiquidGlassPill(Canvas canvas, Rect bounds, float radiusPx, float alphaMultiplier) {
        if (!SyncGramConfig.isLiquidGlassEnabled() || bounds == null || bounds.isEmpty() || alphaMultiplier <= 0.01f) {
            return;
        }
        final int w = bounds.width();
        final int h = bounds.height();
        if (w <= 2 || h <= 2) {
            return;
        }

        final boolean dark = Theme.isCurrentThemeDark();
        final float factor = Math.max(0.2f, Math.min(1f, SyncGramConfig.liquidGlassIntensity / 100f))
                * Math.max(0f, Math.min(1f, alphaMultiplier));
        final float r = Math.max(0f, Math.min(radiusPx, Math.min(w, h) / 2f));

        sharedPillRect.set(bounds);

        // Soft diagonal frosted glass sheen clipped cleanly inside the rounded capsule
        int topSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 28 : 54) * factor));
        int midSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 7 : 16) * factor));
        int bottomTint = ColorUtils.setAlphaComponent(dark ? 0xFF7CE8FF : 0xFF63A4FF, (int) ((dark ? 22 : 16) * factor));

        glassFillPaint.setShader(new LinearGradient(
                bounds.left, bounds.top,
                bounds.left + w * 0.3f, bounds.bottom,
                new int[]{topSheen, midSheen, bottomTint},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(sharedPillRect, r, r, glassFillPaint);
        glassFillPaint.setShader(null);

        // Crisp 0.85dp specular glass rim around the capsule
        float stroke = Math.max(1f, AndroidUtilities.dpf2(0.85f));
        float half = stroke * 0.5f;
        sharedRimRect.set(
                sharedPillRect.left + half,
                sharedPillRect.top + half,
                sharedPillRect.right - half,
                sharedPillRect.bottom - half
        );
        float rimRadius = Math.max(0f, r - half);
        int rimTop = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 90 : 145) * factor));
        int rimMid = ColorUtils.setAlphaComponent(dark ? 0xFFB8F2FF : Color.WHITE, (int) ((dark ? 28 : 48) * factor));
        int rimBottom = ColorUtils.setAlphaComponent(dark ? 0xFF72EFDD : 0xFF5FA8FF, (int) ((dark ? 54 : 38) * factor));

        pillRimPaint.setStrokeWidth(stroke);
        pillRimPaint.setShader(new LinearGradient(
                sharedRimRect.left, sharedRimRect.top,
                sharedRimRect.left + w * 0.2f, sharedRimRect.bottom,
                new int[]{rimTop, rimMid, rimBottom},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(sharedRimRect, rimRadius, rimRadius, pillRimPaint);
        pillRimPaint.setShader(null);
    }

    /**
     * Rectangular Liquid Glass sheen for full-width banners and legacy solid bars only.
     */
    public static void drawLiquidGlassOverlay(Canvas canvas, int width, int height, boolean drawTopBorder, boolean drawBottomBorder) {
        if (!SyncGramConfig.isLiquidGlassEnabled() || width <= 0 || height <= 0) {
            return;
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final float factor = Math.max(0.2f, Math.min(1f, SyncGramConfig.liquidGlassIntensity / 100f));

        int topSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 22 : 42) * factor));
        int midSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 6 : 12) * factor));
        int bottomTint = ColorUtils.setAlphaComponent(dark ? 0xFF7CE8FF : 0xFF5FA8FF, (int) ((dark ? 16 : 12) * factor));

        LinearGradient gradient = new LinearGradient(
                0, 0, width * 0.25f, height,
                new int[]{topSheen, midSheen, bottomTint},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        );
        glassFillPaint.setShader(gradient);
        canvas.drawRect(0, 0, width, height, glassFillPaint);
        glassFillPaint.setShader(null);

        float stroke = Math.max(1f, AndroidUtilities.dpf2(0.7f));
        if (drawTopBorder) {
            glassHighlightPaint.setColor(ColorUtils.setAlphaComponent(dark ? Color.WHITE : 0xFF000000, (int) ((dark ? 44 : 24) * factor)));
            canvas.drawRect(0, 0, width, stroke, glassHighlightPaint);
        }
        if (drawBottomBorder) {
            glassBorderPaint.setColor(ColorUtils.setAlphaComponent(dark ? Color.WHITE : Color.BLACK, (int) ((dark ? 32 : 20) * factor)));
            canvas.drawRect(0, height - stroke, width, height, glassBorderPaint);
        }
    }

    public static void applyBackdropBlur(View backdropView, float radiusDp) {
        if (backdropView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (SyncGramConfig.isLiquidGlassEnabled()) {
                float r = AndroidUtilities.dpf2(radiusDp) * (0.4f + SyncGramConfig.liquidGlassIntensity / 120f);
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
            } else {
                backdropView.setRenderEffect(null);
            }
        }
    }
}
