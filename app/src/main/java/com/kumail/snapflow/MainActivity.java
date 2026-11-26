package com.kumail.snapflow;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends AppCompatActivity implements DownloadStore.Listener {

    private static final int BG_DARK = 0xFF0C0E14;
    private static final int CARD_BG = 0xFF161A25;
    private static final int SURFACE_BG = 0xFF202636;
    private static final int ACCENT = 0xFFFF3D3D;
    private static final int GOLD = 0xFFFFB300;
    private static final int TEXT_PRI = 0xFFF5F7FA;
    private static final int TEXT_SEC = 0xFF98A2B3;

    private FrameLayout contentFrame;
    private View tabHome, tabBrowser, tabDownloads, tabFiles;
    private Button[] navBtns = new Button[4];
    private int currentTab = 0;

    private EditText homeUrlInput;
    private LinearLayout featuredContainer;
    private String activeCat = "All";
    private final List<Button> catButtons = new ArrayList<>();

    private WebView webView;
    private EditText browserUrlInput;
    private ProgressBar webProgress;
    private Button fabSniffed;
    private final Set<String> sniffedUrls = new LinkedHashSet<>();

    private LinearLayout downloadsListLayout;
    private LinearLayout filesListLayout;
    private boolean vaultUnlocked = false;
    private boolean showingVault = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DownloadStore.setListener(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_DARK);

        root.addView(buildTopHeader());

        contentFrame = new FrameLayout(this);
        root.addView(contentFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tabHome = buildHomeTab();
        tabBrowser = buildBrowserTab();
        tabDownloads = buildDownloadsTab();
        tabFiles = buildFilesTab();

        contentFrame.addView(tabHome);
        contentFrame.addView(tabBrowser);
        contentFrame.addView(tabDownloads);
        contentFrame.addView(tabFiles);

        root.addView(buildBottomNav());
        setContentView(root);

        switchTab(0);
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (shared != null && !shared.trim().isEmpty()) {
                String url = extractFirstUrl(shared);
                if (url != null) {
                    homeUrlInput.setText(url);
                    if (isDirectMediaUrl(url)) showQualitySheet("Shared Media", url);
                    else openInBrowser(url);
                }
            }
        }
    }

    private String extractFirstUrl(String text) {
        for (String part : text.split("\\s+")) {
            if (part.startsWith("http://") || part.startsWith("https://")) return part;
        }
        return null;
    }

    private LinearLayout buildTopHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF11141E);
        bar.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView badge = new TextView(this);
        badge.setText("⬇");
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(15);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{ACCENT, GOLD});
        grad.setCornerRadius(dp(11));
        badge.setBackground(grad);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(36));
        blp.rightMargin = dp(10);
        bar.addView(badge, blp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(this);
        t1.setText("SnapFlow");
        t1.setTextColor(TEXT_PRI);
        t1.setTextSize(18);
        t1.setTypeface(null, Typeface.BOLD);
        TextView t2 = new TextView(this);
        t2.setText("ExoPlayer • Material3 • Ad-Free");
        t2.setTextColor(GOLD);
        t2.setTextSize(11);
        titleCol.addView(t1);
        titleCol.addView(t2);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnPaste = makePillButton("📋 Paste", SURFACE_BG, TEXT_PRI);
        btnPaste.setOnClickListener(v -> pasteFromClipboard());
        bar.addView(btnPaste);

        return bar;
    }

    private View buildHomeTab() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(12), dp(14), dp(24));

        LinearLayout searchCard = new LinearLayout(this);
        searchCard.setOrientation(LinearLayout.HORIZONTAL);
        searchCard.setGravity(Gravity.CENTER_VERTICAL);
        searchCard.setBackground(roundRect(CARD_BG, 14));
        searchCard.setPadding(dp(10), dp(8), dp(10), dp(8));

        homeUrlInput = new EditText(this);
        homeUrlInput.setHint("Search or paste video/audio URL...");
        homeUrlInput.setHintTextColor(0xFF667085);
        homeUrlInput.setTextColor(TEXT_PRI);
        homeUrlInput.setTextSize(13.5f);
        homeUrlInput.setSingleLine(true);
        homeUrlInput.setBackgroundColor(Color.TRANSPARENT);
        homeUrlInput.setPadding(dp(6), dp(6), dp(6), dp(6));
        searchCard.addView(homeUrlInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button goBtn = makePillButton("Search / Go", ACCENT, Color.WHITE);
        goBtn.setOnClickListener(v -> handleHomeGo());
        searchCard.addView(goBtn);
        col.addView(searchCard);

        col.addView(sectionHeader("Sites & SpeedDial"));
        String[][] sites = {
            {"YouTube", "https://m.youtube.com", "#FF0000"},
            {"Instagram", "https://www.instagram.com", "#E1306C"},
            {"Facebook", "https://m.facebook.com", "#1877F2"},
            {"TikTok", "https://www.tiktok.com", "#252936"},
            {"Vimeo", "https://vimeo.com", "#1AB7EA"},
            {"Archive.org", "https://archive.org/details/movies", "#4B5563"},
            {"SoundCloud", "https://m.soundcloud.com", "#FF5500"},
            {"Dailymotion", "https://www.dailymotion.com", "#0066DC"}
        };
        for (int i = 0; i < sites.length; i += 4) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams grlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            grlp.bottomMargin = dp(8);
            for (int j = 0; j < 4; j++) {
                final String name = sites[i + j][0];
                final String url = sites[i + j][1];
                final int color = Color.parseColor(sites[i + j][2]);
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setBackground(roundRect(CARD_BG, 14));
                tile.setPadding(dp(6), dp(10), dp(6), dp(10));
                TextView icon = new TextView(this);
                icon.setText(name.substring(0, 1));
                icon.setTextColor(Color.WHITE);
                icon.setTextSize(15);
                icon.setTypeface(null, Typeface.BOLD);
                icon.setGravity(Gravity.CENTER);
                icon.setBackground(roundRect(color, 18));
                tile.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));
                TextView nm = new TextView(this);
                nm.setText(name);
                nm.setTextColor(TEXT_PRI);
                nm.setTextSize(11);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nlp.topMargin = dp(5);
                tile.addView(nm, nlp);
                tile.setOnClickListener(v -> openInBrowser(url));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j < 3) tlp.rightMargin = dp(8);
                gridRow.addView(tile, tlp);
            }
            col.addView(gridRow, grlp);
        }

        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trlp.topMargin = dp(4);
        Button btnWa = makePillButton("💬 WhatsApp Status", 0xFF1B5E20, Color.WHITE);
        btnWa.setOnClickListener(v -> openWhatsAppStatusDialog());
        Button btnVault = makePillButton("🔒 Private Vault", 0xFF311B92, Color.WHITE);
        btnVault.setOnClickListener(v -> {
            if (!vaultUnlocked) promptVaultPin();
            else { showingVault = true; switchTab(3); }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wlp.rightMargin = dp(8);
        toolsRow.addView(btnWa, wlp);
        toolsRow.addView(btnVault, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(toolsRow, trlp);

        col.addView(sectionHeader("Explore & Free Streams"));
        LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] cats = {"All", "Video", "Music"};
        for (final String c : cats) {
            Button cb = makePillButton(c, c.equals(activeCat) ? ACCENT : SURFACE_BG, Color.WHITE);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            cb.setOnClickListener(v -> {
                activeCat = c;
                refreshCategoryChips();
                refreshFeaturedList();
            });
            catButtons.add(cb);
            chipsRow.addView(cb, clp);
        }
        col.addView(chipsRow);

        featuredContainer = new LinearLayout(this);
        featuredContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fclp.topMargin = dp(10);
        col.addView(featuredContainer, fclp);
        refreshFeaturedList();

        sv.addView(col);
        return sv;
    }

    private void handleHomeGo() {
        String q = homeUrlInput.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "Enter a URL or search term", Toast.LENGTH_SHORT).show();
            return;
        }
        if (isDirectMediaUrl(q)) {
            showQualitySheet("Media_" + (System.currentTimeMillis() % 10000), q);
        } else if (q.startsWith("http://") || q.startsWith("https://")) {
            openInBrowser(q);
        } else if (q.contains(".") && !q.contains(" ")) {
            openInBrowser("https://" + q);
        } else {
            openInBrowser("https://duckduckgo.com/?q=" + Uri.encode(q));
        }
    }

    private void refreshCategoryChips() {
        for (Button b : catButtons) {
            boolean sel = b.getText().toString().equals(activeCat);
            b.setBackground(roundRect(sel ? ACCENT : SURFACE_BG, 10));
        }
    }

    private void refreshFeaturedList() {
        if (featuredContainer == null) return;
        featuredContainer.removeAllViews();
        String[][] demos = {
            {"For Bigger Blazes (HD MP4)", "Video • Creative Commons Sample", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4", "Video"},
            {"For Bigger Escapes (HD MP4)", "Video • Creative Commons Sample", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4", "Video"},
            {"Big Buck Bunny (MP4)", "Video • Blender Open Movie", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4", "Video"},
            {"SoundHelix Song 1 (MP3)", "Music • Free 320kbps MP3", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3", "Music"},
            {"SoundHelix Song 2 (MP3)", "Music • Free Audio Track", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3", "Music"}
        };
        for (String[] d : demos) {
            if ("All".equals(activeCat) || activeCat.equals(d[3])) {
                featuredContainer.addView(buildDemoCard(d[0], d[1], d[2]));
            }
        }
    }

    private View buildDemoCard(final String title, final String sub, final String url) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(CARD_BG, 14));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        card.setLayoutParams(clp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView tv1 = new TextView(this);
        tv1.setText(title);
        tv1.setTextColor(TEXT_PRI);
        tv1.setTextSize(14);
        tv1.setTypeface(null, Typeface.BOLD);
        TextView tv2 = new TextView(this);
        tv2.setText(sub);
        tv2.setTextColor(TEXT_SEC);
        tv2.setTextSize(11);
        info.addView(tv1);
        info.addView(tv2);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button playBtn = makePillButton("▶", SURFACE_BG, GOLD);
        playBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, PlayerActivity.class);
            i.setData(Uri.parse(url));
            i.putExtra("title", title);
            startActivity(i);
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.rightMargin = dp(6);
        card.addView(playBtn, plp);

        Button dlBtn = makePillButton("⬇", ACCENT, Color.WHITE);
        dlBtn.setOnClickListener(v -> showQualitySheet(title, url));
        card.addView(dlBtn);

        return card;
    }

    private class SnifferBridge {
        @JavascriptInterface
        public void onMediaFound(String url) {
            inspectMediaUrl(url);
        }
    }

    private View buildBrowserTab() {
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout tb = new LinearLayout(this);
        tb.setOrientation(LinearLayout.HORIZONTAL);
        tb.setGravity(Gravity.CENTER_VERTICAL);
        tb.setBackgroundColor(CARD_BG);
        tb.setPadding(dp(8), dp(8), dp(8), dp(8));

        Button backBtn = makePillButton("◀", SURFACE_BG, TEXT_PRI);
        backBtn.setOnClickListener(v -> { if (webView.canGoBack()) webView.goBack(); });
        tb.addView(backBtn);

        browserUrlInput = new EditText(this);
        browserUrlInput.setText("https://archive.org/details/movies");
        browserUrlInput.setTextColor(TEXT_PRI);
        browserUrlInput.setTextSize(12);
        browserUrlInput.setSingleLine(true);
        browserUrlInput.setBackground(roundRect(SURFACE_BG, 8));
        browserUrlInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ulp.leftMargin = dp(6);
        ulp.rightMargin = dp(6);
        tb.addView(browserUrlInput, ulp);

        Button scanBtn = makePillButton("🔍", SURFACE_BG, GOLD);
        scanBtn.setOnClickListener(v -> injectVideoScanner());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.rightMargin = dp(6);
        tb.addView(scanBtn, slp);

        Button goBtn = makePillButton("Go", ACCENT, Color.WHITE);
        goBtn.setOnClickListener(v -> {
            String u = browserUrlInput.getText().toString().trim();
            if (!u.startsWith("http")) u = "https://" + u;
            openInBrowser(u);
        });
        tb.addView(goBtn);
        col.addView(tb);

        webProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        webProgress.setMax(100);
        webProgress.setVisibility(View.GONE);
        col.addView(webProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(true);
        webView.addJavascriptInterface(new SnifferBridge(), "SnapSniffer");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                webProgress.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
                webProgress.setProgress(newProgress);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                browserUrlInput.setText(url);
                injectVideoScanner();
            }

            @Override
            public void onLoadResource(WebView view, String url) {
                inspectMediaUrl(url);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= 21 && request != null && request.getUrl() != null) {
                    inspectMediaUrl(request.getUrl().toString());
                }
                return super.shouldInterceptRequest(view, request);
            }
        });
        col.addView(webView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        wrap.addView(col);

        fabSniffed = makePillButton("⬇ Download (0)", ACCENT, Color.WHITE);
        fabSniffed.setVisibility(View.GONE);
        fabSniffed.setOnClickListener(v -> showSniffedMediaDialog());
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        flp.setMargins(dp(16), dp(16), dp(16), dp(16));
        wrap.addView(fabSniffed, flp);

        return wrap;
    }

    private void injectVideoScanner() {
        if (webView == null) return;
        String js = "(function(){try{"
                + "document.querySelectorAll('video,audio,source').forEach(function(el){"
                + "var s=el.currentSrc||el.src||el.getAttribute('src');"
                + "if(s&&s.indexOf('http')===0){window.SnapSniffer.onMediaFound(s);}"
                + "});}catch(e){}})();";
        if (Build.VERSION.SDK_INT >= 19) webView.evaluateJavascript(js, null);
        else webView.loadUrl("javascript:" + js);
    }

    private void inspectMediaUrl(final String url) {
        if (isDirectMediaUrl(url)) {
            runOnUiThread(() -> {
                if (sniffedUrls.add(url)) {
                    fabSniffed.setText("⬇ Download (" + sniffedUrls.size() + ")");
                    fabSniffed.setVisibility(View.VISIBLE);
                }
            });
        }
    }

    private boolean isDirectMediaUrl(String url) {
        if (url == null) return false;
        String low = url.toLowerCase();
        return low.contains(".mp4") || low.contains(".mp3") || low.contains(".m4a")
                || low.contains(".webm") || low.contains(".m3u8") || low.contains("mime=video");
    }

    private void showSniffedMediaDialog() {
        final List<String> list = new ArrayList<>(sniffedUrls);
        if (list.isEmpty()) return;
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            String u = list.get(i);
            labels[i] = u.length() > 64 ? "..." + u.substring(u.length() - 60) : u;
        }
        new AlertDialog.Builder(this)
                .setTitle("Detected Media Streams (" + list.size() + ")")
                .setItems(labels, (d, idx) -> showQualitySheet("WebVideo_" + (idx + 1), list.get(idx)))
                .setNegativeButton("Clear", (d, w) -> {
                    sniffedUrls.clear();
                    fabSniffed.setVisibility(View.GONE);
                })
                .show();
    }

    private void openInBrowser(String url) {
        sniffedUrls.clear();
        fabSniffed.setVisibility(View.GONE);
        browserUrlInput.setText(url);
        webView.loadUrl(url);
        switchTab(1);
    }

    private void showQualitySheet(final String title, final String url) {
        final BottomSheetDialog sheetDlg = new BottomSheetDialog(this);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackgroundColor(CARD_BG);
        sheet.setPadding(dp(18), dp(18), dp(18), dp(24));

        TextView hd = new TextView(this);
        hd.setText("Download As");
        hd.setTextColor(TEXT_PRI);
        hd.setTextSize(17);
        hd.setTypeface(null, Typeface.BOLD);
        sheet.addView(hd);

        TextView sub = new TextView(this);
        sub.setText(title);
        sub.setTextColor(TEXT_SEC);
        sub.setTextSize(12);
        sub.setSingleLine(true);
        sub.setPadding(0, dp(2), 0, dp(12));
        sheet.addView(sub);

        addFormatGroup(sheet, "🎵 Music / Audio", new String[]{"MP3 128K", "MP3 320K", "M4A Audio"}, title, url, sheetDlg);
        addFormatGroup(sheet, "🎬 Video Quality", new String[]{"1080P HD MP4", "720P HD MP4", "480P SD MP4", "360P Fast MP4"}, title, url, sheetDlg);

        sheetDlg.setContentView(sheet);
        sheetDlg.show();
    }

    private void addFormatGroup(LinearLayout parent, String label, String[] opts, final String title, final String url, final BottomSheetDialog dlg) {
        TextView gl = new TextView(this);
        gl.setText(label);
        gl.setTextColor(GOLD);
        gl.setTextSize(12.5f);
        gl.setTypeface(null, Typeface.BOLD);
        gl.setPadding(0, dp(6), 0, dp(6));
        parent.addView(gl);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < opts.length; i++) {
            final String fmt = opts[i];
            Button b = makePillButton(fmt.replace(" MP4", "").replace(" Audio", ""), SURFACE_BG, TEXT_PRI);
            b.setTextSize(11);
            b.setOnClickListener(v -> {
                dlg.dismiss();
                DownloadStore.enqueue(this, title, url, fmt);
                Toast.makeText(this, "Downloading: " + title, Toast.LENGTH_SHORT).show();
                switchTab(2);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < opts.length - 1) lp.rightMargin = dp(6);
            row.addView(b, lp);
        }
        parent.addView(row);
    }

    private View buildDownloadsTab() {
        ScrollView sv = new ScrollView(this);
        downloadsListLayout = new LinearLayout(this);
        downloadsListLayout.setOrientation(LinearLayout.VERTICAL);
        downloadsListLayout.setPadding(dp(14), dp(14), dp(14), dp(24));
        sv.addView(downloadsListLayout);
        refreshDownloadsUi();
        return sv;
    }

    private void refreshDownloadsUi() {
        if (downloadsListLayout == null) return;
        downloadsListLayout.removeAllViews();
        downloadsListLayout.addView(sectionHeader("Downloads Queue & History"));
        List<DownloadStore.Item> items = DownloadStore.getItems(this);
        if (items.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No downloads yet. Paste a link or tap ⬇ on any stream!");
            empty.setTextColor(TEXT_SEC);
            empty.setPadding(dp(4), dp(16), dp(4), dp(16));
            downloadsListLayout.addView(empty);
            return;
        }
        for (final DownloadStore.Item it : items) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(roundRect(CARD_BG, 14));
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(10);
            card.setLayoutParams(clp);

            TextView t = new TextView(this);
            t.setText(it.title + "  [" + it.format + "]");
            t.setTextColor(TEXT_PRI);
            t.setTextSize(14);
            t.setTypeface(null, Typeface.BOLD);
            card.addView(t);

            String sizeInfo = DownloadStore.formatSize(it.downloadedBytes)
                    + (it.totalBytes > 0 ? " / " + DownloadStore.formatSize(it.totalBytes) : "");
            TextView st = new TextView(this);
            String errSuffix = (it.errorMsg != null && !it.errorMsg.isEmpty()) ? (" (" + it.errorMsg + ")") : "";
            st.setText(it.status + " • " + sizeInfo + errSuffix);
            st.setTextColor("COMPLETED".equals(it.status) ? 0xFF22C55E : ("FAILED".equals(it.status) ? 0xFFEF4444 : GOLD));
            st.setTextSize(12);
            card.addView(st);

            if ("DOWNLOADING".equals(it.status) || "QUEUED".equals(it.status)) {
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                pb.setIndeterminate(it.totalBytes <= 0);
                if (it.totalBytes > 0) pb.setProgress((int) ((it.downloadedBytes * 100) / it.totalBytes));
                card.addView(pb);
            }

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(8);
            if ("DOWNLOADING".equals(it.status) || "QUEUED".equals(it.status)) {
                Button cBtn = makePillButton("Cancel", SURFACE_BG, 0xFFEF4444);
                cBtn.setOnClickListener(v -> DownloadStore.cancel(this, it.id));
                actions.addView(cBtn);
            } else if ("COMPLETED".equals(it.status)) {
                Button pBtn = makePillButton("▶ Play", ACCENT, Color.WHITE);
                pBtn.setOnClickListener(v -> playLocalFile(it.title, it.localPath));
                actions.addView(pBtn);
            }
            Button dBtn = makePillButton("Delete", SURFACE_BG, TEXT_SEC);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(8);
            dBtn.setOnClickListener(v -> DownloadStore.deleteItem(this, it.id));
            actions.addView(dBtn, dlp);

            card.addView(actions, alp);
            downloadsListLayout.addView(card);
        }
    }

    private View buildFilesTab() {
        ScrollView sv = new ScrollView(this);
        filesListLayout = new LinearLayout(this);
        filesListLayout.setOrientation(LinearLayout.VERTICAL);
        filesListLayout.setPadding(dp(14), dp(14), dp(14), dp(24));
        sv.addView(filesListLayout);
        refreshFilesUi();
        return sv;
    }

    private void refreshFilesUi() {
        if (filesListLayout == null) return;
        filesListLayout.removeAllViews();

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnPub = makePillButton("📁 My Files", !showingVault ? ACCENT : SURFACE_BG, Color.WHITE);
        btnPub.setOnClickListener(v -> { showingVault = false; refreshFilesUi(); });
        Button btnVlt = makePillButton("🔒 Private Vault", showingVault ? ACCENT : SURFACE_BG, Color.WHITE);
        btnVlt.setOnClickListener(v -> {
            if (!vaultUnlocked) promptVaultPin();
            else { showingVault = true; refreshFilesUi(); }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.rightMargin = dp(8);
        modeRow.addView(btnPub, mlp);
        modeRow.addView(btnVlt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filesListLayout.addView(modeRow);

        filesListLayout.addView(sectionHeader(showingVault ? "Locked Private Vault" : "Downloaded Media Files"));
        List<DownloadStore.Item> items = DownloadStore.getItems(this);
        int count = 0;
        for (final DownloadStore.Item it : items) {
            if (!"COMPLETED".equals(it.status)) continue;
            if (it.vaulted != showingVault) continue;
            count++;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(roundRect(CARD_BG, 14));
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(8);
            card.setLayoutParams(clp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView tv1 = new TextView(this);
            tv1.setText(it.title);
            tv1.setTextColor(TEXT_PRI);
            tv1.setTextSize(14);
            tv1.setTypeface(null, Typeface.BOLD);
            TextView tv2 = new TextView(this);
            tv2.setText(it.format + " • " + DownloadStore.formatSize(it.downloadedBytes));
            tv2.setTextColor(TEXT_SEC);
            tv2.setTextSize(11);
            info.addView(tv1);
            info.addView(tv2);
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button pBtn = makePillButton("▶", ACCENT, Color.WHITE);
            pBtn.setOnClickListener(v -> playLocalFile(it.title, it.localPath));
            card.addView(pBtn);

            Button lockBtn = makePillButton(showingVault ? "🔓" : "🔒", SURFACE_BG, GOLD);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.leftMargin = dp(6);
            lockBtn.setOnClickListener(v -> DownloadStore.toggleVault(this, it.id));
            card.addView(lockBtn, llp);

            filesListLayout.addView(card);
        }
        if (count == 0) {
            TextView empty = new TextView(this);
            empty.setText(showingVault ? "Vault is empty. Lock files with 🔒 from My Files." : "No completed files yet.");
            empty.setTextColor(TEXT_SEC);
            empty.setPadding(dp(4), dp(16), dp(4), dp(16));
            filesListLayout.addView(empty);
        }
    }

    private void promptVaultPin() {
        final SharedPreferences sp = getSharedPreferences("snapflow_vault", MODE_PRIVATE);
        final String savedPin = sp.getString("pin", "1234");
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Default PIN: 1234");
        new AlertDialog.Builder(this)
                .setTitle("Unlock Private Vault")
                .setView(input)
                .setPositiveButton("Unlock", (d, w) -> {
                    if (savedPin.equals(input.getText().toString().trim())) {
                        vaultUnlocked = true;
                        showingVault = true;
                        refreshFilesUi();
                    } else {
                        Toast.makeText(this, "Wrong Vault PIN", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openWhatsAppStatusDialog() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 33 &&
                checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 101);
            return;
        }
        File[] candidates = {
            new File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            new File(Environment.getExternalStorageDirectory(), "WhatsApp/Media/.Statuses")
        };
        List<File> found = new ArrayList<>();
        for (File dir : candidates) {
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        String n = f.getName().toLowerCase();
                        if (n.endsWith(".mp4") || n.endsWith(".jpg") || n.endsWith(".png")) found.add(f);
                    }
                }
            }
        }
        if (found.isEmpty()) {
            Toast.makeText(this, "No WhatsApp statuses found", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[found.size()];
        for (int i = 0; i < found.size(); i++) names[i] = found.get(i).getName();
        new AlertDialog.Builder(this)
                .setTitle("Tap to Save Status (" + found.size() + ")")
                .setItems(names, (d, idx) -> saveStatusFile(found.get(idx)))
                .show();
    }

    private void saveStatusFile(File src) {
        File dst = new File(DownloadStore.getOutputDir(this), "WA_" + src.getName());
        try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            Toast.makeText(this, "Saved to " + dst.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Failed to save: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void playLocalFile(String title, String path) {
        if (path == null || !new File(path).exists()) {
            Toast.makeText(this, "File not found on disk", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("title", title);
        i.putExtra("path", path);
        startActivity(i);
    }

    private void pasteFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip()) {
            ClipData cd = cm.getPrimaryClip();
            if (cd != null && cd.getItemCount() > 0) {
                CharSequence txt = cd.getItemAt(0).getText();
                if (txt != null) {
                    homeUrlInput.setText(txt.toString());
                    switchTab(0);
                    Toast.makeText(this, "Pasted from clipboard", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        }
        Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
    }

    private LinearLayout buildBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(0xFF141722);
        nav.setPadding(dp(4), dp(6), dp(4), dp(6));

        String[] labels = {"🏠 Home", "🌐 Browser", "⬇ Downloads", "📁 My Files"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setTextSize(11);
            b.setBackgroundColor(Color.TRANSPARENT);
            b.setOnClickListener(v -> {
                if (idx == 3) showingVault = false;
                switchTab(idx);
            });
            navBtns[i] = b;
            nav.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    private void switchTab(int idx) {
        currentTab = idx;
        tabHome.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        tabBrowser.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        tabDownloads.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        tabFiles.setVisibility(idx == 3 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            navBtns[i].setTextColor(i == idx ? GOLD : TEXT_SEC);
            navBtns[i].setTypeface(null, i == idx ? Typeface.BOLD : Typeface.NORMAL);
        }
        if (idx == 2) refreshDownloadsUi();
        if (idx == 3) refreshFilesUi();
    }

    @Override
    public void onUpdated() {
        if (currentTab == 2) refreshDownloadsUi();
        if (currentTab == 3) refreshFilesUi();
    }

    private TextView sectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_PRI);
        tv.setTextSize(14.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(14), 0, dp(8));
        return tv;
    }

    private Button makePillButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(12);
        b.setBackground(roundRect(bg, 10));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private GradientDrawable roundRect(int color, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
