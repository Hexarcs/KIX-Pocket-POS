package br.hexarcs.kixpocketpos;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

public class ConfigActivity extends Activity {

    private EditText urlField;
    private EditText keyField;
    private TextView resultView;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(MainActivity.BG);
        col.setPadding(48, 64, 48, 48);

        TextView title = new TextView(this);
        title.setText("⚙ Configuração LNbits");
        title.setTextSize(26);
        title.setTextColor(MainActivity.ORANGE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        col.addView(label("Endereço da API (URL do LNbits)"));
        urlField = field("https://seu-lnbits.exemplo", false);
        urlField.setText(MainActivity.apiUrl(this));
        col.addView(urlField);
        TextView urlHint = new TextView(this);
        urlHint.setText("Pode ser a base ou a URL completa /api/v1/payments");
        urlHint.setTextSize(13);
        urlHint.setTextColor(MainActivity.MUTED);
        urlHint.setPadding(0, 8, 0, 0);
        col.addView(urlHint);

        col.addView(label("API key (invoice key)"));
        keyField = field("Chave do LNbits", true);
        // Mascara ao reabrir: campo de senha, nunca mostra em claro
        keyField.setText(MainActivity.apiKey(this));
        col.addView(keyField);
        TextView keyHint = new TextView(this);
        keyHint.setText("Fica salva só neste aparelho. Use a chave invoice-only.");
        keyHint.setTextSize(13);
        keyHint.setTextColor(MainActivity.MUTED);
        keyHint.setPadding(0, 8, 0, 0);
        col.addView(keyHint);

        Button save = button("Salvar", MainActivity.ORANGE, Color.BLACK);
        save.setOnClickListener(v -> {
            if (saveConfig()) {
                Toast.makeText(this, "Configuração salva", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 170);
        slp.setMargins(0, 56, 0, 0);
        col.addView(save, slp);

        Button test = button("Testar conexão", MainActivity.SURFACE, MainActivity.TEXT);
        test.setOnClickListener(v -> testConnection());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 170);
        tlp.setMargins(0, 24, 0, 0);
        col.addView(test, tlp);

        resultView = new TextView(this);
        resultView.setTextSize(16);
        resultView.setGravity(Gravity.CENTER);
        resultView.setPadding(0, 32, 0, 0);
        col.addView(resultView);

        setContentView(col);
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(MainActivity.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 48, 0, 12);
        return t;
    }

    private EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(MainActivity.MUTED);
        e.setTextColor(MainActivity.TEXT);
        e.setTextSize(17);
        e.setSingleLine(true);
        e.setPadding(32, 36, 32, 36);
        GradientDrawable d = new GradientDrawable();
        d.setColor(MainActivity.SURFACE);
        d.setCornerRadius(24f);
        e.setBackground(d);
        e.setInputType(password
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        return e;
    }

    private Button button(String label, int bg, int fg) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(20);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(28f);
        b.setBackground(d);
        return b;
    }

    private boolean saveConfig() {
        String url = urlField.getText().toString().trim();
        String key = keyField.getText().toString().trim();
        if (url.isEmpty() || key.isEmpty()) {
            Toast.makeText(this, "Preencha a URL e a API key", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
        SharedPreferences.Editor ed = MainActivity.prefs(this).edit();
        ed.putString("api_url", url);
        ed.putString("api_key", key);
        ed.apply();
        return true;
    }

    private void testConnection() {
        String url = urlField.getText().toString().trim();
        String key = keyField.getText().toString().trim();
        if (url.isEmpty() || key.isEmpty()) {
            resultView.setTextColor(MainActivity.RED);
            resultView.setText("Preencha a URL e a API key primeiro");
            return;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
        resultView.setTextColor(MainActivity.MUTED);
        resultView.setText("Testando…");
        String payments = MainActivity.paymentsUrl(url);
        // GET na lista de pagamentos valida URL + chave sem criar invoice
        new Thread(() -> {
            try {
                JSONObject resp = MainActivity.httpJson("GET", payments + "?limit=1", key, null);
                handler.post(() -> {
                    resultView.setTextColor(MainActivity.GREEN);
                    resultView.setText("✅ Conexão OK com o LNbits");
                });
            } catch (Exception e) {
                handler.post(() -> {
                    resultView.setTextColor(MainActivity.RED);
                    resultView.setText("❌ Falhou: " + e.getMessage());
                });
            }
        }).start();
    }
}
