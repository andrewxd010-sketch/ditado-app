package com.andrew.ditado;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#F4F1EA");
    private static final int PAD = Color.parseColor("#FFF3A8");
    private static final int PEN = Color.parseColor("#1F3FA8");
    private static final int RED = Color.parseColor("#E4002B");
    private static final int INK = Color.parseColor("#1D2433");
    private static final int MUTE = Color.parseColor("#5B6070");
    private static final int REQ_MIC = 1, REQ_INTENT = 2;

    private EditText txt;
    private TextView live, status;
    private ImageButton mic;
    private LinearLayout list;
    private SpeechRecognizer sr;
    private boolean want = false;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private final ArrayList<long[]> times = new ArrayList<>();
    private final ArrayList<String> notes = new ArrayList<>();

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("ditado", MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(32));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Fale, eu anoto");
        title.setTextSize(32);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(INK);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Toque no microfone, fale normalmente e o texto aparece na folha. Dá para corrigir digitando.");
        sub.setTextColor(MUTE);
        sub.setTextSize(15);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        LinearLayout rec = new LinearLayout(this);
        rec.setOrientation(LinearLayout.HORIZONTAL);
        rec.setGravity(Gravity.CENTER_VERTICAL);
        mic = new ImageButton(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(RED);
        mic.setBackground(circle);
        mic.setImageResource(R.drawable.ic_launcher);
        mic.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        mic.setPadding(0, 0, 0, 0);
        mic.setElevation(dp(6));
        mic.setContentDescription("Começar a gravar");
        rec.addView(mic, new LinearLayout.LayoutParams(dp(84), dp(84)));
        status = new TextView(this);
        status.setTextColor(INK);
        status.setTextSize(16);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setPadding(dp(16), 0, 0, 0);
        rec.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(rec);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(PAD);
        sheetBg.setCornerRadius(dp(10));
        sheet.setBackground(sheetBg);
        sheet.setElevation(dp(4));
        sheet.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(20);
        root.addView(sheet, sp);

        txt = new EditText(this);
        txt.setHint("Sua fala aparece aqui…");
        txt.setTextColor(PEN);
        txt.setTextSize(20);
        txt.setMinLines(8);
        txt.setGravity(Gravity.TOP | Gravity.START);
        txt.setBackground(null);
        txt.setText(prefs.getString("rascunho", ""));
        txt.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable e) { prefs.edit().putString("rascunho", e.toString()).apply(); }
        });
        sheet.addView(txt);

        live = new TextView(this);
        live.setTextColor(MUTE);
        live.setTextSize(18);
        sheet.addView(live);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, dp(14), 0, 0);
        Button save = btn("Guardar", true);
        Button copy = btn("Copiar", false);
        Button share = btn("Enviar", false);
        Button clear = btn("Limpar", false);
        bar.addView(save, weight());
        bar.addView(copy, weight());
        bar.addView(share, weight());
        bar.addView(clear, weight());
        root.addView(bar);

        TextView h2 = new TextView(this);
        h2.setText("Notas guardadas");
        h2.setTextSize(22);
        h2.setTypeface(Typeface.DEFAULT_BOLD);
        h2.setTextColor(INK);
        h2.setPadding(0, dp(28), 0, dp(10));
        root.addView(h2);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        setContentView(scroll);

        save.setOnClickListener(v -> {
            String s = txt.getText().toString().trim();
            if (s.isEmpty()) { toast("A folha está vazia"); return; }
            notes.add(0, s);
            times.add(0, new long[]{System.currentTimeMillis()});
            saveNotes();
            txt.setText("");
            render();
            toast("Nota guardada");
        });
        copy.setOnClickListener(v -> copyText(txt.getText().toString()));
        share.setOnClickListener(v -> shareText(txt.getText().toString()));
        clear.setOnClickListener(v -> { txt.setText(""); toast("Folha limpa"); });
        mic.setOnClickListener(v -> toggle());

        loadNotes();
        render();
        setListening(false);
    }

    private Button btn(String label, boolean main) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        if (main) { g.setColor(PEN); b.setTextColor(Color.WHITE); }
        else { g.setColor(Color.TRANSPARENT); g.setStroke(dp(1.5f), Color.parseColor("#B9C7E6")); b.setTextColor(INK); }
        b.setBackground(g);
        b.setStateListAnimator(null);
        return b;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1);
        p.setMarginEnd(dp(6));
        return p;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void copyText(String s) {
        if (s.trim().isEmpty()) { toast("Nada para copiar"); return; }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("nota", s));
        toast("Copiado");
    }

    private void shareText(String s) {
        if (s.trim().isEmpty()) { toast("Nada para enviar"); return; }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, s);
        startActivity(Intent.createChooser(i, "Enviar nota"));
    }

    // ---------- voz ----------

    private void toggle() {
        if (want) { stopListening(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { fallbackIntent(); return; }
        want = true;
        begin();
    }

    private Intent recIntent() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        return i;
    }

    private void begin() {
        if (sr != null) { sr.destroy(); sr = null; }
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) { setListening(true); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float r) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onEvent(int t, Bundle p) {}
            public void onPartialResults(Bundle p) {
                ArrayList<String> r = p.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty()) live.setText(r.get(0));
            }
            public void onResults(Bundle p) {
                ArrayList<String> r = p.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                live.setText("");
                if (r != null && !r.isEmpty()) append(r.get(0));
                restartIfWanted();
            }
            public void onError(int e) {
                live.setText("");
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    want = false; setListening(false); status.setText("Microfone não autorizado");
                } else if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    want = false; setListening(false); status.setText("Sem internet para reconhecer a voz");
                } else if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        || e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT) {
                    restartIfWanted();
                } else {
                    want = false; setListening(false); status.setText("Erro no reconhecimento (" + e + ")");
                }
            }
        });
        try {
            sr.startListening(recIntent());
            setListening(true);
        } catch (Exception ex) {
            want = false; setListening(false); status.setText("Não consegui ligar o microfone");
        }
    }

    private void restartIfWanted() {
        if (want) h.postDelayed(() -> { if (want) begin(); }, 250);
        else setListening(false);
    }

    private void stopListening() {
        want = false;
        if (sr != null) { try { sr.stopListening(); } catch (Exception ignored) {} }
        setListening(false);
    }

    private void fallbackIntent() {
        try {
            Intent i = recIntent();
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Pode falar");
            startActivityForResult(i, REQ_INTENT);
        } catch (ActivityNotFoundException e) {
            status.setText("Este celular não tem reconhecimento de voz. Instale o app Google.");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_INTENT && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) append(r.get(0));
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] g) {
        super.onRequestPermissionsResult(req, p, g);
        if (req == REQ_MIC) {
            if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) toggle();
            else status.setText("Microfone não autorizado. Libere nas configurações do app.");
        }
    }

    private void setListening(boolean on) {
        mic.setAlpha(on ? 1f : 0.95f);
        mic.setScaleX(on ? 1.08f : 1f);
        mic.setScaleY(on ? 1.08f : 1f);
        mic.setContentDescription(on ? "Parar de gravar" : "Começar a gravar");
        status.setText(on ? "Ouvindo… toque de novo para parar" : "Toque para falar");
    }

    private void append(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        String v = txt.getText().toString();
        boolean cap = v.trim().isEmpty() || v.trim().matches("(?s).*[.!?]$");
        if (cap) s = s.substring(0, 1).toUpperCase(new Locale("pt", "BR")) + s.substring(1);
        String sep = v.isEmpty() || v.endsWith(" ") || v.endsWith("\n") ? "" : " ";
        txt.append(sep + s);
    }

    // ---------- notas ----------

    private void loadNotes() {
        notes.clear(); times.clear();
        try {
            JSONArray a = new JSONArray(prefs.getString("notas", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                notes.add(o.getString("text"));
                times.add(new long[]{o.getLong("t")});
            }
        } catch (Exception ignored) {}
    }

    private void saveNotes() {
        JSONArray a = new JSONArray();
        try {
            for (int i = 0; i < notes.size(); i++) {
                JSONObject o = new JSONObject();
                o.put("t", times.get(i)[0]);
                o.put("text", notes.get(i));
                a.put(o);
            }
        } catch (Exception ignored) {}
        prefs.edit().putString("notas", a.toString()).apply();
    }

    private void render() {
        list.removeAllViews();
        if (notes.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("Nenhuma nota ainda. Grave algo e toque em “Guardar”.");
            e.setTextColor(MUTE);
            list.addView(e);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("dd MMM, HH:mm", new Locale("pt", "BR"));
        for (int i = 0; i < notes.size(); i++) {
            final int idx = i;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.WHITE);
            g.setCornerRadius(dp(10));
            g.setStroke(dp(1), Color.parseColor("#B9C7E6"));
            card.setBackground(g);
            card.setPadding(dp(14), dp(12), dp(14), dp(10));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = dp(10);

            TextView t = new TextView(this);
            t.setText(f.format(new Date(times.get(i)[0])));
            t.setTextColor(MUTE);
            t.setTextSize(13);
            card.addView(t);
            TextView body = new TextView(this);
            body.setText(notes.get(i));
            body.setTextColor(INK);
            body.setTextSize(16);
            body.setPadding(0, dp(4), 0, dp(8));
            card.addView(body);

            LinearLayout acts = new LinearLayout(this);
            Button open = btn("Abrir", false), cp2 = btn("Copiar", false), del = btn("Apagar", false);
            acts.addView(open, weight());
            acts.addView(cp2, weight());
            acts.addView(del, weight());
            card.addView(acts);
            open.setOnClickListener(v -> { txt.setText(notes.get(idx)); txt.setSelection(txt.length()); });
            cp2.setOnClickListener(v -> copyText(notes.get(idx)));
            del.setOnClickListener(v -> {
                notes.remove(idx); times.remove(idx); saveNotes(); render(); toast("Nota apagada");
            });
            list.addView(card, cp);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (want) stopListening();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (sr != null) sr.destroy();
    }
}
