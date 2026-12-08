package com.orbe.browser;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.orbe.browser.ui.OrbeSwitch;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ThemeToggleInstrumentedTest {

    private static final String PREFS = "orbe_prefs";
    private static final String DARK_THEME_KEY = "dark_theme";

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
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        try {
            scenario.onActivity(activity -> {
                String expectedUrl = "https://example.com/orbe-copy-link-test";
                WebView webView = activity.findViewById(R.id.webView);
                webView.loadUrl(expectedUrl);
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
