package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.MediaDataSource;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

public class VideoSeekPreviewImage extends View implements NotificationCenter.NotificationCenterDelegate {
    public final static boolean IS_YOUTUBE_PREVIEWS_SUPPORTED = true;

    private static final DispatchQueue previewQueue = new DispatchQueue("videoSeekPreviewQueue");
    private static final long NO_FRAME = -1;
    private static final long FRAME_INTERVAL_MS = 80;
    // UI thread owns requests/results. The worker owns and serializes decoder access.
    private final LruCache<Long, Bitmap> frames = new LruCache<>(12);
    private VideoPlayer sourcePlayer;
    private MessageObject sourceMessage;
    private File sourceFile;
    private TLRPC.Document sourceStream;
    private int sourceAccount;
    private long sampleStepMs;
    private long nextSourceCheckTime;
    private volatile int sourceGeneration;
    private long pendingFrameTime = NO_FRAME;
    private long wantedFrameTime = NO_FRAME;
    private long shownFrameTime = NO_FRAME;
    private boolean decodeInFlight;
    private boolean scrubbing;
    private boolean ready;
    private AnimatedFileDrawable legacyDecoder;
    private MediaMetadataRetriever retriever;
    private File decoderFile;
    private boolean tryPlatformDecoder = true;
    private Bitmap bitmapToDraw;
    private Drawable frameDrawable;

    private String frameTime;
    private int timeWidth;
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private BitmapShader bitmapShader;
    private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private RectF bitmapRect = new RectF();
    private Matrix matrix = new Matrix();

    private VideoSeekPreviewImageDelegate delegate;

    private PhotoViewerWebView webView;
    private double lastPosition;
    private boolean drawStoryBoard;
    private ImageReceiver storyBoardsReceiver;
    private int ytImageX, ytImageY, ytImageWidth, ytImageHeight;
    private final Path ytPath = new Path();

    private static final class StoryBoardFrame {
        public final double pts;
        public final int left, top;
        public StoryBoardFrame(double pts, int left, int top) {
            this.pts = pts;
            this.left = left;
            this.top = top;
        }
    }

    private long storyBoardMapDocId;
    private long storyBoardPictureDocId;
    private int storyBoardFrameWidth, storyBoardFrameHeight;
    private ArrayList<StoryBoardFrame> storyBoardMap;

    private TLRPC.Document downloadingStoryboardMapDocument;
    private String downloadingStoryBoardMapFilename;

    public interface VideoSeekPreviewImageDelegate {
        void onReady();
    }

