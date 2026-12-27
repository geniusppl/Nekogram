package org.telegram.ui.Components.liquidglass;

import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;

import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ArchivedStickersActivity;
import org.telegram.ui.AudioRecorderSettingsActivity;
import org.telegram.ui.CacheChatsExceptionsFragment;
import org.telegram.ui.CachedMediaLayout;
import org.telegram.ui.Cells.GraySectionCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.ChangeUsernameActivity;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.DataAutoDownloadActivity;
import org.telegram.ui.DataSettingsActivity;
import org.telegram.ui.DebugSettingsActivity;
import org.telegram.ui.Dictation.SpeechSettingsActivity;
import org.telegram.ui.FeaturedStickersActivity;
import org.telegram.ui.FilterChatlistActivity;
import org.telegram.ui.FilterCreateActivity;
import org.telegram.ui.FiltersSetupActivity;
import org.telegram.ui.HeaderSettingsActivity;
import org.telegram.ui.LanguageSelectActivity;
import org.telegram.ui.LiteModeSettingsActivity;
import org.telegram.ui.LogoutActivity;
import org.telegram.ui.NotificationsCustomSettingsActivity;
import org.telegram.ui.NotificationsSettingsActivity;
import org.telegram.ui.NotificationsSoundActivity;
import org.telegram.ui.PasscodeActivity;
import org.telegram.ui.PasskeysActivity;
import org.telegram.ui.PrivacyControlActivity;
import org.telegram.ui.PrivacySettingsActivity;
import org.telegram.ui.PrivacyUsersActivity;
import org.telegram.ui.ProfileNotificationsActivity;
import org.telegram.ui.ProxyListActivity;
import org.telegram.ui.ReactionsDoubleTapManageActivity;
import org.telegram.ui.RestrictedLanguagesSelectActivity;
import org.telegram.ui.RoundVideoSettingsActivity;
import org.telegram.ui.SaveToGallerySettingsActivity;
import org.telegram.ui.SessionsActivity;
import org.telegram.ui.StickersActivity;
import org.telegram.ui.ThemeActivity;
import org.telegram.ui.TopicsNotifySettingsFragments;
import org.telegram.ui.UserInfoActivity;
import org.telegram.ui.web.WebBrowserSettings;

import tw.nekomimi.nekogram.glass.LguiDebug;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/**
 * M4 for the settings subpages: the same {@link ListGlass} cards as the settings main page, under the same
 * switch. The subpage cells are not transparent like the main page's, so their flat theme backgrounds are
 * cleared before each frame (this also covers rebinding and live theme changes).
 */
public final class SettingsGlass {

    /** Settings screens, by exact class. SettingsActivity and ContactsActivity apply ListGlass themselves. */
    private static boolean isSettingsPage(BaseFragment fragment) {
        if (fragment instanceof BaseNekoSettingsActivity) return true;
        final Class<?> c = fragment.getClass();
        for (Class<?> page : PAGES) {
            if (page == c) return true;
        }
        return false;
    }

    private static final Class<?>[] PAGES = {
            // chat settings, folders, stickers
            ThemeActivity.class, FiltersSetupActivity.class, FilterCreateActivity.class, FilterChatlistActivity.class,
            StickersActivity.class, ArchivedStickersActivity.class, FeaturedStickersActivity.class,
            ReactionsDoubleTapManageActivity.class, WebBrowserSettings.class, SpeechSettingsActivity.class,
            // privacy and security
            PrivacySettingsActivity.class, PrivacyControlActivity.class, PrivacyUsersActivity.class,
            PasscodeActivity.class, PasskeysActivity.class,
            // notifications
            NotificationsSettingsActivity.class, NotificationsCustomSettingsActivity.class,
            NotificationsSoundActivity.class, ProfileNotificationsActivity.class, TopicsNotifySettingsFragments.class,
            // data and storage
            DataSettingsActivity.class, DataAutoDownloadActivity.class, SaveToGallerySettingsActivity.class,
            ProxyListActivity.class, CacheChatsExceptionsFragment.class,
            // devices, power saving, language, account
            SessionsActivity.class, LiteModeSettingsActivity.class, LanguageSelectActivity.class,
            RestrictedLanguagesSelectActivity.class, UserInfoActivity.class, ChangeUsernameActivity.class,
            LogoutActivity.class,
            // debug
            DebugSettingsActivity.class, AudioRecorderSettingsActivity.class, RoundVideoSettingsActivity.class,
            HeaderSettingsActivity.class,
    };

    /** The hook for every screen with a simple glass list; anything that is not a settings page is left alone. */
    public static void apply(BaseFragment fragment, RecyclerListView list) {
        if (list != null && isSettingsPage(fragment)) {
            apply(list, fragment.getResourceProvider());
        }
    }

    /** For settings lists that are not the fragment's simple glass list. Call after {@code list.setSections()}. */
    public static void apply(RecyclerListView list, Theme.ResourcesProvider resourcesProvider) {
        if (!PanelGlass.on(LguiDebug.KEY_M3_SETTINGS) || !list.hasSections()) return;
        ListGlass.apply(list, LguiDebug.KEY_M3_SETTINGS, resourcesProvider);

        final ViewTreeObserver.OnPreDrawListener clear = () -> {
            clearFlatBackgrounds(list, resourcesProvider);
            return true;
        };
        list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                v.getViewTreeObserver().addOnPreDrawListener(clear);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(clear);
            }
        });
        if (list.isAttachedToWindow()) {
            list.getViewTreeObserver().addOnPreDrawListener(clear);
        }
    }

    private static void clearFlatBackgrounds(RecyclerListView list, Theme.ResourcesProvider resourcesProvider) {
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        final int gray = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider);
        for (int i = 0, n = list.getChildCount(); i < n; i++) {
            final View child = list.getChildAt(i);
            final Drawable background = child.getBackground();
            // the storage page's media tabs need their own opaque face under the pinned header
            if (background == null || child instanceof CachedMediaLayout) continue;
            if (background instanceof ColorDrawable) {
                final int color = ((ColorDrawable) background).getColor();
                // on the drawable: TextCheckCell.setBackgroundColor ignores some calls
                if (color == white || color == gray) ((ColorDrawable) background.mutate()).setColor(0);
            } else if (child instanceof TextInfoPrivacyCell || child instanceof ShadowSectionCell
                    || child instanceof GraySectionCell) {
                child.setBackground(null); // captions between cards: no grey band across the backdrop
            }
        }
    }

    private SettingsGlass() {}
}
