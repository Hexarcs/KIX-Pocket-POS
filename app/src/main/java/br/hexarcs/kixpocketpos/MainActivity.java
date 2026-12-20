package br.hexarcs.kixpocketpos;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;

public class MainActivity extends Activity {

    static final int BG = Color.parseColor("#0D1117");
    static final int SURFACE = Color.parseColor("#161B22");
    static final int ORANGE = Color.parseColor("#F7931A");
    static final int TEXT = Color.parseColor("#E6EDF3");
    static final int MUTED = Color.parseColor("#8B949E");
    static final int GREEN = Color.parseColor("#3FB950");
    static final int RED = Color.parseColor("#F85149");

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String amount = "";
    private TextView amountView;
    private TextView warnView;
    private Button generateBtn;
    private LinearLayout root;

    // Estado da cobranca
    private String paymentHash;
    private long expiryEpochSec;
    private boolean polling;
    private TextView statusView;
    private TextView countdownView;

    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            if (!polling) return;
            checkStatus();
            handler.postDelayed(this, 3000);
        }
    };
    private final Runnable tickRunnable = new Runnable() {
        @Override public void run() {
            if (countdownView == null) return;
            long left = expiryEpochSec - System.currentTimeMillis() / 1000;
            if (left <= 0) {
                countdownView.setText("Invoice expirada");
                countdownView.setTextColor(RED);
            } else {
                countdownView.setText(String.format(Locale.US, "Expira em %d:%02d", left / 60, left % 60));
                handler.postDelayed(this, 1000);
            }
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showKeypad();
    }

    @Override protected void onResume() {
        super.onResume();
        if (amountView != null) refreshConfigState();
    }

    @Override protected void onDestroy() {
        polling = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    static SharedPreferences prefs(Activity a) {
        return a.getSharedPreferences("kixpocketpos", MODE_PRIVATE);
    }
    static String apiUrl(Activity a) { return prefs(a).getString("api_url", ""); }
    static String apiKey(Activity a) { return prefs(a).getString("api_key", ""); }
    static boolean configured(Activity a) { return !apiUrl(a).isEmpty() && !apiKey(a).isEmpty(); }

    /** Normaliza pra URL completa de invoices: .../api/v1/payments */
    static String paymentsUrl(String raw) {
        String u = raw.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.endsWith("/api/v1/payments")) return u;
        if (u.endsWith("/api/v1")) return u + "/payments";
        return u + "/api/v1/payments";
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private Button makeButton(String label, int bg, int fg, float textSize) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(textSize);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(bg, 28f));
        b.setAllCaps(false);
        return b;
    }

    private void showKeypad() {
        polling = false;
        handler.removeCallbacks(pollRunnable);
        handler.removeCallbacks(tickRunnable);
        countdownView = null;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(48, 64, 48, 48);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("⚡ KIX Pocket POS");
        title.setTextSize(26);
        title.setTextColor(ORANGE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button gear = makeButton("⚙", SURFACE, TEXT, 24);
        gear.setOnClickListener(v -> startActivity(new Intent(this, ConfigActivity.class)));
        header.addView(gear, new LinearLayout.LayoutParams(140, 140));
        root.addView(header);

        warnView = new TextView(this);
        warnView.setTextSize(15);
        warnView.setTextColor(RED);
        warnView.setGravity(Gravity.CENTER);
        warnView.setPadding(0, 24, 0, 0);
        root.addView(warnView);

        amountView = new TextView(this);
        amountView.setTextSize(54);
        amountView.setTextColor(TEXT);
        amountView.setTypeface(Typeface.DEFAULT_BOLD);
        amountView.setGravity(Gravity.CENTER);
        amountView.setPadding(0, 48, 0, 8);
        root.addView(amountView);
        TextView satsLabel = new TextView(this);
        satsLabel.setText("satoshis");
        satsLabel.setTextSize(16);
        satsLabel.setTextColor(MUTED);
        satsLabel.setGravity(Gravity.CENTER);
        satsLabel.setPadding(0, 0, 0, 40);
        root.addView(satsLabel);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "C", "0", "⌫"};
        for (String k : keys) {
            boolean action = k.equals("C") || k.equals("⌫");
            Button b = makeButton(k, SURFACE, action ? ORANGE : TEXT, 30);
            b.setOnClickListener(v -> onKey(k));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = 190;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(10, 10, 10, 10);
            grid.addView(b, lp);
        }
        root.addView(grid);

        generateBtn = makeButton("⚡ Gerar invoice", ORANGE, Color.BLACK, 22);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 180);
        glp.setMargins(10, 36, 10, 0);
        generateBtn.setOnClickListener(v -> createInvoice());
        root.addView(generateBtn, glp);

        updateAmount();
        refreshConfigState();
        setContentView(root);
    }

    private void refreshConfigState() {
        if (warnView == null || generateBtn == null) return;
        if (configured(this)) {
            warnView.setText("");
            generateBtn.setEnabled(true);
            generateBtn.setAlpha(1f);
        } else {
            warnView.setText("Configure a URL e a API key do LNbits na engrenagem ⚙");
            generateBtn.setEnabled(false);
            generateBtn.setAlpha(0.4f);
        }
    }

    private void onKey(String k) {
        if (k.equals("C")) amount = "";
        else if (k.equals("⌫")) { if (!amount.isEmpty()) amount = amount.substring(0, amount.length() - 1); }
        else if (amount.length() < 9) amount = amount.equals("0") ? k : amount + k;
        updateAmount();
    }

    private void updateAmount() {
        long value = amount.isEmpty() ? 0 : Long.parseLong(amount);
        amountView.setText(NumberFormat.getInstance(new Locale("pt", "BR")).format(value));
    }

    private void createInvoice() {
        long sats = amount.isEmpty() ? 0 : Long.parseLong(amount);
        if (sats <= 0) {
            Toast.makeText(this, "Digite um valor em sats", Toast.LENGTH_SHORT).show();
            return;
        }
        generateBtn.setEnabled(false);
        generateBtn.setText("Gerando…");
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("out", false);
                body.put("amount", sats);
                body.put("memo", "KIX Pocket POS");
                JSONObject resp = httpJson("POST", paymentsUrl(apiUrl(this)), apiKey(this), body.toString());
                String bolt11 = resp.optString("bolt11", resp.optString("payment_request", ""));
                paymentHash = resp.optString("payment_hash", "");
                if (bolt11.isEmpty() || paymentHash.isEmpty()) throw new Exception("Resposta do LNbits sem bolt11/payment_hash");
                long expiry = resp.optLong("expiry", 3600);
                expiryEpochSec = System.currentTimeMillis() / 1000 + expiry;
                handler.post(() -> {
                    try { showCharge(sats, bolt11); }
                    catch (Exception ex) {
                        generateBtn.setEnabled(true);
                        generateBtn.setText("⚡ Gerar invoice");
                        Toast.makeText(this, "Erro ao mostrar invoice: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                handler.post(() -> {
                    generateBtn.setEnabled(true);
                    generateBtn.setText("⚡ Gerar invoice");
                    Toast.makeText(this, "Erro ao gerar invoice: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void showCharge(long sats, String bolt11) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(48, 64, 48, 48);
        scroll.addView(col);

        TextView title = new TextView(this);
        title.setText(NumberFormat.getInstance(new Locale("pt", "BR")).format(sats) + " sats");
        title.setTextSize(36);
        title.setTextColor(ORANGE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        col.addView(title);

        statusView = new TextView(this);
        statusView.setText("Aguardando pagamento…");
        statusView.setTextSize(18);
        statusView.setTextColor(MUTED);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, 12, 0, 24);
        col.addView(statusView);

        ImageView qr = new ImageView(this);
        qr.setImageBitmap(qrBitmap(bolt11));
        int qrSize = (int) (getResources().getDisplayMetrics().widthPixels * 0.86);
        col.addView(qr, new LinearLayout.LayoutParams(qrSize, qrSize));

        countdownView = new TextView(this);
        countdownView.setTextSize(16);
        countdownView.setTextColor(MUTED);
        countdownView.setGravity(Gravity.CENTER);
        countdownView.setPadding(0, 24, 0, 8);
        col.addView(countdownView);

        TextView bolt = new TextView(this);
        bolt.setText(bolt11);
        bolt.setTextSize(12);
        bolt.setTextColor(MUTED);
        bolt.setGravity(Gravity.CENTER);
        bolt.setPadding(16, 16, 16, 16);
        bolt.setBackground(rounded(SURFACE, 24f));
        bolt.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("bolt11", bolt11));
            Toast.makeText(this, "Invoice copiada", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(0, 16, 0, 0);
        col.addView(bolt, blp);
        TextView hint = new TextView(this);
        hint.setText("Toque na invoice pra copiar");
        hint.setTextSize(13);
        hint.setTextColor(MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 8, 0, 32);
        col.addView(hint);

        Button cancel = makeButton("Cancelar cobrança", SURFACE, RED, 18);
        cancel.setOnClickListener(v -> { amount = ""; showKeypad(); });
        col.addView(cancel, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 160));

        setContentView(scroll);
        polling = true;
        handler.post(tickRunnable);
        handler.postDelayed(pollRunnable, 900);
    }

    private Bitmap qrBitmap(String bolt11) {
        boolean[][] modules = QrEncoder.encode(bolt11);
        int n = modules.length;
        int quiet = 4;
        int scale = 12;
        int size = (n + quiet * 2) * scale;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.WHITE);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            if (!modules[y][x]) continue;
            for (int dy = 0; dy < scale; dy++) for (int dx = 0; dx < scale; dx++) {
                bmp.setPixel((x + quiet) * scale + dx, (y + quiet) * scale + dy, Color.BLACK);
            }
        }
        return bmp;
    }

    private void checkStatus() {
        new Thread(() -> {
            try {
                String url = paymentsUrl(apiUrl(this)) + "/" + paymentHash;
                JSONObject resp = httpJson("GET", url, apiKey(this), null);
                if (resp.optBoolean("paid", false)) {
                    polling = false;
                    handler.post(this::showPaid);
                }
            } catch (Exception e) {
                handler.post(() -> {
                    if (statusView != null && polling) statusView.setText("Sem conexão, tentando de novo…");
                });
            }
        }).start();
    }

    private void showPaid() {
        handler.removeCallbacks(tickRunnable);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(BG);
        col.setPadding(48, 48, 48, 48);
        TextView check = new TextView(this);
        check.setText("✅");
        check.setTextSize(90);
        check.setGravity(Gravity.CENTER);
        col.addView(check);
        TextView paid = new TextView(this);
        paid.setText("PAGO!");
        paid.setTextSize(64);
        paid.setTextColor(GREEN);
        paid.setTypeface(Typeface.DEFAULT_BOLD);
        paid.setGravity(Gravity.CENTER);
        col.addView(paid);
        Button again = makeButton("Nova cobrança", ORANGE, Color.BLACK, 22);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 180);
        lp.setMargins(0, 64, 0, 0);
        again.setOnClickListener(v -> { amount = ""; showKeypad(); });
        col.addView(again, lp);
        setContentView(col);
    }

    static JSONObject httpJson(String method, String url, String key, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("X-Api-Key", key);
        conn.setRequestProperty("Accept", "application/json");
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
                code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        if (code < 200 || code >= 300) {
            String detail = sb.toString();
            if (detail.length() > 160) detail = detail.substring(0, 160);
            throw new Exception("HTTP " + code + (detail.isEmpty() ? "" : ": " + detail));
        }
        return new JSONObject(sb.toString());
    }
}
