package tw.nekomimi.nekogram.settings;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.ProfileActivity.SearchAdapter.SearchResult;
import org.telegram.ui.UserInfoActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import tw.nekomimi.nekogram.helpers.PasscodeHelper;

/**
 * Settings search: the entries of the Nekogram pages and the text matching.
 * <p>
 * Nekogram rows are read from each page's own {@code fillItems}, so a new row is searchable as soon
 * as it has a {@code slug(...)}. A new page needs one line in {@link #PAGES}.
 * Telegram's own pages are listed by hand in {@code ProfileActivity.SearchAdapter.onCreateSearchArray}.
 */
public class NekoSettingsSearch {

    private static final class Page {
        final int icon;
        final String key;
        final Supplier<BaseNekoSettingsActivity> create;

        Page(int icon, String key, Supplier<BaseNekoSettingsActivity> create) {
            this.icon = icon;
            this.key = key;
            this.create = create;
        }
    }

    private static final Page[] PAGES = {
            new Page(R.drawable.msg_media, "g", NekoGeneralSettingsActivity::new),
            new Page(R.drawable.msg_theme, "a", NekoAppearanceSettingsActivity::new),
            new Page(R.drawable.msg_discussion, "c", NekoChatSettingsActivity::new),
            new Page(R.drawable.msg_fave, "e", NekoExperimentalSettingsActivity::new),
    };

    private static final int GUID_ACCOUNT = 499;
    private static final int GUID_NEKO = guid("neko");

    /** Shown when the search is opened and there is no history: guids of whole pages. */
    public static final int[] SUGGESTED = {GUID_ACCOUNT, 300, 100, 1, 200, 700, 120, 900, 400, GUID_NEKO};

    /** Stable across app versions (recent searches are stored by guid), above every hand written one. */
    private static int guid(String key) {
        return 0x40000000 | (key.hashCode() & 0x3fffffff);
    }

    /** Everything the main settings search adds to Telegram's list. */
    public static List<SearchResult> forMainSettings(BaseFragment host) {
        var list = new ArrayList<SearchResult>();
        list.add(new SearchResult(GUID_ACCOUNT, LocaleController.getString(R.string.SettingsAccount), R.drawable.msg_openprofile,
                () -> host.presentFragment(new UserInfoActivity())));
        var neko = LocaleController.getString(R.string.NekoSettings);
        list.add(new SearchResult(GUID_NEKO, neko, R.drawable.msg_settings,
                () -> host.presentFragment(new NekoSettingsActivity())));
        for (var result : build(host)) {
            // breadcrumbs start at Nekogram settings, so a second word can narrow by page
            var path = new ArrayList<String>();
            path.add(neko);
            if (result.path != null) {
                for (var part : result.path) {
                    if (part != null) path.add(part);
                }
            }
            result.path = path.toArray(new String[0]);
            list.add(result);
        }
        return list;
    }

