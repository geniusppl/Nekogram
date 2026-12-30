package tw.nekomimi.nekogram.bowel;

import android.graphics.Path;

/** SVG path data (M L H V C S Q T A Z, absolute and relative) to android.graphics.Path. */
final class SvgPath {

    private final String d;
    private int i;

    private SvgPath(String d) {
        this.d = d;
    }

    private void skip() {
        while (i < d.length() && (d.charAt(i) == ' ' || d.charAt(i) == ',' || d.charAt(i) == '\n' || d.charAt(i) == '\t')) i++;
    }

    private boolean hasNumber() {
        skip();
        if (i >= d.length()) return false;
        final char c = d.charAt(i);
        return c == '-' || c == '+' || c == '.' || c >= '0' && c <= '9';
    }

    private float number() {
        skip();
        final int start = i;
        if (i < d.length() && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
        boolean dot = false;
        while (i < d.length()) {
            final char c = d.charAt(i);
            if (c >= '0' && c <= '9') i++;
            else if (c == '.' && !dot) {
                dot = true;
                i++;
            } else if (c == 'e' || c == 'E') {
                i += 2;
            } else break;
        }
        return Float.parseFloat(d.substring(start, i));
    }

    private float flag() {
        skip();
        return d.charAt(i++) == '1' ? 1 : 0;
    }

    static Path parse(String data) {
        final Path p = new Path();
        final SvgPath s = new SvgPath(data);
        float x = 0, y = 0, startX = 0, startY = 0, cx = 0, cy = 0;
        char cmd = 'M', last = ' ';
        try {
            while (true) {
                s.skip();
                if (s.i >= data.length()) break;
                if (Character.isLetter(data.charAt(s.i))) cmd = data.charAt(s.i++);
                else if (!s.hasNumber()) break;
                final boolean rel = Character.isLowerCase(cmd);
                final float ox = rel ? x : 0, oy = rel ? y : 0;
                final char up = Character.toUpperCase(cmd);
                switch (up) {
                    case 'M':
                        x = ox + s.number();
                        y = oy + s.number();
                        p.moveTo(x, y);
                        startX = x;
                        startY = y;
                        cmd = rel ? 'l' : 'L';
                        break;
                    case 'L':
                        x = ox + s.number();
                        y = oy + s.number();
                        p.lineTo(x, y);
                        break;
                    case 'H':
                        x = ox + s.number();
                        p.lineTo(x, y);
                        break;
                    case 'V':
                        y = oy + s.number();
                        p.lineTo(x, y);
                        break;
                    case 'C':
                    case 'S': {
                        float x1, y1;
                        if (up == 'C') {
                            x1 = ox + s.number();
                            y1 = oy + s.number();
                        } else {
                            x1 = last == 'C' || last == 'S' ? 2 * x - cx : x;
                            y1 = last == 'C' || last == 'S' ? 2 * y - cy : y;
                        }
                        cx = ox + s.number();
                        cy = oy + s.number();
                        x = ox + s.number();
                        y = oy + s.number();
                        p.cubicTo(x1, y1, cx, cy, x, y);
                        break;
                    }
                    case 'Q':
                        cx = ox + s.number();
                        cy = oy + s.number();
                        x = ox + s.number();
                        y = oy + s.number();
                        p.quadTo(cx, cy, x, y);
                        break;
                    case 'T':
                        cx = last == 'Q' || last == 'T' ? 2 * x - cx : x;
                        cy = last == 'Q' || last == 'T' ? 2 * y - cy : y;
                        x = ox + s.number();
                        y = oy + s.number();
                        p.quadTo(cx, cy, x, y);
                        break;
                    case 'A': {
                        final float rx = s.number(), ry = s.number(), rot = s.number();
                        final float large = s.flag(), sweep = s.flag();
                        final float ex = ox + s.number(), ey = oy + s.number();
                        arc(p, x, y, rx, ry, rot, large != 0, sweep != 0, ex, ey);
                        x = ex;
                        y = ey;
                        break;
                    }
                    case 'Z':
                        p.close();
                        x = startX;
                        y = startY;
                        break;
                    default:
                        return p;
                }
                last = up;
            }
        } catch (RuntimeException ignore) {
            // a malformed path draws as far as it could be read
        }
        return p;
    }

    private static void arc(Path p, float x0, float y0, float rx, float ry, float deg, boolean large, boolean sweep, float x, float y) {
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        if (rx == 0 || ry == 0 || x0 == x && y0 == y) {
            p.lineTo(x, y);
            return;
        }
        final double phi = Math.toRadians(deg), cos = Math.cos(phi), sin = Math.sin(phi);
        final double dx = (x0 - x) / 2.0, dy = (y0 - y) / 2.0;
        final double x1 = cos * dx + sin * dy, y1 = -sin * dx + cos * dy;
        double a = rx, b = ry;
        final double l = x1 * x1 / (a * a) + y1 * y1 / (b * b);
        if (l > 1) {
            a *= Math.sqrt(l);
            b *= Math.sqrt(l);
        }
        final double num = a * a * b * b - a * a * y1 * y1 - b * b * x1 * x1;
        final double den = a * a * y1 * y1 + b * b * x1 * x1;
        final double k = (large != sweep ? 1 : -1) * Math.sqrt(Math.max(0, num / den));
        final double cxp = k * a * y1 / b, cyp = -k * b * x1 / a;
        final double cx = cos * cxp - sin * cyp + (x0 + x) / 2.0, cy = sin * cxp + cos * cyp + (y0 + y) / 2.0;
        final double t0 = Math.atan2((y1 - cyp) / b, (x1 - cxp) / a);
        double dt = Math.atan2((-y1 - cyp) / b, (-x1 - cxp) / a) - t0;
        if (sweep && dt < 0) dt += 2 * Math.PI;
        if (!sweep && dt > 0) dt -= 2 * Math.PI;
        final int n = Math.max(1, (int) Math.ceil(Math.abs(dt) / (Math.PI / 2)));
        final double step = dt / n, h = 4.0 / 3.0 * Math.tan(step / 4);
        for (int i = 0; i < n; i++) {
            final double s = t0 + i * step, e = s + step;
            final double sx = a * Math.cos(s), sy = b * Math.sin(s), ex = a * Math.cos(e), ey = b * Math.sin(e);
            final double c1x = sx - h * a * Math.sin(s), c1y = sy + h * b * Math.cos(s);
            final double c2x = ex + h * a * Math.sin(e), c2y = ey - h * b * Math.cos(e);
            p.cubicTo((float) (cos * c1x - sin * c1y + cx), (float) (sin * c1x + cos * c1y + cy),
                    (float) (cos * c2x - sin * c2y + cx), (float) (sin * c2x + cos * c2y + cy),
                    (float) (cos * ex - sin * ey + cx), (float) (sin * ex + cos * ey + cy));
        }
    }
}
