
package com.winningproductfinder;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.firebase.FirebaseApp;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONObject;

import java.util.concurrent.Executor;

public class MainActivity extends Activity {

    private WebView webView;
    private GenerativeModelFutures model;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FirebaseApp.initializeApp(this);

        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
        );

        GenerativeModel ai = FirebaseAI.getInstance(
                GenerativeBackend.googleAI()
        ).generativeModel("gemini-4-hydrogen");

        model = GenerativeModelFutures.from(ai);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AIInterface(), "AndroidAI");
        webView.loadUrl("file:///android_asset/index.html");

        setContentView(webView);
    }

    public class AIInterface {

        @JavascriptInterface
        public void ask(String question, String requestId) {
            Content prompt = new Content.Builder()
                    .addText(
                        "You are AI COMMERCE, an Arabic and Moroccan Darija " +
                        "e-commerce assistant. Answer helpfully and clearly. " +
                        "Never invent live product prices or search results. " +
                        "If live data is unavailable, say so honestly.\n\n" +
                        "User question: " + question
                    )
                    .build();

            ListenableFuture<GenerateContentResponse> future =
                    model.generateContent(prompt);

            Executor mainExecutor = command -> handler.post(command);

            Futures.addCallback(future, new FutureCallback<GenerateContentResponse>() {
                @Override
                public void onSuccess(GenerateContentResponse result) {
                    String answer = result.getText();
                    sendResult(requestId, answer == null ?
                            "ما وصلني حتى جواب." : answer, false);
                }

                @Override
                public void onFailure(Throwable error) {
                    Log.e("AI_COMMERCE", "Gemini error", error);
                    sendResult(requestId,
                            "وقع مشكل فالاتصال بالذكاء الاصطناعي. حاول مرة أخرى.",
                            true);
                }
            }, mainExecutor);
        }
    }

    private void sendResult(String requestId, String answer, boolean error) {
        String script = "window.onAIResponse && window.onAIResponse(" +
                JSONObject.quote(requestId) + "," +
                JSONObject.quote(answer) + "," + error + ");";

        runOnUiThread(() -> webView.evaluateJavascript(script, null));
    }
}
