
package com.winningproductfinder;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.FirebaseApp;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Candidate;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.type.GoogleSearch;
import com.google.firebase.ai.type.GroundingChunk;
import com.google.firebase.ai.type.GroundingMetadata;
import com.google.firebase.ai.type.SearchEntryPoint;
import com.google.firebase.ai.type.Tool;
import com.google.firebase.ai.type.WebGroundingChunk;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;

public class MainActivity extends Activity {

    private static final String TAG = "AI_COMMERCE";

    private WebView webView;
    private GenerativeModelFutures model;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FirebaseApp.initializeApp(this);

        FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                );

        GenerativeModel generativeModel =
                FirebaseAI.getInstance(
                        GenerativeBackend.googleAI()
                ).generativeModel(
                        "gemini-4-hydrogen",
                        null,
                        null,
                        Arrays.asList(
                                Tool.googleSearch(new GoogleSearch())
                        )
                );

        model = GenerativeModelFutures.from(generativeModel);

        webView = new WebView(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        webView.setWebViewClient(new WebViewClient());

        webView.addJavascriptInterface(
                new AIInterface(),
                "AndroidAI"
        );

        webView.loadUrl(
                "file:///android_asset/index.html"
        );

        setContentView(webView);
    }

    public class AIInterface {

        @JavascriptInterface
        public void ask(String question, String requestId) {

            if (question == null || question.trim().isEmpty()) {
                sendResult(
                        requestId,
                        "كتب السؤال ديالك من فضلك.",
                        true,
                        "{}"
                );
                return;
            }

            String promptText =
                    "You are AI COMMERCE, an Arabic and Moroccan Darija " +
                    "e-commerce research assistant. " +
                    "Answer clearly and practically. " +
                    "You have access to Google Search. " +
                    "For questions about current or trending products, " +
                    "recent market demand, competitor activity, current " +
                    "prices, availability, or time-sensitive facts, " +
                    "use Google Search when relevant. " +
                    "Prefer Morocco-relevant sources when possible. " +
                    "Use MAD for prices. " +
                    "Distinguish sourced facts from estimates. " +
                    "Never invent prices, stock levels, sales volumes, " +
                    "or search results. " +
                    "If reliable current information is unavailable, " +
                    "say so honestly. " +
                    "For general educational questions, answer normally.\n\n" +
                    "User question: " + question;

            Content prompt = new Content.Builder()
                    .addText(promptText)
                    .build();

            ListenableFuture<GenerateContentResponse> future =
                    model.generateContent(prompt);

            Executor mainExecutor =
                    command -> mainHandler.post(command);

            Futures.addCallback(
                    future,
                    new FutureCallback<GenerateContentResponse>() {

                        @Override
                        public void onSuccess(
                                GenerateContentResponse result
                        ) {

                            String answer = result.getText();

                            JSONObject grounding =
                                    buildGroundingPayload(result);

                            sendResult(
                                    requestId,
                                    answer == null
                                            ? "ما وصلني حتى جواب."
                                            : answer,
                                    false,
                                    grounding.toString()
                            );
                        }

                        @Override
                        public void onFailure(Throwable error) {

                            Log.e(
                                    TAG,
                                    "Gemini connection error",
                                    error
                            );

                            String errorMessage = error.getMessage();

                            if (errorMessage == null ||
                                    errorMessage.isEmpty()) {
                                errorMessage =
                                        error.getClass().getSimpleName();
                            }

                            sendResult(
                                    requestId,
                                    "تفاصيل الخطأ: " + errorMessage,
                                    true,
                                    "{}"
                            );
                        }
                    },
                    mainExecutor
            );
        }

        @JavascriptInterface
        public void openSource(String url) {

            if (url == null) return;

            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();

            if (!"https".equalsIgnoreCase(scheme)
                    && !"http".equalsIgnoreCase(scheme)) {
                return;
            }

            mainHandler.post(() -> {
                try {
                    startActivity(
                            new Intent(Intent.ACTION_VIEW, uri)
                    );
                } catch (Exception error) {
                    Log.w(TAG, "Could not open source", error);
                }
            });
        }
    }

    private JSONObject buildGroundingPayload(
            GenerateContentResponse result
    ) {

        JSONObject payload = new JSONObject();
        JSONArray sources = new JSONArray();
        JSONArray searchQueries = new JSONArray();

        try {

            List<Candidate> candidates = result.getCandidates();

            if (candidates != null && !candidates.isEmpty()) {

                GroundingMetadata metadata =
                        candidates.get(0).getGroundingMetadata();

                if (metadata != null) {

                    SearchEntryPoint entryPoint =
                            metadata.getSearchEntryPoint();

                    if (entryPoint != null) {

                        String renderedContent =
                                entryPoint.getRenderedContent();

                        if (renderedContent != null
                                && !renderedContent.isEmpty()) {

                            payload.put(
                                    "renderedContent",
                                    renderedContent
                            );
                        }
                    }

                    List<GroundingChunk> chunks =
                            metadata.getGroundingChunks();

                    if (chunks != null) {

                        for (GroundingChunk chunk : chunks) {

                            if (chunk == null) continue;

                            WebGroundingChunk web = chunk.getWeb();

                            if (web == null) continue;

                            String uri = web.getUri();

                            if (uri == null || uri.trim().isEmpty()) {
                                continue;
                            }

                            JSONObject source = new JSONObject();

                            String title = web.getTitle();

                            source.put(
                                    "title",
                                    (title == null || title.isEmpty())
                                            ? uri
                                            : title
                            );

                            source.put("uri", uri);

                            sources.put(source);
                        }
                    }

                    List<String> queries =
                            metadata.getWebSearchQueries();

                    if (queries != null) {

                        for (String query : queries) {

                            if (query != null
                                    && !query.trim().isEmpty()) {

                                searchQueries.put(query);
                            }
                        }
                    }
                }
            }

            payload.put("sources", sources);
            payload.put("webSearchQueries", searchQueries);

        } catch (JSONException error) {

            Log.w(
                    TAG,
                    "Could not build grounding JSON",
                    error
            );

        } catch (Exception error) {

            Log.w(
                    TAG,
                    "Could not read grounding metadata",
                    error
            );
        }

        return payload;
    }

    private void sendResult(
            String requestId,
            String answer,
            boolean isError,
            String groundingJson
    ) {

        String safeGrounding =
                groundingJson == null ? "{}" : groundingJson;

        String javascript =
                "window.onAIResponse && window.onAIResponse(" +
                JSONObject.quote(requestId) + "," +
                JSONObject.quote(answer) + "," +
                isError + "," +
                JSONObject.quote(safeGrounding) +
                ");";

        runOnUiThread(() -> {

            if (webView != null) {
                webView.evaluateJavascript(javascript, null);
            }
        });
    }
}
