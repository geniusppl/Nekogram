package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.ViewConfiguration;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedLinearLayout;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.Components.liquidglass.PillMotion;
import org.telegram.ui.Components.liquidglass.TabGlass;

import tw.nekomimi.nekogram.glass.FlClashLens;
import tw.nekomimi.nekogram.glass.JellyGlassIndicator;
import tw.nekomimi.nekogram.glass.NekoGlass;

import java.util.HashSet;
import java.util.Set;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.ListAnimator;
import me.vkryl.android.util.ClickHelper;

@SuppressLint("ViewConstructor")
/** The tab bar's glass pill floats over the content: a menu's item lifted out of the content passes under it. */
public class MainTabsLayout extends AnimatedLinearLayout implements ItemOptions.ScrimOccluder {

    @Override
    public void getScrimOcclusions(Utilities.Callback<Path> shapes) {
        if (hasM1Glass()) {
            final int inset = dp(DialogsActivity.MAIN_TABS_MARGIN - .334f);
            final float radius = Math.min(getWidth(), getHeight()) / 2f - inset;
            if (radius > 0) {
                m1Occlusion.rewind();
                m1Occlusion.addRoundRect(inset, inset, getWidth() - inset, getHeight() - inset,
                        radius, radius, Path.Direction.CW);
                shapes.run(m1Occlusion);
            }
        } else if (getBackground() instanceof BlurredBackgroundDrawable) {
            shapes.run(((BlurredBackgroundDrawable) getBackground()).getPath());
        }
    }


    private final Theme.ResourcesProvider resourcesProvider;

    public MainTabsLayout(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
    }

    private TabGlass m1Glass;
    private BlurredBackgroundDrawable m1LegacyBackground;
    private final Path m1Occlusion = new Path();
    private View m1From, m1To, m1PressTab;
    private float m1Progress, m1TouchX;
    private boolean m1Pressed, m1Paging;
    private int m1Finger = -1;
    private float m2DownX, m2DownY, m2TouchY;
    private boolean m2Started, m2Dragging;
    private final Paint m2Ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TabGlass.Foreground m2Foreground = this::captureM2Foreground;

    public boolean hasM1Glass() { return m1Glass != null && m1Glass.active(); }

