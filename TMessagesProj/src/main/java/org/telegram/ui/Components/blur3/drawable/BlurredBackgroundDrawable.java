package org.telegram.ui.Components.blur3.drawable;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.NinePatchDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;

import org.telegram.messenger.utils.RadiiUtils;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.Blur3HashImpl;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.LiquidGlassEffect;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProviderThemed;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.utils.NinePatchBuilder;
import org.telegram.utils.glass.GlassDrawable;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.GlassSettings;
import org.telegram.utils.glass.fade.GlassFadeBlurredDrawable;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceBitmap;
import tw.nekomimi.nekogram.glass.LguiBackdrop;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import org.telegram.utils.glass.source.GlassSourceWrapped;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/**
 * The glass: a rounded rect of a {@link GlassSource} under a tint, with a shadow and a {@link GlassRim}.
 * <p>
 * How it is drawn depends on the source and changes on the fly, as {@link org.telegram.utils.glass.fade.GlassFadeBlurredDrawable}
 * does it ({@link #resolveImpl}):
 * <ul>
 * <li>an opaque tint or a color source: a nine-patch of the fill and the shadow, baked once per color;</li>
 * <li>a bitmap source: its shader in the shape;</li>
 * <li>a source that keeps track of its drawables ({@link BlurredBackgroundDrawableViewFactory.DrawableOwner}), Android 10+:
 * a render node recorded again when the source tells so, with the liquid glass effect where it is allowed and enabled;</li>
 * <li>anything else, a software canvas, before Android 10: the source drawn into the shape on every draw.</li>
 * </ul>
 * The source is picked by the glass settings out of three: the glass under the liquid glass, the frosted one with the
 * blur only, the static one, without a capture, with no blur. A drawable of one source just has it in all three.
 * <p>
 * The rim is always a nine-patch over the result ({@link GlassRimRenderer}).
 */
public class BlurredBackgroundDrawable extends GlassDrawable implements Theme.Colorable {
    private final GlassSource glassSource;
    private final GlassSource frostedSource;
    private final GlassSource staticSource;
    private GlassSource source;

    public BlurredBackgroundDrawable(@NonNull GlassSource source) {
        this(source, source, source);
    }

    public BlurredBackgroundDrawable(@NonNull GlassSource glassSource, @NonNull GlassSource frostedSource, @NonNull GlassSource staticSource) {
        this.glassSource = glassSource;
        this.frostedSource = frostedSource;
        this.staticSource = staticSource;
        source = pickSource();

        boundProps.strokeWidthTop = dpf2(1);
        boundProps.strokeWidthBottom = dpf2(2 / 3f);

        shadowLayerRadius = dpf2(1);
        shadowLayerDx = 0;
        shadowLayerDy = dpf2(1 / 3f);
    }

    @Override
    public void getBoundsWithPaddingInset(@NonNull Rect rect) {
        rect.set(boundProps.boundsWithPadding);
    }

    private boolean clipToOutline = true;

    public BlurredBackgroundDrawable setClipToOutline(boolean clipToOutline) {
        this.clipToOutline = clipToOutline;
        if (renderNodeImpl != null) {
            renderNodeImpl.setClipToOutline(clipToOutline);
        }
        return this;
    }

    public BlurredBackgroundDrawable setPadding(int padding) {
        if (boundProps.padding != padding) {
            boundProps.padding = padding;
            boundProps.build();

            onBoundPropsChanged();
        }
        return this;
    }

    public BlurredBackgroundDrawable setHasPadding(boolean hasPadding) {
        boundProps.hasPadding = hasPadding;
        return this;
    }

    @Override
    public boolean getPadding(@NonNull Rect padding) {
        padding.set(boundProps.padding, boundProps.padding, boundProps.padding, boundProps.padding);
        return boundProps.hasPadding;
    }

    public BlurredBackgroundDrawable setRadius(float radius) {
        Arrays.fill(boundProps.radii, radius);
        Arrays.fill(boundProps.shaderRadii, radius);
        boundProps.build();

        onBoundPropsChanged();
        return this;
    }

    public BlurredBackgroundDrawable setRadius(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        boundProps.radii[0] = boundProps.radii[1] = topLeft;
        boundProps.radii[2] = boundProps.radii[3] = topRight;
        boundProps.radii[4] = boundProps.radii[5] = bottomRight;
        boundProps.radii[6] = boundProps.radii[7] = bottomLeft;
        boundProps.build();

        onBoundPropsChanged();
        return this;
    }

    public void setRadius(float topLeft, float topRight, float bottomRight, float bottomLeft, boolean forceBottomZero) {
        boundProps.radii[0] = boundProps.radii[1] = topLeft;
        boundProps.radii[2] = boundProps.radii[3] = topRight;
        boundProps.radii[4] = boundProps.radii[5] = forceBottomZero ? 0 : bottomRight;
        boundProps.radii[6] = boundProps.radii[7] = forceBottomZero ? 0 : bottomLeft;
        boundProps.shaderRadii[0] = boundProps.shaderRadii[1] = topLeft;
        boundProps.shaderRadii[2] = boundProps.shaderRadii[3] = topRight;
        boundProps.shaderRadii[4] = boundProps.shaderRadii[5] = bottomRight;
        boundProps.shaderRadii[6] = boundProps.shaderRadii[7] = bottomLeft;
        boundProps.build();

        onBoundPropsChanged();
    }

    public BlurredBackgroundDrawable setThickness(int thickness) {
        boundProps.liquidThickness = thickness;
        onBoundPropsChanged();
        return this;
    }

    public void setIntensity(float intensity) {
        boundProps.liquidIntensity = intensity;
        onBoundPropsChanged();
    }

    public static final int ARROW_NONE = -1;
    public static final int ARROW_LEFT = 0;
    public static final int ARROW_TOP = 1;
    public static final int ARROW_RIGHT = 2;
    public static final int ARROW_BOTTOM = 3;

    /**
     * An arrow out of a side (a hint): the bounds hold it, the rect is {@code height} smaller on that side. The arrow is a
     * rounded square turned by 45°: its tip is rounded by {@code tipRadius}, it meets the edge with fillets of
     * {@code filletRadius}. {@code position} is where its axis is along the side (x for the top and the bottom), in the
     * coordinates of the bounds; it stays clear of the corners. For the liquid glass, the thickness of the lens should
     * not be over the radius of the tip, nor over the corners', or the lens breaks at their axes.
     */
    public BlurredBackgroundDrawable setArrow(int side, float position, float height, float tipRadius, float filletRadius) {
        final Props p = boundProps;
        if (p.arrowSide != side || p.arrowPosition != position || p.arrowHeight != height || p.arrowTipRadius != tipRadius || p.arrowFilletRadius != filletRadius) {
            p.arrowSide = side;
            p.arrowPosition = position;
            p.arrowHeight = height;
            p.arrowTipRadius = tipRadius;
            p.arrowFilletRadius = filletRadius;
            p.build();

            onBoundPropsChanged();
            invalidateSelf();
        }
        return this;
    }

    public BlurredBackgroundDrawable clearArrow() {
        return setArrow(ARROW_NONE, 0, 0, 0, 0);
    }

    public Rect getPaddedBounds() {
        return boundProps.boundsWithPadding;
    }

    public Path getPath() {
        return boundProps.path;
    }

    @Override
    protected final void onBoundsChange(@NonNull Rect bounds) {
        super.onBoundsChange(bounds);
        boundProps.bounds.set(bounds);
        boundProps.build();

        onBoundPropsChanged();
    }

    private void onBoundPropsChanged() {
        if (renderNodeImpl != null) {
            renderNodeImpl.onBoundPropsChanged();
        }
    }

    @Override
    protected void onSourceOffsetChange(float sourceOffsetX, float sourceOffsetY) {
        if (renderNodeImpl != null) {
            renderNodeImpl.invalidate();
        }
    }

    public GlassSource getSource() {
        return source;
    }

    public GlassSource getUnwrappedSource() {
        return unwrap(source);
    }

    private static GlassSource unwrap(GlassSource source) {
        while (source instanceof GlassSourceWrapped) {
            source = ((GlassSourceWrapped) source).getSource();
        }
        return source;
    }



    /* Colors */

    private BlurredBackgroundColorProvider colorProvider;
    private int shadowColor, backgroundColor, strokeColorTop, strokeColorBottom, outlineShadowColor, outlineColor;
    private float outlineWidth;
    // the drawable's own shadow, back when a theme no longer overrides it
    private float defaultShadowRadius = -1, defaultShadowDx, defaultShadowDy;

    public BlurredBackgroundColorProvider getColorProvider() {
        return colorProvider;
    }

    public BlurredBackgroundDrawable setColorProvider(BlurredBackgroundColorProvider colorProvider) {
        this.colorProvider = colorProvider;
        if (defaultShadowRadius < 0) {
            defaultShadowRadius = shadowLayerRadius;
            defaultShadowDx = shadowLayerDx;
            defaultShadowDy = shadowLayerDy;
        }
        updateColors();

        if (colorProvider instanceof BlurredBackgroundProvider) {
            BlurredBackgroundProvider provider = (BlurredBackgroundProvider) colorProvider;
            setStrokeWidth(provider.getStrokeWidthTop(), provider.getStrokeWidthBottom());
            setShadowParams(provider.getShadowRadius(), provider.getShadowDx(), provider.getShadowDy());
        }
        return this;
    }

