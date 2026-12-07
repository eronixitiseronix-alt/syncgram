package org.telegram.syncgram;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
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

    private SyncGramGlassHelper() {
    }

    /**
     * Applies balanced Liquid Glass translucency while preserving 100% text contrast
     * on both light and dark themes (no washed-out titles or status bar seams).
     */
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
        // Keep light bars slightly more opaque so dark text stays razor-sharp
        int minAlpha = lum > 0.5 ? 218 : 196;
        int maxAlpha = lum > 0.5 ? 245 : 238;
        int alpha = maxAlpha - (int) ((maxAlpha - minAlpha) * (intensity / 100f));
        return ColorUtils.setAlphaComponent(solidColor, Math.min(origAlpha, alpha));
    }

    /**
     * Draws a seamless Liquid Glass frosted sheen and crisp 0.7dp specular edge.
     * Always call BEFORE super.dispatchDraw() so text and icons render cleanly on top.
     */
    public static void drawLiquidGlassOverlay(Canvas canvas, int width, int height, boolean drawTopBorder, boolean drawBottomBorder) {
        if (!SyncGramConfig.isLiquidGlassEnabled() || width <= 0 || height <= 0) {
            return;
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final float factor = Math.max(0.2f, Math.min(1f, SyncGramConfig.liquidGlassIntensity / 100f));

        // Subtle glass refraction sheen (never obscures foreground text)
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