    public void configureM1Glass(BlurredBackgroundDrawable legacy, TabGlass.Source source, Runnable modeChanged) {
        m1LegacyBackground = legacy;
        m1Glass = new TabGlass(this, true, source,
                () -> Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), () -> {
            final int left = getPaddingLeft(), top = getPaddingTop(), right = getPaddingRight(), bottom = getPaddingBottom();
            setBackground(hasM1Glass() ? null : m1LegacyBackground);
            setPadding(left, top, right, bottom);
            updateM1ChildSelectors();
            modeChanged.run();
        });
    }

    public void refreshM1Glass() {
        if (m1Glass == null) return;
        m1Glass.refresh();
        m1Glass.contentChanged();
    }

    public void invalidateM1Backdrop() {
        if (m1Glass != null) m1Glass.contentChanged();
    }

    public void setM1PageProgress(View from, View to, float progress) {
        m1From = from;
        m1To = to;
        m1Progress = progress;
    }

    public void setM1Paging(boolean paging) {
        m1Paging = paging;
        if (m1Glass != null) m1Glass.setBusy(m1Pressed || paging);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (m1Glass != null) m1Glass.attach();
    }

    @Override
    protected void onDetachedFromWindow() {
        m1Pressed = m1Paging = m2Started = m2Dragging = false;
        m1PressTab = null;
        m1Finger = -1;
        m1From = m1To = null;
        if (m1Glass != null) m1Glass.detach();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (m1Glass != null) m1Glass.visibilityChanged();
    }

    private static final float[] PASS_TEXT_SIZES_DP = {12f, 12f, 10f};
    private static final int[] PASS_PADDINGS_DP = {16, 8, 4};

    private int maxWidthPx;

    public void setMaxWidth(int maxWidthPx) {
        if (this.maxWidthPx != maxWidthPx) {
            this.maxWidthPx = maxWidthPx;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        final int tabHeight = height - getPaddingTop() - getPaddingBottom();

        if (maxWidthPx > 0 && width > maxWidthPx) {
            width = maxWidthPx;
        }

        final int maxTotalWidthForTabs = width - getPaddingLeft() - getPaddingRight();
        final int minTotalWidthForTabs = Math.min(dp(320), maxTotalWidthForTabs);

        int chosenPass = PASS_TEXT_SIZES_DP.length - 1;
        float lastMeasuredTextSize = -1;
        for (int pass = 0; pass < PASS_TEXT_SIZES_DP.length; pass++) {
            if (PASS_TEXT_SIZES_DP[pass] != lastMeasuredTextSize) {
                measureTabTexts(PASS_TEXT_SIZES_DP[pass]);
                lastMeasuredTextSize = PASS_TEXT_SIZES_DP[pass];
            }
            final int padding = dp(PASS_PADDINGS_DP[pass]);
            float total = 0;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                if (!isViewVisible(getChildAt(a))) continue;
                final float withMargin = tabsTextWidth[a] + padding * 2;
                total += withMargin;
            }
            final boolean fits = total <= maxTotalWidthForTabs;
            if (fits || pass == PASS_TEXT_SIZES_DP.length - 1) {
                chosenPass = pass;
                break;
            }
        }

        applyPassTextSize(chosenPass);

        final int tabPadding = dp(PASS_PADDINGS_DP[chosenPass]);
        final int maxTabTextWidthIfEq = (maxTotalWidthForTabs / Math.max(1, visibleChildCount)) - tabPadding * 2;

        float totalWidth = 0;
        int totalWeight = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (!isViewVisible(child)) {
                tabsTextWidth[a] = tabsTextWidthWithMargin[a] = 0;
                tabsWeight[a] = 0;
                continue;
            }

            tabsTextWidthWithMargin[a] = tabsTextWidth[a] + tabPadding * 2;
            tabsWeight[a] = tabsTextWidthWithMargin[a] > (maxTabTextWidthIfEq + tabPadding * 2) ? 0 : 1;

            totalWidth += tabsTextWidthWithMargin[a];
            totalWeight += tabsWeight[a];
        }

        if (totalWeight == 0) {
            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsWeight[a] = isViewVisible(getChildAt(a)) ? 1 : 0;
            }
            totalWeight = visibleChildCount;
        }

        if (totalWidth > maxTotalWidthForTabs) {
            final float m = maxTotalWidthForTabs / totalWidth;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsTextWidthWithMargin[a] *= m;
            }
        } else if (totalWidth < minTotalWidthForTabs) {
            final float growW = minTotalWidthForTabs - totalWidth;
            final float growP = growW / totalWeight;

            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsTextWidthWithMargin[a] += growP * tabsWeight[a];
            }
        }

        int l = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            if (!isViewVisible(getChildAt(a))) {
                continue;
            }

            tabsWidth[a] = Math.round(tabsTextWidthWithMargin[a]);
            tabsLeftPos[a] = l;
            l += tabsWidth[a];
        }
        setMeasuredDimension(l + getPaddingLeft() + getPaddingRight(), height);
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            child.measure(
                MeasureSpec.makeMeasureSpec(tabsWidth[a], MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tabHeight, MeasureSpec.EXACTLY));
        }

        calculateTotalSizesAfterMeasure();
    }

    public interface Tab {
        float measureTextWidth();
        default float measureTextWidth(float textSizeDp) { return measureTextWidth(); }
        default void setTextSizeDp(float textSizeDp) {}
    }



    // fills tabsTextWidth[] and return visible child count;

    private float[] tabsTextWidth;
    private float[] tabsTextWidthWithMargin;
    private int[] tabsWeight;
    private int[] tabsWidth;

    private int[] tabsLeftPos;


    private int visibleChildCount;
    private int biggestTabTextWidth;

    private void measureTabTexts(float textSizeDp) {
        final int childCount = getChildCount();
        if (tabsTextWidth == null || tabsTextWidth.length < childCount) {
            tabsTextWidth = new float[childCount];
            tabsTextWidthWithMargin = new float[childCount];
            tabsWeight = new int[childCount];
            tabsLeftPos = new int[childCount];
            tabsWidth = new int[childCount];
        }

        float maxTabWidthF = 0;
        int index = 0;

        for (int a = 0; a < childCount; a++) {
            final View child = getChildAt(a);
            if (!isViewVisible(child)) {
                tabsTextWidth[a] = -1;
                continue;
            }

            final float tabWidth;
            if (child instanceof MainTabsLayout.Tab) {
                tabWidth = ((MainTabsLayout.Tab) child).measureTextWidth(textSizeDp);
            } else {
                tabWidth = 0;
            }

            tabsTextWidth[a] = tabWidth;
            maxTabWidthF = Math.max(maxTabWidthF, tabWidth);
            index++;
        }

        biggestTabTextWidth = (int) Math.ceil(maxTabWidthF);
        visibleChildCount = index;
    }

    private void applyPassTextSize(int pass) {
        final float textSizeDp = PASS_TEXT_SIZES_DP[pass];
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof MainTabsLayout.Tab) {
                ((MainTabsLayout.Tab) child).setTextSizeDp(textSizeDp);
            }
        }
    }

    @Override
    protected void setChildVisibilityFactor(View view, float factor) {
        final float s = lerp(0.7f, 1f, factor);
        view.setAlpha(factor);
        view.setScaleX(s);
        view.setScaleY(s);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        checkVisualWidth();
        if (changed && m1Glass != null) {
            m1Glass.dirty();
            m1Glass.invalidateBarForeground();
        }
    }

    @Override
    protected void onItemsChanged() {
        super.onItemsChanged();
        checkVisualWidth();
        if (hasM1Glass()) updateM1ChildSelectors();
    }

    private void checkVisualWidth() {
        for (int a = 0, N = getEntriesCount(); a < N; a++) {
            final ListAnimator.Entry<Holder> entry = getEntry(a);
            final float width = entry.getRectF().width();
            ((GlassTabView) entry.item.view).setVisualWidth(width);
        }
    }








    public void setTabSelected(View tab, boolean animated) {
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof GlassTabView) {
                ((GlassTabView) child).setSelected(child == tab, animated);
            }
        }
    }

    private View findSelectedTab() {
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }

            if (child instanceof GlassTabView) {
                if (((GlassTabView) child).isTabSelected()) {
                    return child;
                }
            }
        }
        return null;
    }

    private final Runnable restoreDrawSelector = () -> setSkipDrawSelector(false);

    private boolean drawCustomSelector;
    private void setSkipDrawSelector(boolean skipDrawSelector) {
        drawCustomSelector = skipDrawSelector;
        if (drawCustomSelector) {
            selectorPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider), 0.09f));
        }
        updateM1ChildSelectors();
        invalidate();
    }

    private void updateM1ChildSelectors() {
        final boolean skip = drawCustomSelector || hasM1Glass();
        for (int a = 0, n = getChildCount(); a < n; a++) {
            View child = getChildAt(a);
            if (child instanceof GlassTabView) {
                GlassTabView tab = (GlassTabView) child;
                tab.setSkipDrawSelector(skip);
                if (!hasM1Glass()) tab.setM2Neutral(false);
            }
        }
    }







    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (hasM1Glass()) {
            drawM2Bar(canvas);
            if (canvas.isHardwareAccelerated()) m1Glass.hud(canvas);
            return;
        } else if (drawCustomSelector) {
            final float x = animatedLongSelectedViewCenterX + animatedLongSelectedViewOffsetX;
            final float sWidth = getInterpolatedWidthByX(x, this);
            final float sHeight = getHeight() - getPaddingTop() - getPaddingBottom();

            canvas.drawRoundRect(
                    x - sWidth / 2f, (getHeight() - sHeight) / 2f,
                    x + sWidth / 2f, (getHeight() + sHeight) / 2f,
                    sHeight / 2f, sHeight / 2f, selectorPaint);
        }

        super.dispatchDraw(canvas);
        tw.nekomimi.nekogram.bowel.Bowel.adornTabBar(canvas, getWidth(), getHeight(), dp(DialogsActivity.MAIN_TABS_MARGIN));
        if (hasM1Glass() && canvas.isHardwareAccelerated()) m1Glass.hud(canvas);
    }

    private void drawM2Bar(Canvas canvas) {
        final int inset = dp(DialogsActivity.MAIN_TABS_MARGIN - .334f);
        final float right = getWidth() - inset, bottom = getHeight() - inset;
        if (right <= inset || bottom <= inset) { super.dispatchDraw(canvas); return; }
        final int color = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        final boolean demo = m1Glass.demoBarMotion();
        View selected = findSelectedTab();
        final View from = visibleM1Tab(m1From) ? m1From : selected;
        final boolean hasPill = visibleM1Tab(from);
        final boolean swiping = hasPill && visibleM1Tab(m1To) && m1To != from;
        final float selectedCenter = hasPill ? m1Center(from) : getWidth()/2f;
        final float selectedWidth = hasPill ? m1Width(from) : bottom-inset;
        float center = swiping ? lerp(selectedCenter, m1Center(m1To), m1Progress) : selectedCenter;
        float width = swiping ? lerp(selectedWidth, m1Width(m1To), m1Progress) : selectedWidth;
        boolean follow = swiping;
        if (m1Pressed && visibleM1Tab(m1PressTab)) {
            if (demo) {
                final View over = m2Dragging ? m2TabAt(m1TouchX) : m1PressTab;
                final float extra = dp(8); // PILL_OVER twice, as in the demo
                width = m1Width(over);
                final float half = (width+extra)/2;
                center = m1Center(m1PressTab) + (m2Dragging ? m1TouchX-m2DownX : 0);
                center = Math.max(inset+half, Math.min(right-half, center));
                follow = m2Dragging;
            } else if (isInLongPress) {
                final float clamped = clampXToChildrenCenters(m1TouchX, this);
                center = PillMotion.rubberBand(m1TouchX, clamped, clamped, dp(16));
                width = getInterpolatedWidthByX(clamped, this);
                follow = true;
            } else if (!swiping) {
                center = m1Center(m1PressTab);
                width = m1Width(m1PressTab);
                center += PillMotion.rubberBand(m1TouchX-center, 0, 0, dp(7));
                follow = true;
            }
        }
        float extra = demo ? dp(8) : 0;
        m1Glass.stepBar(selectedCenter, selectedWidth+extra, center, width+extra, inset, inset, right, bottom,
                demo ? bottom-inset-dp(8) : getHeight()-getPaddingTop()-getPaddingBottom(), follow, m1Pressed && hasPill, m2Started && hasPill,
                m2DownX, m2DownY, m1TouchX, m2TouchY);
        m2Started = false;
        final boolean front = hasPill && m1Glass.prepareBarForeground(canvas, m2Foreground);
        final boolean neutral = m1Glass.barCoversForeground(front);
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) instanceof GlassTabView) ((GlassTabView) getChildAt(i)).setM2Neutral(neutral);
        }
        final int save = canvas.save();
        m1Glass.transformBar(canvas);
        m1Glass.drawBarBase(canvas, color, hasPill, front);
        super.dispatchDraw(canvas);
        if (hasPill) m1Glass.drawBarLens(canvas, color, front);
        canvas.restoreToCount(save);
    }

    private void captureM2Foreground(Canvas canvas) {
        m2Ink.setColorFilter(new PorterDuffColorFilter(
                Theme.getColor(Theme.key_glass_tabSelectedText, resourcesProvider), PorterDuff.Mode.SRC_IN));
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            if (!(child instanceof GlassTabView) || !visibleM1Tab(child)) continue;
            final int save = canvas.save();
            canvas.translate(child.getX(), child.getY());
            ((GlassTabView) child).drawM2Foreground(canvas, m2Ink);
            canvas.restoreToCount(save);
        }
    }

    private View m2TabAt(float x) {
        View selected = findSelectedTab();
        final float over = dp(4);
        if (visibleM1Tab(selected) && selected.isEnabled() && selected.isClickable()
                && Math.abs(x-m1Center(selected)) < m1Width(selected)/2+over) return selected;
        View best = m1PressTab;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < getChildCount(); i++) {
            View tab = getChildAt(i);
            if (!visibleM1Tab(tab) || !tab.isEnabled() || !tab.isClickable()) continue;
            float d = Math.abs(x-m1Center(tab));
            if (d < m1Width(tab)/2+over) return tab;
            if (d < distance) { distance = d; best = tab; }
        }
        return best;
    }

    private boolean visibleM1Tab(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && isViewVisible(v) && v.getWidth() > 0;
    }

    private float m1Center(View v) {
        for (int i = 0; i < getEntriesCount(); i++) {
            final ListAnimator.Entry<Holder> e = getEntry(i);
            if (e.item.view == v) return getPaddingLeft() + e.getRectF().centerX();
        }
        return v.getX() + v.getWidth() / 2f;
    }

    private float m1Width(View v) {
        for (int i = 0; i < getEntriesCount(); i++) {
            final ListAnimator.Entry<Holder> e = getEntry(i);
            if (e.item.view == v) return e.getRectF().width();
        }
        return v.getWidth();
    }


    final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final SpringAnimation scaleX = new SpringAnimation(this, DynamicAnimation.SCALE_X, 1f);
    final SpringAnimation scaleY = new SpringAnimation(this, DynamicAnimation.SCALE_Y, 1f);

    final SpringAnimation selectedTabPositionOffsetX = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("selectedTabPositionOffsetX") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.animatedLongSelectedViewOffsetX;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.animatedLongSelectedViewOffsetX = value;
            object.invalidate();
        }
    });
    final SpringAnimation selectedTabPositionX = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("selectedTabPositionX") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.animatedLongSelectedViewCenterX;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.animatedLongSelectedViewCenterX = value;
            object.invalidate();
        }
    });

    {
        selectedTabPositionOffsetX.setSpring(new SpringForce(1)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY));
        scaleX.setSpring(new SpringForce(1f)
            .setStiffness(250)
            .setDampingRatio(0.25f));
        scaleY.setSpring(new SpringForce(1f)
            .setStiffness(250)
            .setDampingRatio(0.25f));
        selectedTabPositionX.setSpring(new SpringForce(1f)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY));
    }

    private float animatedLongSelectedViewCenterX;
    private float animatedLongSelectedViewOffsetX;

    private boolean isInLongPress;
    private float lastLongSelectedViewCenterX;
    private float lastLongSelectedViewWidth;
    private View lastLongSelectedView;




    public static View findChildUnder(ViewGroup parent, float x, float y) {
        for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            View child = parent.getChildAt(i);

            if (child.getVisibility() != View.VISIBLE) continue;

            if (x >= child.getLeft() && x <= child.getRight()
                    && y >= child.getTop() && y <= child.getBottom()) {
                return child;
            }
        }
        return null;
    }

    private void checkLongMove(float x_, float y, boolean start, boolean end) {
        final float x = clampXToChildrenCenters(x_, this);
        final View found = findNearestVisibleChildByX(x, this);
        if (start) {
            View selected = findSelectedTab();
            if (selected != null) {
                animatedLongSelectedViewCenterX = selected.getX() + selected.getWidth() / 2f;
                animatedLongSelectedViewOffsetX = animatedLongSelectedViewCenterX - x;
                selectedTabPositionOffsetX.animateToFinalPosition(0);
                if (selected != found && found != null) {
                    found.performClick();
                }
            }
            selectedTabPositionX.cancel();
        }

        if (!end) {
            animatedLongSelectedViewCenterX = x;
            invalidate();
        }

        if (found != null) {
            lastLongSelectedView = found;
            setTabSelected(found, true);

            if (end) {
                final float vw = found.getWidth();
                final float cx = found.getX() + vw / 2f;
                if (lastLongSelectedViewWidth != vw || lastLongSelectedViewCenterX != cx) {
                    selectedTabPositionX.animateToFinalPosition(cx);
                }
            }
        }
    }

    private final Set<View> tabsWithIgnoreClick = new HashSet<>();
    public void addTabToIgnoreClick(View v) {
        tabsWithIgnoreClick.add(v);
    }

    private final BoolAnimator animatorIsScaled = new BoolAnimator(0, (a, factor, c, g) -> {
        if (hasJelly() || hasM1Glass() && m1Glass.demoBarMotion()) {
            return;
        }
        setScaleX(lerp(1, 1.019f, factor));
        setScaleY(lerp(1, 1.019f, factor));
    }, CubicBezierInterpolator.EASE_OUT_QUINT, 380);

    private final ClickHelper clickHelper = new ClickHelper(new ClickHelper.Delegate() {
        @Override
        public boolean needClickAt(View view, float x, float y) {
            lastLongSelectedView = null;
            final View found = findChildUnder(MainTabsLayout.this, x, y);
            return found != null && !tabsWithIgnoreClick.contains(found);
        }

        @Override
        public void onClickAt(View view, float x, float y) {
        }

        @Override
        public boolean needLongPress(float x, float y) {
            return true;
        }

        @Override
        public boolean needCancelTouchBySlopMove() {
            return false;
        }


        @Override
        public boolean onLongPressRequestedAt(View view, float x, float y) {
            checkPivot(view, x, y);
            isInLongPress = true;
            AndroidUtilities.cancelRunOnUIThread(restoreDrawSelector);
            setSkipDrawSelector(true);
            checkLongMove(x, y, true, false);
            invalidate();
            longTouchStart();
            return true;
        }

        @Override
        public void onLongPressMove(View view, MotionEvent e, float x, float y, float startX, float startY) {
            checkPivot(view, x, y);
            checkLongMove(x, y, false, false);
            invalidate();
        }

        @Override
        public long getLongPressDuration() {
            return ClickHelper.Delegate.super.getLongPressDuration() * 750 / 1000;
        }

        @Override
        public void onLongPressFinish(View view, float x, float y) {
            checkPivot(view, x, y);
            checkLongMove(x, y, false, true);
            isInLongPress = false;
            AndroidUtilities.runOnUIThread(restoreDrawSelector, 450);
            if (lastLongSelectedView != null) {
                lastLongSelectedView.performClick();
            }
            lastLongSelectedView = null;
            invalidate();
            longTouchEnd();
        }

        @Override
        public void onLongPressCancelled(View view, float x, float y) {
            checkPivot(view, x, y);
            checkLongMove(x, y, false, true);
            isInLongPress = false;
            AndroidUtilities.runOnUIThread(restoreDrawSelector, 450);
            lastLongSelectedView = null;
            invalidate();
            longTouchEnd();
        }

        private void longTouchStart() {
            animatorIsScaled.setValue(true, true);

            /*
            if (!scaleX.isRunning()) {
                scaleX.setStartVelocity(-0.45f);
                scaleY.setStartVelocity(-0.45f);
            }
            scaleX.animateToFinalPosition(1.012f);
            scaleY.animateToFinalPosition(1.012f);
            */
        }

        private void longTouchEnd() {
            animatorIsScaled.setValue(false, true);

            /*
            if (!scaleX.isRunning()) {
                scaleX.setStartVelocity(0.25f);
                scaleY.setStartVelocity(0.25f);
            }
            scaleX.animateToFinalPosition(1f);
            scaleY.animateToFinalPosition(1f);
            */
        }
    });

    @Override
    public void setScaleY(float scaleY) {
        super.setScaleY(scaleY);
        checkLayerType();
    }

    @Override
    public void setScaleX(float scaleX) {
        super.setScaleX(scaleX);
        checkLayerType();
    }

    private void checkLayerType() {
        if (jelly != null) {
            return;
        }
        final int layerType = Math.abs(getScaleX() - 1f) < 0.0001f && Math.abs(getScaleY() - 1f) < 0.0001f ?
            View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE;

        if (getLayerType() != layerType) {
            setLayerType(layerType, null);
            invalidate();
        }
    }


    private void checkPivot(View view, float x, float y) {
        if (jelly != null) {
            return;
        }
        float w = view.getWidth();
        float h = view.getHeight();

        if (w <= 0f || h <= 0f) {
            return;
        }

        float cx = w * 0.5f;
        float cy = h * 0.5f;

        float dx = x - cx;
        float dy = y - cy;

        float halfW = w * 0.5f;
        float halfH = h * 0.5f;

        float nx = dx / halfW;
        float ny = dy / halfH;

        float r = (float) Math.sqrt(nx * nx + ny * ny);

        float pivotX;
        float pivotY;

        if (r > 1e-4f) {
            float mappedR = 1.5f * r / (r + 0.5f);

            float scale = mappedR / r;
            pivotX = cx + dx * scale;
            pivotY = cy + dy * scale;
        } else {
            pivotX = cx;
            pivotY = cy;
        }

        pivotX = lerp(cx, pivotX, 1f);
        pivotY = lerp(cy, pivotY, 3f);

        view.setPivotX(pivotX);
        view.setPivotY(pivotY);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (hasM1Glass() && handleM2Touch(ev)) return true;
        clickHelper.onTouchEvent(this, ev);
        return super.dispatchTouchEvent(ev);
    }


    private boolean handleM2Touch(MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            m1PressTab = findChildUnder(this, ev.getX(), ev.getY());
            m1Pressed = visibleM1Tab(m1PressTab) && m1PressTab.isEnabled();
            m1Finger = m1Pressed ? ev.getPointerId(0) : -1;
            m2DownX = m1TouchX = ev.getX();
            m2DownY = m2TouchY = ev.getY();
            m2Started = m1Pressed;
            m2Dragging = false;
        }
        final int index = m1Finger >= 0 ? ev.findPointerIndex(m1Finger) : -1;
        if (index >= 0) {
            m1TouchX = ev.getX(index);
            m2TouchY = ev.getY(index);
        }
        if (action == MotionEvent.ACTION_MOVE && index >= 0 && m1Glass.demoBarMotion() && !m2Dragging
                && !isInLongPress && (!m1PressTab.isLongClickable()
                || ev.getEventTime()-ev.getDownTime() < ViewConfiguration.getLongPressTimeout())) {
            final float dx = Math.abs(m1TouchX-m2DownX);
            if (dx >= ViewConfiguration.get(getContext()).getScaledTouchSlop() && dx > Math.abs(m2TouchY-m2DownY)) {
                m2Dragging = true;
                final MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                clickHelper.onTouchEvent(this, cancel);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            }
        }
        boolean handled = m2Dragging;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_UP && ev.getPointerId(ev.getActionIndex()) == m1Finger) {
            // On Android leave single taps and long presses to the child. Only a slop-qualified
            // drag is ours; it commits once and still uses the tab/pager's existing click checks.
            final View target = m2Dragging && m1Finger >= 0 && action != MotionEvent.ACTION_CANCEL ? m2TabAt(m1TouchX) : null;
            m1Pressed = false;
            m1PressTab = null;
            m1Finger = -1;
            // After the tracked finger lifts in a multi-touch drag, swallow the remainder
            // of that stream too; the child has already seen ACTION_CANCEL.
            m2Dragging = handled && action == MotionEvent.ACTION_POINTER_UP;
            if (target != null && target != findSelectedTab()) target.performClick();
        }
        m1Glass.setBusy(m1Pressed || m1Paging);
        invalidate();
        return handled;
    }

    private static float clampXToChildrenCenters(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return x;
        }

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        boolean found = false;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX < min) min = centerX;
            if (centerX > max) max = centerX;

            found = true;
        }

        if (!found) {
            return x;
        }

        if (x < min) return min;
        if (x > max) return max;
        return x;
    }

    @Nullable
    private static View findNearestVisibleChildByX(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return null;
        }

        View nearest = null;
        float nearestDistance = Float.MAX_VALUE;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;
            float distance = Math.abs(centerX - x);

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = view;
            }
        }

        return nearest;
    }

    private static float getInterpolatedWidthByX(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return 0f;
        }

        View left = null;
        View right = null;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX <= x && (left == null || centerX > getCenterX(left))) {
                left = view;
            }

            if (centerX >= x && (right == null || centerX < getCenterX(right))) {
                right = view;
            }
        }

        if (left == null && right == null) {
            return 0f;
        }

        if (left == null) {
            return right.getWidth();
        }

        if (right == null) {
            return left.getWidth();
        }

        float leftX = getCenterX(left);
        float rightX = getCenterX(right);

        if (left == right || leftX == rightX) {
            return left.getWidth();
        }

        float ratio = (x - leftX) / (rightX - leftX);
        return lerp(left.getWidth(), right.getWidth(), ratio);
    }

    private static float getCenterX(View v) {
        return v.getX() + v.getWidth() * 0.5f;
    }

    // ---------------------------------------------------------------------------------------
    // Nekogram Liquid Glass: jelly glass pill indicator.
    // Drag/stretch/squash/settle behaviour ported from prism_ui NavigationDock
    // (https://github.com/chen08209/prism_ui, FlClash, GPL-3.0). Only active when the
    // Neko "Liquid Glass" switch is on; otherwise jelly == null and nothing below runs.
    // ---------------------------------------------------------------------------------------

    private final JellyGlassIndicator jelly = NekoGlass.isActive() ? new JellyGlassIndicator(this) : null;
    // FlClash's clear glass lens (prism_ui _GlassLens + _LensContent), API 33+
    private final Object flclashLens = jelly != null && Build.VERSION.SDK_INT >= 33 && !jelly.isLgui() ? FlClashLens.create() : null;
    // glass style "Liquid Glass UI": GlassTabBar's lens (tw.nekomimi.nekogram.glass.LguiTabLens)
    private final Object lguiLens = jelly != null && Build.VERSION.SDK_INT >= 33 && jelly.isLgui() ? tw.nekomimi.nekogram.glass.LguiTabLens.create() : null;
    private float lguiLastUp;
    private View lguiLastSelected;
    private Drawable lensBackdrop;
    private boolean jellyPressed;
    private final RectF jellyRect = new RectF();
    private final Path jellyPath = new Path();
    private boolean jellyDragging;
    private float jellyDownX;
    private float jellyDragX;
    private View jellyDragStartSelected;
    private View jellyHover;
    private float jellyGestureX = Float.NaN;
    private long jellyGestureTime;
    private long jellyFollowEndTime;
    private boolean jellyWasFollowing;

    public boolean hasJelly() {
        return jelly != null;
    }

    /**
     * What the lens bends: the bar's blurred backdrop over the whole view (and past it), so the
     * part of the lens that rises above the bar still has something under it.
     */
    public void setLensBackdrop(Drawable backdrop) {
        lensBackdrop = backdrop;
        if (backdrop != null) {
            backdrop.setCallback(this);
        }
    }

    public Drawable getLensBackdrop() {
        return lensBackdrop;
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return who == lensBackdrop || super.verifyDrawable(who);
    }

    /** Center x of the pager position under the finger, or NaN when the pager is not dragged. */
    public void setJellyGestureX(float x) {
        if (jelly == null) {
            return;
        }
        jellyGestureX = x;
        jellyGestureTime = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    public void onViewAdded(View child) {
        super.onViewAdded(child);
        if (jelly != null && child instanceof GlassTabView) {
            ((GlassTabView) child).setSkipDrawSelector(true);
        }
    }

    private float jellyPitch() {
        int count = 0;
        float sum = 0;
        for (int i = 0; i < getChildCount(); i++) {
            final View v = getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && v.getWidth() > 0) {
                sum += v.getWidth();
                count++;
            }
        }
        return count == 0 ? dp(64) : sum / count;
    }

    private boolean drawJelly(Canvas canvas) {
        final float height = getHeight() - getPaddingTop() - getPaddingBottom();
        if (height <= 0) {
            return false;
        }
        final long now = SystemClock.uptimeMillis();
        float targetX;
        int mode;
        if (jellyDragging) {
            targetX = jellyDragX;
            mode = JellyGlassIndicator.MODE_FOLLOW;
        } else if (jellyPressed && !isInLongPress && findNearestVisibleChildByX(clampXToChildrenCenters(jellyDownX, this), this) != null) {
            targetX = getCenterX(findNearestVisibleChildByX(clampXToChildrenCenters(jellyDownX, this), this));
            mode = JellyGlassIndicator.MODE_TRAVEL;
        } else if (isInLongPress) {
            targetX = animatedLongSelectedViewCenterX + animatedLongSelectedViewOffsetX;
            mode = JellyGlassIndicator.MODE_FOLLOW;
        } else if (!Float.isNaN(jellyGestureX) && now - jellyGestureTime < 400) {
            targetX = jellyGestureX;
            mode = JellyGlassIndicator.MODE_FOLLOW;
        } else {
            final View selected = findSelectedTab();
            if (selected == null) {
                return false;
            }
            targetX = getCenterX(selected);
            mode = now - jellyFollowEndTime < 700 ? JellyGlassIndicator.MODE_SETTLE : JellyGlassIndicator.MODE_TRAVEL;
        }
        if (mode == JellyGlassIndicator.MODE_FOLLOW) {
            jellyWasFollowing = true;
        } else if (jellyWasFollowing) {
            jellyWasFollowing = false;
            jellyFollowEndTime = now;
            mode = JellyGlassIndicator.MODE_SETTLE;
        }
        final float targetW = getInterpolatedWidthByX(clampXToChildrenCenters(targetX, this), this);
        if (targetW <= 0) {
            return false;
        }
        jelly.setPitch(jellyPitch());
        jelly.setTarget(targetX, targetW, mode);
        jelly.step();
        applyJellyPress();
        // (GlassTabBar: the pill is PILL_OVER = 4 short of the bar at top and bottom, and lifts 16 bigger)
        final float pillHeight = jelly.isLgui() ? Math.max(1f, height - dp(8)) : height;
        jelly.getRect(jellyRect, getPaddingTop() + height / 2f, pillHeight, dp(FlClashLens.LENS_GROWTH_DP));
        if (jellyRect.height() > getHeight()) {
            jellyRect.inset(0, (jellyRect.height() - getHeight()) / 2f);
        }
        final float r = jellyRect.height() / 2f;
        final float lift = jelly.getLift();
        final int accent = Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider);

        if (jelly.isLgui()) {
            final boolean dark = Theme.isCurrentThemeDark();
            final int pill = NekoGlass.lguiPillColor(dark);
            final float up = jelly.getClear();
            boolean lensDrawn = false;
            if (up >= 0.002f && Build.VERSION.SDK_INT >= 33 && lguiLens != null) {
                // smart-48 diag: bar lens timing (HUD lensBar) + trace section
                final long lensT0 = System.nanoTime();
                android.os.Trace.beginSection("neko.lens.bar");
                try {
                    lensDrawn = drawLguiLens(canvas, pillHeight, up, lift, dark, pill);
                } finally {
                    android.os.Trace.endSection();
                    tw.nekomimi.nekogram.glass.LguiDebug.time(tw.nekomimi.nekogram.glass.LguiDebug.T_LENS_BAR, System.nanoTime() - lensT0);
                }
            }
            if (lensDrawn) {
                lguiLastUp = up;
                return true;
            }
            lguiLastUp = up;
            if (Build.VERSION.SDK_INT >= 33 && lguiLens != null) {
                warmLguiLens(canvas, pillHeight, dark, pill);
            }
            NekoGlass.drawLguiPill(canvas, jellyRect, r, pill, 1f);
            super.dispatchDraw(canvas);
            return true;
        }

        // prism_ui _Lens: on glass the selection rests as a tinted platter and clears as it lifts
        if (lift < 1f) {
            NekoGlass.drawPill(canvas, jellyRect, r, accent, 0f, 1f - Math.max(0f, lift));
        }

        if (lift > 0.004f && Build.VERSION.SDK_INT >= 33 && flclashLens != null && drawFlClashLens(canvas, r, lift, accent)) {
            return true;
        }

        if (lift > 0.02f) {
            // fallback: the lifted lens magnifies what is under it (prism_ui _lensMagnify = 0.16)
            jellyPath.rewind();
            jellyPath.addRoundRect(jellyRect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipOutPath(jellyPath);
            super.dispatchDraw(canvas);
            canvas.restore();
            canvas.save();
            canvas.clipPath(jellyPath);
            final float s = 1f + 0.16f * lift;
            canvas.scale(s, s, jellyRect.centerX(), jellyRect.centerY());
            super.dispatchDraw(canvas);
            canvas.restore();
        } else {
            super.dispatchDraw(canvas);
        }
        return true;
    }

    /**
     * prism_ui _PressTransform: a press swells the bar by min(2 * 1/8, 16dp / longest side) and a
     * pull past either end stretches it along x by pull / width * 0.5 and moves it with the pull.
     */
    private void applyJellyPress() {
        final float panelW = Math.max(1f, getWidth() - dp(DialogsActivity.MAIN_TABS_MARGIN) * 2f);
        final float growth = Math.min(JellyGlassIndicator.PRESS_GROWTH * 2f, dp(JellyGlassIndicator.MAX_PRESS_GROWTH_DP) / panelW);
        final float swell = 1f + jelly.getSwell() * growth;
        final float pull = jelly.getPull();
        final float sx = swell * (1f + Math.abs(pull) / panelW * JellyGlassIndicator.PULL_STRETCH);
        setPivotX(getWidth() / 2f);
        setPivotY(getHeight() / 2f);
        if (Math.abs(getScaleX() - sx) > 1e-4f) {
            setScaleX(sx);
        }
        if (Math.abs(getScaleY() - swell) > 1e-4f) {
            setScaleY(swell);
        }
        if (Math.abs(getTranslationX() - pull) > 0.05f) {
            setTranslationX(pull);
        }
    }

    private final FlClashLens.ContentPainter lensContentPainter = this::drawTabsMagnified;

    /** _LensTint: every destination scaled about its own center, as the lens magnifies it. */
    private void drawTabsMagnified(Canvas canvas, float magnify) {
        final long time = getDrawingTime();
        for (int i = 0, N = getChildCount(); i < N; i++) {
            final View child = getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() <= 0) {
                continue;
            }
            canvas.save();
            canvas.scale(magnify, magnify, child.getX() + child.getWidth() / 2f, child.getY() + child.getHeight() / 2f);
            drawChild(canvas, child, time);
            canvas.restore();
        }
    }

    @androidx.annotation.RequiresApi(api = 33)
    private boolean drawLguiLens(Canvas canvas, float pillHeight, float up, float size, boolean dark, int pill) {
        final tw.nekomimi.nekogram.glass.LguiTabLens lens = (tw.nekomimi.nekogram.glass.LguiTabLens) lguiLens;
        if (lens.isFailed() || !canvas.isHardwareAccelerated()) {
            return false;
        }
        final Drawable backdrop = lensBackdrop != null ? lensBackdrop : getBackground();
        if (backdrop == null) {
            return false;
        }
        final View selected = findSelectedTab();
        if (lguiLastUp < 0.002f || selected != lguiLastSelected) {
            // the labels are pictured once as the lens rises (and when the selection changes)
            lens.invalidateLabels();
            lguiLastSelected = selected;
        }
        final int w = getWidth(), h = getHeight();
        final int out = lensBackdrop != null ? dp(24) : 0;
        final float r = jellyRect.height() / 2f;
        // the tabs outside the lens as they are
        jellyPath.rewind();
        jellyPath.addRoundRect(jellyRect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipOutPath(jellyPath);
        super.dispatchDraw(canvas);
        canvas.restore();
        // and the lens over them: the bar bent round it, the labels magnified in it (tabLens)
        if (!lens.draw(canvas, w, h, jellyRect, pillHeight, up, size, dark, backdrop, -out, -out, w + out, h + out,
                pill, Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) | 0xFF000000, 1f, lguiLabelsPainter)) {
            canvas.save();
            canvas.clipPath(jellyPath);
            final float s = 1f + tw.nekomimi.nekogram.glass.JellyGlassIndicator.LGUI_MAGNIFY * size;
            canvas.scale(s, s, jellyRect.centerX(), jellyRect.centerY());
            super.dispatchDraw(canvas);
            canvas.restore();
        }
        return true;
    }

    /** smart-42: the lens drawn once invisibly ~1 s after the bar shows, so the first tap does not compile its shader. */
    @androidx.annotation.RequiresApi(api = 33)
    private void warmLguiLens(Canvas canvas, float pillHeight, boolean dark, int pill) {
        try {
            final tw.nekomimi.nekogram.glass.LguiTabLens lens = (tw.nekomimi.nekogram.glass.LguiTabLens) lguiLens;
            if (!canvas.isHardwareAccelerated() || !lens.wantsWarm(this)) {
                return;
            }
            final Drawable backdrop = lensBackdrop != null ? lensBackdrop : getBackground();
            if (backdrop == null) {
                return;
            }
            final int w = getWidth(), h = getHeight();
            final int out = lensBackdrop != null ? dp(24) : 0;
            lens.warm(canvas, w, h, jellyRect, pillHeight, dark, backdrop, -out, -out, w + out, h + out,
                pill, Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) | 0xFF000000, lguiLabelsPainter);
            lens.invalidateLabels();
            // smart-43: re-record next frame so the warmed (live, whole-width) lens node leaves this
            // view's display list instead of being re-rendered with every backdrop change at rest
            postInvalidateOnAnimation();
        } catch (Throwable ignore) {
        }
    }

    private final tw.nekomimi.nekogram.glass.LguiTabLens.LabelsPainter lguiLabelsPainter = c -> drawTabsMagnified(c, 1f);

    @androidx.annotation.RequiresApi(api = 33)
    private boolean drawFlClashLens(Canvas canvas, float r, float lift, int accent) {
        final FlClashLens lens = (FlClashLens) flclashLens;
        if (lens.isFailed() || !canvas.isHardwareAccelerated()) {
            return false;
        }
        final Drawable backdrop = lensBackdrop != null ? lensBackdrop : getBackground();
        if (backdrop == null) {
            return false;
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final int w = getWidth(), h = getHeight();
        final int out = lensBackdrop != null ? dp(24) : 0;
        // _lensShadows under the clear lens, then the lens bending the bar (_GlassLens)
        lens.drawShadow(canvas, jellyRect, lift, dark);
        if (!lens.drawGlass(canvas, w, h, jellyRect, r, lift, dark, backdrop, -out, -out, w + out, h + out)) {
            return false;
        }
        // destinations outside the lens as they are
        jellyPath.rewind();
        jellyPath.addRoundRect(jellyRect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipOutPath(jellyPath);
        super.dispatchDraw(canvas);
        canvas.restore();
        // and inside it magnified, tinted and warped by a pane of their own (_LensContent)
        if (!lens.drawContent(canvas, w, h, jellyRect, r, lift, dark, accent, lensContentPainter)) {
            canvas.save();
            canvas.clipPath(jellyPath);
            final float s = 1f + FlClashLens.LENS_MAGNIFY * lift;
            canvas.scale(s, s, jellyRect.centerX(), jellyRect.centerY());
            super.dispatchDraw(canvas);
            canvas.restore();
        }
        return true;
    }

    private void updateJellyDrag(float x) {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = 0; i < getChildCount(); i++) {
            final View v = getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            final float c = getCenterX(v);
            min = Math.min(min, c);
            max = Math.max(max, c);
        }
        if (min > max) {
            return;
        }
        final float pitch = jellyPitch();
        float cx = x;
        if (x < min) {
            cx = min + JellyGlassIndicator.rubberBand(x - min, pitch * JellyGlassIndicator.OVERDRAG);
        } else if (x > max) {
            cx = max + JellyGlassIndicator.rubberBand(x - max, pitch * JellyGlassIndicator.OVERDRAG);
        }
        final float overshoot = x - Math.max(0, Math.min(getWidth(), x));
        jelly.setPull(JellyGlassIndicator.rubberBand(overshoot, Math.min(getWidth(), getHeight()) * 7f / 32f));
        jellyDragX = cx;
        final View found = findNearestVisibleChildByX(clampXToChildrenCenters(cx, this), this);
        if (found != null && found != jellyHover) {
            jellyHover = found;
            setTabSelected(found, true);
            try {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {
            }
        }
        invalidate();
    }

    private boolean handleJellyTouch(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                jellyDragging = false;
                jellyDownX = ev.getX();
                jellyPressed = true;
                jelly.setPressed(true);
                invalidate();
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!jellyDragging) {
                    if (isInLongPress || Math.abs(ev.getX() - jellyDownX) < ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                        return false;
                    }
                    jellyDragging = true;
                    jellyDragStartSelected = findSelectedTab();
                    jellyHover = jellyDragStartSelected;
                    final MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    clickHelper.onTouchEvent(this, cancel);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                updateJellyDrag(ev.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                jellyPressed = false;
                jelly.setPressed(false);
                invalidate();
                if (!jellyDragging) {
                    return false;
                }
                jellyDragging = false;
                jelly.setPull(0);
                View target = null;
                if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    // carry a flick on, as prism_ui _fling does (100ms projection)
                    final float pitch = jellyPitch();
                    final float projected = jellyDragX + Math.max(-pitch, Math.min(pitch, jelly.getVelocity() * 0.1f));
                    target = findNearestVisibleChildByX(clampXToChildrenCenters(projected, this), this);
                }
                if (target != null && target != jellyDragStartSelected) {
                    setTabSelected(target, true);
                    target.performClick();
                } else if (jellyDragStartSelected != null) {
                    setTabSelected(jellyDragStartSelected, true);
                }
                jellyDragStartSelected = null;
                jellyHover = null;
                return true;
        }
        return jellyDragging;
    }
}
