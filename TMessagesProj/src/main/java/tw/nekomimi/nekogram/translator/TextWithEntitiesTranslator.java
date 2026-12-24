package tw.nekomimi.nekogram.translator;

import com.google.net.cronet.okhttptransport.CronetInterceptor;

import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import app.nekogram.translator.AndroidTranslatorConfig;
import app.nekogram.translator.BaiduTranslator;
import app.nekogram.translator.BaseTranslator;
import app.nekogram.translator.DeepLTranslator;
import app.nekogram.translator.GoogleAppTranslator;
import app.nekogram.translator.LingoTranslator;
import app.nekogram.translator.MicrosoftTranslator;
import app.nekogram.translator.SogouTranslator;
import app.nekogram.translator.TranSmartTranslator;
import app.nekogram.translator.YandexTranslator;
import app.nekogram.translator.YouDaoTranslator;
import okhttp3.OkHttpClient;
import tw.nekomimi.nekogram.helpers.CronetHelper;
import tw.nekomimi.nekogram.translator.deepl.DeepLOAuth;
import tw.nekomimi.nekogram.translator.html.TranslationEntities;

public class TextWithEntitiesTranslator implements Translator.ITranslator {

    private static final HashMap<String, TextWithEntitiesTranslator> wrappedTranslators = new HashMap<>();
    private static boolean configuredCallFactory = false;

    public static TextWithEntitiesTranslator of(String type) {
        if (!configuredCallFactory) {
            AndroidTranslatorConfig.setOkhttpClient(buildClient());
            configuredCallFactory = true;
        }
        return wrappedTranslators.computeIfAbsent(type, type1 -> {
            var translator = switch (type1) {
                case Translator.PROVIDER_YANDEX -> YandexTranslator.INSTANCE;
                case Translator.PROVIDER_LINGO -> LingoTranslator.INSTANCE;
                case Translator.PROVIDER_DEEPL -> DeepLTranslator.INSTANCE;
                case Translator.PROVIDER_MICROSOFT -> MicrosoftTranslator.INSTANCE;
                case Translator.PROVIDER_YOUDAO -> YouDaoTranslator.INSTANCE;
                case Translator.PROVIDER_BAIDU -> BaiduTranslator.INSTANCE;
                case Translator.PROVIDER_SOGOU -> SogouTranslator.INSTANCE;
                case Translator.PROVIDER_TENCENT -> TranSmartTranslator.INSTANCE;
                default -> GoogleAppTranslator.INSTANCE;
            };
            return new TextWithEntitiesTranslator(translator);
        });
    }

    private static OkHttpClient buildClient() {
        var builder = new OkHttpClient.Builder();
        builder.connectTimeout(120, TimeUnit.SECONDS);
        builder.readTimeout(120, TimeUnit.SECONDS);
        builder.writeTimeout(120, TimeUnit.SECONDS);
        if (CronetHelper.isAvailable()) {
            builder.addInterceptor(CronetInterceptor.newBuilder(CronetHelper.getEngine()).build());
        }
        return builder.build();
    }

    private final BaseTranslator translator;
    private final boolean isGoogle;
    private final boolean isDeepL;
    private final boolean supportHTML;

    private TextWithEntitiesTranslator(BaseTranslator translator) {
        this.translator = translator;
        isGoogle = translator instanceof GoogleAppTranslator;
        isDeepL = translator instanceof DeepLTranslator;
        supportHTML = !(translator instanceof SogouTranslator);
    }

    @Override
    public Translator.TranslationResult translate(TLRPC.TL_textWithEntities query, String fl, String tl) throws Exception {
        if (isDeepL) {
            DeepLOAuth.configureAccessToken();
        }
        if (supportHTML) {
            var format = isGoogle ? TranslationEntities.Format.BARE : TranslationEntities.Format.ID;
            var html = TranslationEntities.encode(query, format);
            var result = translator.translateSync(html, null, tl);
            var textAndEntitiesTranslated = TranslationEntities.decode(query, result.getTranslation(), format);
            if (sameLanguage(result.getSourceLanguage(), tl)) {
                var mixed = translateMixed(query, tl, format);
                if (mixed != null) {
                    textAndEntitiesTranslated = mixed;
                }
            }
            return Translator.TranslationResult.of(textAndEntitiesTranslated, result.getSourceLanguage());
        } else {
            var result = translator.translateSync(query.text, null, tl);
            String translated = result.getTranslation();
            if (sameLanguage(result.getSourceLanguage(), tl)) {
                var plain = Translator.textWithEntities(query.text, null);
                var mixed = translateMixed(plain, tl, null);
                if (mixed != null) {
                    translated = mixed.text;
                }
            }
            return Translator.TranslationResult.of(
                    Translator.textWithEntities(translated, null)
                    , result.getSourceLanguage());
        }
    }

