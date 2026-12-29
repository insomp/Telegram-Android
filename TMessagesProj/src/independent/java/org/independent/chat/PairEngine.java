package org.independent.chat;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.view.View;
import android.webkit.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Isolated local runtime for the existing cryptographic protocol. No user interface. */
final class PairEngine {
    interface Reply { void receive(JSONObject value, String error); }
    private static final String ORIGIN = "https://appassets.androidplatform.net/";
    private static final String HOME = ORIGIN + "index.html";
    private final Activity activity;
    private final String deployment;
    private final PrivateStore store;
    private final ThreadPoolExecutor io = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48));
    private final ThreadPoolExecutor network = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(24));
    private final Map<String, Reply> callbacks = new HashMap<>();
    private final Runnable ready;
    private final Runnable expired;
    private final Runnable failed;
    private WebView browser;
    private int sequence;
    private boolean running;

    @SuppressLint("SetJavaScriptEnabled")
    PairEngine(Activity activity, Runnable ready, Runnable expired, Runnable failed) throws Exception {
        this.activity = activity;
        this.ready = ready;
        this.expired = expired;
        this.failed = failed;
        deployment = readDeployment();
        store = new PrivateStore(activity);
        browser = new WebView(activity);
        WebView.setWebContentsDebuggingEnabled(false);
        CookieManager.getInstance().setAcceptCookie(false);
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setGeolocationEnabled(false);
        browser.setWebViewClient(new Assets());

        browser.addJavascriptInterface(new AndroidBridge(), "Android");
        browser.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        browser.setFocusable(false);
        browser.setVisibility(View.INVISIBLE);
        activity.addContentView(browser, new android.view.ViewGroup.LayoutParams(1,1));
        browser.loadUrl(HOME);
    }

    void close() {
        running = false;
        callbacks.clear();
        io.shutdownNow();
        network.shutdownNow();
        if (browser != null) {
            browser.removeJavascriptInterface("Android");
            if (browser.getParent() instanceof android.view.ViewGroup owner) owner.removeView(browser);
            browser.destroy();
            browser = null;
        }
    }

    void call(String op, JSONObject args, Reply result) {
        if (!running || callbacks.size() >= 16) {
            result.receive(null, "Please wait and try again.");
            return;
        }
        String id = "ui" + (++sequence);
        callbacks.put(id, result);
        evaluate("window.pairCall(" + JSONObject.quote(id) + "," + JSONObject.quote(op)
                + ",JSON.parse(" + JSONObject.quote(args.toString()) + "))");
    }

    private void evaluate(String source) {
        activity.runOnUiThread(() -> {
            if (browser != null && HOME.equals(browser.getUrl())) browser.evaluateJavascript(source, null);
        });
    }

    private void nativeReply(String id, boolean ok, Object value) {
        String data = value == null ? "null" : value instanceof String
                ? JSONObject.quote((String) value) : value.toString();
        evaluate("window.nativeReply(" + JSONObject.quote(id) + "," + ok
                + ",JSON.parse(" + JSONObject.quote(data) + "))");
    }

    private final class AndroidBridge {
        @JavascriptInterface public void postMessage(String message) {
            if (message == null || message.length() > 24 * 1024 * 1024) return;
            try {
                JSONObject item = new JSONObject(message);
                String id = item.getString("id");
                if (id.isEmpty() || id.length() > 128) return;
                String action = item.getString("action");
                if ("ready".equals(action)) {
                    activity.runOnUiThread(() -> {
                        if (browser == null || running) return;
                        running = true;
                        ready.run();
                    });
                } else if ("result".equals(action)) {
                    activity.runOnUiThread(() -> {
                        Reply reply = callbacks.remove(id);
                        if (reply == null) return;
                        if (item.optBoolean("sessionExpired")) {
                            expired.run();
                        }
                        JSONObject value = item.optJSONObject("value");
                        if (item.optBoolean("ok") && value != null) reply.receive(value, null);
                        else reply.receive(null, item.optString("error", "Could not complete this action."));
                    });
                } else {
                    try {
                        ("request".equals(action) ? network : io).execute(() -> {
                            try {
                                Object value = switch (action) {
                                    case "request" -> ChatTransport.exchange(item, deployment);
                                    case "load" -> deployment != null && "pair.connection".equals(item.getString("key"))
                                            ? deployment : store.load(item.getString("key"));
                                    case "save" -> (deployment != null && "pair.connection".equals(item.getString("key")))
                                            || store.save(item.getString("key"), item.getString("value"));
                                    default -> throw new IllegalArgumentException();
                                };
                                nativeReply(id, true, value);
                            } catch (Exception error) {
                                nativeReply(id, false, null);
                            }
                        });
                    } catch (RejectedExecutionException busy) { nativeReply(id, false, null); }
                }
            } catch (org.json.JSONException invalid) { /* No trustworthy callback ID. */ }
        }
    }
    private String readDeployment() throws Exception {
        String[] files = activity.getAssets().list("");
        if (files == null) throw new IOException();
        if (!java.util.Arrays.asList(files).contains("deployment.json")) return null;
        try (InputStream in = activity.getAssets().open("deployment.json")) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            for (int n; (n = in.read(block)) != -1; ) {
                if (data.size() + n > 32768) throw new IOException();
                data.write(block, 0, n);
            }
            JSONObject target = new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
            if (target.length() != 3 || target.getString("host").isEmpty()
                    || target.getInt("port") < 1 || target.getInt("port") > 65535
                    || target.getString("certificate").isEmpty()) throw new IOException();
            return target.toString();
        }
    }


    private final class Assets extends WebViewClient {
        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            close();
            failed.run();
            return true;
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view,
                                                                    WebResourceRequest request) {
            String url = request.getUrl().toString();
            if (url.startsWith(ORIGIN) && request.getMethod().equals("GET")) {
                String file = url.substring(ORIGIN.length());
                String mime = switch (file) {
                    case "index.html" -> "text/html";
                    case "engine.js", "sodium.js", "keys.js", "direct.js" -> "text/javascript";
                    default -> null;
                };
                if (mime != null && (file.equals("index.html") == request.isForMainFrame())) {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Cache-Control", "no-store");
                    headers.put("X-Content-Type-Options", "nosniff");
                    headers.put("Content-Security-Policy", "default-src 'none'; "
                            + "script-src 'self' 'wasm-unsafe-eval'; style-src 'none'; "
                            + "img-src 'none'; connect-src 'none'; form-action 'none'; "
                            + "base-uri 'none'; frame-src 'none'; frame-ancestors 'none'");
                    try {
                        return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers,
                                activity.getAssets().open(file));
                    } catch (IOException ignored) { }
                }
            }
            return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                    new HashMap<>(), new ByteArrayInputStream(new byte[0]));
        }
    }


}
