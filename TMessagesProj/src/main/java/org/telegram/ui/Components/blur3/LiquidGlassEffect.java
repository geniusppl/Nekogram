package org.telegram.ui.Components.blur3;

import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

import java.util.Arrays;

@RequiresApi(api = 33)
public class LiquidGlassEffect {

    private final RenderNode node;
    // the arrow costs the shader a lot: a shape without it keeps the plain one
    private final RuntimeShader plainShader;
    private RuntimeShader arrowShader;
    private RuntimeShader shader;
    private RenderEffect effect;

    private final boolean neko;
    /** Glass style "Liquid Glass UI": res/raw/neko_lgui_glass.agsl (its input is "uBack"). */
    private final boolean lgui;
    private final tw.nekomimi.nekogram.glass.LguiGlass.Lens lguiLens;

    /** The effects by the phase of the node on the grid of the downsample, they keep the uniforms they were made with. */
    private RenderEffect[] effectPool;
    private float[] effectPoolCenterX;
    private float[] effectPoolCenterY;

    public LiquidGlassEffect(RenderNode node) {
        this.node = node;
        // Nekogram: the Liquid Glass master switch swaps in the KunBox-like optics shader
        neko = tw.nekomimi.nekogram.glass.NekoGlass.isActive();
        final RuntimeShader lguiShader = neko && tw.nekomimi.nekogram.glass.NekoGlass.isLguiStyle() ? tw.nekomimi.nekogram.glass.LguiGlass.create() : null;
        lgui = lguiShader != null;
        lguiLens = lgui ? new tw.nekomimi.nekogram.glass.LguiGlass.Lens() : null;
        if (lgui) {
            shader = plainShader = lguiShader;
        } else if (neko) {
            shader = plainShader = tw.nekomimi.nekogram.glass.NekoGlass.createShader();
        } else {
            final String code = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
            shader = plainShader = new RuntimeShader(code);
        }
        node.setRenderEffect(effect = RenderEffect.createRuntimeShaderEffect(shader, inputName()));
    }

    private String inputName() {
        return lgui ? "uBack" : "img";
    }

    private int downsample;
    private float width, height;
    private float radiusLeftTop;
    private float radiusRightTop;
    private float radiusRightBottom;
    private float radiusLeftBottom;
    private float thickness;
    private float intensity;
    private float index;
    private int foregroundColor;

    private float arrowHeight, arrowTipRadius, arrowFilletRadius, arrowStripe;
    private float arrowAxisX, arrowAxisY, arrowDirX, arrowDirY;
    private boolean arrowChanged;

    /**
     * An arrow on a side of the shape (a hint), see {@link org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable#setArrow}.
     * In the pixels of the screen: the point of the edge on the arrow's axis from the shape's center, the direction out of
     * it, the half width of the stripe of the edge the arrow changes.
     */
    public void setArrow(float axisX, float axisY, float dirX, float dirY, float height, float tipRadius, float filletRadius, float stripe) {
        if (arrowAxisX != axisX || arrowAxisY != axisY || arrowDirX != dirX || arrowDirY != dirY
                || arrowHeight != height || arrowTipRadius != tipRadius || arrowFilletRadius != filletRadius || arrowStripe != stripe) {
            arrowAxisX = axisX;
            arrowAxisY = axisY;
            arrowDirX = dirX;
            arrowDirY = dirY;
            arrowHeight = height;
            arrowTipRadius = tipRadius;
            arrowFilletRadius = filletRadius;
            arrowStripe = stripe;
            arrowChanged = true;
        }
    }

    public void clearArrow() {
        setArrow(0, 0, 0, 0, 0, 0, 0, 0);
    }

