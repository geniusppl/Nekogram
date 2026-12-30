package tw.nekomimi.nekogram.bowel;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Draws a skin pack's shapes on a Canvas whose unit is one dp. Written from the published
 * format description (docs/skin-format.md), not from Bowel's renderer.
 */
public final class BowelRenderer {

    public interface Images {
        Bitmap image(String packId, String name);
    }

    /** Where and when we draw. */
    public static final class Scene {
        public float w, h;
        public boolean dark;
        public boolean tabBar = true;
        public boolean motion;
        public boolean on;
        public float time;
        public int phase;
        public float radius;
        public String lang = "en";
    }

    private static final class Ctx {
        float k = 1f;      // length multiplier of the frame
        float s = 1f;      // accumulated canvas scale, so that percentages stay shares of the area
        float alpha = 1f;
        int copy, seed;
        IdentityHashMap<JsonObject, Integer> slots;
        Map<String, JsonElement> params;
        int depth;

        Ctx child() {
            final Ctx c = new Ctx();
            c.k = k;
            c.s = s;
            c.alpha = alpha;
            c.copy = copy;
            c.seed = seed;
            c.slots = slots;
            c.params = params;
            c.depth = depth;
            return c;
        }
    }

    private final BowelPack pack;
    private final Images images;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, Path> paths = new HashMap<>();
    private Scene scene;

    public BowelRenderer(BowelPack pack, Images images) {
        this.pack = pack;
        this.images = images;
    }

    /** True if the layer must be repainted over time or has to hang over the content. */
    public static boolean isOverlayLayer(JsonObject layer) {
        final String motion = string(layer, "motion", "static");
        return !motion.equals("static") || string(layer, "id", "").startsWith("garland");
    }

    public void drawLayer(Canvas canvas, Scene scene, JsonObject layer) {
        this.scene = scene;
        if (!when(layer, null)) return;
        final Ctx ctx = new Ctx();
        final JsonObject scale = BowelPack.object(layer, "scale");
        if (scale != null) {
            final float dim = "height".equals(string(scale, "by", "width")) ? scene.h : scene.w;
            float k = dim / number(scale, "ref", 1000, ctx);
            k = Math.max(number(scale, "min", 0, ctx), Math.min(number(scale, "max", 1, ctx), k));
            ctx.k = k;
        }
        items(canvas, layer.getAsJsonArray("items"), ctx);
    }

    public void drawItems(Canvas canvas, Scene scene, JsonArray list) {
        this.scene = scene;
        if (list != null) items(canvas, list, new Ctx());
    }

    private void items(Canvas canvas, JsonArray list, Ctx ctx) {
        if (list == null || ctx.depth > 12) return;
        for (JsonElement e : list) {
            if (e.isJsonObject()) item(canvas, e.getAsJsonObject(), ctx);
        }
    }

