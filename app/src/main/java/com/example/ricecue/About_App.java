package com.example.ricecue;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class About_App extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_about_app);

        View mainView = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            // Apply system bars padding (status bar, navigation bar)
            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    Math.max(systemBars.bottom, ime.bottom)
            );

            return WindowInsetsCompat.CONSUMED;
        });

        // Initialize back button
        LinearLayout backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // Find the description TextViews that need justified alignment
        TextView tvDescription1 = findViewById(R.id.tvDescription1);
        TextView tvDescription2 = findViewById(R.id.tvDescription2);

        // Convert TextViews to justified WebViews
        TextView[] paragraphs = new TextView[] {
                tvDescription1,
                tvDescription2
        };

        for (TextView tv : paragraphs) {
            if (tv == null) continue;
            ViewGroup parent = (ViewGroup) tv.getParent();
            if (parent == null) continue;
            int index = parent.indexOfChild(tv);
            ViewGroup.LayoutParams lp = tv.getLayoutParams();
            WebView wv = createJustifiedWebView(tv.getText().toString());
            wv.setLayoutParams(lp);
            parent.removeViewAt(index);
            parent.addView(wv, index);
        }
    }

    private WebView createJustifiedWebView(String text) {
        WebView webView = new WebView(this);
        webView.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setDefaultTextEncodingName("utf-8");
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(false);

        // Match TextView styling from XML (Poppins font, #136232 color, 14sp size)
        String html = "<html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" />" +
                "<style>" +
                "body{margin:0;padding:0;font-family:'Poppins', Arial, sans-serif;color:#136232;line-height:1.5;font-size:14px;text-align:justify;}" +
                "</style></head><body>" +
                text.replace("\n", "<br/>") +
                "</body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        webView.setLayoutParams(lp);
        return webView;
    }
}