    private int outsetX, outsetY;

    public BlurredBackgroundDrawable setOutset(int dx, int dy) {
        this.outsetX = dx;
        this.outsetY = dy;

        return this;
    }

    public int getOutsetX() {
        return outsetX;
    }

    public int getOutsetY() {
        return outsetY;
    }

    private int themeGeneration = org.telegram.ui.ActionBar.ThemeBind.generation();

    /**
     * Called at the start of draw: drawables held in fields and drawn manually (not a view background) are not reached by
     * the theme dispatcher, so they refresh their colors themselves once per theme update.
     */
    private void checkThemeColors() {
        final int generation = org.telegram.ui.ActionBar.ThemeBind.generation();
        if (themeGeneration != generation) {
            themeGeneration = generation;
            try {
                updateColors();
            } catch (Exception e) {
                org.telegram.messenger.FileLog.e(e);
            }
        }
    }

    @Override
    public void updateColors() {
        themeGeneration = org.telegram.ui.ActionBar.ThemeBind.generation();
        if (colorProvider == null) return;
        if (colorProvider instanceof BlurredBackgroundColorProviderThemed) {
            ((BlurredBackgroundColorProviderThemed) colorProvider).updateColors();
        }

        backgroundColor = colorProvider.getBackgroundColor();
        // Nekogram Liquid Glass: themed glass tints are often fully opaque, which paints a solid
        // panel and hides the glass; cap the tint so the refracted backdrop shows (KunBox-like).
        if (tw.nekomimi.nekogram.glass.NekoGlass.isActive()) {
            // cap follows the "Glass transparency" setting (default 50% = 0x73)
            final int cap = Math.round(255 * tw.nekomimi.nekogram.glass.NekoGlass.fillAlpha(0x73 / 255f));
            if (android.graphics.Color.alpha(backgroundColor) > cap) {
                backgroundColor = (backgroundColor & 0x00FFFFFF) | (cap << 24);
            }
        }
        shadowColor = colorProvider.getShadowColor();
        strokeColorTop = colorProvider.getStrokeColorTop();
        strokeColorBottom = colorProvider.getStrokeColorBottom();
        // the outline and the shadow may follow the theme too (e.g. compact mode's glass)
        outlineShadowColor = colorProvider.getOutlineShadowColor();
        outlineColor = colorProvider.getOutlineColor();
        outlineWidth = colorProvider.getOutlineWidth();
        if (colorProvider instanceof BlurredBackgroundProvider) {
            final BlurredBackgroundProvider provider = (BlurredBackgroundProvider) colorProvider;
            setShadowParams(provider.getShadowRadius(), provider.getShadowDx(), provider.getShadowDy());
        } else if (colorProvider.getShadowRadiusOverride() >= 0) {
            setShadowParams(colorProvider.getShadowRadiusOverride(), 0, colorProvider.getShadowDyOverride());
        } else if (defaultShadowRadius >= 0) {
            setShadowParams(defaultShadowRadius, defaultShadowDx, defaultShadowDy);
        }
        rimFromColors = null;
        if (renderNodeImpl != null) {
            renderNodeImpl.onColorsChanged();
        }
    }



    /* Rim */

    private final GlassRimRenderer rimRenderer = new GlassRimRenderer();
    @Nullable private GlassRim rim;
    @Nullable private GlassRim rimFromColors;
    private float lightAngle = GlassRim.LIGHT_TOP;

    /** A rim of its own (e.g. {@link GlassRim#qrBig()}); null for the crescents and the outline of the color provider. */
    public BlurredBackgroundDrawable setRim(@Nullable GlassRim rim) {
        this.rim = rim;
        invalidateSelf();
        return this;
    }

    /** Where the light of the color provider's rim comes from, see {@link GlassRim#lightAngle}. */
    public BlurredBackgroundDrawable setLightAngle(float lightAngle) {
        if (this.lightAngle != lightAngle) {
            this.lightAngle = lightAngle;
            rimFromColors = null;
            invalidateSelf();
        }
        return this;
    }

    private boolean evenRim;

    /** The stroke colors as an even stroke along the whole edge, not the crescents (a hint: its arrow has no top). */
    public BlurredBackgroundDrawable setEvenRim(boolean evenRim) {
        if (this.evenRim != evenRim) {
            this.evenRim = evenRim;
            rimFromColors = null;
            invalidateSelf();
        }
        return this;
    }

    private GlassRim getRim() {
        if (rim != null) {
            return rim;
        }
        if (rimFromColors == null) {
            rimFromColors = evenRim
                ? GlassRim.evenOf(
                    boundProps.strokeWidthTop, strokeColorTop,
                    boundProps.strokeWidthBottom, strokeColorBottom,
                    outlineWidth, outlineColor)
                : GlassRim.of(lightAngle,
                    boundProps.strokeWidthTop, strokeColorTop,
                    boundProps.strokeWidthBottom, strokeColorBottom,
                    outlineWidth, outlineColor);
        }
        return rimFromColors;
    }

    private void drawRim(Canvas canvas, float alpha) {
        final Rect r = boundProps.boundsWithPadding;
        if (boundProps.hasArrow()) {
            rimRenderer.drawPath(canvas, boundProps.path, boundProps.shapeKey, r.left, r.top, r.right, r.bottom, getRim(), alpha);
        } else {
            rimRenderer.draw(canvas, r.left, r.top, r.right, r.bottom, boundProps.radii, getRim(), alpha);
        }
    }



    /* Bound Props */

    private final Props boundProps = new Props();

    private static class Props {
        final Rect bounds = new Rect();
        final float[] radii = new float[8];
        final float[] shaderRadii = new float[8];
        int padding;
        boolean hasPadding;

        int liquidThickness;
        float liquidIntensity = 0.75f;
        float liquidIndex = 1.5f;

        float strokeWidthTop;
        float strokeWidthBottom;

        final Path path = new Path();
        boolean radiiAreSame = true;
        final Rect boundsWithPadding = new Rect();

        int arrowSide = ARROW_NONE;
        float arrowPosition, arrowHeight, arrowTipRadius, arrowFilletRadius;
        /** The rect without the arrow. */
        final RectF body = new RectF();
        /** The arrow along its side, from the side's start (see {@link #buildArrowPath}); half its width at the edge. */
        float arrowAxis, arrowHalfBase;
        /** The space along the side from the arrow to the corners. */
        float arrowFreeStart, arrowFreeEnd;
        /** What the shape with the arrow depends on, for the baked rim. */
        long shapeKey;
        private final Matrix arrowMatrix = new Matrix();
        private final RectF arrowOval = new RectF();
        private final float[] arrowRadii = new float[4];

        boolean hasArrow() {
            return arrowSide != ARROW_NONE && arrowHeight > 0;
        }

        void build() {
            radiiAreSame = RadiiUtils.radiiAreSame(radii);

            boundsWithPadding.set(bounds);
            boundsWithPadding.inset(padding, padding);
            body.set(boundsWithPadding);

            path.rewind();
            if (hasArrow()) {
                buildArrowPath();
            } else {
                path.addRoundRect(
                    boundsWithPadding.left,
                    boundsWithPadding.top,
                    boundsWithPadding.right,
                    boundsWithPadding.bottom,
                    radii, Path.Direction.CW);
            }
            path.close();
        }

