package tw.nekomimi.nekogram.bowel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** One skin pack (skin.json, Bowel skin format 1). Data only; see assets/licenses/bowel-skins.txt. */
public final class BowelPack {

    public final String id;
    public final JsonObject json;

    public BowelPack(String text) {
        json = JsonParser.parseString(text).getAsJsonObject();
        id = json.get("id").getAsString();
    }

    public String name(String lang) {
        final JsonObject names = object(json, "names");
        if (names == null) return id;
        final JsonElement v = names.has(lang) ? names.get(lang) : names.get("en");
        return v == null ? id : v.getAsString();
    }

    public boolean has(boolean dark) {
        return json.has(dark ? "dark" : "light");
    }

    /** The palette that will be used when the app's theme is {@code dark}. */
    public boolean paletteDark(boolean dark) {
        return has(dark) ? dark : !dark;
    }

    public JsonObject look() {
        final JsonObject look = object(json, "look");
        return look == null ? new JsonObject() : look;
    }

    public String lookString(String key, String fallback) {
        final JsonElement v = look().get(key);
        return v == null || !v.isJsonPrimitive() ? fallback : v.getAsString();
    }

    public int color(String token, boolean dark) {
        final JsonObject palette = object(json, paletteDark(dark) ? "dark" : "light");
        JsonElement v = null;
        if (palette != null) {
            if (token.startsWith("route.")) {
                final JsonObject route = object(palette, "route");
                v = route == null ? null : route.get(token.substring(6));
            } else {
                v = palette.get(token);
            }
        }
        if (v != null && v.isJsonPrimitive()) return parseColor(v.getAsString(), dark, 0);
        if ("accent".equals(token) && json.has("accent")) return parseColor(json.get("accent").getAsString(), dark, 0);
        if ("onAccent".equals(token)) return luma(color("accent", dark)) > 0.55f ? 0xff111111 : 0xffffffff;
        final JsonObject colors = object(json, "colors");
        if (colors != null && colors.has(token)) {
            JsonElement c = colors.get(token);
            if (c.isJsonObject()) c = c.getAsJsonObject().get(paletteDark(dark) ? "dark" : "light");
            if (c != null) return parseColor(c.getAsString(), dark, 0);
        }
        return 0;
    }

    public int parseColor(String s, boolean dark, int depth) {
        if (s == null || s.isEmpty() || depth > 4) return 0;
        float alpha = 1f;
        final int at = s.indexOf('@');
        if (at >= 0) {
            try {
                alpha = Float.parseFloat(s.substring(at + 1));
            } catch (NumberFormatException ignore) {
            }
            s = s.substring(0, at);
        }
        int c = 0;
        if (s.startsWith("$")) {
            c = color(s.substring(1), dark);
        } else if (s.startsWith("#") && (s.length() == 7 || s.length() == 9)) {
            final long v = Long.parseLong(s.substring(1), 16);
            c = s.length() == 7 ? (int) (0xff000000L | v) : (int) (((v & 0xff) << 24) | (v >>> 8));
        }
        return multAlpha(c, alpha);
    }

    public static int multAlpha(int c, float a) {
        final int al = Math.max(0, Math.min(255, Math.round((c >>> 24) * a)));
        return (c & 0x00ffffff) | (al << 24);
    }

    public static float luma(int c) {
        return (0.299f * ((c >> 16) & 0xff) + 0.587f * ((c >> 8) & 0xff) + 0.114f * (c & 0xff)) / 255f;
    }

    public JsonArray layers(String surface) {
        final JsonObject surfaces = object(json, "surfaces");
        final JsonObject s = surfaces == null ? null : object(surfaces, surface);
        return s == null || !s.has("layers") ? new JsonArray() : s.getAsJsonArray("layers");
    }

    public JsonArray adorn(String target) {
        final JsonObject adorn = object(json, "adorn");
        final JsonElement v = adorn == null ? null : adorn.get(target);
        return v == null || !v.isJsonArray() ? null : v.getAsJsonArray();
    }

    public JsonObject symbol(String name) {
        final JsonObject symbols = object(json, "symbols");
        return symbols == null ? null : object(symbols, name);
    }

    public int twinkleMs() {
        final JsonObject m = object(json, "motion");
        return m != null && m.has("twinkle") ? Math.max(200, m.get("twinkle").getAsInt()) : 900;
    }

    static JsonObject object(JsonObject o, String key) {
        final JsonElement v = o == null ? null : o.get(key);
        return v != null && v.isJsonObject() ? v.getAsJsonObject() : null;
    }
}
