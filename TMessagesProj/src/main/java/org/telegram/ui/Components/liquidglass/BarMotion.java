package org.telegram.ui.Components.liquidglass;

// MIT License
// Copyright (c) 2026 Glass HQ
// Copyright (c) 2026 unzoid
// Copyright (c) 2026 ktiays (UiUi)
// Copyright (c) 2025-2026 ktiays (IPR)
// Copyright (c) 2024-Present ktiays (Respring)
//
// Permission is hereby granted, free of charge, to any person obtaining a copy of this software
// and associated documentation files (the "Software"), to deal in the Software without
// restriction, including without limitation the rights to use, copy, modify, merge, publish,
// distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
// Software is furnished to do so, subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in all copies or
// substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
// BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
// NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
// DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
// OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

/** Bottom bar motion adapted from glass-tab-bar-motion.ts. All inputs and outputs are in dp. */
final class BarMotion {
    enum Preset { DEMO, M1 }
    private static final float HANG = .22f, NEAR = 8, LIFT = 16, PULL = 32;
    private static final float SETTLE = .4f, FOLLOW = .2f, SIZE = .25f, RISE = .25f, FADE = .4f;
    private final Spring x = new Spring(), width = new Spring(), lift = new Spring(), clear = new Spring();
    private final Spring grow = new Spring(), pullX = new Spring(), pullY = new Spring(), strain = new Spring();
    private final Spring flexX = new Spring(), flexY = new Spring(), drift = new Spring();
    private final Spring glow = new Spring(), spread = new Spring();
    private float flexToX, flexToY, driftTo, flexResponse, flexDamping;
    private float prevX, speed, acceleration, since, age, glowLevel;
    private boolean initialized, raised, bending, sampled, firstSample;
    private long last;
    float center, halfWidth, halfHeight, up, size, sx = 1, sy = 1, dx, dy, flash, reach = 1.65f;

    void reset() { initialized = raised = bending = false; last = 0; }

    private void resetFlex() {
        flexX.snap(1); flexY.snap(1); drift.snap(0);
        flexToX = flexToY = 1; driftTo = 0;
        flexResponse = .444f; flexDamping = .56f;
        sampled = firstSample = false;
        speed = acceleration = since = 0;
    }

    boolean update(long now, float selected, float restWidth, float restHeight,
                   float target, float targetWidth, boolean follow, boolean down, boolean pressed,
                   boolean animate, float barW, float barH, float fromX, float fromY, float touchX, float touchY) {
        if (!initialized || !animate) {
            x.snap(selected); width.snap(restWidth);
            lift.snap(0); clear.snap(0); grow.snap(1); strain.snap(0); pullX.snap(0); pullY.snap(0);
            glow.snap(0); spread.snap(0); age = HANG; glowLevel = 0;
            raised = bending = false;
            resetFlex();
            initialized = true;
        }
        float dt = last == 0 ? 1f / 60 : Math.min(.05f, Math.max(0, (now - last) * 1e-9f));
        last = now;
        if (animate && pressed) {
            // Start on the first presented frame, including a tap that ends before that frame.
            dt = Math.min(dt > 0 ? dt : 1f / 60, 1f / 60);
            raised = true; age = 0;
            if (glow.x < .08f) spread.snap(0);
            glowLevel = Math.min(.75f, Math.max(0, glow.x) + .25f);
        }
        boolean moving = false;
        if (!animate) { x.snap(target); width.snap(targetWidth); }
        else {
            moving = x.step(target, follow ? FOLLOW : SETTLE, .85f, dt, 1);
            moving |= width.step(targetWidth, SIZE, 1, dt, 1);
        }
        age += dt;
        if (!down && age >= HANG && Math.abs(x.x - target) < NEAR) raised = false;
        moving |= lift.step(raised ? 1 : 0, RISE, 1, dt, LIFT);
        moving |= clear.step(raised ? 1 : 0, raised ? RISE : FADE, 1, dt, 2);

        final float longest = Math.max(barW, barH);
        final float t = longest < 120 ? 0 : clamp((Math.min(barW, barH) - 44) / 116, 0, 1);
        final float s = longest < 120 ? 0 : clamp((longest - 44) / 116, 0, 1);
        final float threshold = longest < 120 ? 2000 : 6000 + 18000 * t;
        final boolean held = animate && down;
        final float alongX = held ? along(touchX, fromX, barW, threshold) : 0;
        final float alongY = held ? along(touchY, fromY, barH, threshold) : 0;
        final float barResponse = held ? .262f + .052f * s : .4f - .04f * s;
        final float barDamping = held ? .625f : .375f + .225f * s;
        moving |= grow.step(held ? 1 + (16 - 12 * t) / Math.max(longest, 1) : 1, barResponse, barDamping, dt, longest);
        moving |= pullX.step(alongX * barW, barResponse, barDamping, dt, 1);
        moving |= pullY.step(alongY * barH, barResponse, barDamping, dt, 1);
        moving |= strain.step(Math.abs(alongX) - Math.abs(alongY), barResponse, barDamping, dt, longest);
        sx = Math.max(.01f, grow.x + strain.x); sy = Math.max(.01f, grow.x - strain.x);
        dx = pullX.x * sx; dy = pullY.x * sy;

        boolean lit = animate && (held || age < .2f);
        moving |= glow.omega(lit ? glowLevel : 0, lit ? 60 : 5.5, 1, dt, 1);
        boolean spreading = spread.omega(lit || glow.x > .004f ? 1 : 0, 5, 1, dt, 1);
        moving |= lit && !held || spreading && glow.x > .004f;
        flash = glow.x > .004f ? 3.55f * glow.x : 0;
        reach = 1.65f + 3 * clamp(spread.x, 0, 1);

        size = lift.x;
        up = clamp(clear.x, 0, 1);
        if (raised || up > 0 || size > 0 || bending) {
            bending = flex(dt, barW / 2 + dx + (x.x - barW / 2) * sx,
                    targetWidth + (raised ? LIFT : 0), restHeight + (raised ? LIFT : 0));
        } else resetFlex();
        center = x.x + drift.x * flexX.x;
        halfWidth = Math.max(1, (width.x + LIFT * size) * flexX.x / 2);
        halfHeight = Math.max(1, (restHeight + LIFT * size) * flexY.x / 2);
        boolean needsFrame = moving || bending || raised && !down;
        if (!needsFrame) last = 0;
        return needsFrame;
    }

