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
    /**
     * Glass style "Liquid Glass UI" on a glass that is not the tab bar or the folder tabs: the
     * smart-27 material (res/raw/neko_lgui_rest_glass.agsl), much lighter than the full one.
     */
    private final boolean lguiRest;
    private final tw.nekomimi.nekogram.glass.LguiRestGlass.Lens restLens;
    /** Screen px in a px of the node for the full material (0 = the downsample). */
    private float lguiScale;
    /** Liquid Glass UI: the mip chain of the page's picture the shader reads (textureLod). */
    private final tw.nekomimi.nekogram.glass.LguiGlass.Atlas lguiAtlas;
    /** Liquid Glass UI: the glass stands off the page (a tab bar), and casts the deeper shadow. */
    private boolean lguiFloating;
    private float lguiCenterX, lguiCenterY;
    private int lguiDownsample = 1;

    /** The effects by the phase of the node on the grid of the downsample, they keep the uniforms they were made with. */
    private RenderEffect[] effectPool;
    private float[] effectPoolCenterX;
    private float[] effectPoolCenterY;

    public LiquidGlassEffect(RenderNode node) {
        this(node, true);
    }

    /** @param lguiBar the glass is the tab bar or the folder tabs: the only ones with the full Liquid Glass UI material. */
    public LiquidGlassEffect(RenderNode node, boolean lguiBar) {
        this.node = node;
        // Nekogram: the Liquid Glass master switch swaps in the KunBox-like optics shader
        neko = tw.nekomimi.nekogram.glass.NekoGlass.isActive();
        final boolean lguiStyle = neko && tw.nekomimi.nekogram.glass.NekoGlass.usesAdvancedGlass();
        final RuntimeShader lguiShader = lguiStyle && lguiBar ? tw.nekomimi.nekogram.glass.LguiGlass.create() : null;
        lgui = lguiShader != null;
        lguiLens = lgui ? new tw.nekomimi.nekogram.glass.LguiGlass.Lens() : null;
        lguiAtlas = lgui ? new tw.nekomimi.nekogram.glass.LguiGlass.Atlas() : null;
        final RuntimeShader restShader = lguiStyle && !lgui ? tw.nekomimi.nekogram.glass.LguiRestGlass.create() : null;
        lguiRest = restShader != null;
        restLens = lguiRest ? new tw.nekomimi.nekogram.glass.LguiRestGlass.Lens() : null;
        if (lgui) {
            shader = plainShader = lguiShader;
        } else if (lguiRest) {
            shader = plainShader = restShader;
        } else if (neko) {
            shader = plainShader = tw.nekomimi.nekogram.glass.NekoGlass.createShader();
        } else {
            final String code = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
            shader = plainShader = new RuntimeShader(code);
        }
        node.setRenderEffect(effect = RenderEffect.createRuntimeShaderEffect(shader, inputName()));
    }

    public boolean isLgui() {
        return lgui;
    }

    /** M3: toolbar pills and the input bar take PanelGlass in place of the rest glass. */
    private boolean nekoPanel, nekoSearch;
    private float[] nekoKey;
    private RuntimeShader nekoShader;

    public void setNekoPanel(boolean panel) {
        setNekoPanel(panel, false);
    }

    public void setNekoPanel(boolean panel, boolean search) {
        panel &= lguiRest;
        search &= panel;
        if (nekoPanel != panel || nekoSearch != search) {
            nekoPanel = panel;
            nekoSearch = search;
            nekoKey = null;
            // make the rest glass set itself up again
            width = -1;
            effectPool = null;
            effect = null;
        }
    }

    public boolean isNekoPanel() {
        return nekoPanel;
    }

    /** Liquid Glass UI rest glass (title bars, search, input): LguiRestGlass. */
    public boolean isLguiRest() {
        return lguiRest;
    }

    public void setLguiFloating(boolean floating) {
        lguiFloating = floating;
    }

    /** The full material works at this many screen px per px of the node (DPR cap), 0 = the downsample. */
    public void setLguiScale(float scale) {
        lguiScale = scale;
    }

    private String inputName() {
        return lgui || lguiRest ? "uBack" : "img";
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

        if (nekoPanel) {
            final float scale = 1f / downsample;
            final float[] key = {(bodyX + width / 2 - nodeOffsetX) * scale, (bodyY + height / 2 - nodeOffsetY) * scale,
                    width / 2 * scale, height / 2 * scale, radiusLeftTop * scale, radiusRightTop * scale,
                    radiusRightBottom * scale, radiusLeftBottom * scale, foregroundColor, downsample};
            if (effect == null || !Arrays.equals(key, nekoKey)) {
                if (nekoShader == null) {
                    nekoShader = org.telegram.ui.Components.liquidglass.PanelGlass.liveShader();
                }
                final RenderEffect live = org.telegram.ui.Components.liquidglass.PanelGlass.liveEffect(nekoShader,
                        AndroidUtilities.density * scale, key[0], key[1], key[2], key[3], key[4], key[5], key[6], key[7], foregroundColor, nekoSearch);
                if (live != null) {
                    nekoKey = key;
                    node.setRenderEffect(effect = live);
                    tw.nekomimi.nekogram.glass.LguiDebug.fxNew++;
                    return;
                }
                setNekoPanel(false); // shader refused: the rest glass below
            } else {
                return;
            }
        }
        if (lgui) {
            final float s = lguiScale > 0 ? lguiScale : downsample;
            updateLgui(width, height, radiusLeftTop, radiusRightTop, radiusRightBottom, radiusLeftBottom, foregroundColor, s);
            lguiCenterX = (bodyX + width / 2 - nodeOffsetX) / s;
            lguiCenterY = (bodyY + height / 2 - nodeOffsetY) / s;
            lguiDownsample = downsample;
            return;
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
            if (lguiRest) {
                updateRest(width, height, radiusLeftTop, radiusRightTop, radiusRightBottom, radiusLeftBottom, foregroundColor, downsample);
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
            if (lguiRest) {
                // (set above)
            } else if (arrowHeight > 0 && !neko) {
                if (arrowShader == null) {
                    arrowShader = new RuntimeShader(AndroidUtilities.readRes(R.raw.liquid_glass_arrow_shader));
                }
                shader = arrowShader;
            } else {
                shader = plainShader;
            }
            if (!lguiRest) {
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
            if (lguiRest) {
                // the canvas reaches as far past the body's centre as the body does
                restLens.cx = centerX;
                restLens.cy = centerY;
                restLens.canvasW = centerX + width / 2f / downsample + 1f;
                restLens.canvasH = centerY + height / 2f / downsample + 1f;
                tw.nekomimi.nekogram.glass.LguiRestGlass.apply(shader, restLens);
                tw.nekomimi.nekogram.glass.LguiRestGlass.setInputs(shader, null, null, true);
            } else {
                shader.setFloatUniform("center", centerX, centerY);
            }
            phaseEffect = RenderEffect.createRuntimeShaderEffect(shader, inputName());
            tw.nekomimi.nekogram.glass.LguiDebug.fxNew++;
            if (lguiRest) {
                tw.nekomimi.nekogram.glass.LguiDebug.topo(shader == plainShader ? "rest" : "restArrow", node.getWidth(), node.getHeight());
            }
            effectPool[effectIndex] = phaseEffect;
            effectPoolCenterX[effectIndex] = centerX;
            effectPoolCenterY[effectIndex] = centerY;
        }
        if (effect != phaseEffect) {
            node.setRenderEffect(effect = phaseEffect);
        }
    }


    /**
     * A GlassLayer of Liquid Glass UI (glass-layer.tsx) at rest, as the kit's components wear it
     * when nobody says otherwise: the `hybrid` surface (glass-surface.tsx DEFAULT_SURFACE), its
     * frosted face over the sharp picture of the page, frosted by the face's own 10px, its rim
     * catching the colour round it. In the shader's node pixels (1 / downsample of the screen's).
     */
    private void updateLgui(float width, float height, float rlt, float rrt, float rrb, float rlb, int foregroundColor, float downsample) {
        final float scale = 1f / downsample;
        final tw.nekomimi.nekogram.glass.LguiGlass.Lens m = lguiLens.reset();
        m.dpr = Math.max(0.1f, AndroidUtilities.density) * scale;
        final float r = Math.min(Math.min(rlt, rrt), Math.min(rrb, rlb));
        final int page = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite) | 0xFF000000;
        final boolean dark = AndroidUtilities.computePerceivedBrightness(page) < 0.5f;
        // GlassLayer's tint: 0.6 when nobody says (it is the face's kitLight on a dark page)
        m.layerGlass(tw.nekomimi.nekogram.glass.LguiGlass.SURFACE_HYBRID, width * scale, height * scale, r * scale, dark, lguiFloating, 0.6f);
        m.hx = width / 2f * scale;
        m.hy = height / 2f * scale;
        m.radius = r * scale;
        m.color = foregroundColor | 0xFF000000;
        m.surface = page;
    }

    /**
     * glass-layer.tsx at rest over the bar's (already blurred) backdrop, as smart-27 drew it: tint
     * cover = the glass colour's alpha, in the shader's node pixels (1 / downsample of the
     * screen's). No drop shadow: the node ends at the glass.
     */
    private void updateRest(float width, float height, float rlt, float rrt, float rrb, float rlb, int foregroundColor, int downsample) {
        final float scale = 1f / downsample;
        final tw.nekomimi.nekogram.glass.LguiRestGlass.Lens m = restLens.reset();
        final float r = Math.min(Math.min(rlt, rrt), Math.min(rrb, rlb));
        m.restGlass(height * scale, r * scale, Color.alpha(foregroundColor) / 255f);
        m.shadow = 0f;
        m.hx = width / 2f * scale;
        m.hy = height / 2f * scale;
        m.radius = r * scale;
        m.color = foregroundColor | 0xFF000000;
        m.surface = foregroundColor | 0xFF000000;
    }

    /**
     * Liquid Glass UI: records the node (whose position is the canvas) as the mip chain of the
     * page's picture `painter` draws, and puts the glass on it. Nothing is drawn again until the
     * picture changes: the chain's layers and the effect are kept by the render thread.
     */
    public void recordLgui(tw.nekomimi.nekogram.glass.LguiGlass.Painter painter) {
        final tw.nekomimi.nekogram.glass.LguiGlass.Lens m = lguiLens;
        final int w = Math.max(1, node.getWidth()), h = Math.max(1, node.getHeight());
        m.originX = 0;
        m.originY = 0;
        m.canvasW = w;
        m.canvasH = h;
        m.cx = lguiCenterX;
        m.cy = lguiCenterY;
        lguiAtlas.record(node, w, h, m.backSkip(), tw.nekomimi.nekogram.glass.LguiGlass.maxLod(m), m, painter);
        tw.nekomimi.nekogram.glass.LguiGlass.apply(shader, m);
        tw.nekomimi.nekogram.glass.LguiGlass.setInputs(shader, null, null, true);
        node.setRenderEffect(effect = RenderEffect.createRuntimeShaderEffect(shader, inputName()));
        tw.nekomimi.nekogram.glass.LguiDebug.fxNew++;
    }
}