    public VideoSeekPreviewImage(Context context, VideoSeekPreviewImageDelegate videoSeekPreviewImageDelegate) {
        super(context);
        setVisibility(INVISIBLE);

        frameDrawable = context.getResources().getDrawable(R.drawable.videopreview);
        textPaint.setTextSize(dp(13));
        textPaint.setColor(0xffffffff);

        delegate = videoSeekPreviewImageDelegate;
        placeholderPaint.setColor(0xcc111111);
        storyBoardsReceiver = new ImageReceiver();
        storyBoardsReceiver.setParentView(this);

        storyBoardsReceiver.setDelegate((imageReceiver, set, thumb, memCache) -> {
            if (set && scrubbing) {
                if (webView == null && storyBoardMap == null) {
                    return;
                }
                int viewSize = dp(150);

                if (webView != null) {
                    int imageCount = webView.getYoutubeStoryboardImageCount((int) lastPosition);
                    if (imageCount <= 0) return;
                    int rows = (int) Math.ceil(imageCount / 5f);
                    int columns = Math.min(imageCount, 5);

                    float bitmapWidth = storyBoardsReceiver.getBitmapWidth() / (float) columns;
                    float bitmapHeight = storyBoardsReceiver.getBitmapHeight() / (float) rows;

                    int imageIndex = Math.min(webView.getYoutubeStoryboardImageIndex((int) lastPosition), imageCount - 1);
                    int row = imageIndex / 5;
                    int column = imageIndex % 5;

                    ytImageX = (int) (column * bitmapWidth);
                    ytImageY = (int) (row * bitmapHeight);
                    ytImageWidth = (int) bitmapWidth;
                    ytImageHeight = (int) bitmapHeight;
                } else {
                    StoryBoardFrame frame = null;
                    for (int i = 0; i < storyBoardMap.size(); ++i) {
                        final StoryBoardFrame f = storyBoardMap.get(i);
                        final double left = i == 0 ? 0 : f.pts;
                        final double right = i == storyBoardMap.size() - 1 ? 99999999 : storyBoardMap.get(i + 1).pts;
                        if (lastPosition >= left && lastPosition <= right) {
                            frame = f;
                            break;
                        }
                    }
                    if (frame != null) {
                        ytImageX = frame.left;
                        ytImageY = frame.top;
                        ytImageWidth = storyBoardFrameWidth;
                        ytImageHeight = storyBoardFrameHeight;
                    } else return;
                }

                if (ytImageWidth <= 0 || ytImageHeight <= 0) return;
                drawStoryBoard = true;
                float aspect = (float) ytImageWidth / ytImageHeight;
                int viewWidth;
                int viewHeight;
                if (aspect > 1.0f) {
                    viewWidth = viewSize;
                    viewHeight = (int) (viewSize / aspect);
                } else {
                    viewHeight = viewSize;
                    viewWidth = (int) (viewSize * aspect);
                }
                ViewGroup.LayoutParams layoutParams = getLayoutParams();
                if (getVisibility() != VISIBLE || layoutParams.width != viewWidth || layoutParams.height != viewHeight) {
                    layoutParams.width = viewWidth;
                    layoutParams.height = viewHeight;
                    setVisibility(VISIBLE);
                    requestLayout();
                }
                invalidate();
            }
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        storyBoardsReceiver.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        storyBoardsReceiver.onDetachedFromWindow();
    }

    public void setProgressForYouTube(PhotoViewerWebView webView, float progress, int width) {
        if (sourcePlayer != null) close();
        this.webView = webView;
        scrubbing = true;
        final long duration = webView.getVideoDuration();
        if (duration <= 0 || Float.isNaN(progress) || !webView.hasYoutubeStoryboards()) return;
        final long time = (long) (duration * progress);
        updateTime(time);
        lastPosition = time / 1000.0;
        String url = webView.getYoutubeStoryboard((int) lastPosition);
        if (url != null) {
            drawStoryBoard = false;
            storyBoardsReceiver.setImage(url, null, null, null, 0);
        }
    }

    public void setProgress(MessageObject message, float progress, long duration, int width) {
        if (duration <= 0 || Float.isNaN(progress)) return;
        webView = null;
        scrubbing = true;
        final long time = Math.min(duration - 1, Math.max(0, (long) (duration * progress)));
        updateTime(time);
        if (storyBoardMap != null) {
            TLRPC.Document picture = findDocumentById(message, storyBoardPictureDocId);
            if (picture != null) {
                lastPosition = time / 1000.0;
                storyBoardsReceiver.setImage(ImageLocation.getForDocument(picture), null, null, null, message, 0);
                if (drawStoryBoard) return;
            }
        }
        if (bitmapToDraw == null && getVisibility() != VISIBLE) {
            showPreviewSize(dp(76), dp(32));  // Time only while waiting for frame data.
        }
        if (sourceFile == null && sourceStream == null) return;
        // Quantize by time, capped to about one sample per four seek-bar pixels.
        final long step = Math.max(200, duration / Math.max(1, width / 4));
        final long sampleTime = time / step * step;
        sampleStepMs = step;
        if (wantedFrameTime == sampleTime) return;
        wantedFrameTime = sampleTime;
        final Bitmap cached = frames.get(sampleTime);
        if (cached != null) {
            pendingFrameTime = NO_FRAME;
            showFrame(cached, sampleTime);
            return;
        }
        if (shownFrameTime != NO_FRAME && Math.abs(shownFrameTime - sampleTime) > Math.max(750, step * 2)) {
            clearFrame();
            showPreviewSize(dp(76), dp(32));
        }
        pendingFrameTime = sampleTime;
        requestFrame();
    }

    private void updateTime(long time) {
        frameTime = AndroidUtilities.formatShortDuration((int) (time / 1000));
        timeWidth = (int) Math.ceil(textPaint.measureText(frameTime));
        invalidate();
    }

    private void requestFrame() {
        if (decodeInFlight || pendingFrameTime == NO_FRAME || sourceFile == null && sourceStream == null) return;
        decodeInFlight = true;
        final int generation = sourceGeneration;
        final File file = sourceFile;
        final TLRPC.Document stream = sourceStream;
        final int account = sourceAccount;
        final long sampleTime = pendingFrameTime;
        final int size = Math.min(320, Math.max(160, dp(120)));
        pendingFrameTime = NO_FRAME;
        previewQueue.postRunnable(() -> {
            Bitmap frame = null;
            try {
                if (generation == sourceGeneration) {
                    frame = file != null ? decodeFrame(file, sampleTime, size) : decodeAvailableStreamFrame(account, stream, sampleTime, size);
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                FileLog.e(e);
            }
            final Bitmap result = frame;
            AndroidUtilities.runOnUIThread(() -> {
                decodeInFlight = false;
                if (generation == sourceGeneration && result != null) {
                    frames.put(sampleTime, result);
                    if (pendingFrameTime == sampleTime) pendingFrameTime = NO_FRAME;
                    if (scrubbing && !drawStoryBoard && wantedFrameTime != NO_FRAME
                            && (wantedFrameTime == sampleTime || shownFrameTime != wantedFrameTime
                            && Math.abs(wantedFrameTime - sampleTime) <= Math.max(250, sampleStepMs))) {
                        showFrame(result, sampleTime);
                    }
                } else if (result != null) {
                    result.recycle();  // Never displayed or added to the cache.
                }
                requestFrame();
            });
        }, FRAME_INTERVAL_MS);
    }

    private Bitmap decodeAvailableStreamFrame(int account, TLRPC.Document document, long time, int size) {
        if (Build.VERSION.SDK_INT < 27) return null;
        try (MediaDataSource data = FileLoader.getInstance(account).openVideoPreviewSource(document)) {
            if (data == null) return null;
            MediaMetadataRetriever decoder = new MediaMetadataRetriever();
            try {
                decoder.setDataSource(data);
                return decoder.getScaledFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size);
            } finally {
                decoder.release();
            }
        } catch (IOException | RuntimeException e) {
            return null;  // No network wait or seek on the active player.
        }
    }

    private Bitmap decodeFrame(File file, long time, int size) {
        if (!file.equals(decoderFile)) {
            releaseDecoder();
            decoderFile = file;
        }
        if (Build.VERSION.SDK_INT >= 27 && tryPlatformDecoder) {
            try {
                if (retriever == null) {
                    retriever = new MediaMetadataRetriever();
                    retriever.setDataSource(file.getAbsolutePath());
                }
                Bitmap frame = retriever.getScaledFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size);
                if (frame != null) return frame;
            } catch (RuntimeException e) {
                // Try the app's decoder if the platform extractor does not support this file.
            }
            releaseDecoder();
            decoderFile = file;
            tryPlatformDecoder = false;
        }
        if (legacyDecoder == null) {
            legacyDecoder = new AnimatedFileDrawable(file, true, 0, 0, null, null, null, 0, 0, true, null);
        }
        final Bitmap frame = legacyDecoder.getFrameAtTime(time, false);
        if (frame == null) return null;
        try {
            final float scale = Math.min(1f, size / (float) Math.max(frame.getWidth(), frame.getHeight()));
            if (scale == 1f) return frame;
            return Bitmap.createScaledBitmap(frame, Math.max(1, Math.round(frame.getWidth() * scale)), Math.max(1, Math.round(frame.getHeight() * scale)), true);
        } finally {
            if (Math.max(frame.getWidth(), frame.getHeight()) > size) frame.recycle();
        }
    }

    private void releaseDecoder() {
        if (retriever != null) {
            try {
                retriever.release();
            } catch (Exception e) {
                FileLog.e(e);
            }
            retriever = null;
        }
        if (legacyDecoder != null) {
            legacyDecoder.recycle();
            legacyDecoder = null;
        }
        decoderFile = null;
        tryPlatformDecoder = true;
    }

    private void showFrame(Bitmap frame, long time) {
        bitmapToDraw = frame;
        shownFrameTime = time;
        bitmapShader = new BitmapShader(frame, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        bitmapPaint.setShader(bitmapShader);
        final int size = dp(150);
        final float scale = size / (float) Math.max(frame.getWidth(), frame.getHeight());
        showPreviewSize(Math.max(1, Math.round(frame.getWidth() * scale)), Math.max(1, Math.round(frame.getHeight() * scale)));
        invalidate();
    }

    private void showPreviewSize(int width, int height) {
        final ViewGroup.LayoutParams params = getLayoutParams();
        if (getVisibility() != VISIBLE || params.width != width || params.height != height) {
            params.width = width;
            params.height = height;
            setVisibility(VISIBLE);
            requestLayout();
        }
    }

    private void clearFrame() {
        bitmapToDraw = null;
        shownFrameTime = NO_FRAME;
        bitmapShader = null;
        bitmapPaint.setShader(null);
    }

    public void endScrub() {
        scrubbing = false;
        pendingFrameTime = wantedFrameTime = NO_FRAME;
    }

    public void open(MessageObject message, VideoPlayer player) {
        if (player == null) return;
        final boolean differentVideo = player != sourcePlayer || message != sourceMessage;
        if (differentVideo) {
            close();
            sourcePlayer = player;
            sourceMessage = message;
        }
        final long now = SystemClock.uptimeMillis();
        if (now < nextSourceCheckTime) return;
        nextSourceCheckTime = now + 1000;
        File file = player.getFile();
        final Uri uri = player.getCurrentUri();
        if (file == null && player.getQualitiesCount() > 0 && !scrubbing) {
            file = player.getLowestFile();
        }
        TLRPC.Document stream = null;
        if (file == null && uri != null && "tg".equalsIgnoreCase(uri.getScheme()) && message != null) {
            final TLRPC.Document playingDocument = player.getCurrentDocument();
            final TLRPC.Document document = playingDocument != null ? playingDocument : message.getDocument();
            if (document != null && String.valueOf(document.id).equals(uri.getQueryParameter("id"))) {
                final File completed = FileLoader.getInstance(message.currentAccount).getPathToAttach(document, null, false, false);
                if (completed.isFile()) file = completed;
                else if (Build.VERSION.SDK_INT >= 27) stream = document;
            }
        }
        if (!Objects.equals(sourceFile, file) || sourceStream != stream) {
            ++sourceGeneration;
            sourceFile = file;
            sourceStream = stream;
            sourceAccount = message == null ? 0 : message.currentAccount;
            frames.evictAll();
            clearFrame();
            pendingFrameTime = wantedFrameTime = NO_FRAME;
            previewQueue.postRunnable(this::releaseDecoder);
        }

        final TLRPC.Document storyboardMapDocument = findDocumentByMimeType(message, "application/x-tgstoryboardmap");
        final long mapId = storyboardMapDocument == null ? 0 : storyboardMapDocument.id;
        if (storyBoardMapDocId != mapId) {
            storyBoardMapDocId = mapId;
            storyBoardMap = null;
            if (storyboardMapDocument != null) {
                final File mapFile = FileLoader.getInstance(message.currentAccount).getPathToAttach(storyboardMapDocument);
                if (mapFile.isFile()) {
                    parseStoryBoardMap(mapFile);
                } else {
                    downloadingStoryBoardMapFilename = FileLoader.getAttachFileName(storyboardMapDocument);
                    downloadingStoryboardMapDocument = storyboardMapDocument;
                    listen(message.currentAccount);
                    FileLoader.getInstance(message.currentAccount).loadFile(storyboardMapDocument, message, FileLoader.PRIORITY_NORMAL_UP, 0);
                }
            }
        }
        if (!ready) {
            ready = true;
            delegate.onReady();
        }
    }

    private int listeningCurrentAccount = -1;
    private void listen(int account) {
        if (listeningCurrentAccount == account) return;
        if (account == -1) {
            NotificationCenter.getInstance(listeningCurrentAccount).removeObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(listeningCurrentAccount).removeObserver(this, NotificationCenter.fileLoadFailed);
        } else {
            NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.fileLoadFailed);
        }
        listeningCurrentAccount = account;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.fileLoaded) {
            final String location = (String) args[0];
            if (location.equals(downloadingStoryBoardMapFilename)) {
                File file = FileLoader.getInstance(account).getPathToAttach(downloadingStoryboardMapDocument);
                if (file != null && file.exists()) {
                    parseStoryBoardMap(file);
                }
                downloadingStoryBoardMapFilename = null;
                downloadingStoryboardMapDocument = null;
                listen(-1);
            }
        } else if (id == NotificationCenter.fileLoadFailed) {
            final String location = (String) args[0];
            if (location.equals(downloadingStoryBoardMapFilename)) {
                downloadingStoryBoardMapFilename = null;
                downloadingStoryboardMapDocument = null;
                listen(-1);
            }
        }
    }

