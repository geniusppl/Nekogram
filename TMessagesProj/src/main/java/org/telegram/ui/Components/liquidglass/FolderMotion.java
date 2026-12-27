package org.telegram.ui.Components.liquidglass;

// MIT License
//
// Copyright (c) 2026 Bilal Abdullah Gürşen
//
// Permission is hereby granted, free of charge, to any person obtaining a copy
// of this software and associated documentation files (the "Software"), to deal
// in the Software without restriction, including without limitation the rights
// to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
// copies of the Software, and to permit persons to whom the Software is
// furnished to do so, subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in all
// copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
// IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
// FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
// AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
// LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
// OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
// SOFTWARE.

/** Segmented-control motion from the Liquid Glass UI GlassLens demo. */
final class FolderMotion {
    private static final float SLIDE = 14f, SLIDE_DAMPING = .75f;
    private static final float DRAG = 40f, DRAG_DAMPING = .999f;
    private static final float PRESS = 16f, PRESS_DAMPING = .6f;
    private static final float TRAVEL_WIDTH = .12f, TRAVEL_HEIGHT = .35f;
    private final BarMotion.Spring x = new BarMotion.Spring(), width = new BarMotion.Spring();
    private final BarMotion.Spring press = new BarMotion.Spring();
    private boolean initialized, pulse, wasMoving;
    private long last;
    float center, halfWidth, halfHeight, lift;

    void reset() {
        initialized = pulse = wasMoving = false;
        last = 0;
    }

    boolean update(long now, float selected, float selectedWidth, float target, float targetWidth,
                   float height, boolean follow, boolean down, boolean start, boolean animate) {
        if (!initialized || !animate) {
            x.snap(animate ? selected : target);
            width.snap(animate ? selectedWidth : targetWidth);
            press.snap(0);
            pulse = false;
            initialized = true;
        }
        boolean moving = false;
        if (animate) {
            final float elapsed = (now - last) * 1e-9f;
            final float dt = last == 0 || !wasMoving && elapsed > .05f
                    ? 1f / 60 : Math.min(.05f, Math.max(0, elapsed));
            final float omega = follow ? DRAG : SLIDE, damping = follow ? DRAG_DAMPING : SLIDE_DAMPING;
            moving = x.omega(target, omega, damping, dt, 1);
            moving |= width.omega(targetWidth, omega, damping, dt, 1);
            // Consume a DOWN that arrived between two frames, even if UP has already arrived.
            if (start && !down) pulse = true;
            final boolean traveling = Math.abs(x.x - target) > targetWidth * .06f;
            moving |= press.omega(down || pulse || traveling ? 1 : 0, PRESS, PRESS_DAMPING, start ? 1f / 60 : dt, 100);
            if (press.x >= .18f || down) pulse = false;
        }
        center = x.x;
        lift = BarMotion.clamp(press.x, 0, 1);
        final float growth = BarMotion.clamp(press.x, 0, 1.15f);
        halfWidth = Math.max(1, width.x * (1 + TRAVEL_WIDTH * growth) / 2);
        halfHeight = Math.max(1, height * (1 + TRAVEL_HEIGHT * growth) / 2);
        wasMoving = moving;
        last = now;
        return moving;
    }
}
