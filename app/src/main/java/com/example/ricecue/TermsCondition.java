package com.example.ricecue;

import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.widget.TextView;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

public class TermsCondition extends AppCompatActivity {

    private CheckBox cbAgree;
    private LinearLayout btnContinue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_terms_condition);

        // Initialize views
        cbAgree = findViewById(R.id.cbAgree);
        btnContinue = findViewById(R.id.btnContinue);

        // Identify paragraph TextViews to convert to justified WebViews
        TextView tvAcceptanceContent = findViewById(R.id.tvAcceptanceContent);
        TextView tvDescriptionContent = findViewById(R.id.tvDescriptionContent);
        TextView tvObligationsContent = findViewById(R.id.tvObligationsContent);
        TextView tvDataCollectionContent = findViewById(R.id.tvDataCollectionContent);
        TextView tvStorageContent = findViewById(R.id.tvStorageContent);
        TextView tvUserRightsContent = findViewById(R.id.tvUserRightsContent);
        TextView tvIntellectualContent = findViewById(R.id.tvIntellectualContent);
        TextView tvLiabilityContent = findViewById(R.id.tvLiabilityContent);
        TextView tvContactIntro = findViewById(R.id.tvContactIntro);

        TextView[] paragraphs = new TextView[] {
                tvAcceptanceContent,
                tvDescriptionContent,
                tvObligationsContent,
                tvDataCollectionContent,
                tvStorageContent,
                tvUserRightsContent,
                tvIntellectualContent,
                tvLiabilityContent,
                tvContactIntro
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


        btnContinue.setOnClickListener(v -> {
            if (cbAgree.isChecked()) {
                Toast.makeText(TermsCondition.this, "Terms accepted", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(TermsCondition.this, "Please agree to the Terms and Conditions", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private WebView createJustifiedWebView(String text) {
        WebView webView = new WebView(this);
        webView.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setDefaultTextEncodingName("utf-8");
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(false);

        // Match TextView look-and-feel (font, color, size)
        String html = "<html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" />" +
                "<style>" +
                "body{margin:0;padding:0;font-family:'Poppins', Arial, sans-serif;color:#333333;line-height:1.4;font-size:14px;text-align:justify;}" +
                "</style></head><body>" +
                text.replace("\n", "<br/>") +
                "</body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);

        // Layout params to match the original TextView
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        webView.setLayoutParams(lp);
        return webView;
    }

    // removed HTML page builder to preserve existing layout structure

}