        /**
         * The rect with the arrow, built with its side on top (the side along x, the arrow up) and turned into place.
         * The geometry is the shader's one (liquid_glass_shader.agsl, sdArrowEdge).
         */
        private void buildArrowPath() {
            final boolean vertical = arrowSide == ARROW_LEFT || arrowSide == ARROW_RIGHT;
            switch (arrowSide) {
                case ARROW_LEFT: body.left += arrowHeight; break;
                case ARROW_TOP: body.top += arrowHeight; break;
                case ARROW_RIGHT: body.right -= arrowHeight; break;
                default: body.bottom -= arrowHeight; break;
            }
            final float w = vertical ? body.height() : body.width();
            final float h = vertical ? body.width() : body.height();
            // the corners as they are with the side on top: top-left, top-right, bottom-right, bottom-left
            final int first;
            switch (arrowSide) {
                case ARROW_LEFT: first = 3; break;
                case ARROW_TOP: first = 0; break;
                case ARROW_RIGHT: first = 1; break;
                default: first = 2; break;
            }
            final float maxRadius = Math.max(0, Math.min(w, h) / 2f);
            for (int i = 0; i < 4; i++) {
                arrowRadii[i] = Math.min(radii[((first + i) % 4) * 2], maxRadius);
            }
            final float rTL = arrowRadii[0], rTR = arrowRadii[1], rBR = arrowRadii[2], rBL = arrowRadii[3];
            final float ah = arrowHeight;
            final float rt = Math.min(arrowTipRadius, ah);
            final float rf = arrowFilletRadius;
            final float S = (float) Math.sqrt(0.5);
            final float SQ2m1 = (float) Math.sqrt(2) - 1;
            arrowHalfBase = ah + (rt + rf) * SQ2m1;

            float ax;
            switch (arrowSide) {
                case ARROW_LEFT: ax = body.bottom - arrowPosition; break;
                case ARROW_TOP: ax = arrowPosition - body.left; break;
                case ARROW_RIGHT: ax = arrowPosition - body.top; break;
                default: ax = body.right - arrowPosition; break;
            }
            final float minAx = rTL + arrowHalfBase, maxAx = w - rTR - arrowHalfBase;
            ax = minAx <= maxAx ? MathUtils.clamp(ax, minAx, maxAx) : w / 2f;
            arrowAxis = ax;
            arrowFreeStart = ax - rTL;
            arrowFreeEnd = w - rTR - ax;

            path.moveTo(rTL, 0);
            // the fillet, the side up to the tip, the tip, the side down, the fillet
            final float cf = arrowHalfBase;
            arrowOval.set(ax - cf - rf, -2 * rf, ax - cf + rf, 0);
            path.arcTo(arrowOval, 90, -45, false);
            arrowOval.set(ax - rt, -ah, ax + rt, -ah + 2 * rt);
            path.arcTo(arrowOval, 225, 90, false);
            arrowOval.set(ax + cf - rf, -2 * rf, ax + cf + rf, 0);
            path.arcTo(arrowOval, 135, -45, false);
            corner(w - rTR * 2, 0, rTR, 270);
            corner(w - rBR * 2, h - rBR * 2, rBR, 0);
            corner(0, h - rBL * 2, rBL, 90);
            corner(0, 0, rTL, 180);

            switch (arrowSide) {
                case ARROW_LEFT: arrowMatrix.setRotate(-90); arrowMatrix.postTranslate(body.left, body.bottom); break;
                case ARROW_TOP: arrowMatrix.setTranslate(body.left, body.top); break;
                case ARROW_RIGHT: arrowMatrix.setRotate(90); arrowMatrix.postTranslate(body.right, body.top); break;
                default: arrowMatrix.setRotate(180); arrowMatrix.postTranslate(body.right, body.bottom); break;
            }
            path.transform(arrowMatrix);

            long k = 0xcbf29ce484222325L;
            k = mix(k, arrowSide);
            k = mix(k, Math.round(w * 4));
            k = mix(k, Math.round(h * 4));
            k = mix(k, Math.round(ax * 4));
            k = mix(k, Math.round(ah * 4));
            k = mix(k, Math.round(rt * 4));
            k = mix(k, Math.round(rf * 4));
            for (float r : arrowRadii) {
                k = mix(k, Math.round(r * 4));
            }
            // the subpixel position of the body in the bounds
            k = mix(k, Math.round((body.left - boundsWithPadding.left) * 4));
            k = mix(k, Math.round((body.top - boundsWithPadding.top) * 4));
            shapeKey = k;
        }

        private void corner(float left, float top, float r, float startAngle) {
            if (r <= 0) {
                // a sharp corner is the corner of its oval
                path.lineTo(left, top);
                return;
            }
            arrowOval.set(left, top, left + r * 2, top + r * 2);
            path.arcTo(arrowOval, startAngle, 90, false);
        }

        private static long mix(long k, int v) {
            k ^= v;
            return k * 0x100000001b3L;
        }

        /** The direction out of the body on the arrow's side, x and y. */
        float arrowDirX() {
            return arrowSide == ARROW_LEFT ? -1 : arrowSide == ARROW_RIGHT ? 1 : 0;
        }

        float arrowDirY() {
            return arrowSide == ARROW_TOP ? -1 : arrowSide == ARROW_BOTTOM ? 1 : 0;
        }

        /** The point of the edge on the arrow's axis, in the coordinates of the bounds. */
        float arrowAxisX() {
            switch (arrowSide) {
                case ARROW_LEFT: return body.left;
                case ARROW_RIGHT: return body.right;
                case ARROW_TOP: return body.left + arrowAxis;
                default: return body.right - arrowAxis;
            }
        }

        float arrowAxisY() {
            switch (arrowSide) {
                case ARROW_TOP: return body.top;
                case ARROW_BOTTOM: return body.bottom;
                case ARROW_RIGHT: return body.top + arrowAxis;
                default: return body.bottom - arrowAxis;
            }
        }

        void drawShadows(Canvas canvas, Paint paint, boolean useInAppKeyboardOptimization) {
            if (useInAppKeyboardOptimization && !hasArrow()) {
                final float bottom = MathUtils.clamp(boundsWithPadding.top + radii[0] * 2,
                        boundsWithPadding.top, boundsWithPadding.bottom);

                canvas.save();
                canvas.clipRect(bounds.left, bounds.top, bounds.right, bottom);
                canvas.drawRoundRect(boundsWithPadding.left, boundsWithPadding.top,
                        boundsWithPadding.right, bottom, radii[0], radii[0], paint);
                canvas.restore();
            } else {
                draw(canvas, paint);
            }
        }

        void draw(Canvas canvas, Paint paint) {
            if (radiiAreSame && !hasArrow()) {
                canvas.drawRoundRect(
                    boundsWithPadding.left,
                    boundsWithPadding.top,
                    boundsWithPadding.right,
                    boundsWithPadding.bottom,
                    radii[0], radii[0], paint);
            } else {
                canvas.drawPath(path, paint);
            }
        }
    }



    /* Outline */

    private ViewOutlineProvider viewOutlineProvider;