    // Smart boost: mixed-language messages. When the whole message is detected as the
    // target language, the engine returns it unchanged and foreign paragraphs stay
    // untranslated. Translate it line by line instead (cut only where no entity spans the
    // line break), keeping lines that are already in the target language, code blocks
    // and bare links as they are.
    private static final Pattern ONLY_LINKS = Pattern.compile("^\\s*(https?://\\S+\\s*)+$");
    private static final Pattern HAS_LETTER = Pattern.compile("\\p{L}{2,}");
    private static final ExecutorService POOL = Executors.newFixedThreadPool(6);

    private static boolean sameLanguage(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        int i = x.indexOf('-'), j = y.indexOf('-');
        if (i > 0) x = x.substring(0, i);
        if (j > 0) y = y.substring(0, j);
        return x.equals(y);
    }

    private static TLRPC.TL_textWithEntities slice(TLRPC.TL_textWithEntities source, int start, int end) {
        TLRPC.TL_textWithEntities part = new TLRPC.TL_textWithEntities();
        part.text = source.text.substring(start, end);
        if (source.entities != null) {
            for (TLRPC.MessageEntity entity : source.entities) {
                if (entity.offset < start || entity.offset + entity.length > end) continue;
                TLRPC.MessageEntity copy = TLObject.deepCopy(entity, TLRPC.MessageEntity::TLdeserialize);
                copy.offset -= start;
                part.entities.add(copy);
            }
        }
        return part;
    }

    private static boolean spansCut(TLRPC.TL_textWithEntities source, int cut) {
        if (source.entities == null) return false;
        for (TLRPC.MessageEntity e : source.entities) {
            if (e.offset <= cut && cut < e.offset + e.length) return true;
        }
        return false;
    }

    /** @param format null: plain text (no entities kept). Returns null when there is nothing to split. */
    private TLRPC.TL_textWithEntities translateMixed(TLRPC.TL_textWithEntities query, String tl, TranslationEntities.Format format) throws Exception {
        String text = query.text;
        if (text == null || text.indexOf('\n') < 0) return null;
        List<TLRPC.TL_textWithEntities> groups = new ArrayList<>();
        int start = 0;
        for (int i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) {
            if (spansCut(query, i)) continue;
            groups.add(slice(query, start, i));
            start = i + 1;
        }
        groups.add(slice(query, start, text.length()));
        if (groups.size() < 2) return null;

        List<Future<TLRPC.TL_textWithEntities>> futures = new ArrayList<>();
        for (TLRPC.TL_textWithEntities g : groups) {
            boolean skip = !HAS_LETTER.matcher(g.text).find()
                    || ONLY_LINKS.matcher(g.text).matches();
            if (!skip) {
                for (TLRPC.MessageEntity e : g.entities) {
                    if (e instanceof TLRPC.TL_messageEntityPre) {
                        skip = true;
                        break;
                    }
                }
            }
            if (skip) {
                futures.add(null);
                continue;
            }
            futures.add(POOL.submit(() -> {
                try {
                    String input = format == null ? g.text : TranslationEntities.encode(g, format);
                    var r = translator.translateSync(input, null, tl);
                    if (sameLanguage(r.getSourceLanguage(), tl)) return g;
                    String out = r.getTranslation();
                    if (out == null) return g;
                    out = out.replaceAll("[\\r\\n]+$", "");
                    return format == null ? Translator.textWithEntities(out, null) : TranslationEntities.decode(g, out, format);
                } catch (Exception e) {
                    return g;
                }
            }));
        }
        TLRPC.TL_textWithEntities[] parts = new TLRPC.TL_textWithEntities[groups.size()];
        for (int k = 0; k < groups.size(); k++) {
            Future<TLRPC.TL_textWithEntities> f = futures.get(k);
            TLRPC.TL_textWithEntities t = f == null ? null : f.get(60, TimeUnit.SECONDS);
            parts[k] = t != null ? t : groups.get(k);
        }
        return TranslationEntities.join(parts);
    }

    @Override
    public boolean supportLanguage(String language) {
        return translator.supportLanguage(language);
    }

    @Override
    public List<String> getTargetLanguages() {
        return translator.getTargetLanguages();
    }
}