    public void parseStoryBoardMap(File file) {
        if (file == null) {
            storyBoardMap = null;
            return;
        }
        try (RandomAccessFile ram = new RandomAccessFile(file, "r")) {
            long picId = 0;
            int frameWidth = 0;
            int frameHeight = 0;
            final ArrayList<StoryBoardFrame> frames = new ArrayList<>();

            String line;
            while ((line = ram.readLine()) != null) {
                if (line.startsWith("file=mtproto:")) {
                    picId = Long.parseLong(line.substring(13));
                } else if (line.startsWith("frame_width=")) {
                    frameWidth = Integer.parseInt(line.substring(12));
                } else if (line.startsWith("frame_height=")) {
                    frameHeight = Integer.parseInt(line.substring(13));
                } else {
                    String[] parts = line.split(",");
                    if (parts.length == 3) {
                        frames.add(new StoryBoardFrame(Double.parseDouble(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                    }
                }
            }
            Collections.sort(frames, Comparator.comparingDouble(o -> o.pts));

            storyBoardPictureDocId = picId;
            storyBoardFrameWidth = frameWidth;
            storyBoardFrameHeight = frameHeight;
            storyBoardMap = frames;

        } catch (Exception e) {
            FileLog.e(e);
            storyBoardMap = null;
        }
    }

    public static TLRPC.Document findDocumentByMimeType(MessageObject messageObject, final String mimeType) {
        if (messageObject == null) return null;
        final TLRPC.MessageMedia media = MessageObject.getMedia(messageObject);
        if (media == null) return null;
        if (media.document != null && mimeType.equalsIgnoreCase(media.document.mime_type))
            return media.document;
        for (TLRPC.Document document : media.alt_documents) {
            if (mimeType.equalsIgnoreCase(document.mime_type)) {
                return document;
            }
        }
        return null;
    }

    public static TLRPC.Document findDocumentById(MessageObject messageObject, final long id) {
        if (messageObject == null) return null;
        final TLRPC.MessageMedia media = MessageObject.getMedia(messageObject);
        if (media == null) return null;
        if (media.document != null && media.document.id == id)
            return media.document;
        for (TLRPC.Document document : media.alt_documents) {
            if (document.id == id) {
                return document;
            }
        }
        return null;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        setPivotY(getMeasuredHeight());
    }

    public boolean isReady() {
        return ready;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (frameTime == null) return;
        if (drawStoryBoard) {
            canvas.save();
            ytPath.rewind();
            AndroidUtilities.rectTmp.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
            ytPath.addRoundRect(AndroidUtilities.rectTmp, dp(6), dp(6), Path.Direction.CW);
            canvas.clipPath(ytPath);

            canvas.scale((float) getWidth() / ytImageWidth, (float) getHeight() / ytImageHeight);
            canvas.translate(-ytImageX, -ytImageY);
            storyBoardsReceiver.setImageCoords(0, 0, storyBoardsReceiver.getBitmapWidth(), storyBoardsReceiver.getBitmapHeight());
            storyBoardsReceiver.draw(canvas);
            canvas.restore();

            frameDrawable.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
            frameDrawable.draw(canvas);

            canvas.drawText(frameTime, (getMeasuredWidth() - timeWidth) / 2f, getMeasuredHeight() - dp(9), textPaint);
        } else if (bitmapToDraw != null && bitmapShader != null) {
            matrix.reset();
            float scale = getMeasuredWidth() / (float) bitmapToDraw.getWidth();
            matrix.preScale(scale, scale);
            bitmapRect.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
            canvas.drawRoundRect(bitmapRect, dp(6), dp(6), bitmapPaint);
            frameDrawable.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
            frameDrawable.draw(canvas);

            canvas.drawText(frameTime, (getMeasuredWidth() - timeWidth) / 2f, getMeasuredHeight() - dp(9), textPaint);
        } else {
            bitmapRect.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
            canvas.drawRoundRect(bitmapRect, dp(6), dp(6), placeholderPaint);
            canvas.drawText(frameTime, (getMeasuredWidth() - timeWidth) / 2f, getMeasuredHeight() - dp(9), textPaint);
        }
    }

    public void close() {
        endScrub();
        ++sourceGeneration;
        sourcePlayer = null;
        sourceMessage = null;
        sourceFile = null;
        sourceStream = null;
        nextSourceCheckTime = 0;
        previewQueue.postRunnable(this::releaseDecoder);
        frames.evictAll();
        clearFrame();
        setVisibility(INVISIBLE);
        ready = false;
        frameTime = null;
        webView = null;
        drawStoryBoard = false;
        storyBoardMapDocId = 0;
        downloadingStoryBoardMapFilename = null;
        downloadingStoryboardMapDocument = null;
        storyBoardMap = null;
        listen(-1);
        storyBoardsReceiver.setImageBitmap((Drawable) null);
        invalidate();
    }
}
