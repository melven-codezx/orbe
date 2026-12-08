package com.orbe.browser;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.app.DownloadManager;
import android.os.SystemClock;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.orbe.browser.ui.OrbeSwitch;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class ThemeToggleInstrumentedTest {

    private static final String PREFS = "orbe_prefs";
    private static final String DARK_THEME_KEY = "dark_theme";
    private static final String DOWNLOAD_IDS_KEY = "download_ids";

    @Test
    public void themeTogglePersistsAcrossActivityRecreation() {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(DARK_THEME_KEY).commit();

        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        try {
            scenario.onActivity(activity -> {
                OrbeSwitch themeSwitch = activity.findViewById(R.id.switchDarkTheme);
                assertFalse(themeSwitch.isChecked());

                activity.findViewById(R.id.fab).performClick();
                assertEquals(View.VISIBLE, activity.findViewById(R.id.panel).getVisibility());
                themeSwitch.performClick();

                assertTrue(themeSwitch.isChecked());
                assertTrue(activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getBoolean(DARK_THEME_KEY, false));
            });

            scenario.recreate();
            scenario.onActivity(activity -> {
                OrbeSwitch themeSwitch = activity.findViewById(R.id.switchDarkTheme);
                assertTrue(themeSwitch.isChecked());
                assertTrue(activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getBoolean(DARK_THEME_KEY, false));

                activity.findViewById(R.id.fab).performClick();
                themeSwitch.performClick();
                assertFalse(themeSwitch.isChecked());
                assertFalse(activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getBoolean(DARK_THEME_KEY, true));
            });
        } finally {
            scenario.close();
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(DARK_THEME_KEY).commit();
        }
    }

    @Test
    public void copyLinkCopiesTheCurrentPageAddress() {
        String expectedUrl = "https://example.invalid/orbe-copy-link-test";
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        try {
            scenario.onActivity(activity ->
                    ((WebView) activity.findViewById(R.id.webView)).loadUrl(expectedUrl));

            long deadline = SystemClock.elapsedRealtime() + 5000L;
            final String[] currentUrl = {null};
            while (!expectedUrl.equals(currentUrl[0])
                    && SystemClock.elapsedRealtime() < deadline) {
                scenario.onActivity(activity -> currentUrl[0] =
                        ((WebView) activity.findViewById(R.id.webView)).getUrl());
                if (!expectedUrl.equals(currentUrl[0])) SystemClock.sleep(100L);
            }
            assertEquals("WebView did not reach the test URL", expectedUrl, currentUrl[0]);

            scenario.onActivity(activity -> {
                activity.findViewById(R.id.fab).performClick();
                activity.findViewById(R.id.btnCopyLink).performClick();

                ClipboardManager clipboard = (ClipboardManager)
                        activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertNotNull(clipboard);
                ClipData clip = clipboard.getPrimaryClip();
                assertNotNull(clip);
                assertEquals(expectedUrl, clip.getItemAt(0).getText().toString());
            });
        } finally {
            scenario.close();
        }
    }

    @Test
    public void uploadAcceptTypesKeepMimeTypesAndMapExtensions() {
        assertArrayEquals(new String[]{"image/*", "image/jpeg", "application/pdf"},
                MainActivity.normalizeAcceptTypes(new String[]{"image/*,.jpg,application/pdf"}));
    }


    @Test
    public void fileChooserIntentHonorsAcceptedTypesAndMultipleMode() {
        WebChromeClient.FileChooserParams multiple = new TestChooserParams(
                new String[]{"image/png", "application/pdf"},
                WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE);
        Intent chooser = MainActivity.buildFileChooserIntent(multiple, "Choose a file");
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        Intent picker = (Intent) chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(picker);
        assertEquals(Intent.ACTION_GET_CONTENT, picker.getAction());
        assertEquals("*/*", picker.getType());
        assertArrayEquals(new String[]{"image/png", "application/pdf"},
                picker.getStringArrayExtra(Intent.EXTRA_MIME_TYPES));
        assertTrue(picker.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false));

        WebChromeClient.FileChooserParams single = new TestChooserParams(
                new String[]{"application/pdf"}, WebChromeClient.FileChooserParams.MODE_OPEN);
        Intent singlePicker = (Intent) MainActivity.buildFileChooserIntent(single, "Choose a file")
                .getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals("application/pdf", singlePicker.getType());
        assertFalse(singlePicker.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, true));
    }

    private static final class TestChooserParams extends WebChromeClient.FileChooserParams {
        private final String[] acceptTypes;
        private final int mode;

        TestChooserParams(String[] acceptTypes, int mode) {
            this.acceptTypes = acceptTypes;
            this.mode = mode;
        }

        @Override public Intent createIntent() {
            return new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
        }
        @Override public String[] getAcceptTypes() { return acceptTypes; }
        @Override public String getFilenameHint() { return null; }
        @Override public int getMode() { return mode; }
        @Override public CharSequence getTitle() { return "Choose a file"; }
        @Override public boolean isCaptureEnabled() { return false; }
    }


    @Test
    public void activeBrowserDownloadAppearsWithProgressOnEmulator() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        preferences.edit().remove(DOWNLOAD_IDS_KEY).commit();
        DownloadManager manager = (DownloadManager) appContext.getSystemService(Context.DOWNLOAD_SERVICE);
        assertNotNull(manager);

        SlowFileServer server = new SlowFileServer();
        ActivityScenario<MainActivity> browser = ActivityScenario.launch(MainActivity.class);
        ActivityScenario<DownloadsActivity> downloads = null;
        long downloadId = 0L;
        try {
            browser.onActivity(activity -> {
                try {
                    Method startDownload = MainActivity.class.getDeclaredMethod("startDownload",
                            String.class, String.class, String.class, String.class);
                    startDownload.setAccessible(true);
                    startDownload.invoke(activity, server.url(), "Orbe-CI-Test/1.0",
                            "attachment; filename=orbe-ci-transfer-test.bin", "application/octet-stream");
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });

            assertTrue("DownloadManager did not connect to the emulator test server",
                    server.awaitConnection(10, TimeUnit.SECONDS));

            long idDeadline = SystemClock.elapsedRealtime() + 5000L;
            while (downloadId <= 0L && SystemClock.elapsedRealtime() < idDeadline) {
                Set<String> ids = preferences.getStringSet(DOWNLOAD_IDS_KEY, null);
                if (ids != null && !ids.isEmpty()) {
                    try {
                        downloadId = Long.parseLong(ids.iterator().next());
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (downloadId <= 0L) SystemClock.sleep(100L);
            }
            assertTrue("Orbe did not persist the browser download ID", downloadId > 0L);

            downloads = ActivityScenario.launch(DownloadsActivity.class);
            final String[] summary = {""};
            final int[] rowCount = {0};
            final boolean[] progressVisible = {false};
            long screenDeadline = SystemClock.elapsedRealtime() + 10000L;
            do {
                ActivityScenario<DownloadsActivity> currentScenario = downloads;
                currentScenario.onActivity(activity -> {
                    summary[0] = ((TextView) activity.findViewById(R.id.downloadsSummary))
                            .getText().toString();
                    LinearLayout list = activity.findViewById(R.id.downloadsList);
                    rowCount[0] = list.getChildCount();
                    progressVisible[0] = containsProgressBar(list);
                });
                if (summary[0].contains("1 ativos") && rowCount[0] > 0 && progressVisible[0]) break;
                SystemClock.sleep(250L);
            } while (SystemClock.elapsedRealtime() < screenDeadline);

            assertTrue("Expected one active Orbe download, got: " + summary[0], summary[0].contains("1 ativos"));
            assertTrue("The active download row was not rendered", rowCount[0] > 0);
            assertTrue("The active row did not display a progress bar", progressVisible[0]);
        } finally {
            if (downloads != null) downloads.close();
            browser.close();
            if (downloadId > 0L) manager.remove(downloadId);
            preferences.edit().remove(DOWNLOAD_IDS_KEY).commit();
            server.close();
        }
    }

    private static boolean containsProgressBar(View view) {
        if (view instanceof ProgressBar) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsProgressBar(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static final class SlowFileServer implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final CountDownLatch connected = new CountDownLatch(1);
        private volatile boolean closed;
        private volatile Socket activeSocket;
        private final Thread worker;

        SlowFileServer() throws IOException {
            serverSocket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            worker = new Thread(this::serve, "orbe-emulator-download-server");
            worker.setDaemon(true);
            worker.start();
        }

        String url() {
            return "http://127.0.0.1:" + serverSocket.getLocalPort() + "/orbe-test.bin";
        }

        boolean awaitConnection(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        private void serve() {
            try (Socket socket = serverSocket.accept()) {
                activeSocket = socket;
                connected.countDown();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        socket.getInputStream(), StandardCharsets.US_ASCII));
                String line;
                while ((line = reader.readLine()) != null && !line.isEmpty()) {
                }

                int totalBytes = 4 * 1024 * 1024;
                OutputStream output = socket.getOutputStream();
                String headers = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: application/octet-stream\r\n"
                        + "Content-Disposition: attachment; filename=orbe-ci-transfer-test.bin\r\n"
                        + "Content-Length: " + totalBytes + "\r\n"
                        + "Connection: close\r\n\r\n";
                output.write(headers.getBytes(StandardCharsets.US_ASCII));
                output.flush();
                byte[] chunk = new byte[16 * 1024];
                int sent = 0;
                while (!closed && sent < totalBytes) {
                    int amount = Math.min(chunk.length, totalBytes - sent);
                    output.write(chunk, 0, amount);
                    output.flush();
                    sent += amount;
                    Thread.sleep(50L);
                }
            } catch (Exception ignored) {
            } finally {
                connected.countDown();
            }
        }

        @Override
        public void close() {
            closed = true;
            try {
                if (activeSocket != null) activeSocket.close();
                serverSocket.close();
            } catch (IOException ignored) {
            }
            worker.interrupt();
        }
    }

    @Test
    public void downloadsScreenOpensWithLiveListContainer() {
        ActivityScenario<DownloadsActivity> scenario = ActivityScenario.launch(DownloadsActivity.class);
        try {
            scenario.onActivity(activity -> {
                assertNotNull(activity.findViewById(R.id.downloadsTitle));
                assertNotNull(activity.findViewById(R.id.downloadsSummary));
                assertNotNull(activity.findViewById(R.id.downloadsList));
                assertNotNull(activity.findViewById(R.id.downloadsEmpty));
            });
        } finally {
            scenario.close();
        }
    }

}