    private boolean when(JsonObject o, Ctx ctx) {
        final JsonObject w = BowelPack.object(o, "when");
        if (w == null) return true;
        for (Map.Entry<String, JsonElement> e : w.entrySet()) {
            final JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "dark":
                    if (v.getAsBoolean() != scene.dark) return false;
                    break;
                case "minWidth":
                    if (scene.w < v.getAsFloat()) return false;
                    break;
                case "maxWidth":
                    if (scene.w >= v.getAsFloat()) return false;
                    break;
                case "minHeight":
                    if (scene.h < v.getAsFloat()) return false;
                    break;
                case "maxHeight":
                    if (scene.h >= v.getAsFloat()) return false;
                    break;
                case "platform":
                    if (!"mobile".equals(v.getAsString())) return false;
                    break;
                case "tabBar":
                    if (v.getAsBoolean() != scene.tabBar) return false;
                    break;
                case "motion":
                    if (v.getAsBoolean() != scene.motion) return false;
                    break;
                case "on":
                    if (v.getAsBoolean() != scene.on) return false;
                    break;
                case "cell":
                    return false;
                default:
                    break;
            }
        }
        return true;
    }

    private void item(Canvas canvas, JsonObject o, Ctx ctx) {
        if (!when(o, ctx)) return;
        final String kind = string(o, "kind", "");
        switch (kind) {
            case "scatter":
                scatter(canvas, o, ctx);
                return;
            case "along":
                along(canvas, o, ctx);
                return;
            default:
                break;
        }
        final JsonArray at = array(o, "at");
        final float x = at == null ? 0 : len(at.get(0), ctx, scene.w, 0);
        final float y = at == null ? 0 : len(at.get(1), ctx, scene.h, 0);
        final float rotate = number(o, "rotate", 0, ctx);
        final Ctx c = ctx.child();
        c.alpha *= number(o, "alpha", 1, ctx);
        if (c.alpha <= 0.004f) return;

        final boolean framed = kind.equals("group") || kind.equals("use") || kind.equals("path");
        float sx = 1, sy = 1;
        final JsonElement scale = o.has("scale") ? resolve(o.get("scale"), ctx) : null;
        if (scale != null) {
            if (scale.isJsonArray()) {
                sx = len(scale.getAsJsonArray().get(0), unit(ctx), scene.w, 1);
                sy = len(scale.getAsJsonArray().get(1), unit(ctx), scene.h, 1);
            } else if (scale.getAsJsonPrimitive().isString() && scale.getAsString().startsWith("%max")) {
                float u = 1;
                final JsonObject symbol = pack.symbol(string(o, "symbol", ""));
                if (symbol != null && symbol.has("unit")) u = symbol.get("unit").getAsFloat();
                sx = sy = parse(scale.getAsString().substring(4)) / 100f * Math.max(scene.w, scene.h) / u / ctx.s;
            } else {
                sx = sy = scale.getAsFloat();
            }
        }
        final boolean percentScale = scale != null && (scale.isJsonArray() && scale.getAsJsonArray().get(0).getAsString().contains("%")
                || scale.isJsonPrimitive() && scale.getAsJsonPrimitive().isString());
        if (framed) {
            if (!percentScale) {
                sx *= ctx.k;
                sy *= ctx.k;
            }
            c.k = 1;
        }
        canvas.save();
        canvas.translate(x, y);
        if (rotate != 0) canvas.rotate(rotate);
        if (framed && (sx != 1 || sy != 1)) {
            canvas.scale(sx, sy);
            c.s *= Math.max(0.001f, (Math.abs(sx) + Math.abs(sy)) / 2f);
        }
        draw(canvas, kind, o, c);
        canvas.restore();
    }

    private static Ctx unit(Ctx ctx) {
        final Ctx c = ctx.child();
        c.k = 1;
        return c;
    }

    private float aw(Ctx c) {
        return scene.w / c.s;
    }

    private float ah(Ctx c) {
        return scene.h / c.s;
    }

    private void draw(Canvas canvas, String kind, JsonObject o, Ctx c) {
        switch (kind) {
            case "group": {
                if ("self".equals(string(o, "clip", ""))) {
                    final Path clip = new Path();
                    final float r = Math.min(scene.radius, Math.min(scene.w, scene.h) / 2f);
                    clip.addRoundRect(new RectF(0, 0, aw(c), ah(c)), r, r, Path.Direction.CW);
                    canvas.clipPath(clip);
                }
                final Ctx in = c.child();
                in.depth++;
                items(canvas, array(o, "items"), in);
                break;
            }
            case "use": {
                final JsonObject symbol = pack.symbol(string(o, "symbol", ""));
                if (symbol == null) break;
                final Ctx in = c.child();
                in.depth++;
                in.params = new HashMap<>();
                final JsonObject defaults = BowelPack.object(symbol, "params");
                if (defaults != null) {
                    for (Map.Entry<String, JsonElement> e : defaults.entrySet()) {
                        in.params.put(e.getKey(), resolve(e.getValue(), c));
                    }
                }
                final JsonObject given = BowelPack.object(o, "params");
                if (given != null) {
                    for (Map.Entry<String, JsonElement> e : given.entrySet()) {
                        in.params.put(e.getKey(), resolve(e.getValue(), c));
                    }
                }
                items(canvas, array(symbol, "items"), in);
                break;
            }
            case "rect": {
                final JsonArray size = array(o, "size");
                if (size == null) break;
                final float w = len(size.get(0), c, aw(c), 0), h = len(size.get(1), c, ah(c), 0);
                final RectF r = new RectF(0, 0, w, h);
                if ("center".equals(string(o, "origin", ""))) r.offset(-w / 2, -h / 2);
                final float radius = Math.max(0, Math.min(number(o, "radius", 0, c) * c.k, Math.min(w, h) / 2));
                final Path p = new Path();
                p.addRoundRect(r, radius, radius, Path.Direction.CW);
                shape(canvas, p, r, o, c, 1f);
                break;
            }
            case "circle": {
                final float r = len(o.get("r"), c, Math.min(aw(c), ah(c)), 0);
                if (r <= 0) break;
                final Path p = new Path();
                p.addCircle(0, 0, r, Path.Direction.CW);
                shape(canvas, p, new RectF(-r, -r, r, r), o, c, c.k);
                break;
            }
            case "path": {
                final String d = string(o, "d", "");
                Path p = paths.get(d);
                if (p == null) {
                    p = SvgPath.parse(d);
                    paths.put(d, p);
                }
                final RectF box = new RectF();
                p.computeBounds(box, true);
                shape(canvas, p, box, o, c, 1f);
                break;
            }
            case "line": {
                final JsonArray to = array(o, "to");
                if (to == null) break;
                final JsonArray at = array(o, "at");
                final float x0 = at == null ? 0 : len(at.get(0), c, aw(c), 0), y0 = at == null ? 0 : len(at.get(1), c, ah(c), 0);
                stroke(colorOf(o.get("color"), c), number(o, "width", 1, c) * c.k, string(o, "cap", "butt"), null);
                canvas.drawLine(0, 0, len(to.get(0), c, aw(c), 0) - x0, len(to.get(1), c, ah(c), 0) - y0, paint);
                break;
            }
            case "glow": {
                final float r = len(o.get("r"), c, Math.min(aw(c), ah(c)), 0);
                final int color = colorOf(o.get("color"), c);
                if (r <= 0 || (color >>> 24) == 0) break;
                fill(color);
                paint.setAlpha(255);
                paint.setShader(new RadialGradient(0, 0, r,
                        new int[]{color, BowelPack.multAlpha(color, 0.45f), color & 0x00ffffff},
                        new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(0, 0, r, paint);
                paint.setShader(null);
                break;
            }
            case "fill": {
                final Path p = new Path();
                final RectF r = new RectF(0, 0, aw(c), ah(c));
                p.addRect(r, Path.Direction.CW);
                shape(canvas, p, r, o, c, 1f);
                break;
            }
            case "vignette": {
                final int color = colorOf(o.get("color"), c);
                final float from = Math.min(0.99f, number(o, "from", 0.55f, c));
                final float w = aw(c), h = ah(c), r = (float) Math.hypot(w, h) / 2f;
                fill(color);
                paint.setAlpha(255);
                paint.setShader(new RadialGradient(w / 2, h / 2, r,
                        new int[]{color & 0x00ffffff, color & 0x00ffffff, color},
                        new float[]{0f, from, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
                break;
            }
            case "grid": {
                final float step = Math.max(4, number(o, "step", 24, c) * c.k);
                final float width = number(o, "width", 1, c) * c.k;
                final JsonObject major = BowelPack.object(o, "major");
                final int every = major == null ? 0 : (int) number(major, "every", 5, c);
                final int minor = colorOf(o.get("color"), c);
                final int big = major == null ? minor : colorOf(major.get("color"), c);
                int i = 0;
                for (float x = 0; x <= aw(c); x += step, i++) {
                    stroke(every > 0 && i % every == 0 ? big : minor, width, "butt", null);
                    canvas.drawLine(x, 0, x, ah(c), paint);
                }
                i = 0;
                for (float y = 0; y <= ah(c); y += step, i++) {
                    stroke(every > 0 && i % every == 0 ? big : minor, width, "butt", null);
                    canvas.drawLine(0, y, aw(c), y, paint);
                }
                break;
            }
            case "lines": {
                final float step = Math.max(2, number(o, "step", 4, c) * c.k);
                final float angle = number(o, "angle", 0, c);
                stroke(colorOf(o.get("color"), c), number(o, "width", 1, c) * c.k, "butt", null);
                final float w = aw(c), h = ah(c), d = (float) Math.hypot(w, h);
                canvas.save();
                canvas.clipRect(0, 0, w, h);
                canvas.rotate(angle, w / 2, h / 2);
                final float top = angle == 0 ? 0 : (h - d) / 2, bottom = angle == 0 ? h : (h + d) / 2;
                for (float y = top; y <= bottom; y += step) {
                    canvas.drawLine((w - d) / 2, y, (w + d) / 2, y, paint);
                }
                canvas.restore();
                break;
            }
            case "dots": {
                final float step = Math.max(5, number(o, "step", 8, c) * c.k);
                final float r = number(o, "r", 1.5f, c) * c.k;
                final float angle = number(o, "angle", 0, c);
                final JsonArray center = array(o, "center");
                final float reach = o.has("reach") ? len(o.get("reach"), c, Math.max(aw(c), ah(c)), 0) : 0;
                final float cx = center == null ? 0 : len(center.get(0), c, aw(c), 0);
                final float cy = center == null ? 0 : len(center.get(1), c, ah(c), 0);
                fill(colorOf(o.get("color"), c));
                final float w = aw(c), h = ah(c);
                final double cos = Math.cos(Math.toRadians(angle)), sin = Math.sin(Math.toRadians(angle));
                final float d = (float) Math.hypot(w, h);
                int row = 0;
                for (float v = -d / 2; v <= d / 2; v += step, row++) {
                    for (float u = -d / 2 + (row % 2) * step / 2; u <= d / 2; u += step) {
                        final float x = (float) (w / 2 + u * cos - v * sin), y = (float) (h / 2 + u * sin + v * cos);
                        if (x < -r || y < -r || x > w + r || y > h + r) continue;
                        float rr = r;
                        if (center != null && reach > 0) {
                            final float t = (float) Math.hypot(x - cx, y - cy) / reach;
                            if (t >= 1) continue;
                            rr = r * (1 - t) * (1 - t);
                        }
                        canvas.drawCircle(x, y, rr, paint);
                    }
                }
                break;
            }
            case "grain": {
                final float amount = Math.max(60, number(o, "amount", 400, c));
                final int seed = (int) number(o, "seed", 0, c);
                final int n = Math.min(3000, (int) (aw(c) * ah(c) / amount));
                fill(colorOf(o.get("color"), c));
                for (int i = 0; i < n; i++) {
                    final float x = hash(seed + i) * aw(c), y = hash(seed + 40 + i * 3) * ah(c);
                    canvas.drawRect(x, y, x + 1, y + 1, paint);
                }
                break;
            }
            case "image": {
                final Bitmap b = images == null ? null : images.image(pack.id, string(o, "src", ""));
                final JsonArray size = array(o, "size");
                if (b == null || size == null) break;
                final float w = len(size.get(0), c, aw(c), 0), h = len(size.get(1), c, ah(c), 0);
                fill(0xffffffff);
                paint.setAlpha((int) (255 * c.alpha));
                paint.setFilterBitmap(true);
                canvas.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(0, 0, w, h), paint);
                break;
            }
            case "text": {
                final JsonObject text = BowelPack.object(o, "text");
                if (text == null) break;
                final JsonElement v = text.has(scene.lang) ? text.get(scene.lang) : text.get("en");
                if (v == null) break;
                fill(colorOf(o.get("color"), c));
                final Typeface face = face(string(o, "face", pack.lookString("font", "sans")));
                final boolean bold = number(o, "weight", 400, c) >= 600;
                final boolean italic = o.has("italic") && o.get("italic").getAsBoolean();
                paint.setTypeface(Typeface.create(face, (bold ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0)));
                paint.setTextSize(number(o, "size", 12, c) * c.k);
                final String s = v.getAsString();
                final float max = o.has("maxWidth") ? len(o.get("maxWidth"), c, aw(c), 0) : 0;
                if (max > 0 && paint.measureText(s) > max) paint.setTextSize(paint.getTextSize() * max / paint.measureText(s));
                canvas.drawText(s, 0, -paint.ascent(), paint);
                paint.setTypeface(null);
                break;
            }
            case "ridge":
                ridge(canvas, o, c);
                break;
            case "drift":
                drift(canvas, o, c);
                break;
            case "particles":
                particles(canvas, o, c);
                break;
            default:
                break;
        }
    }

    public static Typeface face(String name) {
        if (name == null) return Typeface.DEFAULT;
        final String n = name.toLowerCase();
        if (n.startsWith("mono") || n.startsWith("plex") || n.contains("monospace")) return Typeface.MONOSPACE;
        if (n.startsWith("serif") || n.startsWith("didot") || n.endsWith(",serif") || n.endsWith(", serif")) return Typeface.SERIF;
        if (n.startsWith("din")) return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
        return Typeface.DEFAULT;
    }

    private void fill(int color) {
        paint.setShader(null);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void stroke(int color, float width, String cap, float[] dash) {
        fill(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap("round".equals(cap) ? Paint.Cap.ROUND : "square".equals(cap) ? Paint.Cap.SQUARE : Paint.Cap.BUTT);
        paint.setPathEffect(dash == null ? null : new DashPathEffect(dash, 0));
    }

    private void shape(Canvas canvas, Path p, RectF box, JsonObject o, Ctx c, float widthScale) {
        final JsonElement f = o.get("fill");
        if (f != null) paintWith(canvas, p, box, f, c, false, 0, null, null);
        final JsonElement s = o.get("stroke");
        if (s != null) {
            float[] dash = null;
            final JsonArray d = array(o, "dash");
            if (d != null) dash = new float[]{d.get(0).getAsFloat(), d.get(1).getAsFloat()};
            paintWith(canvas, p, box, s, c, true, number(o, "width", 1, c) * widthScale, string(o, "cap", "butt"), dash);
        }
    }

    private void paintWith(Canvas canvas, Path p, RectF box, JsonElement value, Ctx c, boolean stroke, float width, String cap, float[] dash) {
        final JsonElement v = resolve(value, c);
        if (v == null) return;
        if (stroke) stroke(0xffffffff, width, cap, dash);
        else fill(0xffffffff);
        if (v.isJsonObject() && v.getAsJsonObject().has("linear")) {
            final JsonObject g = v.getAsJsonObject().getAsJsonObject("linear");
            final double a = Math.toRadians(number(g, "angle", 180, c));
            final float dx = (float) Math.sin(a), dy = -(float) Math.cos(a);
            final float half = (Math.abs(box.width() * dx) + Math.abs(box.height() * dy)) / 2f;
            final int[][] colors = new int[1][];
            final float[] pos = stops(g, c, colors);
            paint.setShader(new LinearGradient(box.centerX() - dx * half, box.centerY() - dy * half,
                    box.centerX() + dx * half, box.centerY() + dy * half, colors[0], pos, Shader.TileMode.CLAMP));
            paint.setAlpha((int) (255 * c.alpha));
        } else if (v.isJsonObject() && v.getAsJsonObject().has("radial")) {
            final JsonObject g = v.getAsJsonObject().getAsJsonObject("radial");
            final JsonArray center = array(g, "center");
            final float cx = box.left + box.width() * (center == null ? 0.5f : center.get(0).getAsFloat());
            final float cy = box.top + box.height() * (center == null ? 0.5f : center.get(1).getAsFloat());
            final int[][] colors = new int[1][];
            final float[] pos = stops(g, c, colors);
            paint.setShader(new RadialGradient(cx, cy, Math.max(0.1f, number(g, "r", 1, c) * Math.min(box.width(), box.height()) / 2f),
                    colors[0], pos, Shader.TileMode.CLAMP));
            paint.setAlpha((int) (255 * c.alpha));
        } else {
            final int color = colorOf(v, c);
            if ((color >>> 24) == 0) return;
            paint.setColor(color);
        }
        canvas.drawPath(p, paint);
        paint.setShader(null);
        paint.setPathEffect(null);
    }

    private float[] stops(JsonObject g, Ctx c, int[][] colors) {
        final JsonArray stops = g.getAsJsonArray("stops");
        colors[0] = new int[stops.size()];
        final float[] pos = new float[stops.size()];
        final Ctx opaque = c.child();
        opaque.alpha = 1;
        for (int i = 0; i < stops.size(); i++) {
            final JsonArray stop = stops.get(i).getAsJsonArray();
            colors[0][i] = colorOf(stop.get(0), opaque);
            pos[i] = stop.get(1).getAsFloat();
        }
        return pos;
    }

    private int colorOf(JsonElement value, Ctx c) {
        final JsonElement v = value == null ? null : resolve(value, c);
        if (v == null || !v.isJsonPrimitive()) return 0;
        return BowelPack.multAlpha(pack.parseColor(v.getAsString(), scene.dark, 0), c.alpha);
    }

    /** Settles light/dark, pick, rand, twinkle, blink, swing and $param. */
    private JsonElement resolve(JsonElement v, Ctx c) {
        for (int guard = 0; v != null && guard < 8; guard++) {
            if (v.isJsonObject()) {
                final JsonObject o = v.getAsJsonObject();
                if (o.size() == 2 && o.has("light") && o.has("dark")) {
                    v = o.get(scene.dark ? "dark" : "light");
                } else if (o.has("pick")) {
                    final JsonArray a = o.getAsJsonArray("pick");
                    final boolean random = o.has("rand") && o.get("rand").getAsBoolean();
                    final int i = random ? (int) (hash(c.seed + c.copy * 7919) * a.size()) : c.copy % a.size();
                    v = a.get(Math.min(a.size() - 1, i));
                } else if (o.has("rand")) {
                    final JsonArray a = o.getAsJsonArray("rand");
                    final Integer slot = c.slots == null ? null : c.slots.get(o);
                    final float lo = a.get(0).getAsFloat(), hi = a.get(1).getAsFloat();
                    return new JsonPrimitive(lo + (hi - lo) * hash(c.seed + c.copy * 7919 + 101 * (slot == null ? 1 : slot)));
                } else if (o.has("twinkle")) {
                    final JsonArray a = o.getAsJsonArray("twinkle");
                    final float lo = a.get(0).getAsFloat(), hi = a.get(1).getAsFloat();
                    return new JsonPrimitive(lo + (hi - lo) * hash(c.copy * 17 + scene.phase));
                } else if (o.has("blink")) {
                    final JsonArray a = o.getAsJsonArray("blink");
                    return a.get(scene.phase & 1);
                } else if (o.has("swing")) {
                    final JsonObject s = o.getAsJsonObject("swing");
                    final float period = Math.max(0.1f, number(s, "period", 4, c));
                    return new JsonPrimitive((float) (number(s, "deg", 0, c)
                            * Math.sin(2 * Math.PI * scene.time / period + number(s, "phase", 0, c))));
                } else {
                    return v;
                }
            } else if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && v.getAsString().startsWith("$param.")) {
                String name = v.getAsString().substring(7);
                float alpha = 1;
                final int at = name.indexOf('@');
                if (at >= 0) {
                    alpha = parse(name.substring(at + 1));
                    name = name.substring(0, at);
                }
                v = c.params == null ? null : c.params.get(name);
                if (at >= 0 && v != null && v.isJsonPrimitive()) return new JsonPrimitive(v.getAsString() + "@" + alpha);
                return v;
            } else {
                return v;
            }
        }
        return v;
    }

    private float number(JsonObject o, String key, float fallback, Ctx c) {
        final JsonElement v = o.has(key) ? resolve(o.get(key), c) : null;
        return v == null || !v.isJsonPrimitive() ? fallback : v.getAsFloat();
    }

    /** A length or position: 12, "37%", "100% - 38", "%max 50", "%min 36". */
    private float len(JsonElement value, Ctx c, float dim, float fallback) {
        final JsonElement v = value == null ? null : resolve(value, c);
        if (v == null || !v.isJsonPrimitive()) return fallback;
        if (!v.getAsJsonPrimitive().isString()) return v.getAsFloat() * c.k;
        final String s = v.getAsString().trim();
        if (s.startsWith("%max")) return parse(s.substring(4)) / 100f * Math.max(scene.w, scene.h) / c.s;
        if (s.startsWith("%min")) return parse(s.substring(4)) / 100f * Math.min(scene.w, scene.h) / c.s;
        final int pct = s.indexOf('%');
        if (pct < 0) return parse(s) * c.k;
        float out = parse(s.substring(0, pct)) / 100f * dim;
        final String rest = s.substring(pct + 1).replace(" ", "");
        if (rest.length() > 1) out += (rest.charAt(0) == '-' ? -1 : 1) * parse(rest.substring(1)) * c.k;
        return out;
    }

    private static float parse(String s) {
        try {
            return Float.parseFloat(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static float hash(int i) {
        int x = (int) ((i & 0xffffffffL) * 2654435761L) ^ 0x9e3779b9;
        x ^= x >>> 15;
        x *= (int) 2246822519L;
        x ^= x >>> 13;
        return ((x & 0xffffffffL) % 10000L) / 10000f;
    }

    private static void slots(JsonElement e, IdentityHashMap<JsonObject, Integer> out) {
        if (e.isJsonObject()) {
            final JsonObject o = e.getAsJsonObject();
            if (o.has("rand") && o.get("rand").isJsonArray()) {
                out.put(o, out.size() + 1);
                return;
            }
            for (Map.Entry<String, JsonElement> x : o.entrySet()) slots(x.getValue(), out);
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) slots(x, out);
        }
    }

    private void scatter(Canvas canvas, JsonObject o, Ctx ctx) {
        final JsonObject region = BowelPack.object(o, "region");
        final JsonObject item = BowelPack.object(o, "item");
        if (region == null || item == null) return;
        final int seed = (int) number(o, "seed", 0, ctx);
        int count = (int) number(o, "count", 0, ctx);
        final JsonArray rect = array(region, "rect");
        final JsonArray polygon = array(region, "polygon");
        float x0 = 0, y0 = 0, x1 = 0, y1 = 0;
        float[][] poly = null;
        if (rect != null) {
            x0 = len(rect.get(0), ctx, aw(ctx), 0);
            y0 = len(rect.get(1), ctx, ah(ctx), 0);
            x1 = len(rect.get(2), ctx, aw(ctx), 0);
            y1 = len(rect.get(3), ctx, ah(ctx), 0);
        } else if (polygon != null) {
            poly = new float[polygon.size()][2];
            x0 = y0 = Float.MAX_VALUE;
            x1 = y1 = -Float.MAX_VALUE;
            for (int i = 0; i < poly.length; i++) {
                poly[i][0] = len(polygon.get(i).getAsJsonArray().get(0), ctx, aw(ctx), 0);
                poly[i][1] = len(polygon.get(i).getAsJsonArray().get(1), ctx, ah(ctx), 0);
                x0 = Math.min(x0, poly[i][0]);
                y0 = Math.min(y0, poly[i][1]);
                x1 = Math.max(x1, poly[i][0]);
                y1 = Math.max(y1, poly[i][1]);
            }
        } else {
            return;
        }
        if (o.has("density")) {
            count = Math.max(count, (int) ((x1 - x0) * (y1 - y0) / Math.max(200, number(o, "density", 1000, ctx))));
        }
        count = Math.min(count, 800);
        final Ctx c = ctx.child();
        c.seed = seed;
        c.slots = new IdentityHashMap<>();
        slots(item, c.slots);
        for (int i = 0; i < count; i++) {
            float x = 0, y = 0;
            boolean ok = false;
            for (int attempt = 0; attempt < 32 && !ok; attempt++) {
                x = x0 + (x1 - x0) * hash(seed + i + 1000 * attempt);
                y = y0 + (y1 - y0) * hash(seed + 40 + i + 1000 * attempt);
                ok = poly == null || inside(poly, x, y);
            }
            if (!ok) continue;
            c.copy = i;
            canvas.save();
            canvas.translate(x, y);
            item(canvas, item, c);
            canvas.restore();
        }
    }

    private static boolean inside(float[][] p, float x, float y) {
        boolean in = false;
        for (int i = 0, j = p.length - 1; i < p.length; j = i++) {
            if ((p[i][1] > y) != (p[j][1] > y) && x < (p[j][0] - p[i][0]) * (y - p[i][1]) / (p[j][1] - p[i][1]) + p[i][0]) {
                in = !in;
            }
        }
        return in;
    }

    private void along(Canvas canvas, JsonObject o, Ctx ctx) {
        final JsonObject curve = BowelPack.object(o, "curve");
        final JsonObject item = BowelPack.object(o, "item");
        final JsonObject cat = curve == null ? null : BowelPack.object(curve, "catenary");
        if (item == null || cat == null) return;
        final JsonArray points = cat.has("through") ? cat.getAsJsonArray("through") : new JsonArray();
        if (!cat.has("through")) {
            points.add(cat.get("from"));
            points.add(cat.get("to"));
        }
        final float sag = number(cat, "sag", 0, ctx) * ctx.k;
        final float every = number(o, "every", 0, ctx) * ctx.k;
        final int count = (int) number(o, "count", 0, ctx);
        final float from = number(o, "from", 0, ctx), to = number(o, "to", 1, ctx);
        final boolean orient = o.has("orient") && o.get("orient").getAsBoolean();
        final Ctx c = ctx.child();
        c.seed = (int) number(o, "seed", 0, ctx);
        c.slots = new IdentityHashMap<>();
        slots(item, c.slots);
        int i = 0;
        for (int span = 0; span + 1 < points.size(); span++) {
            final JsonArray a = points.get(span).getAsJsonArray(), b = points.get(span + 1).getAsJsonArray();
            final float ax = len(a.get(0), ctx, aw(ctx), 0), ay = len(a.get(1), ctx, ah(ctx), 0);
            final float bx = len(b.get(0), ctx, aw(ctx), 0), by = len(b.get(1), ctx, ah(ctx), 0);
            final float chord = (float) Math.hypot(bx - ax, by - ay);
            if (chord <= 0) continue;
            final int n = every > 0 ? (int) ((to - from) * chord / every) + 1 : count;
            for (int j = 0; j < n && i < 900; j++, i++) {
                final float t = every > 0 ? from + j * every / chord : n == 1 ? from : from + (to - from) * j / (n - 1f);
                c.copy = i;
                canvas.save();
                canvas.translate(ax + (bx - ax) * t, ay + (by - ay) * t + sag * 4 * t * (1 - t));
                if (orient) canvas.rotate((float) Math.toDegrees(Math.atan2(by - ay + sag * 4 * (1 - 2 * t), bx - ax)));
                item(canvas, item, c);
                canvas.restore();
            }
        }
    }

    private void ridge(Canvas canvas, JsonObject o, Ctx c) {
        final String edge = string(o, "edge", "bottom");
        final boolean top = edge.equals("top");
        final float w = aw(c), h = ah(c), base = top ? 0 : h, dir = top ? 1 : -1;
        final float lift = number(o, "lift", 0, c) * c.k;
        final int seed = (int) number(o, "seed", 0, c);
        final Path p = new Path();
        p.moveTo(0, base);
        final JsonArray points = array(o, "points");
        if (points != null) {
            float px = 0, ph = lift;
            p.lineTo(0, base + dir * ph);
            for (JsonElement e : points) {
                final JsonArray pt = e.getAsJsonArray();
                final float x = pt.get(0).getAsFloat() * w;
                final float height = len(pt.get(1), c, h, 0) + lift;
                p.quadTo((px + x) / 2, base + dir * (Math.max(ph, height) + 6 * c.k), x, base + dir * height);
                px = x;
                ph = height;
            }
            p.lineTo(px, base);
        } else {
            final JsonArray depth = array(o, "depth");
            if (depth == null) return;
            final float d0 = depth.get(0).getAsFloat() * c.k, d1 = depth.get(1).getAsFloat() * c.k;
            final int bumps = Math.max(1, (int) number(o, "bumps", 8, c));
            final JsonArray rough = array(o, "rough");
            final float r0 = rough == null ? 0 : rough.get(0).getAsFloat() * c.k;
            final float r1 = rough == null ? 0 : rough.get(1).getAsFloat() * c.k;
            final boolean quad = "quad".equals(string(o, "ease", ""));
            float px = 0;
            p.lineTo(0, base + dir * (d0 + lift));
            for (int j = 1; j <= bumps; j++) {
                final float t = j / (float) bumps;
                final float d = d0 + (d1 - d0) * (quad ? t * t : t) - r0 * hash(seed + j) + lift;
                final float x = w * t;
                p.quadTo((px + x) / 2, base + dir * (d + r1 * hash(seed + 40 + j)), x, base + dir * d);
                px = x;
            }
            p.lineTo(w, base);
        }
        p.close();
        paintWith(canvas, p, new RectF(0, 0, w, h), o.get("fill"), c, false, 0, null, null);
    }

    /** Snow lying on a control's top edge. */
    private void drift(Canvas canvas, JsonObject o, Ctx c) {
        final float w = aw(c), depth = number(o, "depth", 5, c);
        final float r = Math.min(scene.radius, Math.min(scene.w, scene.h) / 2f);
        final float lumps = Math.max(8, number(o, "lumps", 20, c));
        final float from = r * 0.3f, to = w - r * 0.3f;
        if (to <= from) return;
        final int seed = Math.round(w + scene.h);
        final Path p = new Path();
        p.moveTo(from, r * 0.45f);
        final int n = Math.max(1, Math.round((to - from) / lumps));
        float px = from;
        for (int i = 1; i <= n; i++) {
            final float x = from + (to - from) * i / n;
            p.quadTo((px + x) / 2, -depth * (0.6f + 0.7f * hash(seed + i)), x, i == n ? r * 0.45f : -depth * 0.25f);
            px = x;
        }
        p.quadTo(w - r * 0.6f, 0, w - r, depth * 0.35f);
        p.lineTo(r, depth * 0.35f);
        p.quadTo(r * 0.6f, 0, from, r * 0.45f);
        p.close();
        final JsonArray icicles = array(o, "icicles");
        if (icicles != null) {
            for (float x = r + 4; x < w - r - 4; x += 17) {
                final float len = icicles.get(0).getAsFloat() + (icicles.get(1).getAsFloat()) * hash(seed + (int) x);
                p.addCircle(x, depth * 0.35f + len * 0.5f, 1.1f, Path.Direction.CW);
            }
        }
        if (o.has("shade")) {
            canvas.save();
            canvas.translate(0, 1.2f);
            paintWith(canvas, p, new RectF(0, -depth, w, depth), o.get("shade"), c, false, 0, null, null);
            canvas.restore();
        }
        paintWith(canvas, p, new RectF(0, -depth, w, depth), o.get("fill"), c, false, 0, null, null);
    }

    private void particles(Canvas canvas, JsonObject o, Ctx c) {
        final float w = aw(c), h = ah(c);
        final int n = Math.min(120, (int) (w * h / Math.max(1500, number(o, "density", 4200, c))));
        final float[] size = range(o, "size", 1, 2.5f, c), speed = range(o, "speed", 10, 40, c);
        final float[] sway = range(o, "sway", 4, 12, c), alpha = range(o, "alpha", 0.3f, 0.8f, c);
        final float starAbove = number(o, "starAbove", 2, c), spin = number(o, "spin", 0, c);
        final String fall = string(o, "fall", "down");
        final JsonArray shapes = array(o, "shapes");
        final String first = shapes == null ? "dot" : shapes.get(0).getAsString();
        final String second = shapes == null || shapes.size() < 2 ? first : shapes.get(1).getAsString();
        final int color = colorOf(o.get("color"), c);
        for (int i = 0; i < n; i++) {
            final float depth = hash(i * 3 + 7);
            final float s = size[0] + (size[1] - size[0]) * depth * depth;
            final float v = speed[0] + (speed[1] - speed[0]) * depth;
            final float a = sway[0] + (sway[1] - sway[0]) * depth;
            final boolean vertical = fall.equals("down") || fall.equals("up");
            final float span = (vertical ? h : w) + 20;
            float main = (hash(i * 5 + 11) * span + v * scene.time) % span - 10;
            if (fall.equals("up") || fall.equals("left")) main = (vertical ? h : w) - main;
            final float cross = hash(i * 7 + 13) * (vertical ? w : h) + a * (float) Math.sin(scene.time * 0.8f + i);
            final float x = vertical ? cross : main, y = vertical ? main : cross;
            fill(BowelPack.multAlpha(color, alpha[0] + (alpha[1] - alpha[0]) * depth));
            final String shape = depth > starAbove ? second : first;
            if (shape.equals("star6")) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(0.7f, s * 0.35f));
                final float len = s * 1.8f, turn = spin * scene.time + i;
                for (int k = 0; k < 3; k++) {
                    final float dx = (float) Math.cos(turn + k * Math.PI / 3) * len, dy = (float) Math.sin(turn + k * Math.PI / 3) * len;
                    canvas.drawLine(x - dx, y - dy, x + dx, y + dy, paint);
                }
            } else if (shape.equals("square")) {
                canvas.drawRect(x - s, y - s, x + s, y + s, paint);
            } else if (shape.equals("petal")) {
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(i * 37 + scene.time * 40);
                canvas.drawRoundRect(new RectF(-s * 1.4f, -s * 0.7f, s * 1.4f, s * 0.7f), s, s, paint);
                canvas.restore();
            } else {
                canvas.drawCircle(x, y, s, paint);
            }
        }
    }

    private float[] range(JsonObject o, String key, float lo, float hi, Ctx c) {
        final JsonElement v = o.has(key) ? resolve(o.get(key), c) : null;
        if (v == null || !v.isJsonArray()) return new float[]{lo, hi};
        return new float[]{v.getAsJsonArray().get(0).getAsFloat(), v.getAsJsonArray().get(1).getAsFloat()};
    }

    static String string(JsonObject o, String key, String fallback) {
        final JsonElement v = o.get(key);
        return v != null && v.isJsonPrimitive() ? v.getAsString() : fallback;
    }

    private static JsonArray array(JsonObject o, String key) {
        final JsonElement v = o.get(key);
        return v != null && v.isJsonArray() ? v.getAsJsonArray() : null;
    }
}