    /** The entries under Nekogram settings. */
    static ArrayList<SearchResult> build(BaseFragment host) {
        var list = new ArrayList<SearchResult>();
        for (var page : PAGES) {
            try {
                addPage(list, host, page);
            } catch (Exception e) {
                // one broken page must not take the whole search down
                FileLog.e(e);
            }
        }
        var chat = LocaleController.getString(R.string.Chat);
        list.add(new SearchResult(guid("emoji:useSystemEmoji"), LocaleController.getString(R.string.EmojiUseDefault), null, chat, LocaleController.getString(R.string.EmojiSets), R.drawable.msg_theme, () -> {
            var fragment = new NekoEmojiSettingsActivity();
            host.presentFragment(fragment);
            fragment.scrollToRow("useSystemEmoji", null);
        }));
        if (!PasscodeHelper.isSettingsHidden()) {
            list.add(new SearchResult(guid("passcode"), LocaleController.getString(R.string.PasscodeNeko), R.drawable.msg_secret,
                    () -> host.presentFragment(new NekoPasscodeSettingsActivity())));
        }

        list.add(new SearchResult(guid("downloadHistory"), LocaleController.getString(R.string.DownloadHistory), R.drawable.msg_download,
                () -> host.presentFragment(new NekoDownloadHistoryActivity())));

        var channel = "@" + LocaleController.getString(R.string.OfficialChannelUsername);
        list.add(new SearchResult(guid("channel"), LocaleController.getString(R.string.OfficialChannel), channel, R.drawable.msg2_help,
                () -> host.getMessagesController().openByUserName(LocaleController.getString(R.string.OfficialChannelUsername), host, 1)));
        list.add(new SearchResult(guid("website"), LocaleController.getString(R.string.OfficialSite), "nekogram.app", R.drawable.msg2_help,
                () -> Browser.openUrl(host.getParentActivity(), "https://nekogram.app")));
        list.add(new SearchResult(guid("sourceCode"), LocaleController.getString(R.string.ViewSourceCode), "GitHub", R.drawable.msg2_help,
                () -> Browser.openUrl(host.getParentActivity(), "https://github.com/Nekogram/Nekogram")));
        list.add(new SearchResult(guid("translation"), LocaleController.getString(R.string.Translation), LocaleController.getString(R.string.TranslationAbout), R.drawable.msg2_help,
                () -> Browser.openUrl(host.getParentActivity(), "https://neko.crowdin.com/nekogram")));
        list.add(new SearchResult(guid("donate"), LocaleController.getString(R.string.Donate), LocaleController.getString(R.string.DonateAbout), R.drawable.msg2_help,
                () -> host.presentFragment(new NekoDonateActivity())));
        return list;
    }

    private static void addPage(List<SearchResult> list, BaseFragment host, Page page) {
        var fragment = page.create.get();
        var items = new ArrayList<UItem>();
        fragment.fillItems(items, null);
        var title = fragment.getActionBarTitle();
        list.add(new SearchResult(guid(page.key), title, page.icon, () -> host.presentFragment(page.create.get())));
        String header = null;
        for (var item : items) {
            if (item.viewType == UniversalAdapter.VIEW_TYPE_HEADER) {
                header = item.text.toString();
                continue;
            } else if (item.viewType == UniversalAdapter.VIEW_TYPE_SHADOW) {
                header = null;
                continue;
            }
            var slug = item.slug;
            if (TextUtils.isEmpty(slug)) continue;
            // sliders have no text of their own: they are indexed under their header
            var text = item.text != null ? item.text : header;
            if (TextUtils.isEmpty(text)) continue;
            list.add(new SearchResult(guid(page.key + ":" + slug), text.toString(), null, title, title.equals(header) ? null : header, page.icon, () -> {
                var target = page.create.get();
                host.presentFragment(target);
                target.scrollToRow(slug, null);
            }));
        }
    }

    /** Words of the query; the full width space of Chinese keyboards separates too. */
    public static String[] splitQuery(String query) {
        var trimmed = query.replace('\u3000', ' ').trim();
        return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
    }

    private static int indexOf(String text, String word) {
        for (int i = 0, max = text.length() - word.length(); i <= max; i++) {
            if (text.regionMatches(true, i, word, 0, word.length())) return i;
        }
        return -1;
    }

    public static boolean startsWith(String title, String[] words) {
        return words.length > 0 && indexOf(title, words[0]) == 0;
    }

    /**
     * Substring match (Chinese has no word breaks). Every word has to be in the title or in the
     * breadcrumbs, and at least one in the title.
     *
     * @return the title with the matches highlighted, or null if it does not match
     */
    public static CharSequence match(String title, String[] path, String[] words, String[] translit, int color) {
        SpannableStringBuilder result = null;
        for (int i = 0; i < words.length; i++) {
            var word = words[i];
            int index = indexOf(title, word);
            if (index < 0 && translit[i] != null) {
                word = translit[i];
                index = indexOf(title, word);
            }
            if (index >= 0) {
                if (result == null) result = new SpannableStringBuilder(title);
                result.setSpan(new ForegroundColorSpan(color), index, index + word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            boolean inPath = false;
            if (path != null) {
                for (var part : path) {
                    if (part != null && indexOf(part, words[i]) >= 0) {
                        inPath = true;
                        break;
                    }
                }
            }
            if (!inPath) return null;
        }
        return result;
    }
}
