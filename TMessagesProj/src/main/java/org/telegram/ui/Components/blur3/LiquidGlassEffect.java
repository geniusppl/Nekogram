package org.telegram.ui.Components.blur3;

import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.Components.glass.design.GlassMaterial;

@RequiresApi(api = 33)
public class LiquidGlassEffect {

    private final RenderNode node;
    private final RuntimeShader shader;
    private RenderEffect effect;

    public LiquidGlassEffect(RenderNode node) {
        this.node = node;
        final String code = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
        shader = new RuntimeShader(code);
        node.setRenderEffect(effect = RenderEffect.createRuntimeShaderEffect(shader, "img"));
    }

    private float resolutionX, resolutionY;
    private float centerX, centerY;
    private float sizeX, sizeY;
    private float radiusLeftTop;
    private float radiusRightTop;
    private float radiusRightBottom;
    private float radiusLeftBottom;
    private float thickness;
    private float intensity;
    private float index;
    private float dispersion = -1f;
    private float specularIntensity = -1f;
    private float isDark = -1f;
    private float pressAmount = -1f;
    private int foregroundColor;

    public void update(
        float left, float top, float right, float bottom,
        float radiusLeftTop, float radiusRightTop, float radiusRightBottom, float radiusLeftBottom,

        float thickness,
        float intensity,
        float index,
        int foregroundColor
    ) {
        final boolean dark = GlassMaterial.isDarkTheme();
        final float scaledIntensity = intensity * GlassMaterial.getRefractionScale();
        final float disp = GlassMaterial.getDispersionStrength();
        final float spec = GlassMaterial.getSpecularStrength(dark);
        update(
            left, top, right, bottom,
            radiusLeftTop, radiusRightTop, radiusRightBottom, radiusLeftBottom,
            thickness, scaledIntensity, index, foregroundColor,
            disp, spec, dark, 0f
        );
    }

    public void update(
        float left, float top, float right, float bottom,
        float radiusLeftTop, float radiusRightTop, float radiusRightBottom, float radiusLeftBottom,
        float thickness,
        float intensity,
        float index,
        int foregroundColor,
        float dispersion,
        float specularIntensity,
        boolean darkTheme,
        float pressAmount
    ) {
        float resolutionX = node.getWidth();
        float resolutionY = node.getHeight();
        float centerX = (left + right) / 2;
        float centerY = (top + bottom) / 2;
        float width = right - left, height = bottom - top;
        float sizeX = width / 2;
        float sizeY = height / 2;

        if (radiusLeftTop + radiusLeftBottom > height && (radiusLeftTop + radiusLeftBottom) > 0f) {
            float a = radiusLeftTop / (radiusLeftTop + radiusLeftBottom);
            radiusLeftTop = height * a;
            radiusLeftBottom = height * (1.0f - a);
        }
        if (radiusRightTop + radiusRightBottom > height && (radiusRightTop + radiusRightBottom) > 0f) {
            float a = radiusRightTop / (radiusRightTop + radiusRightBottom);
            radiusRightTop = height * a;
            radiusRightBottom = height * (1.0f - a);
        }

        final float darkFloat = darkTheme ? 1f : 0f;
        final float clampedPress = Math.max(0f, Math.min(1f, pressAmount));
        final float clampedDispersion = Math.max(0f, Math.min(0.25f, dispersion));
        final float clampedSpecular = Math.max(0f, Math.min(1f, specularIntensity));

        if (
            Math.abs(this.resolutionX - resolutionX) > 0.1f ||
            Math.abs(this.resolutionY - resolutionY) > 0.1f ||
            Math.abs(this.centerX - centerX) > 0.1f ||
            Math.abs(this.centerY - centerY) > 0.1f ||
            Math.abs(this.sizeX - sizeX) > 0.1f ||
            Math.abs(this.sizeY - sizeY) > 0.1f ||
            Math.abs(this.radiusLeftTop - radiusLeftTop) > 0.1f ||
            Math.abs(this.radiusRightTop - radiusRightTop) > 0.1f ||
            Math.abs(this.radiusRightBottom - radiusRightBottom) > 0.1f ||
            Math.abs(this.radiusLeftBottom - radiusLeftBottom) > 0.1f ||
            Math.abs(this.thickness - thickness) > 0.1f ||
            Math.abs(this.intensity - intensity) > 0.01f ||
            Math.abs(this.index - index) > 0.01f ||
            Math.abs(this.dispersion - clampedDispersion) > 0.002f ||
            Math.abs(this.specularIntensity - clampedSpecular) > 0.005f ||
            Math.abs(this.isDark - darkFloat) > 0.1f ||
            Math.abs(this.pressAmount - clampedPress) > 0.005f ||
            this.foregroundColor != foregroundColor
        ) {
            this.foregroundColor = foregroundColor;

            final float a = Color.alpha(foregroundColor) / 255f;
            final float r = Color.red(foregroundColor) / 255f * a;
            final float g = Color.green(foregroundColor) / 255f * a;
            final float b = Color.blue(foregroundColor) / 255f * a;

            shader.setFloatUniform("resolution", this.resolutionX = resolutionX, this.resolutionY = resolutionY);
            shader.setFloatUniform("center", this.centerX = centerX, this.centerY = centerY);
            shader.setFloatUniform("size", this.sizeX = sizeX, this.sizeY = sizeY);
            shader.setFloatUniform("radius", this.radiusRightBottom = radiusRightBottom, this.radiusRightTop = radiusRightTop, this.radiusLeftBottom = radiusLeftBottom, this.radiusLeftTop = radiusLeftTop);
            shader.setFloatUniform("thickness", this.thickness = thickness);
            shader.setFloatUniform("refract_intensity", this.intensity = intensity);
            shader.setFloatUniform("refract_index", this.index = index);
            shader.setFloatUniform("dispersion", this.dispersion = clampedDispersion);
            shader.setFloatUniform("specular_intensity", this.specularIntensity = clampedSpecular);
            shader.setFloatUniform("is_dark", this.isDark = darkFloat);
            shader.setFloatUniform("press_amount", this.pressAmount = clampedPress);
            shader.setFloatUniform("foreground_color_premultiplied", r, g, b, a);
            node.setRenderEffect(effect = RenderEffect.createRuntimeShaderEffect(shader, "img"));
        }
    }

}
