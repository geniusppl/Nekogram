package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.glass.GlassDialogCards;
import tw.nekomimi.nekogram.glass.NekoGlass;
import tw.nekomimi.nekogram.helpers.EmojiHelper;

public class NekoAppearanceSettingsActivity extends BaseNekoSettingsActivity {

    private final int emojiSetsRow = rowId++;
    private final int predictiveBackAnimationRow = rowId++;
    private final int gooeyAvatarAnimationRow = rowId++;
    private final int formatTimeWithSecondsRow = rowId++;
    private final int disableNumberRoundingRow = rowId++;
    private final int hideBottomNavigationBarRow = rowId++;
    private final int tabletModeRow = rowId++;

    private final int hideStoriesRow = rowId++;
    private final int mediaPreviewRow = rowId++;
    private final int miniSenderAvatarRow = rowId++;

    private final int hideAllTabRow = rowId++;
    private final int tabsTitleTypeRow = rowId++;
    private final int tabsPositionRow = rowId++;

    private final int strokeOnViewsRow = rowId++;
    private final int liquidGlassRow = rowId++;
    private final int glassCardRadiusRow = rowId++;
    private final int glassPreviewRow = rowId++;
    private final int glassTransparencyRow = rowId++;
    private final int glassStyleRow = rowId++;
    private final int bowelSkinRow = rowId++;
    private final int bowelEffectsRow = rowId++;
    private final int dbgBarRow = rowId++;
    private final int dbgTabsRow = rowId++;
    private final int dbgCardShadowRow = rowId++;
    private final int dbgOtherRow = rowId++;
    private final int dbgHudRow = rowId++;
    private final int dbgMenuFlowRow = rowId++;
    private final int dbgTabCheapRow = rowId++;
    private final int dbgBarCheapRow = rowId++;
    private final int dbgBarLensRow = rowId++;
    private final int dbgTabsLensRow = rowId++;
    private final int dbgM2LegacyMotionRow = rowId++;
    private final int dbgM2TabsLegacyMotionRow = rowId++;
    private final int dbgM3MenuRow = rowId++;
    private final int dbgM3DialogRow = rowId++;
    private final int dbgM3SheetRow = rowId++;
    private final int dbgM3TopRow = rowId++;
    private final int dbgM3InputRow = rowId++;
    private final int dbgM3CardsRow = rowId++;
    private final int dbgM3ClearRow = rowId++;
    private final int dbgM3SettingsRow = rowId++;
    private final int dbgM3ContactsRow = rowId++;
    private final int dbgM3SwitchRow = rowId++;
    private final int dbgM3SearchRow = rowId++;

