package com.mano.noise;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class Main extends Activity {
    static final int BG = Color.parseColor("#0C0A1F"), CARD = Color.parseColor("#1A1740"), TXT = Color.parseColor("#F3F0FF"), SUB = Color.parseColor("#9C97C9"), PINK = Color.parseColor("#FB7185");
    volatile boolean running; Thread th; TextView big, lvl, stat, btn; Graph graph; double min = 999, max = 0, sum = 0; long cnt = 0; float[] hist = new float[90];

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    GradientDrawable bg(int c, int r) { GradientDrawable g = new GradientDrawable(); g.setColor(c); g.setCornerRadius(dp(r)); return g; }
    TextView tv(String s, int size, int color, boolean bold) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); t.setGravity(Gravity.CENTER); return t; }
    LinearLayout.LayoutParams lp(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }
    static int color(double db) { return db < 50 ? Color.parseColor("#34D399") : db < 70 ? Color.parseColor("#FBBF24") : db < 85 ? Color.parseColor("#FB923C") : Color.parseColor("#F87171"); }
    static String level(double db) { return db < 40 ? "🤫 هادئ جداً" : db < 55 ? "🙂 هادئ" : db < 70 ? "🗣️ عادي (كلام)" : db < 85 ? "🔊 مرتفع ومزعج" : "⚠️ ضار لو طال التعرض"; }

    class Graph extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Graph(android.content.Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), dp(140)); }
        @Override protected void onDraw(Canvas c) { float bw = getWidth() / (float) hist.length; int H = getHeight();
            for (int i = 0; i < hist.length; i++) { float v = Math.max(0, Math.min(1, hist[i] / 110f)); p.setColor(hist[i] == 0 ? Color.parseColor("#26225A") : color(hist[i])); c.drawRoundRect(i * bw + 1, H - Math.max(dp(3), v * H), (i + 1) * bw - 1, H, 4, 4, p); } }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG); sv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16), dp(40), dp(16), dp(40)); sv.addView(c);
        TextView t = tv("🎚️ مقياس الضوضاء", 28, PINK, true); t.setGravity(Gravity.START); c.addView(t);
        TextView s = tv("قيّس ضجيج المكان حواليك لحظة بلحظة", 14, SUB, false); s.setGravity(Gravity.START); c.addView(s);
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(16), dp(24), dp(16), dp(20)); card.setBackground(bg(CARD, 24));
        big = tv("--", 72, TXT, true); card.addView(big); card.addView(tv("ديسيبل (تقريبي)", 13, SUB, false)); lvl = tv("اضغط ابدأ", 18, TXT, true); card.addView(lvl, lp(8)); c.addView(card, lp(16));
        graph = new Graph(this); LinearLayout gc = new LinearLayout(this); gc.setPadding(dp(12), dp(12), dp(12), dp(12)); gc.setBackground(bg(CARD, 20)); gc.addView(graph, new LinearLayout.LayoutParams(-1, -2)); c.addView(gc, lp(12));
        stat = tv("الأدنى: -   المتوسط: -   الأعلى: -", 14, TXT, true); c.addView(stat, lp(12));
        btn = tv("▶️ ابدأ القياس", 18, Color.BLACK, true); btn.setPadding(dp(16), dp(16), dp(16), dp(16)); btn.setBackground(bg(PINK, 20)); btn.setOnClickListener(v -> toggle()); c.addView(btn, lp(16));
        TextView n = tv("القيم تقريبية: ميكروفون الهاتف غير معاير، فالأرقام للمقارنة والتقدير فقط وليست لقياس رسمي. لا يتم تسجيل أو حفظ أي صوت.", 12, SUB, false); n.setGravity(Gravity.START); c.addView(n, lp(14));
        setContentView(sv);
    }

    void toggle() {
        if (running) { stop(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        start();
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) { if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) start(); else Toast.makeText(this, "لازم إذن الميكروفون للقياس", Toast.LENGTH_LONG).show(); }
    @Override protected void onPause() { super.onPause(); stop(); }

    void start() {
        min = 999; max = 0; sum = 0; cnt = 0; hist = new float[90]; running = true; btn.setText("⏹️ إيقاف"); btn.setBackground(bg(Color.parseColor("#3B3680"), 20)); btn.setTextColor(TXT);
        th = new Thread(() -> {
            int rate = 44100, buf = Math.max(AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 8192); AudioRecord ar = null;
            try { ar = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buf); ar.startRecording(); short[] d = new short[4410];
                while (running) { int n = ar.read(d, 0, d.length); if (n <= 0) continue; double s = 0; for (int i = 0; i < n; i++) s += d[i] * (double) d[i]; double rms = Math.sqrt(s / n); double db = Math.max(0, 20 * Math.log10(Math.max(rms, 1) / 32768.0) + 100);
                    final double v = db; runOnUiThread(() -> update(v)); }
            } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "تعذّر فتح الميكروفون", Toast.LENGTH_LONG).show()); running = false; }
            finally { if (ar != null) { try { ar.stop(); } catch (Exception e) {} ar.release(); } }
        }); th.start();
    }
    void stop() { running = false; if (btn != null) { btn.setText("▶️ ابدأ القياس"); btn.setBackground(bg(PINK, 20)); btn.setTextColor(Color.BLACK); } }

    void update(double db) {
        if (!running) return; min = Math.min(min, db); max = Math.max(max, db); sum += db; cnt++;
        System.arraycopy(hist, 1, hist, 0, hist.length - 1); hist[hist.length - 1] = (float) db; graph.invalidate();
        big.setText(String.valueOf(Math.round(db))); big.setTextColor(color(db)); lvl.setText(level(db));
        stat.setText("الأدنى: " + Math.round(min) + "   المتوسط: " + Math.round(sum / cnt) + "   الأعلى: " + Math.round(max));
    }
}
