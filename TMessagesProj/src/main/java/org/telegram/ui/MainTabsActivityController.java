package org.telegram.ui;

public interface MainTabsActivityController {
    void setTabsVisible(boolean visible);
    default boolean hasM1Glass() { return false; }
    default void invalidateM1Backdrop() {}
}