    public ViewOutlineProvider getViewOutlineProvider() {
        if (viewOutlineProvider == null) {
            viewOutlineProvider = new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    BlurredBackgroundDrawable.this.getOutline(outline);
                }
            };
        }
        return viewOutlineProvider;
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        if (boundProps.hasArrow()) {
            // a path with the fillets is not convex: before Android 11 the outline is the rect alone
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                outline.setPath(boundProps.path);
            } else {
                final RectF body = boundProps.body;
                outline.setRoundRect((int) body.left, (int) body.top, (int) body.right, (int) body.bottom, boundProps.radii[0]);
            }
            return;
        }
        BlurredBackgroundDrawable.getOutline(outline, boundProps.boundsWithPadding, boundProps.radii);
    }

    private static Path tmpPath = new Path();
    private static void getOutline(Outline outline, Rect rect, float[] radii) {
        final boolean radiiAreSame = RadiiUtils.radiiAreSame(radii);
        if (radiiAreSame) {
            outline.setRoundRect(rect, Math.min(radii[0], Math.min(rect.width(), rect.height()) / 2f));
        } else {
            if (tmpPath == null) {
                tmpPath = new Path();
            } else {
                tmpPath.rewind();
            }
            tmpPath.addRoundRect(
                rect.left, rect.top,
                rect.right, rect.bottom,
                radii, Path.Direction.CW
            );
            outline.setConvexPath(tmpPath);
        }
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {

    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }



    /* Shadow and stroke params */

    private boolean inAppKeyboardOptimization;

    public void enableInAppKeyboardOptimization() {
        inAppKeyboardOptimization = true;
    }

    private float shadowLayerRadius;
    private float shadowLayerDx;
    private float shadowLayerDy;
    private float shadowAlpha = 1.0f;

    public void setShadowParams(float radius, float dx, float dy) {
        shadowLayerRadius = radius;
        shadowLayerDx = dx;
        shadowLayerDy = dy;
    }

    public void setShadowAlpha(float alpha) {
        shadowAlpha = alpha;
    }

    public void setStrokeWidth(float strokeWidthTop, float strokeWidthBottom) {
        boundProps.strokeWidthTop = strokeWidthTop;
        boundProps.strokeWidthBottom = strokeWidthBottom;
        rimFromColors = null;
    }



    /* Liquid glass and the glass settings */

    /** Liquid Glass UI: the glass stands off the page (a tab bar): its face casts the deeper shadow. */
    private boolean lguiFloating;
    /**
     * Liquid Glass UI: the glass is the bottom tab bar or the folder tabs, the only glass that wears
     * the full material; every other glass keeps the smart-27 one (LguiRestGlass).
     */
    private boolean lguiBar;

    public void setLguiFloating(boolean floating) {
        if (floating && !lguiBar) {
            lguiBar = true;
            if (impl != null) {
                impl.invalidate();
            }
        }
        if (lguiFloating != floating) {
            lguiFloating = floating;
            if (impl != null) {
                impl.invalidate();
            }
            invalidateSelf();
        }
    }

    /** Liquid Glass UI: this glass is a bar (the tab bar, the folder tabs) and wears the full material. */
    public void setLguiBar(boolean bar) {
        if (lguiBar != bar) {
            lguiBar = bar;
            if (impl != null) {
                impl.invalidate();
            }
            invalidateSelf();
        }
    }

    /**
     * Liquid Glass UI: the page behind moved (a scroll, a tab switch: never an idle frame), the
     * bar's picture of its glass is taken again (record() keeps it to one per RECAPTURE_MS).
     */
    private final tw.nekomimi.nekogram.glass.LguiBackdrop.Watcher lguiBackdropWatcher = motion -> {
        if (!motion) {
            // smart-33: content only: one picture once the page is quiet (the impl draws itself then)
            if (this.renderNodeImpl != null) {
                this.renderNodeImpl.invalidateSoft();
            }
            return;
        }
        if (this.renderNodeImpl != null) {
            this.renderNodeImpl.invalidate();
        }
        invalidateSelf();
    };

    private boolean liquidGlassEffectAllowed;
    private int glassSettingsGeneration = GlassEngine.getGlassSettingsGenerationId();

    /** The screen wants the liquid glass here: it is drawn while the glass settings have it on (Android 13+). */
    public void setLiquidGlassEffectAllowed() {
        if (!liquidGlassEffectAllowed) {
            liquidGlassEffectAllowed = true;
            implInvalidated = true;
        }
    }

    private boolean isLiquidGlassEffectEnabled() {
        return liquidGlassEffectAllowed && getGlassSettings().isLiquidGlassEnabled && Build.VERSION.SDK_INT >= 33;
    }

    private GlassSource pickSource() {
        if (!getGlassSettings().isBlurEnabled) {
            return staticSource;
        }
        return isLiquidGlassEffectEnabled() ? glassSource : frostedSource;
    }

    @Override
    protected void onGlassSettingsChanged(GlassSettings glassSettings) {
        implInvalidated = true;
        // the tint depends on them too
        updateColors();
        invalidateSelf();
    }

    /** Drawables drawn by hand are not reached by the engine: they see a change of the settings when drawn. */
    private void checkGlassSettings() {
        final int generation = GlassEngine.getGlassSettingsGenerationId();
        if (glassSettingsGeneration != generation) {
            glassSettingsGeneration = generation;
            setGlassSettings(GlassEngine.getCurrentGlassSettings());
        }
    }



    /* Display list (the render node implementation records, the others draw directly) */

    @Override
    public boolean shouldHaveDisplayList() {
        return resolveImpl() == renderNodeImpl && renderNodeImpl != null;
    }

    @Override
    public void buildDisplayList() {
        updateDisplayList();
    }

    @Override
    public boolean isLguiBarGlass() {
        return lguiBar && renderNodeImpl instanceof ImplRenderNode && ((ImplRenderNode) renderNodeImpl).isLguiBar();
    }

    @Override
    public boolean hasDisplayList() {
        return resolveImpl() != renderNodeImpl || renderNodeImpl == null || renderNodeImpl.hasDisplayList();
    }

    public void updateDisplayList() {
        if (resolveImpl() == renderNodeImpl && renderNodeImpl != null) {
            renderNodeImpl.record();
        }
    }

    /** Records the glass again on its next draw, e.g. when what is behind it changed without a scroll. */
    public void invalidateDisplayList() {
        if (renderNodeImpl != null) {
            // smart-33: a generic content invalidation; a Liquid Glass UI bar pictures it once it is quiet
            renderNodeImpl.invalidateSoft();
        }
    }

    @Override
    protected void onAlphaChanged(int oldAlpha, int alpha) {
        if (renderNodeImpl != null) {
            renderNodeImpl.setAlpha(alpha / 255f);
        }
    }



    /* Drawing */

    @Override
    public void draw(@NonNull Canvas canvas) {
        checkThemeColors();
        checkGlassSettings();
        if (boundProps.boundsWithPadding.isEmpty()) {
            return;
        }

        Impl impl = resolveImpl();
        GlassSource drawn = source;
        if (impl == renderNodeImpl && !canvas.isHardwareAccelerated()) {
            // a capture into a bitmap: the source's own fallback, drawn as such a source is drawn
            drawn = softwareSource(getUnwrappedSource());
            impl = directImpl(drawn);
        }
        impl.draw(canvas, drawn);
        drawRim(canvas, getAlpha() / 255f);
    }

    private static GlassSource softwareSource(GlassSource source) {
        source = unwrap(source);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && source instanceof GlassSourceRenderNode) {
            final GlassSource fallback = ((GlassSourceRenderNode) source).getFallbackSource();
            return fallback != null ? unwrap(fallback) : source;
        }
        return source;
    }

    private Impl impl;
    private boolean implInvalidated = true;
    private GlassSource resolvedFor;
    private boolean resolvedOpaque;

    private final ImplColor colorImpl = new ImplColor();
    private ImplBitmap bitmapImpl;
    private ImplCanvas canvasImpl;
    // typed as Impl: the render node one is only loaded on Android 10+
    private Impl renderNodeImpl;

    /**
     * The implementation for the source as it is now: a wrapped source may change, a tint may become opaque (the glass
     * without blur), the liquid glass may be switched on or off.
     */
    private Impl resolveImpl() {
        if (implInvalidated) {
            final GlassSource picked = pickSource();
            if (source != picked) {
                source = picked;
                if (renderNodeImpl != null) {
                    renderNodeImpl.invalidate();
                }
            }
        }
        final GlassSource unwrapped = getUnwrappedSource();
        final boolean opaque = Color.alpha(backgroundColor) == 255;
        if (impl == null || implInvalidated || resolvedFor != unwrapped || resolvedOpaque != opaque) {
            implInvalidated = false;
            resolvedFor = unwrapped;
            resolvedOpaque = opaque;

            final Impl newImpl;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && source instanceof BlurredBackgroundDrawableViewFactory.DrawableOwner
                    && !(unwrapped instanceof GlassSourceColor) && !(unwrapped instanceof GlassSourceBitmap)) {
                // the source records into its drawables and tells them when to record again
                if (renderNodeImpl == null) {
                    renderNodeImpl = createRenderNodeImpl();
                }
                newImpl = renderNodeImpl;
            } else {
                newImpl = directImpl(unwrapped);
            }
            if (renderNodeImpl != null) {
                renderNodeImpl.setLiquidGlassEnabled(newImpl == renderNodeImpl && isLiquidGlassEffectEnabled());
            }
            if (impl != newImpl && impl != null) {
                impl.discard();
            }
            impl = newImpl;
        }
        return impl;
    }

    /** The implementation drawing the source directly. */
    private Impl directImpl(GlassSource source) {
        source = unwrap(source);
        if (Color.alpha(backgroundColor) == 255 || source instanceof GlassSourceColor) {
            return colorImpl;
        }
        if (source instanceof GlassSourceBitmap) {
            if (bitmapImpl == null) {
                bitmapImpl = new ImplBitmap();
            }
            return bitmapImpl;
        }
        if (canvasImpl == null) {
            canvasImpl = new ImplCanvas();
        }
        return canvasImpl;
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private Impl createRenderNodeImpl() {
        final Impl impl = new ImplRenderNode();
        impl.setClipToOutline(clipToOutline);
        impl.setAlpha(getAlpha() / 255f);
        impl.onBoundPropsChanged();
        return impl;
    }

    private abstract static class Impl {
        abstract void draw(Canvas canvas, GlassSource source);

        void discard() {

        }

        /* The render node implementation's own */

        void setClipToOutline(boolean clipToOutline) {

        }

        void setAlpha(float alpha) {

        }

        void invalidate() {

        }

        /** A generic content invalidation (not a motion nor a changed value): see ImplRenderNode. */
        void invalidateSoft() {
            invalidate();
        }

        boolean hasDisplayList() {
            return true;
        }

        void record() {

        }

        void setLiquidGlassEnabled(boolean enabled) {

        }

        void onBoundPropsChanged() {

        }

        void onColorsChanged() {

        }
    }

    /** An opaque tint or a color source: the fill and the shadow as a nine-patch, baked once per color. */
    private final class ImplColor extends Impl {
        private final Blur3HashImpl hashBuilder = new Blur3HashImpl();
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect ninePatchPadding = new Rect();
        private NinePatchDrawable ninePatch;
        private long ninePatchHash;
        private final Bitmap[] ninePatchRef = new Bitmap[1];

        @Override
        void draw(Canvas canvas, GlassSource source) {
            final GlassSource unwrapped = unwrap(source);
            final int sourceColor = Color.alpha(backgroundColor) != 255 && unwrapped instanceof GlassSourceColor
                ? ((GlassSourceColor) unwrapped).getColor() : 0;
            drawFill(canvas, ColorUtils.compositeColors(backgroundColor, sourceColor));
        }

        /** The fill (may be transparent: the shadow alone) in the shape. */
        void drawFill(Canvas canvas, int fillColor) {
            if (Color.alpha(fillColor) == 0 && Color.alpha(shadowColor) == 0) {
                return;
            }
            if (boundProps.hasArrow()) {
                // not sliceable: the path with its shadow
                final float alpha = getAlpha() / 255f;
                arrowPaint.setColor(Theme.multAlpha(fillColor, alpha));
                final int shadow = Theme.multAlpha(shadowColor, alpha * shadowAlpha);
                if (Color.alpha(shadow) != 0) {
                    arrowPaint.setShadowLayer(shadowLayerRadius, shadowLayerDx, shadowLayerDy, shadow);
                } else {
                    arrowPaint.clearShadowLayer();
                }
                canvas.drawPath(boundProps.path, arrowPaint);
                return;
            }
            final NinePatchDrawable ninePatch = check(fillColor);
            final Rect b = boundProps.boundsWithPadding;
            ninePatch.setBounds(
                b.left - ninePatchPadding.left,
                b.top - ninePatchPadding.top,
                b.right + ninePatchPadding.right,
                b.bottom + ninePatchPadding.bottom
            );
            ninePatch.setAlpha(getAlpha());
            ninePatch.draw(canvas);
        }

        /** The fill (may be transparent) with the shadow, for the current radii and shadow. */
        NinePatchDrawable check(int fillColor) {
            hashBuilder.start();
            hashBuilder.add(fillColor);
            hashBuilder.add(shadowColor);
            hashBuilder.add(boundProps.radii);
            hashBuilder.addF(shadowLayerRadius);
            hashBuilder.addF(shadowLayerDx);
            hashBuilder.addF(shadowLayerDy);
            final long hash = hashBuilder.get();

            if (ninePatch == null || ninePatchHash != hash) {
                ninePatchHash = hash;
                final int colorHint = Color.alpha(fillColor) == 255 ? fillColor : NinePatchBuilder.NO_COLOR;
                ninePatch = NinePatchBuilder.createNinePatch(
                    ninePatchRef,
                    fillColor,
                    boundProps.radii,
                    shadowLayerRadius,
                    shadowColor,
                    shadowLayerDx,
                    shadowLayerDy,
                    colorHint
                );
                ninePatch.getPadding(ninePatchPadding);
            }
            return ninePatch;
        }
    }

    /** A bitmap source: its shader in the shape, over the shadow of a transparent nine-patch. */
    private final class ImplBitmap extends Impl {
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix shaderMatrix = new Matrix();
        private WeakReference<Bitmap> bitmapInShader = new WeakReference<>(null);
        private @Nullable BitmapShader bitmapShader;

        {
            bitmapPaint.setFilterBitmap(true);
        }

        @Override
        void draw(Canvas canvas, GlassSource s) {
            final GlassSourceBitmap source = (GlassSourceBitmap) unwrap(s);
            final int alpha = getAlpha();
            final Bitmap newBitmap = source.getBitmap();
            if (newBitmap != bitmapInShader.get()) {
                bitmapInShader = new WeakReference<>(newBitmap);
                if (newBitmap != null && !newBitmap.isRecycled()) {
                    bitmapShader = new BitmapShader(newBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    bitmapPaint.setShader(bitmapShader);
                } else {
                    bitmapShader = null;
                    bitmapPaint.setShader(null);
                }
            }

            if (Color.alpha(shadowColor) > 0) {
                colorImpl.drawFill(canvas, 0);
            }

            if (bitmapShader != null && newBitmap != null && !newBitmap.isRecycled() && alpha > 0) {
                shaderMatrix.set(source.getMatrix());
                shaderMatrix.postTranslate(-getSourceOffsetX(), -getSourceOffsetY());
                bitmapShader.setLocalMatrix(shaderMatrix);
                bitmapPaint.setAlpha(alpha);
                boundProps.draw(canvas, bitmapPaint);
            }

            final int backgroundColor = Theme.multAlpha(BlurredBackgroundDrawable.this.backgroundColor, alpha / 255f);
            if (Color.alpha(backgroundColor) > 0) {
                fillPaint.setColor(backgroundColor);
                boundProps.draw(canvas, fillPaint);
            }
        }
    }

    /** Any source: drawn into the shape on every draw, under the tint. */
    private final class ImplCanvas extends Impl {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        {
            shadowPaint.setColor(0);
        }

        @Override
        void draw(Canvas canvas, GlassSource source) {
            final int alpha = getAlpha();
            if (alpha == 0) {
                return;
            }

            final int backgroundColor = Theme.multAlpha(BlurredBackgroundDrawable.this.backgroundColor, alpha / 255f);
            if (Color.alpha(shadowColor) > 0 && alpha == 255 && shadowAlpha > 0) {
                shadowPaint.setShadowLayer(shadowLayerRadius, shadowLayerDx, shadowLayerDy, Theme.multAlpha(shadowColor, shadowAlpha));
                boundProps.drawShadows(canvas, shadowPaint, inAppKeyboardOptimization);
            }

            final Rect b = boundProps.boundsWithPadding;
            final float sL = b.left + getSourceOffsetX();
            final float sT = b.top + getSourceOffsetY();
            final float sR = b.right + getSourceOffsetX();
            final float sB = b.bottom + getSourceOffsetY();

            final boolean needSaveLayer = alpha != 255;
            if (needSaveLayer) {
                canvas.saveLayerAlpha(b.left, b.top, b.right, b.bottom, alpha);
            }

            canvas.save();
            canvas.clipPath(boundProps.path);
            canvas.translate(b.left, b.top);
            canvas.translate(-sL, -sT);
            source.draw(canvas, sL, sT, sR, sB);
            canvas.restore();

            if (Color.alpha(backgroundColor) > 0) {
                fillPaint.setColor(backgroundColor);
                boundProps.draw(canvas, fillPaint);
            }

            if (needSaveLayer) {
                canvas.restore();
            }
        }
    }

    /**
     * A source that keeps track of its drawables (Android 10+): recorded into a render node, recorded again when the
     * source, the bounds, the position or the colors change. The liquid glass effect works on the recorded source.
     */
    @RequiresApi(api = Build.VERSION_CODES.Q)
    private final class ImplRenderNode extends Impl {
        // a 1dp blur in the design
        private final float OUTLINE_SHADOW_RADIUS = dpf2(0.55f);

        private final Outline outline = new Outline();
        private final Rect outlineRect = new Rect();
        private final RenderNode renderNode = new RenderNode("BlurredNode");
        private final RenderNode renderNodeFill = new RenderNode("BlurredFill");
        private final Paint paintShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private LiquidGlassEffect liquidGlassEffect;
        /** The bar-ness the effect was made for (see lguiBar). */
        private boolean liquidGlassEffectBar;
        private boolean invalidated = true;

        /*
         * Liquid Glass UI on a bar: its glass is rendered once into a bitmap (rest glass) at ≤ 2 px
         * per dp, and the bitmap drawn, so that the heavy material does not run again on every frame
         * the page moves behind it. Taken again when the page changed (LguiBackdrop), at most every
         * RECAPTURE_MS, and once more when it rests.
         */
        private Bitmap lguiRestBitmap;
        private long lguiRestTakenAt;
        private boolean lguiRestFailed;
        private float lguiFillScale = 1f, lguiFillTx, lguiFillTy;
        private final Paint lguiBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        /** The size of the glass the picture was taken at, and of the last record. */
        private int lguiRestW, lguiRestH, lguiLastW, lguiLastH;
        private long lguiLastRecordAt;
        /*
         * smart-31: one pending retake at most, armed only by a record() that was turned away
         * (too soon after the last picture) or drew the live glass (the bar changing size). It is
         * never armed by a draw, so a bar at rest draws its bitmap and nothing else, every frame.
         */
        private boolean lguiRetakePosted;
        /**
         * A new picture is wanted: something asked for the glass again (invalidate(): the page
         * moved, colours, bounds, settings). A record() nobody asked for (the engine re-recording
         * display lists) keeps the picture it has.
         */
        private boolean lguiWant = true;
        /** The bitmap's own placement (it may be of an earlier, lower-res record). */
        private float lguiRestScale = 1f, lguiRestTx, lguiRestTy;
        /*
         * smart-32: while the page moves the picture is taken at 1 px per dp (lguiLowRes) and
         * asynchronously (LguiBackdrop.AsyncShot), the bar keeping its last picture until the new
         * one is back; once the page rests one more at the full 2 px per dp (lguiFullRetake).
         */
        private boolean lguiRestLowRes;
        private boolean lguiForceFull;
        private LguiBackdrop.AsyncShot lguiAsync;
        /** smart-39: the 1 px per dp pictures get a reader of their own (no reader made again on each switch). */
        private LguiBackdrop.AsyncShot lguiAsyncLow;
        /** smart-39: a request still on its way (≤ this long): no second one, the next one when it is back. */
        private static final long SHOT_IN_FLIGHT_MAX_NS = 1500_000_000L;

        private boolean lguiShotInFlight() {
            return lguiShotPending && lguiShotAskedAt != 0 && System.nanoTime() - lguiShotAskedAt < SHOT_IN_FLIGHT_MAX_NS;
        }
        private int lguiShotToken;
        private int lguiShotW, lguiShotH;
        private float lguiShotScale = 1f, lguiShotTx, lguiShotTy;
        private boolean lguiShotLowRes;
        private boolean lguiFullPosted;
        /** A 1 px per dp picture was asked for: one at full res is owed once the page rests. */
        private boolean lguiNeedFull;
        /** An asked picture not back yet (since lguiRestTakenAt). */
        private boolean lguiShotPending;
        private long lguiShotAskedAt;
        /** smart-38: the folder tabs' track takes a picture no more often than this, and none while the page moves. */
        private static final long TAB_TRACK_MIN_GAP_MS = 600;
        private final LguiBackdrop.AsyncShot.Callback lguiShotCallback = (bitmap, token) -> {
            if (token != lguiShotToken || !isLguiBar()) {
                return;
            }
            lguiShotPending = false;
            if (lguiShotAskedAt != 0) {
                tw.nekomimi.nekogram.glass.LguiDebug.time(lguiFloating ? tw.nekomimi.nekogram.glass.LguiDebug.T_BAR_SHOT : tw.nekomimi.nekogram.glass.LguiDebug.T_TAB_SHOT, System.nanoTime() - lguiShotAskedAt);
                lguiShotAskedAt = 0;
            }
            lguiRestBitmap = bitmap;
            lguiRestW = lguiShotW;
            lguiRestH = lguiShotH;
            lguiRestScale = lguiShotScale;
            lguiRestTx = lguiShotTx;
            lguiRestTy = lguiShotTy;
            lguiRestLowRes = lguiShotLowRes;
            // draw it: record() keeps it (nothing new asked for) and records the bitmap
            invalidated = true;
            invalidateSelf();
        };
        private final Runnable lguiFullRetake = new Runnable() {
            @Override
            public void run() {
                lguiFullPosted = false;
                if (!isLguiBar() || !lguiNeedFull) {
                    return;
                }
                final long since = android.os.SystemClock.uptimeMillis() - LguiBackdrop.lastChangeAt();
                if (since < LguiBackdrop.MOTION_MS) {
                    postLguiFull(LguiBackdrop.MOTION_MS - since + 10);
                    return;
                }
                lguiForceFull = true;
                lguiWant = true;
                invalidated = true;
                invalidateSelf();
            }
        };

        private void postLguiFull(long delay) {
            if (!lguiFullPosted) {
                lguiFullPosted = true;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(lguiFullRetake, Math.max(1, delay));
            }
        }

        private final Runnable lguiRetake = () -> {
            lguiRetakePosted = false;
            if (isLguiBar()) {
                invalidated = true;
                lguiWant = true;
                invalidateSelf();
            }
        };

        private void postLguiRetake(long delay) {
            if (!lguiRetakePosted) {
                lguiRetakePosted = true;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(lguiRetake, Math.max(1, delay));
            }
        }

        private boolean isLguiBar() {
            return liquidGlassEffect != null && Build.VERSION.SDK_INT >= 33 && liquidGlassEffect.isLgui();
        }
        private boolean clipToOutline = true;
        private final RectF sourceBounds = new RectF();

        /** How much the lens is downsampled: as the source is. */
        private int getLensDownsample() {
            if (liquidGlassEffect == null || Build.VERSION.SDK_INT < 33 || !(source instanceof GlassFadeBlurredDrawable.GlassFadeDownsampledSource)) {
                return 1;
            }
            final GlassFadeBlurredDrawable.GlassFadeDownsampledSource downsampled = (GlassFadeBlurredDrawable.GlassFadeDownsampledSource) source;
            if (!downsampled.isDownsampledSourceSupported()) {
                return 1;
            }
            return Math.max(downsampled.getDownsample(), 1);
        }

        ImplRenderNode() {
            renderNode.setClipToOutline(true);
            renderNode.setClipToBounds(true);
            paintShadow.setColor(0);
        }

        @Override
        void setClipToOutline(boolean clipToOutline) {
            this.clipToOutline = clipToOutline;
            // the arrow's path is not an outline every Android clips by: the canvas clips it
            renderNode.setClipToOutline(clipToOutline && !boundProps.hasArrow());
        }

        @Override
        void setAlpha(float alpha) {
            renderNode.setAlpha(alpha);
        }

        @Override
        void invalidate() {
            invalidated = true;
            lguiWant = true;
        }

        /*
         * smart-33: generic content invalidations no longer have a Liquid Glass UI bar's heavy glass
         * pictured at once: one picture once they have been quiet CONTENT_QUIET_MS (or after
         * CONTENT_MAX_WAIT_MS of no quiet), at most once per CONTENT_MIN_GAP_MS. Other glass as before.
         */
        private long lguiSoftAt, lguiSoftFirstAt, lguiSoftDoneAt;
        private boolean lguiSoftPosted;
        private final Runnable lguiSoftRun = new Runnable() {
            @Override
            public void run() {
                lguiSoftPosted = false;
                if (!isLguiBar()) {
                    return;
                }
                final long now = android.os.SystemClock.uptimeMillis();
                final long wait = Math.max(
                    Math.min(lguiSoftAt + LguiBackdrop.CONTENT_QUIET_MS, lguiSoftFirstAt + LguiBackdrop.CONTENT_MAX_WAIT_MS) - now,
                    lguiSoftDoneAt + LguiBackdrop.CONTENT_MIN_GAP_MS - now);
                if (wait > 0) {
                    lguiSoftPosted = true;
                    org.telegram.messenger.AndroidUtilities.runOnUIThread(this, wait);
                    return;
                }
                lguiSoftDoneAt = now;
                lguiWant = true;
                invalidated = true;
                invalidateSelf();
            }
        };

        @Override
        void invalidateSoft() {
            if (!isLguiBar() || lguiRestBitmap == null || lguiRestFailed) {
                invalidate();
                return;
            }
            lguiSoftAt = android.os.SystemClock.uptimeMillis();
            if (!lguiSoftPosted) {
                lguiSoftPosted = true;
                lguiSoftFirstAt = lguiSoftAt;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(lguiSoftRun, LguiBackdrop.CONTENT_QUIET_MS);
            }
        }

        /** smart-33: what the bar's picture was taken for; an unchanged setter is a no-op. */
        private float[] lguiPropsSig;
        private final float[] lguiPropsSigNow = new float[34];
        private boolean lguiColorSigSet;
        private int lguiColorSig;

        private boolean boundPropsUnchanged() {
            final Props p = boundProps;
            final float[] k = lguiPropsSigNow;
            final Rect b = p.boundsWithPadding;
            int i = 0;
            k[i++] = b.left; k[i++] = b.top; k[i++] = b.right; k[i++] = b.bottom;
            k[i++] = p.body.left; k[i++] = p.body.top; k[i++] = p.body.right; k[i++] = p.body.bottom;
            for (int j = 0; j < 8; j++) {
                k[i++] = p.radii[j];
                k[i++] = p.shaderRadii[j];
            }
            k[i++] = p.liquidThickness;
            k[i++] = p.liquidIntensity;
            k[i++] = p.liquidIndex;
            k[i++] = p.arrowSide;
            k[i++] = p.arrowPosition;
            k[i++] = p.arrowHeight;
            k[i++] = p.arrowTipRadius;
            k[i++] = p.arrowFilletRadius;
            k[i++] = clipToOutline ? 1 : 0;
            k[i++] = 0;
            final boolean same = lguiPropsSig != null && Arrays.equals(lguiPropsSig, k);
            if (!same) {
                if (lguiPropsSig == null) {
                    lguiPropsSig = new float[k.length];
                } else if (lguiPropsSig[2] - lguiPropsSig[0] != k[2] - k[0] || lguiPropsSig[3] - lguiPropsSig[1] != k[3] - k[1]) {
                    // a size change: a real trigger
                    LguiBackdrop.resume();
                }
                System.arraycopy(k, 0, lguiPropsSig, 0, k.length);
            }
            return same;
        }

        @Override
        boolean hasDisplayList() {
            // smart-37: a debug-flat glass never records its node; without this the engine saw
            // "visible without a display list" on every frame (FLAG_INVALIDATED_POSITIONS each frame)
            return renderNode.hasDisplayList() || debugFlat();
        }

        @Override
        void setLiquidGlassEnabled(boolean enabled) {
            if (enabled == (liquidGlassEffect != null) || Build.VERSION.SDK_INT < 33) {
                return;
            }
            lguiWant = true;
            if (enabled) {
                liquidGlassEffect = new LiquidGlassEffect(renderNodeFill, liquidGlassEffectBar = lguiBar);
            } else {
                liquidGlassEffect = null;
                renderNodeFill.setRenderEffect(null);
            }
            invalidated = true;
        }

        @Override
        void onBoundPropsChanged() {
            // smart-33: setRadius/setPadding/setThickness/setIntensity with the values it has: nothing to do
            if (boundPropsUnchanged() && isLguiBar() && renderNode.hasDisplayList()) {
                return;
            }
            final Rect b = boundProps.boundsWithPadding;
            outlineRect.set(0, 0, b.width(), b.height());
            getOutline(outline, outlineRect, boundProps.radii);
            outline.setAlpha(1);

            if (!b.isEmpty()) {
                renderNodeFill.setPosition(0, 0, b.width(), b.height());
                renderNode.setPosition(0, 0, b.width(), b.height());
                renderNode.setOutline(outline);
                renderNode.setClipToOutline(clipToOutline && !boundProps.hasArrow());
                invalidated = true;
                lguiWant = true;
            }
        }

        @Override
        void onColorsChanged() {
            // smart-33: updateColors() with the same tint (MainTabsActivity.blur3_updateColors): nothing to do
            // (only the tint is in the bar's picture; shadows and strokes are drawn live)
            final boolean same = lguiColorSigSet && lguiColorSig == backgroundColor;
            lguiColorSigSet = true;
            lguiColorSig = backgroundColor;
            if (same && isLguiBar() && renderNode.hasDisplayList()) {
                return;
            }
            invalidated = true;
            lguiWant = true;
        }

        @Override
        void record() {
            invalidated = false;
            if (liquidGlassEffect != null && Build.VERSION.SDK_INT >= 33 && liquidGlassEffectBar != lguiBar) {
                renderNodeFill.setRenderEffect(null);
                liquidGlassEffect = new LiquidGlassEffect(renderNodeFill, liquidGlassEffectBar = lguiBar);
                lguiRestBitmap = null;
            }
            final Rect b = boundProps.boundsWithPadding;
            final float sL = b.left + getSourceOffsetX();
            final float sT = b.top + getSourceOffsetY();
            final float sR = b.right + getSourceOffsetX();
            final float sB = b.bottom + getSourceOffsetY();

            // the lens works in the pixels of the source, on their grid, as a progressive blur does
            final int downsample = getLensDownsample();
            final float originX, originY;
            if (downsample > 1) {
                final GlassFadeBlurredDrawable.GlassFadeDownsampledSource downsampled = (GlassFadeBlurredDrawable.GlassFadeDownsampledSource) source;
                originX = GlassFadeBlurredDrawable.alignDownsampleOrigin(sL, downsampled.getDownsampleOffsetX(), downsample) - downsample;
                originY = GlassFadeBlurredDrawable.alignDownsampleOrigin(sT, downsampled.getDownsampleOffsetY(), downsample) - downsample;
                renderNodeFill.setPosition(0, 0,
                    (int) Math.ceil((sR - originX) / downsample) + 1,
                    (int) Math.ceil((sB - originY) / downsample) + 1);
            } else {
                originX = sL;
                originY = sT;
                renderNodeFill.setPosition(0, 0, b.width(), b.height());
            }
            // Liquid Glass UI on a bar: the material at no more than 2 px per dp (the source's DPR cap)
            final boolean lguiBarNow = isLguiBar();
            final long lguiNow = android.os.SystemClock.uptimeMillis();
            // smart-32: while the page moves (or the bar changes size) 1 px per dp, at rest 2
            final boolean lguiSizeMoving = (b.width() != lguiLastW || b.height() != lguiLastH)
                && lguiNow - lguiLastRecordAt < LguiBackdrop.RECAPTURE_MS;
            final boolean lguiLowRes = lguiBarNow && !lguiForceFull && (LguiBackdrop.isMoving() || lguiSizeMoving);
            final float lguiScale = lguiBarNow && downsample <= 1
                ? Math.max(1f, org.telegram.messenger.AndroidUtilities.density / (lguiLowRes ? 1f : 2f)) : 0f;
            if (lguiScale > 1f) {
                renderNodeFill.setPosition(0, 0,
                    Math.max(1, (int) Math.ceil(b.width() / lguiScale)),
                    Math.max(1, (int) Math.ceil(b.height() / lguiScale)));
            }
            final float fillScale = lguiScale > 1f ? lguiScale : downsample;
            renderNodeFill.setPivotX(0f);
            renderNodeFill.setPivotY(0f);
            renderNodeFill.setScaleX(fillScale);
            renderNodeFill.setScaleY(fillScale);
            renderNodeFill.setTranslationX(originX - sL);
            renderNodeFill.setTranslationY(originY - sT);
            lguiFillScale = fillScale;
            lguiFillTx = originX - sL;
            lguiFillTy = originY - sT;
            if (lguiBarNow && Build.VERSION.SDK_INT >= 33) {
                liquidGlassEffect.setLguiScale(lguiScale > 1f ? lguiScale : 0f);
            }

            if (liquidGlassEffect != null && Build.VERSION.SDK_INT >= 33) {
                final RectF body = boundProps.body;
                final int thickness = Math.max(Math.min(
                    boundProps.liquidThickness <= 0 ? dp(11) : boundProps.liquidThickness,
                    (int) (Math.min(body.width(), body.height()) / 5)), 1);

                if (boundProps.hasArrow()) {
                    // the stripe the arrow changes, with the lens' band past its fillets, but clear of the corners
                    final float stripe = Math.max(boundProps.arrowHalfBase, Math.min(boundProps.arrowHalfBase + thickness + 1,
                        Math.min(boundProps.arrowFreeStart, boundProps.arrowFreeEnd)));
                    liquidGlassEffect.setArrow(
                        boundProps.arrowAxisX() - body.centerX(), boundProps.arrowAxisY() - body.centerY(),
                        boundProps.arrowDirX(), boundProps.arrowDirY(),
                        boundProps.arrowHeight, Math.min(boundProps.arrowTipRadius, boundProps.arrowHeight), boundProps.arrowFilletRadius,
                        stripe);
                } else {
                    liquidGlassEffect.clearArrow();
                }
                liquidGlassEffect.setLguiFloating(lguiFloating);
                liquidGlassEffect.update(
                    body.width(), body.height(),
                    body.left - b.left, body.top - b.top,
                    boundProps.shaderRadii[0], boundProps.shaderRadii[2], boundProps.shaderRadii[4], boundProps.shaderRadii[6],
                    thickness,
                    boundProps.liquidIntensity,
                    boundProps.liquidIndex,
                    backgroundColor,
                    originX - sL, originY - sT,
                    downsample
                );
            }

            // Liquid Glass UI on a bar: what this record does with the glass (see lguiRestBitmap)
            final long now = lguiNow;
            final boolean lguiPictured = lguiBarNow && !lguiRestFailed && Color.alpha(backgroundColor) != 255;
            // the bar changing size frame after frame (an animation): the live glass until it stops
            final boolean lguiLive = lguiPictured
                && (b.width() != lguiLastW || b.height() != lguiLastH)
                && now - lguiLastRecordAt < tw.nekomimi.nekogram.glass.LguiBackdrop.RECAPTURE_MS;
            // a picture of this size that nobody asked to be taken again, or one taken a moment
            // ago: keep it (in the second case take the next one a little later)
            final boolean lguiTooSoon = now - lguiRestTakenAt < tw.nekomimi.nekogram.glass.LguiBackdrop.RECAPTURE_MS;
            boolean lguiKeep = lguiPictured && !lguiLive && lguiRestBitmap != null
                && b.width() == lguiRestW && b.height() == lguiRestH
                && (!lguiWant || lguiTooSoon);
            if (!lguiKeep && lguiPictured && !lguiLive && lguiRestBitmap != null
                    && b.width() == lguiRestW && b.height() == lguiRestH && lguiShotInFlight()) {
                // smart-39: a picture is on its way: the last one meanwhile, nothing recorded (lguiWant kept)
                lguiKeep = true;
            }
            if (lguiPictured && !lguiKeep && !lguiLive && lguiRestBitmap != null
                    && b.width() == lguiRestW && b.height() == lguiRestH
                    && !lguiShotInFlight()) {
                // smart-33: a heavy picture of a glass that has one of its size
                final boolean syncOnly = Build.VERSION.SDK_INT < 29 || (lguiAsync != null && lguiAsync.isFailed()) || (lguiAsyncLow != null && lguiAsyncLow.isFailed());
                if (syncOnly && lguiLowRes) {
                    // the synchronous fallback stalls the UI thread: none while scrolling, one when it rests
                    lguiKeep = true;
                    lguiWant = false;
                    lguiNeedFull = true;
                    postLguiFull(LguiBackdrop.MOTION_MS + 10);
                } else if (!LguiBackdrop.admitCapture()) {
                    // failsafe: asked for too often at rest, the last picture until a real trigger
                    lguiKeep = true;
                    lguiWant = false;
                }
            }
            // smart-38: the folder tabs' track (the hybrid glass that is not floating) takes no picture
            // while the page moves under it: each one runs the full material over the whole strip and
            // stalled every frame (~400 ms) on device. The last picture is kept; one when it rests.
            if (lguiPictured && !lguiKeep && !lguiFloating && !lguiForceFull && !lguiLive
                    && lguiRestBitmap != null && b.width() == lguiRestW && b.height() == lguiRestH
                    && (LguiBackdrop.isMoving() || lguiSizeMoving || now - lguiRestTakenAt < TAB_TRACK_MIN_GAP_MS)) {
                lguiKeep = true;
                lguiWant = false;
                lguiNeedFull = true;
                postLguiFull(Math.max(LguiBackdrop.MOTION_MS + 10, TAB_TRACK_MIN_GAP_MS - (now - lguiRestTakenAt)));
                tw.nekomimi.nekogram.glass.LguiDebug.tabKeep++;
            }
            lguiLastRecordAt = now;
            lguiLastW = b.width();
            lguiLastH = b.height();

            Canvas c;
            if (liquidGlassEffect != null && Build.VERSION.SDK_INT >= 33 && liquidGlassEffect.isLgui()) {
                if (lguiKeep) {
                    // (nothing is recorded: the node is drawn only into the next picture)
                    if (lguiWant) {
                        postLguiRetake(tw.nekomimi.nekogram.glass.LguiBackdrop.RECAPTURE_MS - (now - lguiRestTakenAt));
                    }
                } else
                // Liquid Glass UI: the page's picture as a mip chain, the glass read from it
                liquidGlassEffect.recordLgui(pc -> {
                    if (lguiScale > 1f) {
                        pc.save();
                        pc.scale(1f / lguiScale, 1f / lguiScale);
                        pc.translate(-sL, -sT);
                        source.draw(pc, sL, sT, sR, sB);
                        pc.restore();
                    } else if (downsample > 1) {
                        sourceBounds.set(sL, sT, sR, sB);
                        ((GlassFadeBlurredDrawable.GlassFadeDownsampledSource) source).drawDownsampled(pc, sourceBounds, downsample, originX, originY);
                    } else {
                        pc.save();
                        pc.translate(-sL, -sT);
                        source.draw(pc, sL, sT, sR, sB);
                        pc.restore();
                    }
                });
            } else {
            c = renderNodeFill.beginRecording();
            if (downsample > 1) {
                sourceBounds.set(sL, sT, sR, sB);
                ((GlassFadeBlurredDrawable.GlassFadeDownsampledSource) source).drawDownsampled(c, sourceBounds, downsample, originX, originY);
            } else {
                c.save();
                c.translate(-sL, -sT);
                source.draw(c, sL, sT, sR, sB);
                c.restore();
            }
            renderNodeFill.endRecording();
            }

            // Liquid Glass UI on a bar: the picture of its glass, taken now (see lguiRestBitmap)
            Bitmap rest = null;
            if (lguiKeep) {
                rest = lguiRestBitmap;
            } else if (lguiLive) {
                // one picture when it stops
                postLguiRetake(tw.nekomimi.nekogram.glass.LguiBackdrop.RECAPTURE_MS + 16);
            } else if (lguiPictured) {
                // (the node also holds the mip chain right of and below the glass: only the glass is pictured)
                final int snapW = Math.max(1, Math.min(renderNodeFill.getWidth(), (int) Math.ceil((b.width() - lguiFillTx) / lguiFillScale) + 1));
                final int snapH = Math.max(1, Math.min(renderNodeFill.getHeight(), (int) Math.ceil((b.height() - lguiFillTy) / lguiFillScale) + 1));
                // smart-32: asked of a renderer of its own, the bar drawing its last picture until it is back
                boolean asked = false;
                // smart-39: one request at a time, also while the page moves (a wanted one follows when it is back)
                final boolean inFlight = lguiShotInFlight();
                final boolean wantAfter = inFlight && lguiWant;
                if (inFlight) {
                    // (asked already, nothing new since: wait for it, the live glass meanwhile)
                    asked = true;
                } else if (Build.VERSION.SDK_INT >= 29) {
                    if (lguiLowRes ? lguiAsyncLow == null : lguiAsync == null) {
                        if (lguiLowRes) {
                            lguiAsyncLow = new LguiBackdrop.AsyncShot();
                        } else {
                            lguiAsync = new LguiBackdrop.AsyncShot();
                        }
                    }
                    final LguiBackdrop.AsyncShot shot = lguiLowRes ? lguiAsyncLow : lguiAsync;
                    if (!shot.isFailed()) {
                        asked = shot.request(renderNodeFill, snapW, snapH, lguiFillScale, lguiFillTx, lguiFillTy, ++lguiShotToken, lguiShotCallback);
                    }
                }
                if (inFlight) {
                    rest = lguiRestBitmap != null && b.width() == lguiRestW && b.height() == lguiRestH ? lguiRestBitmap : null;
                } else if (asked) {
                    lguiShotPending = true;
                    lguiShotAskedAt = System.nanoTime();
                    lguiShotW = b.width();
                    lguiShotH = b.height();
                    lguiShotScale = lguiFillScale;
                    lguiShotTx = lguiFillTx;
                    lguiShotTy = lguiFillTy;
                    lguiShotLowRes = lguiLowRes;
                    // the last picture meanwhile (none of this size yet: the live glass, this once)
                    rest = lguiRestBitmap != null && b.width() == lguiRestW && b.height() == lguiRestH ? lguiRestBitmap : null;
                    tw.nekomimi.nekogram.glass.LguiBackdrop.watch(lguiBackdropWatcher);
                } else {
                    rest = tw.nekomimi.nekogram.glass.LguiBackdrop.snapshot(renderNodeFill, snapW, snapH, lguiFillScale, lguiFillTx, lguiFillTy);
                    if (rest == null) {
                        // keep the live glass (smart-29) where the picture cannot be taken
                        lguiRestFailed = true;
                    } else {
                        tw.nekomimi.nekogram.glass.LguiBackdrop.watch(lguiBackdropWatcher);
                        lguiRestW = b.width();
                        lguiRestH = b.height();
                        lguiRestScale = lguiFillScale;
                        lguiRestTx = lguiFillTx;
                        lguiRestTy = lguiFillTy;
                        lguiRestLowRes = lguiLowRes;
                    }
                }
                if (!inFlight) {
                    lguiRestTakenAt = now;
                    lguiNeedFull = lguiLowRes;
                    lguiForceFull = false;
                }
                lguiWant = wantAfter;
                if (lguiLowRes) {
                    // the full picture once the page rests
                    postLguiFull(LguiBackdrop.MOTION_MS + 10);
                }
            }
            if (!lguiKeep) {
                lguiRestBitmap = rest != null ? rest : (lguiPictured && !lguiLive ? lguiRestBitmap : null);
            }

            c = renderNode.beginRecording();
            if (Color.alpha(backgroundColor) == 255) {
                // nothing shows through an opaque tint (the glass without blur)
                c.drawColor(backgroundColor);
            } else if (rest != null) {
                c.save();
                c.translate(lguiRestTx, lguiRestTy);
                c.scale(lguiRestScale, lguiRestScale);
                c.drawBitmap(rest, 0, 0, lguiBitmapPaint);
                c.restore();
            } else {
                c.drawRenderNode(renderNodeFill);
                if (liquidGlassEffect == null && Color.alpha(backgroundColor) != 0) {
                    c.drawColor(backgroundColor);
                }
            }
            renderNode.endRecording();
        }

        // smart-34 debug: this glass replaced by a flat fill (no shader, no blur, no capture)
        private boolean debugFlat() {
            if (liquidGlassEffect == null || Build.VERSION.SDK_INT < 33) {
                return false;
            }
            if (liquidGlassEffect.isLgui()) {
                return lguiFloating ? tw.nekomimi.nekogram.glass.LguiDebug.flatBar() : tw.nekomimi.nekogram.glass.LguiDebug.flatTabs();
            }
            return liquidGlassEffect.isLguiRest() && tw.nekomimi.nekogram.glass.LguiDebug.flatOther();
        }

        private final android.graphics.Path debugFlatPath = new android.graphics.Path();
        private final Paint debugFlatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        void draw(Canvas canvas, GlassSource source) {
            if (!isLguiBar()) {
                drawImpl(canvas, source);
                return;
            }
            final long t0 = System.nanoTime();
            try {
                drawImpl(canvas, source);
            } finally {
                tw.nekomimi.nekogram.glass.LguiDebug.time(lguiFloating ? tw.nekomimi.nekogram.glass.LguiDebug.T_BAR_DRAW : tw.nekomimi.nekogram.glass.LguiDebug.T_TAB_DRAW, System.nanoTime() - t0);
            }
        }

        private void drawImpl(Canvas canvas, GlassSource source) {
            if (debugFlat()) {
                debugFlatPath.rewind();
                if (boundProps.hasArrow()) {
                    debugFlatPath.addPath(boundProps.path);
                } else {
                    debugFlatPath.addRoundRect(boundProps.body, boundProps.shaderRadii, android.graphics.Path.Direction.CW);
                }
                debugFlatPaint.setColor(tw.nekomimi.nekogram.glass.LguiDebug.flatColor(backgroundColor));
                debugFlatPaint.setAlpha(Math.round(debugFlatPaint.getAlpha() * Math.max(0f, Math.min(1f, renderNode.getAlpha()))));
                canvas.drawPath(debugFlatPath, debugFlatPaint);
                invalidated = true;
                return;
            }
            if (!renderNode.hasDisplayList() || invalidated) {
                final boolean lguiTimed = isLguiBar();
                final long tr = lguiTimed ? System.nanoTime() : 0;
                if (lguiTimed) {
                    tw.nekomimi.nekogram.glass.LguiDebug.barRecord++;
                }
                record();
                if (lguiTimed) {
                    tw.nekomimi.nekogram.glass.LguiDebug.time(lguiFloating ? tw.nekomimi.nekogram.glass.LguiDebug.T_BAR_REC : tw.nekomimi.nekogram.glass.LguiDebug.T_TAB_REC, System.nanoTime() - tr);
                }
            }

            final int color = Theme.multAlpha(shadowColor, renderNode.getAlpha() * shadowAlpha);
            if (Color.alpha(color) != 0) {
                paintShadow.setShadowLayer(shadowLayerRadius, shadowLayerDx, shadowLayerDy, color);
                boundProps.drawShadows(canvas, paintShadow, inAppKeyboardOptimization);
            }
            final int outlineShadow = Theme.multAlpha(outlineShadowColor, renderNode.getAlpha() * shadowAlpha);
            if (Color.alpha(outlineShadow) != 0) {
                paintShadow.setShadowLayer(OUTLINE_SHADOW_RADIUS, 0, 0, outlineShadow);
                boundProps.drawShadows(canvas, paintShadow, inAppKeyboardOptimization);
            }

            final Rect b = boundProps.boundsWithPadding;
            canvas.save();
            if (boundProps.hasArrow()) {
                canvas.clipPath(boundProps.path);
            }
            canvas.translate(b.left, b.top);
            canvas.drawRenderNode(renderNode);
            canvas.restore();
        }

        @Override
        void discard() {
            renderNode.discardDisplayList();
            renderNodeFill.discardDisplayList();
            lguiRestBitmap = null;
            tw.nekomimi.nekogram.glass.LguiBackdrop.unwatch(lguiBackdropWatcher);
            org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(lguiRetake);
            lguiRetakePosted = false;
            org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(lguiFullRetake);
            lguiFullPosted = false;
            org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(lguiSoftRun);
            lguiSoftPosted = false;
            lguiPropsSig = null;
            lguiColorSigSet = false;
            lguiShotToken++;
            lguiShotPending = false;
            lguiNeedFull = false;
            if (Build.VERSION.SDK_INT >= 29) {
                if (lguiAsync != null) {
                    lguiAsync.release();
                    lguiAsync = null;
                }
                if (lguiAsyncLow != null) {
                    lguiAsyncLow.release();
                    lguiAsyncLow = null;
                }
            }
            lguiWant = true;
            invalidated = true;
        }
    }
}
