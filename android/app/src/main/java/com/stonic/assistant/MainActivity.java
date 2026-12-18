package com.stonic.assistant;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract;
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
import android.speech.tts.TextToSpeech;
import android.speech.RecognizerIntent;
import java.util.Locale;
import java.util.ArrayList;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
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
    private String pendingContactName;
    private String pendingContactMessage;
    private static final int REQUEST_CONTACTS = 41;
    private static final int REQUEST_VOICE = 42;
    private TextToSpeech speech;
    private String persona = "female";
    private int agentSteps = 0;
    private String activeAgentTask = "";
    private JSONObject pendingApprovalAction = null;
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
        TextView orb = new TextView(this);
        orb.setText("✦"); orb.setTextSize(64); orb.setTextColor(0xFF62E7F4);
        orb.setGravity(Gravity.CENTER); page.addView(orb, new LinearLayout.LayoutParams(-1, 112));
        ObjectAnimator pulse = ObjectAnimator.ofFloat(orb, "alpha", 0.55f, 1f);
        pulse.setDuration(1200); pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE); pulse.start();
        Button personaButton = new Button(this);
        personaButton.setText("Voice: Female  •  Tap to change");
        page.addView(personaButton);
        personaButton.setOnClickListener(v -> {
            persona = persona.equals("female") ? "male" : "female";
            personaButton.setText("Voice: " + (persona.equals("female") ? "Female" : "Male") + "  •  Tap to change");
            if (speech != null) selectSpeechVoice();
        });
        Button permission = new Button(this);
        permission.setText("Enable phone control");
        page.addView(permission);
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        ScrollView scroll = new ScrollView(this);
        log = new TextView(this); log.setTextColor(0xFFE8EEFF); log.setTextSize(15);
        log.setPadding(12, 18, 12, 18);
        log.setText("Stonic is ready. Your conversations are saved on this phone. Try: “Send message to Ali: Hello”, “Open WhatsApp”, “Search Chrome for jobs”, “Type hello”, or “Full control”.\n");
        scroll.addView(log);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.setMargins(0, 14, 0, 14); page.addView(scroll, scrollParams);
        command = new EditText(this); command.setSingleLine(true);
        command.setHint("Tell Stonic what to do..."); command.setTextColor(0xFFFFFFFF);
        command.setHintTextColor(0xFF9BA6C0); page.addView(command);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button voice = new Button(this); voice.setText("Speak");
        Button run = new Button(this); run.setText("Run command");
        actions.addView(voice, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(run, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(actions);
        voice.setOnClickListener(v -> startVoiceInput());
        run.setOnClickListener(v -> handleCommand(command.getText().toString().trim()));
        speech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) selectSpeechVoice();
        });
        setContentView(page);
    }

    private void say(String text) {
        runOnUiThread(() -> {
            log.append("\n" + text + "\n");
            if (text.startsWith("Stonic: ") && speech != null) {
                speech.speak(text.substring(7), TextToSpeech.QUEUE_FLUSH, null, "stonic-reply");
            }
        });
    }

    private void selectSpeechVoice() {
        if (speech == null) return;
        speech.setLanguage(Locale.getDefault());
        for (android.speech.tts.Voice voice : speech.getVoices()) {
            String n = voice.getName().toLowerCase(Locale.ROOT);
            if (persona.equals("female") && (n.contains("female") || n.contains("woman"))) {
                speech.setVoice(voice); return;
            }
            if (persona.equals("male") && (n.contains("male") || n.contains("man"))) {
                speech.setVoice(voice); return;
            }
        }
    }

    private void startVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_VOICE);
            return;
        }
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Stonic");
            startActivityForResult(intent, REQUEST_VOICE);
        } catch (Exception e) {
            say("Voice input is not available on this phone.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 20 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri file = data.getData();
            try {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(file, getContentResolver().getType(file));
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(view);
                say("Opening selected file.");
            } catch (Exception e) {
                say("No app on this phone can open that file type.");
            }
            return;
        }
        if (requestCode == REQUEST_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                command.setText(matches.get(0));
                handleCommand(matches.get(0));
            }
        }
    }

    @Override protected void onDestroy() {
        if (speech != null) { speech.stop(); speech.shutdown(); }
        super.onDestroy();
    }

    private void handleCommand(String raw) {
        if (raw.isEmpty()) return;
        say("You: " + raw);
        String s = raw.toLowerCase(Locale.ROOT).trim();
        if (s.equals("confirm") || s.equals("yes, do it") || s.equals("approve")) {
            if (pendingApprovalAction == null) { say("There is no action waiting for approval."); return; }
            JSONObject approved = pendingApprovalAction;
            pendingApprovalAction = null;
            say("Stonic: Proceeding with the action you approved.");
            executeAIAction(approved);
            return;
        }
        if (s.equals("cancel") || s.equals("no, cancel")) {
            pendingApprovalAction = null;
            say("Stonic: Cancelled. I did not perform the action.");
            return;
        }
        // Natural voice commands for sending a prepared WhatsApp message.
        if (s.startsWith("message ") || s.startsWith("whatsapp ") ||
            s.startsWith("send message to ") || s.startsWith("write message to ") ||
            s.startsWith("open whatsapp and write to ")) {
            int colon = raw.indexOf(':');
            if (colon > 0) {
                String header = raw.substring(0, colon).trim();
                String contact;
                if (header.toLowerCase(Locale.ROOT).startsWith("send message to "))
                    contact = header.substring("send message to ".length()).trim();
                else if (header.toLowerCase(Locale.ROOT).startsWith("write message to "))
                    contact = header.substring("write message to ".length()).trim();
                else if (header.toLowerCase(Locale.ROOT).startsWith("open whatsapp and write to "))
                    contact = header.substring("open whatsapp and write to ".length()).trim();
                else
                    contact = header.substring(header.indexOf(' ') + 1).trim();
                String message = raw.substring(colon + 1).trim();
                if (!contact.isEmpty() && !message.isEmpty()) {
                    startWhatsAppContactMessage(contact, message);
                    return;
                }
            }
        }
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
        if (s.equals("full control") || s.equals("take full control") ||
            s.equals("control my phone") || s.equals("full control yourself")) {
            if (StonicAccessibilityService.isEnabled()) {
                say("Phone control is active. Tell me: open WhatsApp, send message to a contact: your message, search Chrome for something, click a visible button, type text, scroll down, go back, or open a file. I will ask you to send messages yourself.");
            } else {
                say("To control apps, first tap Enable phone control and turn on Stonic phone control in Android Accessibility settings.");
            }
            return;
        }
        if (s.startsWith("open ")) {
            // Route compound natural-language instructions to the screen-aware agent.
            if (s.contains(" and ") || s.contains(" then ")) { askAI(raw, false); return; }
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
        if (s.equals("go back") || s.equals("back")) {
            say(StonicAccessibilityService.goBack() ? "Going back." : "Phone control is not enabled.");
            return;
        }
        if (s.equals("go home") || s.equals("home screen")) {
            say(StonicAccessibilityService.goHome() ? "Going to Home." : "Phone control is not enabled.");
            return;
        }
        if (s.equals("scroll down") || s.equals("scroll up")) {
            boolean ok = StonicAccessibilityService.scroll(s.equals("scroll down"));
            say(ok ? "Scrolled " + (s.equals("scroll down") ? "down." : "up.") : "No scrollable area found.");
            return;
        }
        if (s.startsWith("click ")) {
            String label = raw.substring(6).trim();
            boolean ok = StonicAccessibilityService.clickVisibleText(label);
            say(ok ? "Clicked: " + label : "I couldn't find that text. Enable Stonic phone control and keep the target app open."); return;
        }
        if (s.startsWith("write ") || s.startsWith("draft ") || s.startsWith("reply ")) { askAI(raw, false); return; }
        askAI(raw, false);
    }


    private void executeAIAction(JSONObject action) {
        if (action == null) return;
        String type = action.optString("type", "");
        String target = action.optString("target", "");
        String text = action.optString("text", "");
        switch (type) {
            case "open_app": if (!openApp(target)) say("I couldn't find the app " + target + "."); break;
            case "search_web": if (!text.isEmpty()) openUrl("https://www.google.com/search?q=" + enc(text)); break;
            case "open_url": openSafeUrl(text.isEmpty() ? target : text); break;
            case "youtube_search":
                if (!text.isEmpty()) openYouTubeSearch(text, false);
                else say("Tell me what to search for on YouTube.");
                break;
            case "youtube_play":
                if (!text.isEmpty()) openYouTubeSearch(text, true);
                else say("Tell me which song or video to play.");
                break;
            case "type_text": say(StonicAccessibilityService.typeIntoFocusedField(text) ? "Text entered. I did not send it." : "No active text box found. Open the target app and tap its text box first."); break;
            case "click_text": say(StonicAccessibilityService.clickVisibleText(target) ? "Tapped " + target + "." : "I couldn't find that visible control. Keep the target screen open."); break;
            case "scroll": boolean down = target.equalsIgnoreCase("down"); say(StonicAccessibilityService.scroll(down) ? "Scrolled " + target + "." : "No scrollable area found."); break;
            case "back": say(StonicAccessibilityService.goBack() ? "Going back." : "Phone control is not enabled."); break;
            case "home": say(StonicAccessibilityService.goHome() ? "Going to Home." : "Phone control is not enabled."); break;
            case "open_files": Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT); picker.setType("*/*"); picker.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(picker, 20); break;
            case "whatsapp_draft": if (!target.isEmpty() && !text.isEmpty()) startWhatsAppContactMessage(target, text); else say("Tell me the contact and the message you want drafted."); break;
            default: say("I understood your request, but this action is not supported yet."); break;
        }
    }

    private void startWhatsAppContactMessage(String contact, String message) {
        pendingContactName = contact;
        pendingContactMessage = message;
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQUEST_CONTACTS);
            say("Please allow Contacts permission, then Stonic will find " + contact + ".");
            return;
        }
        openWhatsAppContact();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CONTACTS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openWhatsAppContact();
            } else {
                say("Contacts permission was not allowed. Stonic cannot search your contacts.");
            }
        } else if (requestCode == REQUEST_VOICE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceInput();
            } else {
                say("Microphone permission was not allowed. You can still type commands.");
            }
        }
    }

    private void openWhatsAppContact() {
        if (pendingContactName == null || pendingContactMessage == null) return;
        String wanted = pendingContactName;
        String message = pendingContactMessage;
        Cursor cursor = null;
        try {
            String selection = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?";
            cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER},
                selection, new String[]{"%" + wanted + "%"},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor == null || !cursor.moveToFirst()) {
                say("I couldn't find " + wanted + " in your phone contacts. Save the contact first, then try again.");
                return;
            }
            String number = cursor.getString(1);
            String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
            if (digits.startsWith("00")) digits = digits.substring(2);
            if (digits.isEmpty()) {
                say("This contact has no usable phone number.");
                return;
            }
            Intent chat = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/" + digits + "?text=" + enc(message)));
            chat.setPackage("com.whatsapp");
            chat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(chat);
            say("Opened WhatsApp chat for " + wanted + " with your message ready. Review it and press Send yourself.");
        } catch (Exception e) {
            say("Couldn't open that WhatsApp chat. Check that WhatsApp is installed and the contact has a phone number.");
        } finally {
            if (cursor != null) cursor.close();
            pendingContactName = null;
            pendingContactMessage = null;
        }
    }

    private boolean openApp(String name) {
        String n = name.toLowerCase().trim(); String pkg = null;
        if (n.contains("whatsapp")) pkg = "com.whatsapp";
        else if (n.contains("chrome")) pkg = "com.android.chrome";
        else if (n.contains("youtube")) pkg = "com.google.android.youtube";
        else if (n.contains("gmail")) pkg = "com.google.android.gm";
        else if (n.contains("maps")) pkg = "com.google.android.apps.maps";
        else if (n.contains("settings")) { startActivity(new Intent(Settings.ACTION_SETTINGS)); say("Opening Settings."); return true; }

        Intent launch = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            // Find an installed app by its launcher name (e.g. Facebook, TikTok).
            Intent launcherIntent = new Intent(Intent.ACTION_MAIN, null);
            launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            android.content.pm.ResolveInfo best = null;
            android.content.pm.ResolveInfo partial = null;
            String wanted = n.replaceAll("[^a-z0-9]", "");
            for (android.content.pm.ResolveInfo info : getPackageManager().queryIntentActivities(launcherIntent, 0)) {
                CharSequence labelValue = info.loadLabel(getPackageManager());
                String label = labelValue == null ? "" : labelValue.toString();
                String normalized = label.toLowerCase().replaceAll("[^a-z0-9]", "");
                if (normalized.equals(wanted)) { best = info; break; }
                if (partial == null && (normalized.startsWith(wanted) || wanted.startsWith(normalized))) partial = info;
            }
            if (best == null) best = partial;
            if (best != null && best.activityInfo != null) {
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setClassName(best.activityInfo.packageName, best.activityInfo.name);
            }
        }
        if (launch == null) return false;
        try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
            say("Opening " + name + " app.");
            return true;
        } catch (Exception e) {
            say("Couldn't open the " + name + " app.");
            return false;
        }
    }
    private void openYouTubeSearch(String query, boolean playFirstMatch) {
        try {
            String url = "https://www.youtube.com/results?search_query=" + enc(query);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage("com.google.android.youtube");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            say(playFirstMatch ? "Searching YouTube for " + query + ". I will try to open the matching result." :
                "Searching YouTube for " + query + ".");
            if (playFirstMatch) {
                new android.os.Handler(getMainLooper()).postDelayed(() -> {
                    boolean clicked = StonicAccessibilityService.clickVisibleText(query);
                    if (!clicked) say("Search results are open. Tap the matching song or video to play it.");
                }, 3500);
            }
        } catch (Exception e) {
            say("Couldn't open YouTube. Check that the YouTube app is installed.");
        }
    }

    private void openSafeUrl(String value) {
        try {
            Uri uri = Uri.parse(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null ||
                uri.getUserInfo() != null) {
                say("For safety, Stonic can only open a valid HTTPS link.");
                return;
            }
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
            say("Opening the link.");
        } catch (Exception e) {
            say("I could not open that link.");
        }
    }

    private void openUrl(String url) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { say("Couldn't open the link."); } }
    private String enc(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (Exception e) { return value; } }

    private void askAI(String message, boolean draft) {
        boolean continuing = "__continue__".equals(message);
        if (!continuing) {
            agentSteps = 0;
            activeAgentTask = message;
        }
        if (agentSteps >= 12) {
            say("I stopped after 12 steps to keep control safe. Tell me to continue if needed.");
            return;
        }
        agentSteps++;
        say(continuing ? "Stonic is checking the next step..." : "Stonic is thinking...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(API).openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                String history = getSharedPreferences("stonic_memory", MODE_PRIVATE).getString("conversation_history", "");
                String screen = StonicAccessibilityService.getActiveScreenText();
                String contextualMessage = "You are Stonic, a practical Android assistant.\n" +
                    (history.isEmpty() ? "" : "Conversation history:\n" + history + "\n") +
                    "Original user task: " + activeAgentTask + "\n" +
                    (continuing ? "Continue the original task. Choose the next safe action from the current screen.\n" : "") +
                    "Current active-screen accessibility snapshot (may be incomplete):\n" + screen;
                JSONObject body = new JSONObject();
                body.put("message", contextualMessage);
                body.put("screen", screen);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int httpStatus = c.getResponseCode();
                java.io.InputStream responseStream = (httpStatus >= 200 && httpStatus < 300)
                    ? c.getInputStream() : c.getErrorStream();
                if (responseStream == null) {
                    throw new java.io.IOException("Server HTTP " + httpStatus + " returned no response.");
                }
                StringBuilder result = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(responseStream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) result.append(line);
                }
                JSONObject data = new JSONObject(result.toString());
                if (httpStatus < 200 || httpStatus >= 300) {
                    String serverMessage = data.optString("reply", data.optString("error", result.toString()));
                    throw new java.io.IOException("Server HTTP " + httpStatus + ": " + serverMessage);
                }
                String modelOutput = data.optString("reply", "No reply received.");
                String reply = modelOutput;
                JSONObject plannedAction = null;
                boolean done = true;
                boolean requiresConfirmation = false;
                try {
                    JSONObject plan = new JSONObject(modelOutput);
                    reply = plan.optString("reply", "Okay.");
                    plannedAction = plan.optJSONObject("action");
                    done = plan.optBoolean("done", plannedAction == null);
                    requiresConfirmation = plan.optBoolean("requires_confirmation", false);
                } catch (Exception ignored) { }
                final JSONObject actionToRun = plannedAction;
                final boolean taskDone = done;
                final boolean approvalNeeded = requiresConfirmation;
                final String assistantReply = reply;
                if (!continuing) {
                    String updatedHistory = history + (history.isEmpty() ? "" : "\n") +
                        "User: " + activeAgentTask + "\nAssistant: " + reply;
                    if (updatedHistory.length() > 8000)
                        updatedHistory = updatedHistory.substring(updatedHistory.length() - 8000);
                    getSharedPreferences("stonic_memory", MODE_PRIVATE).edit()
                        .putString("conversation_history", updatedHistory).apply();
                }
                if (approvalNeeded) {
                    pendingApprovalAction = actionToRun;
                    say("Stonic: " + assistantReply + (actionToRun == null
                        ? " Please review this step before continuing."
                        : " Say CONFIRM to perform this prepared step, or CANCEL to stop."));
                    return;
                }
                if (actionToRun != null) {
                    runOnUiThread(() -> {
                        executeAIAction(actionToRun);
                        if (!taskDone && agentSteps < 12) {
                            new android.os.Handler(getMainLooper()).postDelayed(
                                () -> askAI("__continue__", false), 1600);
                        } else if (taskDone) {
                            say("Stonic: " + assistantReply);
                        }
                    });
                } else {
                    say("Stonic: " + assistantReply);
                }
            } catch (Exception e) {
                String detail = e.getMessage();
                if (detail == null || detail.trim().isEmpty()) detail = e.getClass().getSimpleName();
                say("Stonic: Connection problem — " + detail);
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }
}
