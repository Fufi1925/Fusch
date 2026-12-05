package com.spoofgps.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;

public class LoginActivity extends Activity {
    private static final String ISSUER = "https://fufi.eu.pythonanywhere.com";
    private static final String CLIENT = "eDkVGkcu1AZs5HGsuCq8lCA9dgQ4LjFDbuSyfdxX";
    private static final String REDIRECT = ISSUER + "/fusch/callback/";
    private TextView status;
    private Button button;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(48, 48, 48, 48);
        layout.setBackgroundColor(Color.rgb(11, 15, 23));
        TextView title = new TextView(this);
        title.setText("Willkommen bei Fusch");
        title.setTextSize(27);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);
        status = new TextView(this);
        status.setText("Melde dich mit deiner Fufi ID an, um fortzufahren.");
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 20, 0, 35);
        layout.addView(status);
        button = new Button(this);
        button.setText("Mit Fufi ID anmelden");
        layout.addView(button, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        button.setOnClickListener(v -> begin());
        setContentView(layout);
        handle(getIntent());
    }

    private static String randomValue() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }
    private void begin() {
        try {
            String verifier = randomValue(), state = randomValue(), nonce = randomValue();
            String challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)), Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
            getPreferences(MODE_PRIVATE).edit().putString("verifier", verifier).putString("state", state).putString("nonce", nonce).putLong("started", System.currentTimeMillis()).apply();
            Uri uri = Uri.parse(ISSUER + "/authorize/").buildUpon()
                .appendQueryParameter("client_id", CLIENT).appendQueryParameter("redirect_uri", REDIRECT)
                .appendQueryParameter("response_type", "code").appendQueryParameter("scope", "openid profile")
                .appendQueryParameter("state", state).appendQueryParameter("nonce", nonce)
                .appendQueryParameter("code_challenge", challenge).appendQueryParameter("code_challenge_method", "S256").build();
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
            status.setText("Schließe die Anmeldung im Browser ab und tippe dort auf „Fusch öffnen“.");
        } catch (Exception e) { status.setText("Der Browser konnte nicht geöffnet werden. Bitte versuche es erneut."); }
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }
    private void handle(Intent intent) {
        Uri uri = intent == null ? null : intent.getData();
        if (uri == null || !"fuschid".equals(uri.getScheme()) || !"login".equals(uri.getHost()) || !"/callback".equals(uri.getPath())) return;
        String expected = getPreferences(MODE_PRIVATE).getString("state", "");
        String verifier = getPreferences(MODE_PRIVATE).getString("verifier", "");
        String nonce = getPreferences(MODE_PRIVATE).getString("nonce", "");
        long started = getPreferences(MODE_PRIVATE).getLong("started", 0);
        getPreferences(MODE_PRIVATE).edit().clear().apply();
        String received = uri.getQueryParameter("state"), code = uri.getQueryParameter("code");
        if (expected.isEmpty() || received == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), received.getBytes(StandardCharsets.UTF_8)) || code == null || System.currentTimeMillis() - started > 600000) {
            status.setText("Die Anmeldung wurde abgebrochen oder ist abgelaufen. Bitte erneut anmelden.");
            return;
        }
        button.setEnabled(false);
        status.setText("Anmeldung wird geprüft …");
        new Thread(() -> {
            try {
                String body = "grant_type=authorization_code&client_id=" + Uri.encode(CLIENT) + "&redirect_uri=" + Uri.encode(REDIRECT) + "&code=" + Uri.encode(code) + "&code_verifier=" + Uri.encode(verifier);
                JSONObject tokens = request(ISSUER + "/token/", body);
                validate(tokens.getString("id_token"), nonce);
                runOnUiThread(() -> { startActivity(new Intent(this, MainActivity.class)); finish(); });
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("Anmeldung konnte nicht geprüft werden. Prüfe deine Verbindung und versuche es erneut."); button.setEnabled(true); });
            }
        }).start();
    }
    private static JSONObject request(String url, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000); conn.setReadTimeout(15000); conn.setInstanceFollowRedirects(false);
        if (body != null) {
            conn.setRequestMethod("POST"); conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (java.io.OutputStream out = conn.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        if (conn.getResponseCode() != 200) throw new Exception("HTTP error");
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) != -1) { out.write(buf, 0, n); if (out.size() > 131072) throw new Exception("Response too large"); }
            return new JSONObject(out.toString("UTF-8"));
        } finally { conn.disconnect(); }
    }
    private static byte[] decode(String value) { return Base64.decode(value, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP); }
    private static void validate(String jwt, String nonce) throws Exception {
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) throw new Exception("Invalid token");
        JSONObject header = new JSONObject(new String(decode(parts[0]), StandardCharsets.UTF_8));
        JSONObject claims = new JSONObject(new String(decode(parts[1]), StandardCharsets.UTF_8));
        if (!"RS256".equals(header.optString("alg"))) throw new Exception("Invalid algorithm");
        org.json.JSONArray keys = request(ISSUER + "/.well-known/jwks.json", null).getJSONArray("keys");
        JSONObject key = null;
        for (int i = 0; i < keys.length(); i++) {
            JSONObject candidate = keys.getJSONObject(i);
            if (header.optString("kid").equals(candidate.optString("kid")) && "RSA".equals(candidate.optString("kty"))) { key = candidate; break; }
        }
        if (key == null) throw new Exception("Unknown key");
        RSAPublicKeySpec spec = new RSAPublicKeySpec(new BigInteger(1, decode(key.getString("n"))), new BigInteger(1, decode(key.getString("e"))));
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(KeyFactory.getInstance("RSA").generatePublic(spec));
        signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        Object audience = claims.get("aud");
        boolean validAudience = CLIENT.equals(audience);
        if (audience instanceof org.json.JSONArray) {
            org.json.JSONArray arr = (org.json.JSONArray) audience;
            validAudience = arr.length() == 1 && CLIENT.equals(arr.optString(0));
        }
        long now = System.currentTimeMillis() / 1000;
        if (!signature.verify(decode(parts[2])) || !ISSUER.equals(claims.optString("iss")) ||
            !validAudience || !nonce.equals(claims.optString("nonce")) || claims.optString("sub").isEmpty() ||
            claims.optLong("exp", 0) <= now || claims.optLong("iat", now + 61) > now + 60)
            throw new Exception("Invalid identity token");
    }
}
