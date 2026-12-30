package tw.nekomimi.nekogram.bowel;

/** Maps a Telegram theme color to the skin's palette by the role it plays. */
public final class BowelPalette {

    public final boolean dark;
    public final int paper, paper2, card, sheet, ink, ink2, mute, faint, hair, hover, signal, good, warn;
    public final int accent, onAccent, accentText;

    public BowelPalette(BowelPack pack, boolean appDark) {
        dark = pack.paletteDark(appDark);
        paper = pack.color("paper", appDark);
        paper2 = pack.color("paper2", appDark);
        card = pack.color("card", appDark);
        sheet = pack.color("sheet", appDark);
        ink = pack.color("ink", appDark);
        ink2 = pack.color("ink2", appDark);
        mute = pack.color("mute", appDark);
        faint = pack.color("faint", appDark);
        hair = pack.color("hair", appDark);
        hover = pack.color("hover", appDark);
        signal = pack.color("signal", appDark);
        good = pack.color("good", appDark);
        warn = pack.color("warn", appDark);
        accent = pack.color("accent", appDark) | 0xff000000;
        onAccent = BowelPack.luma(accent) > 0.55f ? 0xff111111 : 0xffffffff;
        accentText = readable(accent);
    }

    public static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            final int x = (a >>> shift) & 0xff, y = (b >>> shift) & 0xff;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    private static double contrast(int a, int b) {
        final double x = lum(a), y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double lum(int c) {
        final double[] v = new double[3];
        for (int i = 0; i < 3; i++) {
            final double s = ((c >> (16 - 8 * i)) & 0xff) / 255.0;
            v[i] = s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    private int readable(int c) {
        for (int i = 0; i < 10 && contrast(c, card) < 3; i++) c = mix(c, ink, 0.15f);
        return c;
    }

    private static boolean has(String s, String... parts) {
        for (String p : parts) if (s.contains(p)) return true;
        return false;
    }

    /** {@code name}: the theme key; {@code in}: the base theme's color; {@code baseDark}: that theme's polarity. */
    public int map(String name, int in, boolean baseDark) {
        if (name == null) name = "";
        if (in == 0) return 0;
        // these sit on photos, video, calls or identity colors, or are shadows: keep them
        if (has(name, "avatar_background", "avatar_nameInMessage", "chat_media", "voipgroup", "premium", "statisticChart",
                "chat_service", "player_", "location_", "stories_circle", "Shadow", "shadow", "Overlay", "chat_attachPhoto")) {
            return in;
        }
        final int alpha = in >>> 24;
        final int out;
        switch (name) {
            case "windowBackgroundWhite":
            case "chat_inBubble":
                out = card;
                break;
            case "windowBackgroundGray":
            case "actionBarDefault":
            case "actionBarDefaultArchived":
            case "chat_wallpaper":
                out = paper;
                break;
            case "chat_wallpaper_gradient_to":
            case "chat_wallpaper_gradient_to2":
            case "chat_wallpaper_gradient_to3":
                out = paper2;
                break;
            case "dialogBackground":
            case "actionBarDefaultSubmenuBackground":
            case "chats_menuBackground":
                out = sheet;
                break;
            case "chat_inBubbleSelected":
                out = mix(card, accent, 0.10f);
                break;
            case "chat_outBubble":
            case "chat_outBubbleGradient1":
            case "chat_outBubbleGradient2":
            case "chat_outBubbleGradient3":
                out = mix(card, accent, 0.20f);
                break;
            case "chat_outBubbleSelected":
                out = mix(card, accent, 0.30f);
                break;
            case "divider":
                return hair;
            case "listSelectorSDK21":
                return hover;
            case "chats_actionBackground":
            case "featuredStickers_addButton":
            case "switchTrackChecked":
            case "switch2TrackChecked":
                out = accent;
                break;
            case "chats_actionIcon":
            case "featuredStickers_buttonText":
            case "chats_unreadCounterText":
            case "checkboxCheck":
            case "dialogRoundCheckBoxCheck":
            case "chats_verifiedCheck":
                out = onAccent;
                break;
            default:
                if (name.startsWith("chat_out")) {
                    // out bubbles are a light tint of the accent here, so their content reads like incoming
                    out = has(name, "Time", "Info", "Views") ? mute : has(name, "Text", "Loader", "Sent", "Icon", "Check", "Line", "Name", "Title")
                            ? (has(name, "messageText") ? ink : accentText) : byColor(in, baseDark);
                } else {
                    out = byColor(in, baseDark);
                }
                break;
        }
        return (out & 0x00ffffff) | (alpha << 24);
    }

    private int byColor(int in, boolean baseDark) {
        final int r = (in >> 16) & 0xff, g = (in >> 8) & 0xff, b = in & 0xff;
        final int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        final float l = BowelPack.luma(in);
        final float bg = baseDark ? 0.12f : 1f, fg = baseDark ? 1f : 0f;
        final float t = Math.max(0, Math.min(1, (l - bg) / (fg - bg)));
        if ((max - min) / 255f < 0.17f) {
            if (l < bg && baseDark) return paper;
            final float[] stops = {0f, 0.07f, 0.22f, 0.48f, 0.75f, 1f};
            final int[] colors = {card, paper2, faint | 0xff000000, mute, ink2, ink};
            for (int i = 1; i < stops.length; i++) {
                if (t <= stops[i]) return mix(colors[i - 1], colors[i], (t - stops[i - 1]) / (stops[i] - stops[i - 1]));
            }
            return ink;
        }
        final float d = max - min;
        float hue = max == r ? (g - b) / d : max == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        hue = (hue * 60 + 360) % 360;
        final int base = hue < 16 || hue >= 340 ? signal : hue < 65 ? warn : hue < 170 ? good : accentText;
        final boolean tint = baseDark ? l < 0.28f : l > 0.82f;
        return tint ? mix(card, base | 0xff000000, 0.18f) : readable(base | 0xff000000);
    }
}