    private boolean flex(float dt, float x, float w, float h) {
        since += dt;
        final float drawn = x + drift.x * flexX.x;
        if (!firstSample || since > .050000001f) {
            firstSample = true; sampled = false; prevX = drawn;
            since = speed = acceleration = 0;
        } else if (since >= .4f / 120) {
            float delta = .3f * (drawn - prevX);
            float weight = sampled ? .3f : 1;
            float next = speed + weight * (delta / since - speed);
            acceleration += weight * ((Math.abs(next) - Math.abs(speed)) / since - acceleration);
            speed = next; prevX += delta; sampled = true; since = 0;
        }
        boolean moving = flexX.step(flexToX, flexResponse, flexDamping, dt, w);
        moving |= flexY.step(flexToY, flexResponse, flexDamping, dt, h);
        moving |= drift.step(driftTo, flexResponse, flexDamping, dt, 1);
        float t = clamp((Math.min(w, h) - 37) / 33, 0, 1);
        float room = 10 + 90 * t;
        float low = .9f - .15f * t, high = 1.1f + .05f * t;
        float push = Math.abs(acceleration) < .001f ? 0 : acceleration / (2000 + 500 * t);
        float widest = Math.min(high, 1 + room / w), thinnest = Math.max(low, 1 - room / h);
        flexToX = soft(1 + push * (widest - 1), Math.max(low, 1 - room / w), widest);
        flexToY = soft(1 + push * (thinnest - 1), thinnest, Math.min(high, 1 + room / h));
        driftTo = (1 - flexToX) * w / 2 * (speed < -.001f ? -1 : 1);
        flexResponse = .444f + .056f * t; flexDamping = .56f + .34f * t;
        return moving || Math.abs(flexToX - flexX.x) > .0001f || Math.abs(flexToY - flexY.x) > .0001f;
    }

    private static float along(float now, float start, float length, float threshold) {
        float way = now - start, inside = clamp(now, 0, length) - clamp(start, 0, length);
        return Math.signum(way) * Math.min(PULL / Math.max(1, length), (Math.abs(way) - .75f * Math.abs(inside)) / threshold);
    }
    private static float soft(float x, float low, float high) {
        float edge = clamp(x, low, high), tail = (high - low) / 3;
        return tail > 0 ? edge + tail * (float) Math.tanh(.55f * (x - edge) / tail) : edge;
    }
    static float clamp(float x, float low, float high) { return Math.max(low, Math.min(high, x)); }

    private static final class Spring {
        float x, v;
        void snap(float target) { x = target; v = 0; }
        boolean step(float target, float response, float z, float dt, float unit) {
            return omega(target, 2 * Math.PI / response, z, dt, unit);
        }
        boolean omega(float target, double w, float z, float dt, float unit) {
            double d = x - target, decay = w * z, e = Math.exp(-decay * dt);
            if (z > .9995f) {
                double b = v + w * d;
                x = target + (float) ((d + b * dt) * e);
                v = (float) ((v - w * b * dt) * e);
            } else {
                double wd = w * Math.sqrt(1 - z * z), b = (v + decay * d) / wd;
                double cos = Math.cos(wd * dt), sin = Math.sin(wd * dt), delta = (d * cos + b * sin) * e;
                x = target + (float) delta;
                v = (float) (e * wd * (b * cos - d * sin) - decay * delta);
            }
            float scale = Math.max(1, Math.abs(target));
            if (Math.abs(x - target) < .0005f * scale && Math.abs(v) < .005f * scale
                    || Math.abs(x - target) * unit < .01f && Math.abs(v) * unit < .2f) {
                snap(target);
                return false;
            }
            return true;
        }
    }
}
