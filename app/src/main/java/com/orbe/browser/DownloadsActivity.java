package com.orbe.browser;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.MimeTypeMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;

/** Página do Orbe que acompanha os ficheiros transferidos pelo DownloadManager. */
public class DownloadsActivity extends Activity {

    private static final String PREFS = "orbe_prefs";
    private static final String K_DARK_THEME = "dark_theme";
    private static final String K_DOWNLOAD_IDS = "download_ids";

    private View root;
    private ImageView btnBack, btnRefresh;
    private TextView title, summary, hint, emptyState;
    private ScrollView scrollView;
    private LinearLayout downloadsList;
    private DownloadManager downloadManager;
    private boolean darkTheme;
    private int surfaceColor, cardColor, inkColor, secondaryColor, borderColor, iconColor;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            refreshDownloads();
            handler.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloads);
        root = findViewById(R.id.downloadsRoot);
        btnBack = findViewById(R.id.btnBack);
        btnRefresh = findViewById(R.id.btnRefresh);
        title = findViewById(R.id.downloadsTitle);
        summary = findViewById(R.id.downloadsSummary);
        hint = findViewById(R.id.downloadsHint);
        emptyState = findViewById(R.id.downloadsEmpty);
        scrollView = findViewById(R.id.downloadsScroll);
        downloadsList = findViewById(R.id.downloadsList);
        downloadManager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        darkTheme = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_DARK_THEME, false);

        applyTheme();
        title.setTypeface(Ui.font(this, true));
        summary.setTypeface(Ui.font(this, false));
        hint.setTypeface(Ui.font(this, false));
        emptyState.setTypeface(Ui.font(this, false));
        btnBack.setOnClickListener(v -> finish());
        btnRefresh.setOnClickListener(v -> refreshDownloads());
        refreshDownloads();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshTask);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void applyTheme() {
        surfaceColor = getColor(darkTheme ? R.color.orbe_dark_surface : R.color.orbe_surface);
        cardColor = getColor(darkTheme ? R.color.orbe_dark_panel : R.color.orbe_card);
        inkColor = getColor(darkTheme ? R.color.orbe_dark_ink : R.color.orbe_ink);
        secondaryColor = getColor(darkTheme ? R.color.orbe_dark_ink_soft : R.color.orbe_ink_soft);
        borderColor = getColor(darkTheme ? R.color.orbe_dark_border : R.color.orbe_border_light);
        iconColor = getColor(darkTheme ? R.color.orbe_dark_icon : R.color.orbe_ghost);

        root.setBackgroundColor(surfaceColor);
        title.setTextColor(inkColor);
        summary.setTextColor(secondaryColor);
        hint.setTextColor(secondaryColor);
        emptyState.setTextColor(secondaryColor);
        btnBack.setBackgroundTintList(ColorStateList.valueOf(iconColor));
        btnRefresh.setBackgroundTintList(ColorStateList.valueOf(iconColor));
        btnBack.setImageTintList(ColorStateList.valueOf(inkColor));
        btnRefresh.setImageTintList(ColorStateList.valueOf(inkColor));
        getWindow().setStatusBarColor(surfaceColor);
        getWindow().setNavigationBarColor(surfaceColor);
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (darkTheme) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (darkTheme) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void refreshDownloads() {
        if (downloadManager == null) {
            summary.setText(getString(R.string.downloads_unavailable));
            emptyState.setText(getString(R.string.downloads_unavailable));
            emptyState.setVisibility(View.VISIBLE);
            scrollView.setVisibility(View.GONE);
            return;
        }

        int oldScrollY = scrollView.getScrollY();
        List<DownloadItem> items = new ArrayList<>();
        Set<String> storedIds = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getStringSet(K_DOWNLOAD_IDS, null);
        List<Long> trackedIds = new ArrayList<>();
        if (storedIds != null) {
            for (String value : storedIds) {
                try {
                    long id = Long.parseLong(value);
                    if (id > 0L) trackedIds.add(id);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        long[] queryIds = new long[trackedIds.size()];
        for (int i = 0; i < trackedIds.size(); i++) queryIds[i] = trackedIds.get(i);

        Cursor cursor = null;
        try {
            if (queryIds.length > 0) {
                cursor = downloadManager.query(new DownloadManager.Query().setFilterById(queryIds));
            }
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    items.add(new DownloadItem(
                            cursorLong(cursor, DownloadManager.COLUMN_ID),
                            cursorString(cursor, DownloadManager.COLUMN_TITLE),
                            cursorString(cursor, DownloadManager.COLUMN_URI),
                            cursorInt(cursor, DownloadManager.COLUMN_STATUS),
                            cursorInt(cursor, DownloadManager.COLUMN_REASON),
                            cursorLong(cursor, DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                            cursorLong(cursor, DownloadManager.COLUMN_TOTAL_SIZE_BYTES),
                            cursorLong(cursor, DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)));
                } while (cursor.moveToNext());
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }

        Collections.sort(items, (a, b) -> Long.compare(b.lastModified, a.lastModified));
        int activeCount = 0;
        int completedCount = 0;
        for (DownloadItem item : items) {
            if (item.status == DownloadManager.STATUS_PENDING
                    || item.status == DownloadManager.STATUS_RUNNING
                    || item.status == DownloadManager.STATUS_PAUSED) activeCount++;
            if (item.status == DownloadManager.STATUS_SUCCESSFUL) completedCount++;
        }
        summary.setText(getString(R.string.downloads_summary, activeCount, completedCount));

        boolean isEmpty = items.isEmpty();
        emptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        scrollView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        downloadsList.removeAllViews();
        if (!isEmpty) {
            for (DownloadItem item : items) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = dp(10);
                downloadsList.addView(createDownloadRow(item), params);
            }
            scrollView.post(() -> scrollView.scrollTo(0, Math.min(oldScrollY, downloadsList.getHeight())));
        }
    }

    private LinearLayout createDownloadRow(DownloadItem item) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        card.setBackground(rounded(cardColor, dp(20), borderColor));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView fileTitle = new TextView(this);
        fileTitle.setTypeface(Ui.font(this, true));
        fileTitle.setTextColor(inkColor);
        fileTitle.setTextSize(15);
        fileTitle.setMaxLines(2);
        fileTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        fileTitle.setText(item.title == null || item.title.trim().isEmpty()
                ? getString(R.string.download_status_running) : item.title);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginEnd(dp(10));
        top.addView(fileTitle, titleParams);

        TextView state = new TextView(this);
        state.setText(statusText(item));
        state.setTextColor(statusColor(item.status));
        state.setTextSize(11.5f);
        state.setPadding(dp(9), dp(5), dp(9), dp(5));
        state.setBackground(rounded(iconColor, dp(999), 0));
        top.addView(state, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(top);

        String host = hostFor(item.url);
        if (!host.isEmpty()) {
            TextView source = new TextView(this);
            source.setText(host);
            source.setTextColor(secondaryColor);
            source.setTextSize(12);
            source.setMaxLines(1);
            source.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sourceParams.topMargin = dp(4);
            card.addView(source, sourceParams);
        }

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        boolean indeterminate = (item.status == DownloadManager.STATUS_RUNNING
                || item.status == DownloadManager.STATUS_PENDING) && item.totalBytes <= 0;
        progress.setIndeterminate(indeterminate);
        if (!indeterminate) {
            if (item.status == DownloadManager.STATUS_SUCCESSFUL) progress.setProgress(100);
            else if (item.totalBytes > 0) {
                progress.setProgress((int) Math.max(0, Math.min(100,
                        item.downloadedBytes * 100L / item.totalBytes)));
            } else progress.setProgress(0);
        }
        progress.setProgressTintList(ColorStateList.valueOf(getColor(R.color.orbe_primary)));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(
                getColor(darkTheme ? R.color.orbe_dark_divider : R.color.orbe_track_off)));
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        progressParams.topMargin = dp(12);
        card.addView(progress, progressParams);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView size = new TextView(this);
        size.setText(sizeText(item));
        size.setTextColor(secondaryColor);
        size.setTextSize(11.5f);
        LinearLayout.LayoutParams sizeParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        footer.addView(size, sizeParams);

        TextView action = new TextView(this);
        boolean completed = item.status == DownloadManager.STATUS_SUCCESSFUL;
        action.setText(getString(completed ? R.string.download_open
                : item.status == DownloadManager.STATUS_FAILED ? R.string.download_remove : R.string.download_cancel));
        action.setTextColor(getColor(R.color.orbe_primary));
        action.setTextSize(13);
        action.setTypeface(Ui.font(this, true));
        action.setPadding(dp(12), dp(8), dp(12), dp(8));
        action.setBackground(rounded(iconColor, dp(14), 0));
        action.setClickable(true);
        action.setFocusable(true);
        action.setOnClickListener(v -> {
            if (item.status == DownloadManager.STATUS_SUCCESSFUL) openDownload(item.id);
            else removeDownload(item.id);
        });
        footer.addView(action, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(footer);
        return card;
    }

    private void removeDownload(long id) {
        if (downloadManager != null) downloadManager.remove(id);
        Set<String> currentIds = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getStringSet(K_DOWNLOAD_IDS, null);
        Set<String> updatedIds = currentIds == null ? new HashSet<>() : new HashSet<>(currentIds);
        updatedIds.remove(Long.toString(id));
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putStringSet(K_DOWNLOAD_IDS, updatedIds).apply();
        refreshDownloads();
    }

    private String statusText(DownloadItem item) {
        switch (item.status) {
            case DownloadManager.STATUS_PENDING:
                return getString(R.string.download_status_pending);
            case DownloadManager.STATUS_RUNNING:
                if (item.totalBytes > 0) {
                    int percent = (int) Math.max(0, Math.min(100, item.downloadedBytes * 100L / item.totalBytes));
                    return getString(R.string.download_progress, percent);
                }
                return getString(R.string.download_status_running);
            case DownloadManager.STATUS_PAUSED:
                if (item.reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK) {
                    return getString(R.string.download_waiting_network);
                }
                if (item.reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI) {
                    return getString(R.string.download_waiting_wifi);
                }
                return getString(R.string.download_status_paused);
            case DownloadManager.STATUS_SUCCESSFUL:
                return getString(R.string.download_status_complete);
            default:
                return getString(R.string.download_status_failed);
        }
    }

    private int statusColor(int status) {
        if (status == DownloadManager.STATUS_SUCCESSFUL) return getColor(R.color.orbe_ok);
        if (status == DownloadManager.STATUS_FAILED) return 0xFFEF4444;
        if (status == DownloadManager.STATUS_PAUSED) return 0xFFF59E0B;
        return getColor(R.color.orbe_primary);
    }

    private String sizeText(DownloadItem item) {
        if (item.totalBytes > 0) {
            return formatBytes(item.downloadedBytes) + " / " + formatBytes(item.totalBytes);
        }
        if (item.downloadedBytes > 0) return formatBytes(item.downloadedBytes);
        return getString(R.string.download_size_unknown);
    }

    private String hostFor(String url) {
        if (url == null) return "";
        try {
            String host = Uri.parse(url).getHost();
            return host == null ? "" : host;
        } catch (Exception e) {
            return "";
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.getDefault(), "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private void openDownload(long id) {
        try {
            Uri uri = downloadManager.getUriForDownloadedFile(id);
            if (uri == null) {
                Toast.makeText(this, R.string.download_open_error, Toast.LENGTH_SHORT).show();
                return;
            }
            String mimeType = downloadManager.getMimeTypeForDownloadedFile(id);
            if (mimeType == null || mimeType.trim().isEmpty()) {
                mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                        MimeTypeMap.getFileExtensionFromUrl(uri.toString()));
            }
            if (mimeType == null || mimeType.trim().isEmpty()) mimeType = "*/*";
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(uri, mimeType);
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(view);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.download_open_error, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.download_open_error, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float value) {
        return Math.round(Ui.dp(this, value));
    }

    private GradientDrawable rounded(int fill, float radiusPx, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radiusPx);
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private String cursorString(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? null : cursor.getString(index);
    }

    private int cursorInt(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? 0 : cursor.getInt(index);
    }

    private long cursorLong(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? 0L : cursor.getLong(index);
    }

    private static final class DownloadItem {
        final long id;
        final String title;
        final String url;
        final int status;
        final int reason;
        final long downloadedBytes;
        final long totalBytes;
        final long lastModified;

        DownloadItem(long id, String title, String url, int status, int reason,
                     long downloadedBytes, long totalBytes, long lastModified) {
            this.id = id;
            this.title = title;
            this.url = url;
            this.status = status;
            this.reason = reason;
            this.downloadedBytes = downloadedBytes;
            this.totalBytes = totalBytes;
            this.lastModified = lastModified;
        }
    }
}
