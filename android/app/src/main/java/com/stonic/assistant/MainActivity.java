package com.stonic.assistant;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private TextView log;
    private EditText command;
    private static final String API = "https://stonic-ai-server1.tanhag123321.workers.dev";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(22, 32, 22, 20);
        page.setBackgroundColor(0xFF080A12);
        TextView title = new TextView(this);
        title.setText("STONIC"); title.setTextSize(27); title.setTextColor(0xFF62E7F4);
        title.setGravity(Gravity.CENTER);
        page.addView(title, new LinearLayout.LayoutParams(-1, 64));
        TextView intro = new TextView(this);
        intro.setText("Your Android AI assistant"); intro.setTextColor(0xFFE8EEFF);
        intro.setTextSize(16); intro.setGravity(Gravity.CENTER);
        page.addView(intro, new LinearLayout.LayoutParams(-1, 42));
        Button permission = new Button(this);
        permission.setText("Enable phone control");
        page.addView(permission);
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        ScrollView scroll = new ScrollView(this);
        log = new TextView(this); log.setTextColor(0xFFE8EEFF); log.setTextSize(15);
        log.setPadding(12, 18, 12, 18);
        log.setText("Stonic is ready. Try: Open WhatsApp, Write WhatsApp: Hello, Search Chrome for jobs, Open a file, or Click Settings.\\n");
        scroll.addView(log);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.setMargins(0, 14, 0, 14); page.addView(scroll, scrollParams);
        command = new EditText(this); command.setSingleLine(true);
        command.setHint("Tell Stonic what to do..."); command.setTextColor(0xFFFFFFFF);
        command.setHintTextColor(0xFF9BA6C0); page.addView(command);
        Button run = new Button(this); run.setText("Run command"); page.addView(run);
        run.setOnClickListener(v -> handleCommand(command.getText().toString().trim()));
        setContentView(page);
    }

    private void say(String text) { runOnUiThread(() -> log.append("\\n" + text + "\\n")); }

    private void handleCommand(String raw) {
        if (raw.isEmpty()) return;
        say("You: " + raw);
        String s = raw.toLowerCase();
        String draft = null;
        if (s.startsWith("write whatsapp:")) draft = raw.substring("write whatsapp:".length()).trim();
        else if (s.startsWith("open whatsapp and write ")) draft = raw.substring("open whatsapp and write ".length()).trim();
        if (draft != null) {
            if (draft.isEmpty()) { say("Please add the message after 'Write WhatsApp:'."); return; }
            getSharedPreferences("stonic_drafts", MODE_PRIVATE).edit()
                .putString("pending_whatsapp_draft", draft).apply();
            if (!openApp("whatsapp")) say("Could not open WhatsApp.");
            say("Draft saved. In WhatsApp, open the chat and tap the message box. Stonic will type it there. You must press Send yourself.");
            return;
        }
        if (s.startsWith("open ")) {
            String target = raw.substring(5).trim();
            if (target.equalsIgnoreCase("file") || target.equalsIgnoreCase("a file") || target.equalsIgnoreCase("files")) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i, 20);
                say("Choose the file you want to open."); return;
            }
            if (openApp(target)) return;
            if (target.startsWith("http")) { openUrl(target); return; }
            say("I couldn't find that app. I'll search for it on the web.");
            openUrl("https://www.google.com/search?q=" + enc(target)); return;
        }
        if (s.startsWith("search chrome for ")) { openUrl("https://www.google.com/search?q=" + enc(raw.substring(18).trim())); return; }
        if (s.startsWith("search for ")) { openUrl("https://www.google.com/search?q=" + enc(raw.substring(11).trim())); return; }
        if (s.startsWith("find me a job") || s.startsWith("search jobs") || s.startsWith("find jobs")) {
            String q = raw.replaceFirst("(?i)find me a job|search jobs|find jobs", "").trim();
            if (q.isEmpty()) q = "jobs near me";
            openUrl("https://www.google.com/search?q=" + enc(q + " jobs")); return;
        }
        if (s.startsWith("type ")) {
            boolean ok = StonicAccessibilityService.typeIntoFocusedField(raw.substring(5));
            say(ok ? "Typed the text. I did not send it." : "No active text field found. Use 'Write WhatsApp: your message' to prepare a WhatsApp draft.");
            return;
        }
        if (s.startsWith("click ")) {
            String label = raw.substring(6).trim();
            boolean ok = StonicAccessibilityService.clickVisibleText(label);
            say(ok ? "Clicked: " + label : "I couldn't find that text. Enable Stonic phone control and keep the target app open."); return;
        }
        if (s.startsWith("write ") || s.startsWith("draft ") || s.startsWith("reply ")) { askAI(raw, true); return; }
        askAI(raw, false);
    }

    private boolean openApp(String name) {
        String n = name.toLowerCase(); String pkg = null;
        if (n.contains("whatsapp")) pkg = "com.whatsapp";
        else if (n.contains("chrome")) pkg = "com.android.chrome";
        else if (n.contains("youtube")) pkg = "com.google.android.youtube";
        else if (n.contains("gmail")) pkg = "com.google.android.gm";
        else if (n.contains("maps")) pkg = "com.google.android.apps.maps";
        else if (n.contains("settings")) { startActivity(new Intent(Settings.ACTION_SETTINGS)); say("Opening Settings."); return true; }
        if (pkg == null) return false;
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) { say(name + " is not installed."); return true; }
        startActivity(launch); say("Opening " + name + "."); return true;
    }
    private void openUrl(String url) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { say("Couldn't open the link."); } }
    private String enc(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (Exception e) { return value; } }

    private void askAI(String message, boolean draft) {
        say("Stonic is thinking...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(API).openConnection(); c.setRequestMethod("POST");
                c.setConnectTimeout(20000); c.setReadTimeout(30000); c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                JSONObject body = new JSONObject(); body.put("message", message);
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                BufferedReader reader = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder result = new StringBuilder(); String line;
                while ((line = reader.readLine()) != null) result.append(line);
                JSONObject data = new JSONObject(result.toString());
                say((draft ? "Draft: " : "Stonic: ") + data.optString("reply", "No reply received."));
            } catch (Exception e) { say("AI connection error. Check your internet and try again."); }
            finally { if (c != null) c.disconnect(); }
        }).start();
    }
}