    /**
     * Sizes are of the shape on the screen, its rect {@code bodyX, bodyY} from the shape's origin (the arrow is out of it).
     * The node may be downsampled: {@code downsample} pixels of the screen in a pixel of it, its origin {@code nodeOffset}
     * away from the shape's. The shader works in the pixels of the node.
     */
    public void update(
        float width, float height,
        float bodyX, float bodyY,
        float radiusLeftTop, float radiusRightTop, float radiusRightBottom, float radiusLeftBottom,

        float thickness,
        float intensity,
        float index,
        int foregroundColor,

        float nodeOffsetX, float nodeOffsetY,
        int downsample
    ) {
        if (radiusLeftTop + radiusLeftBottom > height) {
            float a = radiusLeftTop / (radiusLeftTop + radiusLeftBottom);
            radiusLeftTop = height * a;
            radiusLeftBottom = height * (1.0f - a);
        }
        if (radiusRightTop + radiusRightBottom > height) {
            float a = radiusRightTop / (radiusRightTop + radiusRightBottom);
            radiusRightTop = height * a;
            radiusRightBottom = height * (1.0f - a);
        }

        if (
            this.downsample != downsample ||
            Math.abs(this.width - width) > 0.1f ||
            Math.abs(this.height - height) > 0.1f ||
            Math.abs(this.radiusLeftTop - radiusLeftTop) > 0.1f ||
            Math.abs(this.radiusRightTop - radiusRightTop) > 0.1f ||
            Math.abs(this.radiusRightBottom - radiusRightBottom) > 0.1f ||
            Math.abs(this.radiusLeftBottom - radiusLeftBottom) > 0.1f ||
            Math.abs(this.thickness - thickness) > 0.1f ||
            Math.abs(this.intensity - intensity) > 0.1f ||
            Math.abs(this.index - index) > 0.1f ||
            this.foregroundColor != foregroundColor ||
            arrowChanged
        ) {
            arrowChanged = false;
            if (lgui) {
                updateLgui(width, height, radiusLeftTop, radiusRightTop, radiusRightBottom, radiusLeftBottom, foregroundColor, downsample);
                this.foregroundColor = foregroundColor;
                this.downsample = downsample;
                this.width = width;
                this.height = height;
                this.radiusRightBottom = radiusRightBottom;
                this.radiusRightTop = radiusRightTop;
                this.radiusLeftBottom = radiusLeftBottom;
                this.radiusLeftTop = radiusLeftTop;
                this.thickness = thickness;
                this.intensity = intensity;
                this.index = index;
            }
            // Nekogram glass shader has no arrow: keep its plain lens
            if (lgui) {
                // (set above)
            } else if (arrowHeight > 0 && !neko) {
                if (arrowShader == null) {
                    arrowShader = new RuntimeShader(AndroidUtilities.readRes(R.raw.liquid_glass_arrow_shader));
                }
                shader = arrowShader;
            } else {
                shader = plainShader;
            }
            if (!lgui) {
            this.foregroundColor = foregroundColor;

            final float a = Color.alpha(foregroundColor) / 255f;
            final float r = Color.red(foregroundColor) / 255f * a;
            final float g = Color.green(foregroundColor) / 255f * a;
            final float b = Color.blue(foregroundColor) / 255f * a;
            final float scale = 1f / downsample;

            this.downsample = downsample;
            this.width = width;
            this.height = height;
            this.radiusRightBottom = radiusRightBottom;
            this.radiusRightTop = radiusRightTop;
            this.radiusLeftBottom = radiusLeftBottom;
            this.radiusLeftTop = radiusLeftTop;
            this.thickness = thickness;

            shader.setFloatUniform("size", width / 2 * scale, height / 2 * scale);
            shader.setFloatUniform("radius", radiusRightBottom * scale, radiusRightTop * scale, radiusLeftBottom * scale, radiusLeftTop * scale);
            shader.setFloatUniform("thickness", thickness * scale);
            shader.setFloatUniform("refract_intensity", this.intensity = intensity);
            shader.setFloatUniform("refract_index", this.index = index);
            shader.setFloatUniform("foreground_color_premultiplied", r, g, b, a);
            if (neko) {
                tw.nekomimi.nekogram.glass.NekoGlass.setOpticsUniforms(shader, width, height, false,
                    tw.nekomimi.nekogram.glass.NekoGlass.isDark(foregroundColor | 0xFF000000), scale);
            }
            if (shader == arrowShader) {
                shader.setFloatUniform("arrow", arrowHeight * scale, arrowTipRadius * scale, arrowFilletRadius * scale, arrowStripe * scale);
                shader.setFloatUniform("arrow_axis", arrowAxisX * scale, arrowAxisY * scale, arrowDirX, arrowDirY);
            }

            }
            // and the last one for a node off the grid of the screen, e.g. a view on its way
            final int poolSize = downsample * downsample + 1;
            if (effectPool == null || effectPool.length != poolSize) {
                effectPool = new RenderEffect[poolSize];
                effectPoolCenterX = new float[poolSize];
                effectPoolCenterY = new float[poolSize];
            } else {
                Arrays.fill(effectPool, null);
            }
        }

        final float centerX = (bodyX + width / 2 - nodeOffsetX) / downsample;
        final float centerY = (bodyY + height / 2 - nodeOffsetY) / downsample;
        final boolean onGrid = nodeOffsetX == (int) nodeOffsetX && nodeOffsetY == (int) nodeOffsetY;
        final int effectIndex = onGrid
            ? Math.floorMod((int) -nodeOffsetY, downsample) * downsample + Math.floorMod((int) -nodeOffsetX, downsample)
            : effectPool.length - 1;
        RenderEffect phaseEffect = effectPool[effectIndex];
        if (phaseEffect == null || effectPoolCenterX[effectIndex] != centerX || effectPoolCenterY[effectIndex] != centerY) {
            if (lgui) {
                // the canvas reaches as far past the body's centre as the body does
                lguiLens.cx = centerX;
                lguiLens.cy = centerY;
                lguiLens.canvasW = centerX + width / 2f / downsample + 1f;
                lguiLens.canvasH = centerY + height / 2f / downsample + 1f;
                tw.nekomimi.nekogram.glass.LguiGlass.apply(shader, lguiLens);
                tw.nekomimi.nekogram.glass.LguiGlass.setInputs(shader, null, null, true);
            } else {
                shader.setFloatUniform("center", centerX, centerY);
            }
            phaseEffect = RenderEffect.createRuntimeShaderEffect(shader, inputName());
            effectPool[effectIndex] = phaseEffect;
            effectPoolCenterX[effectIndex] = centerX;
            effectPoolCenterY[effectIndex] = centerY;
        }
        if (effect != phaseEffect) {
            node.setRenderEffect(effect = phaseEffect);
        }
    }


    /**
     * glass-layer.tsx at rest over the bar's (already blurred) backdrop: tint cover = the glass
     * colour's alpha, in the shader's node pixels (1 / downsample of the screen's). No drop shadow:
     * the node ends at the glass.
     */
    private void updateLgui(float width, float height, float rlt, float rrt, float rrb, float rlb, int foregroundColor, int downsample) {
        final float scale = 1f / downsample;
        final tw.nekomimi.nekogram.glass.LguiGlass.Lens m = lguiLens.reset();
        final float r = Math.min(Math.min(rlt, rrt), Math.min(rrb, rlb));
        m.restGlass(height * scale, r * scale, Color.alpha(foregroundColor) / 255f);
        m.shadow = 0f;
        m.hx = width / 2f * scale;
        m.hy = height / 2f * scale;
        m.radius = r * scale;
        m.color = foregroundColor | 0xFF000000;
        m.surface = foregroundColor | 0xFF000000;
    }
}