    private GlassPreviewCell glassPreview;

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.ChangeChannelNameColor2)));
        items.add(EmojiSetCellFactory.of(emojiSetsRow, LocaleController.getString(R.string.EmojiSets)).slug("emojiSets"));
        items.add(UItem.asCheck(predictiveBackAnimationRow, LocaleController.getString(R.string.PredictiveBackAnimation)).slug("predictiveBackAnimation").setChecked(NekoConfig.predictiveBackAnimation));
        items.add(UItem.asCheck(gooeyAvatarAnimationRow, LocaleController.getString(R.string.GooeyAvatarAnimation)).slug("gooeyAvatarAnimation").setChecked(NekoConfig.gooeyAvatarAnimation));
        items.add(UItem.asCheck(formatTimeWithSecondsRow, LocaleController.getString(R.string.FormatWithSeconds)).slug("formatTimeWithSeconds").setChecked(NekoConfig.formatTimeWithSeconds));
        items.add(UItem.asCheck(disableNumberRoundingRow, LocaleController.getString(R.string.DisableNumberRounding), "4.8K -> 4777").slug("disableNumberRounding").setChecked(NekoConfig.disableNumberRounding));
        items.add(UItem.asCheck(hideBottomNavigationBarRow, LocaleController.getString(R.string.HideBottomNavigationBar)).setChecked(NekoConfig.hideBottomNavigationBar).slug("hideBottomNavigationBar"));
        items.add(TextSettingsCellFactory.of(tabletModeRow, LocaleController.getString(R.string.TabletMode), switch (NekoConfig.tabletMode) {
            case NekoConfig.TABLET_AUTO -> LocaleController.getString(R.string.TabletModeAuto);
            case NekoConfig.TABLET_ENABLE -> LocaleController.getString(R.string.Enable);
            default -> LocaleController.getString(R.string.Disable);
        }).slug("tabletMode"));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.SavedDialogsTab)));
        items.add(UItem.asCheck(hideStoriesRow, LocaleController.getString(R.string.HideStories)).slug("hideStories").setChecked(NekoConfig.hideStories));
        items.add(UItem.asCheck(mediaPreviewRow, LocaleController.getString(R.string.MediaPreview)).slug("mediaPreview").setChecked(NekoConfig.mediaPreview));
        items.add(UItem.asCheck(miniSenderAvatarRow, LocaleController.getString(R.string.MiniSenderAvatar)).slug("miniSenderAvatar").setChecked(NekoConfig.miniSenderAvatar));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.Filters)));
        items.add(UItem.asCheck(hideAllTabRow, LocaleController.getString(R.string.HideAllTab)).slug("hideAllTab").setChecked(NekoConfig.hideAllTab));
        items.add(TextSettingsCellFactory.of(tabsTitleTypeRow, LocaleController.getString(R.string.TabTitleType), switch (NekoConfig.tabsTitleType) {
            case NekoConfig.TITLE_TYPE_TEXT ->
                    LocaleController.getString(R.string.TabTitleTypeText);
            case NekoConfig.TITLE_TYPE_ICON ->
                    LocaleController.getString(R.string.TabTitleTypeIcon);
            default -> LocaleController.getString(R.string.TabTitleTypeMix);
        }).slug("tabsTitleType"));
        items.add(TextSettingsCellFactory.of(tabsPositionRow, LocaleController.getString(R.string.TabsPosition), LocaleController.getString(NekoConfig.bottomFilterTabs ? R.string.TabsPositionBottom : R.string.TabsPositionTop)).slug("tabsPosition"));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.LiteOptionsBlur2)));
        items.add(UItem.asCheck(strokeOnViewsRow, LocaleController.getString(R.string.StrokeOnViews)).setChecked(NekoConfig.strokeOnViews).slug("strokeOnViews"));
        items.add(UItem.asCheck(liquidGlassRow, LocaleController.getString(R.string.LiquidGlass), LocaleController.getString(NekoGlass.isSupported() ? R.string.LiquidGlassInfo : R.string.LiquidGlassRequires13))
                .setChecked(NekoConfig.liquidGlass && NekoGlass.isSupported())
                .setEnabled(NekoGlass.isSupported())
                .slug("liquidGlass"));
        if (NekoConfig.liquidGlass && NekoGlass.isSupported()) {
            final boolean flClash = NekoConfig.glassStyle == NekoConfig.GLASS_STYLE_FLCLASH;
            final boolean bowel = NekoConfig.glassStyle == NekoConfig.GLASS_STYLE_BOWEL;
            final int styleName = bowel ? R.string.GlassStyleBowel : flClash ? R.string.GlassStyleFlClash
                    : NekoGlass.isGlassHq() ? R.string.GlassStyleHq : R.string.GlassStyleLgui;
            final boolean unavailable = !flClash && !bowel && !tw.nekomimi.nekogram.glass.LguiGlass.probe();
            items.add(TextSettingsCellFactory.of(glassStyleRow, LocaleController.getString(R.string.GlassStyle),
                    LocaleController.getString(styleName)
                    + (unavailable ? " " + LocaleController.getString(R.string.GlassStyleUnavailable) : "")).slug("glassStyle"));
            if (bowel) {
                final tw.nekomimi.nekogram.bowel.BowelPack pack = tw.nekomimi.nekogram.bowel.Bowel.pack();
                items.add(TextSettingsCellFactory.of(bowelSkinRow, LocaleController.getString(R.string.BowelSkin),
                        pack == null ? "" : tw.nekomimi.nekogram.bowel.BowelPicker.name(pack)).slug("bowelSkin"));
                items.add(UItem.asCheck(bowelEffectsRow, LocaleController.getString(R.string.BowelEffects)).slug("bowelEffects").setChecked(NekoConfig.bowelEffects));
            }
            if (NekoGlass.usesAdvancedGlass()) {
                // Shared diagnostics. Off = the existing flat/fallback path for that surface.
                items.add(UItem.asCheck(dbgBarRow, "调试：底栏玻璃").slug("nekoDbgLguiBar").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR)));
                items.add(UItem.asCheck(dbgTabsRow, "调试：文件夹标签玻璃").slug("nekoDbgLguiTabs").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_TABS)));
                items.add(UItem.asCheck(dbgTabCheapRow, "调试：标签玻璃轻量取样").slug("nekoDbgLguiTabCheap").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_TAB_CHEAP)));
                items.add(UItem.asCheck(dbgBarCheapRow, "调试：底栏玻璃轻量取样").slug("nekoDbgLguiBarCheap").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR_CHEAP)));
                items.add(UItem.asCheck(dbgBarLensRow, "调试：底栏放大镜").slug("nekoDbgLguiBarLens").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR_LENS)));
                items.add(UItem.asCheck(dbgTabsLensRow, "调试：标签放大镜").slug("nekoDbgLguiTabsLens").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_TABS_LENS)));
                items.add(UItem.asCheck(dbgM2LegacyMotionRow, "调试：底栏使用 M1 弹簧").slug("nekoDbgM2LegacyMotion").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M2_LEGACY_MOTION)));
                items.add(UItem.asCheck(dbgM2TabsLegacyMotionRow, "调试：文件夹标签使用 M1 弹簧").slug("nekoDbgM2TabsLegacyMotion").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M2_TABS_LEGACY_MOTION)));
                items.add(UItem.asCheck(dbgM3MenuRow, "调试：M3 菜单玻璃").slug("nekoDbgM3Menu").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_MENU)));
                items.add(UItem.asCheck(dbgM3DialogRow, "调试：M3 对话框玻璃").slug("nekoDbgM3Dialog").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_DIALOG)));
                items.add(UItem.asCheck(dbgM3SheetRow, "调试：M3 底部面板玻璃").slug("nekoDbgM3Sheet").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SHEET)));
                items.add(UItem.asCheck(dbgM3TopRow, "调试：M3 顶栏玻璃").slug("nekoDbgM3TopBar").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_TOP)));
                items.add(UItem.asCheck(dbgM3InputRow, "调试：M3 输入栏玻璃").slug("nekoDbgM3Input").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_INPUT)));
                items.add(UItem.asCheck(dbgM3CardsRow, "调试：M3 会话卡片玻璃").slug("nekoDbgM3Cards").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CARDS)));
                items.add(UItem.asCheck(dbgM3SettingsRow, "调试：M3 设置页玻璃").slug("nekoDbgM3Settings").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SETTINGS)));
                items.add(UItem.asCheck(dbgM3ContactsRow, "调试：M3 联系人页玻璃").slug("nekoDbgM3Contacts").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CONTACTS)));
                items.add(UItem.asCheck(dbgM3SearchRow, "调试：M3 搜索玻璃").slug("nekoDbgM3Search").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SEARCH)));
                items.add(UItem.asCheck(dbgM3SwitchRow, "调试：M3 液态玻璃开关").slug(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SWITCH).setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SWITCH)));
                items.add(UItem.asCheck(dbgM3ClearRow, "调试：M3 面板全透明（零磨砂零底色）").slug("nekoDbgM3Clear").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CLEAR)));
                items.add(UItem.asCheck(dbgCardShadowRow, "调试：聊天卡片阴影").slug("nekoDbgLguiCardShadow").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_CARD_SHADOW)));
                items.add(UItem.asCheck(dbgOtherRow, "调试：其他玻璃（标题栏/搜索框/输入框）").slug("nekoDbgLguiOther").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_OTHER)));
                items.add(UItem.asCheck(dbgHudRow, "调试：显示性能面板").slug("nekoDbgLguiHud").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_HUD)));
                items.add(UItem.asCheck(dbgMenuFlowRow, "调试：菜单流动动画").slug("nekoDbgLguiMenuFlow").setChecked(tw.nekomimi.nekogram.glass.LguiDebug.get(tw.nekomimi.nekogram.glass.LguiDebug.KEY_MENU_FLOW)));
            }
            items.add(UItem.asShadow(null));
            if (!bowel) {
                if (glassPreview == null && getContext() != null) {
                    glassPreview = new GlassPreviewCell(getContext());
                }
                if (glassPreview != null) {
                    items.add(UItem.asCustom(glassPreviewRow, glassPreview));
                }
                items.add(UItem.asHeader(LocaleController.getString(R.string.GlassCardRadius)));
                final UItem[] holder = new UItem[2];
                final UItem radius = UItem.asIntSlideView(1,
                        GlassDialogCards.RADIUS_MIN_DP, GlassDialogCards.radiusDp(), GlassDialogCards.RADIUS_MAX_DP,
                        val -> val + "dp",
                        val -> {
                            NekoConfig.setGlassCardRadius(val);
                            if (holder[0] != null) {
                                holder[0].intValue = val;
                            }
                            if (glassPreview != null) {
                                glassPreview.invalidate();
                            }
                        });
                holder[0] = radius;
                radius.id = glassCardRadiusRow;
                items.add(radius.slug("glassCardRadius"));
                items.add(UItem.asHeader(LocaleController.getString(R.string.GlassTransparency)));
                final UItem transparency = UItem.asIntSlideView(1,
                        0, Math.max(0, Math.min(100, NekoConfig.glassTransparency)), 100,
                        val -> val + "%",
                        val -> {
                            NekoConfig.setGlassTransparency(val);
                            if (holder[1] != null) {
                                holder[1].intValue = val;
                            }
                            if (glassPreview != null) {
                                glassPreview.invalidate();
                            }
                        });
                holder[1] = transparency;
                transparency.id = glassTransparencyRow;
                items.add(transparency.slug("glassTransparency"));
            }
        }
        items.add(UItem.asShadow(null));

    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        var id = item.id;
        if (id == tabletModeRow) {
            ArrayList<String> arrayList = new ArrayList<>();
            ArrayList<Integer> types = new ArrayList<>();
            arrayList.add(LocaleController.getString(R.string.TabletModeAuto));
            types.add(NekoConfig.TABLET_AUTO);
            arrayList.add(LocaleController.getString(R.string.Enable));
            types.add(NekoConfig.TABLET_ENABLE);
            arrayList.add(LocaleController.getString(R.string.Disable));
            types.add(NekoConfig.TABLET_DISABLE);
            showPopup(arrayList, types.indexOf(NekoConfig.tabletMode), item, view, i -> {
                NekoConfig.setTabletMode(types.get(i));
                listView.adapter.notifyItemChanged(position, PARTIAL);
                AndroidUtilities.resetTabletFlag();
                if (getParentActivity() instanceof LaunchActivity) {
                    ((LaunchActivity) getParentActivity()).invalidateTabletMode();
                }
            });
        } else if (id == emojiSetsRow) {
            presentFragment(new NekoEmojiSettingsActivity());
        } else if (id == disableNumberRoundingRow) {
            NekoConfig.toggleDisableNumberRounding();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.disableNumberRounding);
            }
        } else if (id == mediaPreviewRow) {
            NekoConfig.toggleMediaPreview();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.mediaPreview);
            }
        } else if (id == hideStoriesRow) {
            NekoConfig.toggleHideStories();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.hideStories);
            }
            getNotificationCenter().postNotificationName(NotificationCenter.storiesEnabledUpdate);
        } else if (id == formatTimeWithSecondsRow) {
            NekoConfig.toggleFormatTimeWithSeconds();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.formatTimeWithSeconds);
            }
            parentLayout.rebuildAllFragmentViews(false, false);
        } else if (id == hideAllTabRow) {
            NekoConfig.toggleHideAllTab();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.hideAllTab);
            }
            getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            getNotificationCenter().postNotificationName(NotificationCenter.mainUserInfoChanged);
        } else if (id == tabsTitleTypeRow) {
            ArrayList<String> arrayList = new ArrayList<>();
            ArrayList<Integer> types = new ArrayList<>();
            arrayList.add(LocaleController.getString(R.string.TabTitleTypeText));
            types.add(NekoConfig.TITLE_TYPE_TEXT);
            arrayList.add(LocaleController.getString(R.string.TabTitleTypeIcon));
            types.add(NekoConfig.TITLE_TYPE_ICON);
            arrayList.add(LocaleController.getString(R.string.TabTitleTypeMix));
            types.add(NekoConfig.TITLE_TYPE_MIX);
            showPopup(arrayList, types.indexOf(NekoConfig.tabsTitleType), item, view, i -> {
                NekoConfig.setTabsTitleType(types.get(i));
                listView.adapter.notifyItemChanged(position, PARTIAL);
                getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            });
        } else if (id == predictiveBackAnimationRow) {
            NekoConfig.togglePredictiveBackAnimation();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.predictiveBackAnimation);
            }
            showRestartBulletin();
        } else if (id == hideBottomNavigationBarRow) {
            NekoConfig.toggleHideBottomNavigationBar();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.hideBottomNavigationBar);
            }
            parentLayout.rebuildAllFragmentViews(false, false);
        } else if (id == tabsPositionRow) {
            ArrayList<String> arrayList = new ArrayList<>();
            arrayList.add(LocaleController.getString(R.string.TabsPositionTop));
            arrayList.add(LocaleController.getString(R.string.TabsPositionBottom));
            showPopup(arrayList, NekoConfig.bottomFilterTabs ? 1 : 0, item, view, i -> {
                NekoConfig.setBottomFilterTabs(i == 1);
                listView.adapter.notifyItemChanged(position, PARTIAL);
                parentLayout.rebuildAllFragmentViews(false, false);
            });
        } else if (id == dbgBarRow || id == dbgTabsRow || id == dbgCardShadowRow || id == dbgOtherRow || id == dbgHudRow || id == dbgMenuFlowRow || id == dbgTabCheapRow || id == dbgBarCheapRow || id == dbgBarLensRow || id == dbgTabsLensRow || id == dbgM2LegacyMotionRow || id == dbgM2TabsLegacyMotionRow || id == dbgM3MenuRow || id == dbgM3DialogRow || id == dbgM3SheetRow || id == dbgM3TopRow || id == dbgM3InputRow || id == dbgM3CardsRow || id == dbgM3ClearRow || id == dbgM3SettingsRow || id == dbgM3ContactsRow || id == dbgM3SwitchRow || id == dbgM3SearchRow) {
            final String key = id == dbgBarRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR
                    : id == dbgTabsRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_TABS
                    : id == dbgCardShadowRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_CARD_SHADOW
                    : id == dbgOtherRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_OTHER
                    : id == dbgMenuFlowRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_MENU_FLOW
                    : id == dbgTabCheapRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_TAB_CHEAP
                    : id == dbgBarCheapRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR_CHEAP
                    : id == dbgBarLensRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_BAR_LENS
                    : id == dbgTabsLensRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_TABS_LENS
                    : id == dbgM2LegacyMotionRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M2_LEGACY_MOTION
                    : id == dbgM2TabsLegacyMotionRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M2_TABS_LEGACY_MOTION
                    : id == dbgM3MenuRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_MENU
                    : id == dbgM3DialogRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_DIALOG
                    : id == dbgM3SheetRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SHEET
                    : id == dbgM3TopRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_TOP
                    : id == dbgM3InputRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_INPUT
                    : id == dbgM3CardsRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CARDS
                    : id == dbgM3ClearRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CLEAR
                    : id == dbgM3SettingsRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SETTINGS
                    : id == dbgM3ContactsRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_CONTACTS
                    : id == dbgM3SwitchRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SWITCH
                    : id == dbgM3SearchRow ? tw.nekomimi.nekogram.glass.LguiDebug.KEY_M3_SEARCH
                    : tw.nekomimi.nekogram.glass.LguiDebug.KEY_HUD;
            final boolean on = tw.nekomimi.nekogram.glass.LguiDebug.toggle(key);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(on);
            }
            // takes effect at once: the screens behind are built again
            parentLayout.rebuildAllFragmentViews(false, false);
        } else if (id == glassStyleRow) {
            ArrayList<String> arrayList = new ArrayList<>();
            ArrayList<Integer> types = new ArrayList<>();
            arrayList.add(LocaleController.getString(R.string.GlassStyleLgui));
            types.add(NekoConfig.GLASS_STYLE_LGUI);
            arrayList.add(LocaleController.getString(R.string.GlassStyleFlClash));
            types.add(NekoConfig.GLASS_STYLE_FLCLASH);
            arrayList.add(LocaleController.getString(R.string.GlassStyleHq));
            types.add(NekoConfig.GLASS_STYLE_HQ);
            arrayList.add(LocaleController.getString(R.string.GlassStyleBowel));
            types.add(NekoConfig.GLASS_STYLE_BOWEL);
            showPopup(arrayList, Math.max(0, types.indexOf(NekoConfig.glassStyle)), item, view, i -> {
                NekoConfig.setGlassStyle(types.get(i));
                applyBowel();
                listView.adapter.update(true);
                if (glassPreview != null) {
                    glassPreview.invalidate();
                }
                parentLayout.rebuildAllFragmentViews(false, false);
                showRestartBulletin();
            });
        } else if (id == bowelSkinRow) {
            tw.nekomimi.nekogram.bowel.BowelPicker.show(getParentActivity(), NekoConfig.bowelSkin, skin -> {
                NekoConfig.setBowelSkin(skin);
                applyBowel();
            });
        } else if (id == bowelEffectsRow) {
            NekoConfig.toggleBowelEffects();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.bowelEffects);
            }
            applyBowel();
        } else if (id == liquidGlassRow) {
            if (!NekoGlass.isSupported()) {
                return;
            }
            NekoConfig.toggleLiquidGlass();
            applyBowel();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.liquidGlass);
            }
            listView.adapter.update(true);
            parentLayout.rebuildAllFragmentViews(false, false);
            showRestartBulletin();
        } else if (id == strokeOnViewsRow) {
            NekoConfig.toggleStrokeOnViews();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.strokeOnViews);
            }
        } else if (id == gooeyAvatarAnimationRow) {
            NekoConfig.toggleGooeyAvatarAnimation();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.gooeyAvatarAnimation);
            }
        } else if (id == miniSenderAvatarRow) {
            NekoConfig.toggleMiniSenderAvatar();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(NekoConfig.miniSenderAvatar);
            }
        }
    }

    @Override
    protected String getActionBarTitle() {
        return LocaleController.getString(R.string.ChangeChannelNameColor2);
    }

    @Override
    protected String getKey() {
        return "a";
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView == null) return;
        notifyItemChanged(emojiSetsRow);
    }

    private static class EmojiSetCellFactory extends UItem.UItemFactory<EmojiSetCell> {
        static {
            setup(new EmojiSetCellFactory());
        }

        @Override
        public EmojiSetCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new EmojiSetCell(context, false, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            var cell = (EmojiSetCell) view;
            var pack = cell.getPack();
            var newPack = EmojiHelper.getInstance().getCurrentEmojiPackInfo();
            cell.setData(newPack, pack != null && !pack.getPackId().equals(newPack.getPackId()), divider);
        }

        public static UItem of(int id, String title) {
            var item = UItem.ofFactory(EmojiSetCellFactory.class);
            item.id = id;
            item.text = title;
            return item;
        }
    }

    /** Recolors the app after the Bowel style or one of its options changed; does nothing otherwise. */
    private void applyBowel() {
        final boolean was = tw.nekomimi.nekogram.bowel.Bowel.on;
        tw.nekomimi.nekogram.bowel.Bowel.reload();
        if (!was && !tw.nekomimi.nekogram.bowel.Bowel.on) return;
        org.telegram.ui.ActionBar.Theme.refreshThemeColors();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
        if (parentLayout != null) {
            parentLayout.rebuildAllFragmentViews(false, false);
        }
    }
}
