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
     * Converts a solid surface color into a translucent Liquid Glass base color.
     */
    public static int applyGlassAlpha(int solidColor) {
        if (!SyncGramConfig.isLiquidGlassEnabled()) {
            return solidColor;
        }
        if (Color.alpha(solidColor) == 0) {
            return solidColor;
        }
        int intensity = Math.max(20, Math.min(95, SyncGramConfig.liquidGlassIntensity));
        // Higher intensity -> more frosted translucency (alpha ~ 155..215)
        int alpha = 235 - (int) (intensity * 0.85f);
        return ColorUtils.setAlphaComponent(solidColor, Math.max(130, Math.min(230, alpha)));
    }

    /**
     * Draws Liquid Glass refraction sheen and subtle specular edge lines on top of a bar or panel.
     */
    public static void drawLiquidGlassOverlay(Canvas canvas, int width, int height, boolean drawTopBorder, boolean drawBottomBorder) {
        if (!SyncGramConfig.isLiquidGlassEnabled() || width <= 0 || height <= 0) {
            return;
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final float factor = SyncGramConfig.liquidGlassIntensity / 100f;

        // Top luminous sheen gradient (frosted glass reflection)
        int topSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 36 : 72) * factor));
        int midSheen = ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 10 : 24) * factor));
        int bottomTint = ColorUtils.setAlphaComponent(dark ? 0xFF7CE8FF : 0xFF3A86FF, (int) ((dark ? 18 : 14) * factor));

        LinearGradient gradient = new LinearGradient(
                0, 0, width * 0.35f, height,
                new int[]{topSheen, midSheen, bottomTint},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        );
        glassFillPaint.setShader(gradient);
        canvas.drawRect(0, 0, width, height, glassFillPaint);
        glassFillPaint.setShader(null);

        float stroke = Math.max(1f, AndroidUtilities.dpf2(0.8f));
        if (drawTopBorder) {
            glassHighlightPaint.setColor(ColorUtils.setAlphaComponent(Color.WHITE, (int) ((dark ? 68 : 130) * factor)));
            canvas.drawRect(0, 0, width, stroke, glassHighlightPaint);
        }
        if (drawBottomBorder) {
            glassBorderPaint.setColor(ColorUtils.setAlphaComponent(dark ? Color.WHITE : Color.BLACK, (int) ((dark ? 36 : 26) * factor)));
            canvas.drawRect(0, height - stroke, width, height, glassBorderPaint);
        }
    }

    /**
     * Applies Android 12+ RenderEffect blur to a dedicated backdrop view (not text foregrounds).
     */
    public static void applyBackdropBlur(View backdropView, float radiusDp) {
        if (backdropView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (SyncGramConfig.isLiquidGlassEnabled()) {
                float r = AndroidUtilities.dpf2(radiusDp) * (0.5f + SyncGramConfig.liquidGlassIntensity / 100f);
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
            } else {
                backdropView.setRenderEffect(null);
            }
        }
    }
}
