package il.co.aichat.android4;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.AsyncTask;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import java.security.SecureRandom;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class MainActivity extends Activity {
    private final int ink = Color.rgb(30, 41, 59);
    private final int muted = Color.rgb(100, 116, 139);
    private final int accent = Color.rgb(79, 70, 229);
    private LinearLayout messages;
    private ScrollView scroll;
    private EditText question;
    private TextView status;
    private SharedPreferences prefs;
    private String provider = "Gemini";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("assistant", MODE_PRIVATE);
        provider = prefs.getString("provider", "Gemini");
        buildScreen();
        restoreHistory();
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(radius);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(246, 248, 252));
        root.setPadding(14, 12, 14, 10);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(16, 14, 12, 14);
        header.setBackground(shape(Color.WHITE, 22));
        header.setElevation(5);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("העוזר האישי", 22, ink, true);
        TextView sub = text("עוזר חכם • פשוט ונוח", 12, muted, false);
        titles.addView(title); titles.addView(sub);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        Button settings = new Button(this);
        settings.setText("⚙ הגדרות");
        settings.setTextSize(12);
        settings.setTextColor(accent);
        settings.setBackground(shape(Color.rgb(238, 240, 255), 18));
        settings.setOnClickListener(v -> showSettings());
        header.addView(settings);
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        status = text("מחובר לממשק • " + provider, 12, muted, false);
        status.setPadding(8, 10, 8, 8);
        root.addView(status);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(2, 8, 2, 12);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout composer = new LinearLayout(this);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(8, 8, 8, 8);
        composer.setBackground(shape(Color.WHITE, 22));
        composer.setElevation(4);
        question = new EditText(this);
        question.setTextSize(15);
        question.setSingleLine(false);
        question.setMinLines(1);
        question.setMaxLines(4);
        question.setHint("כתוב הודעה...");
        question.setPadding(12, 8, 12, 8);
        question.setBackgroundColor(Color.TRANSPARENT);
        composer.addView(question, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = new Button(this);
        send.setText("שלח");
        send.setTextColor(Color.WHITE);
        send.setTextSize(14);
        send.setBackground(shape(accent, 18));
        send.setOnClickListener(v -> sendMessage());
        composer.addView(send, new LinearLayout.LayoutParams(76, 48));
        root.addView(composer, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        addMessage("שלום! אני העוזר האישי שלך. כדי להתחיל, פתח את ההגדרות והזן מפתח API של Gemini או GPT.", false, false);
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(20, 10, 20, 4);
        TextView label = text("בחר ספק AI", 14, ink, true);
        box.addView(label);
        Spinner spinner = new Spinner(this);
        String[] choices = {"Gemini", "GPT"};
        spinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, choices));
        spinner.setSelection("GPT".equals(provider) ? 1 : 0);
        box.addView(spinner);
        EditText key = new EditText(this);
        key.setSingleLine(true);
        key.setHint("מפתח API");
        key.setInputType(129);
        key.setText(prefs.getString("key_" + provider, ""));
        box.addView(key);
        new AlertDialog.Builder(this).setTitle("הגדרות העוזר")
            .setView(box)
            .setPositiveButton("שמירה", (d, w) -> {
                String selected = spinner.getSelectedItem().toString();
                prefs.edit().putString("key_" + provider, key.getText().toString().trim())
                    .putString("provider", selected).apply();
                provider = selected;
                status.setText("מוכן לשימוש • " + provider);
            })
            .setNegativeButton("ביטול", null).show();
    }

    private void restoreHistory() {
        String saved = prefs.getString("history", "");
        if (saved.length() == 0) return;
        try {
            JSONArray a = new JSONArray(saved);
            messages.removeAllViews();
            for (int i=0; i<a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                addMessage(o.optString("text"), o.optBoolean("user"), false);
            }
        } catch (Exception ignored) { }
    }

    private void addMessage(String value, boolean user, boolean save) {
        TextView bubble = text(value, 15, user ? Color.WHITE : ink, false);
        bubble.setPadding(14, 11, 14, 11);
        bubble.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels * 0.82f));
        bubble.setBackground(shape(user ? accent : Color.WHITE, 18));
        LinearLayout line = new LinearLayout(this);
        line.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);
        line.setPadding(4, 5, 4, 5);
        line.addView(bubble);
        messages.addView(line, new LinearLayout.LayoutParams(-1, -2));
        if (save) {
            try {
                JSONArray a = new JSONArray(prefs.getString("history", "[]"));
                JSONObject o = new JSONObject(); o.put("text", value); o.put("user", user); a.put(o);
                while (a.length() > 80) a.remove(0);
                prefs.edit().putString("history", a.toString()).apply();
            } catch (Exception ignored) { }
        }
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void sendMessage() {
        final String q = question.getText().toString().trim();
        if (q.length() == 0) return;
        final String key = prefs.getString("key_" + provider, "");
        if (key.length() == 0) {
            new AlertDialog.Builder(this).setMessage("צריך להזין מפתח API בהגדרות לפני שליחת שאלה.")
                .setPositiveButton("הבנתי", null).show();
            return;
        }
        question.setText("");
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(question.getWindowToken(), 0);
        addMessage(q, true, true);
        status.setText("חושב...");
        new AssistantTask(provider, key, q).execute();
    }

    private class AssistantTask extends AsyncTask<Void, Void, String> {
        String service, key, prompt;
        AssistantTask(String s, String k, String p) { service=s; key=k; prompt=p; }
        protected String doInBackground(Void... v) {
            HttpURLConnection c = null;
            try {
                String endpoint;
                JSONObject body = new JSONObject();
                if ("Gemini".equals(service)) {
                    endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + key;
                    JSONObject part = new JSONObject(); part.put("text", prompt);
                    JSONArray parts = new JSONArray(); parts.put(part);
                    JSONObject content = new JSONObject(); content.put("parts", parts);
                    JSONArray contents = new JSONArray(); contents.put(content);
                    body.put("contents", contents);
                } else {
                    endpoint = "https://api.openai.com/v1/chat/completions";
                    body.put("model", "gpt-4o-mini");
                    JSONArray msgs = new JSONArray();
                    JSONObject m = new JSONObject(); m.put("role", "user"); m.put("content", prompt); msgs.put(m);
                    body.put("messages", msgs);
                }
                URL url = new URL(endpoint);
                c = (HttpURLConnection)url.openConnection();
                c.setConnectTimeout(25000); c.setReadTimeout(45000);
                c.setRequestMethod("POST"); c.setDoOutput(true);
                if (c instanceof HttpsURLConnection) {
                    try { ((HttpsURLConnection)c).setSSLSocketFactory(SSLContext.getInstance("TLSv1.2").getSocketFactory()); }
                    catch (Exception ignored) { }
                }
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                if ("GPT".equals(service)) c.setRequestProperty("Authorization", "Bearer " + key);
                byte[] data = body.toString().getBytes("UTF-8");
                OutputStream out = c.getOutputStream(); out.write(data); out.close();
                int code = c.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String response = readAll(in);
                if (code < 200 || code >= 300) return "שגיאת שרת (" + code + "): " + response;
                JSONObject result = new JSONObject(response);
                if ("Gemini".equals(service)) {
                    return result.getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", "לא התקבלה תשובה");
                }
                return result.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "לא התקבלה תשובה");
            } catch (Exception e) {
                return "לא הצלחתי להתחבר לשירות. בדוק חיבור לאינטרנט, מפתח API ותמיכת HTTPS במכשיר. פרטים: " + e.getMessage();
            } finally { if (c != null) c.disconnect(); }
        }
        protected void onPostExecute(String answer) {
            addMessage(answer, false, true);
            status.setText("מוכן • " + service);
        }
    }

    private String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder b = new StringBuilder(); String line;
        while ((line=r.readLine()) != null) b.append(line);
        r.close(); return b.toString();
    }
}
