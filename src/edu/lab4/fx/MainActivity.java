package edu.lab4.fx;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.graphics.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.math.*;
import java.net.*;
import java.time.*;
import java.util.*;

public final class MainActivity extends Activity {
    static final String SOURCE = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-hist-90d.xml";
    static final int INK = 0xff183443, TEAL = 0xff006f68;
    LinearLayout body;
    SharedPreferences prefs;
    Spinner left, right;
    TextView status, output;
    Button refresh, convert;
    EditText input;
    Market market;
    int period;
    boolean busy;
    String note = "", from = "EUR", to = "USD", amount = "1";

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("market", MODE_PRIVATE);
        if (saved != null) {
            from = saved.getString("from", from); to = saved.getString("to", to);
            amount = saved.getString("amount", amount); period = saved.getInt("period");
        }
        try {
            String cached = prefs.getString("xml", "");
            if (!cached.isEmpty()) market = Market.parse(cached.getBytes("UTF-8"));
        } catch (Exception ignored) { note = "Кэш повреждён."; }
        if (market != null) note = "Сохранённые данные";
        render();
        load();
    }
    void remember() {
        if (period == 0 && input != null) {
            amount = input.getText().toString();
            from = left.getSelectedItem().toString(); to = right.getSelectedItem().toString();
        }
    }
    @Override public void onSaveInstanceState(Bundle b) {
        remember(); super.onSaveInstanceState(b);
        b.putString("from", from); b.putString("to", to); b.putString("amount", amount); b.putInt("period", period);
    }
    int dp(int v) { return Math.round(getResources().getDisplayMetrics().density * v); }
    TextView label(String s, int size) {
        TextView v = new TextView(this);
        v.setText(s); v.setTextSize(size); v.setTextColor(INK); v.setPadding(0,dp(6),0,dp(5)); body.addView(v);
        return v;
    }
    Button button(String title, View.OnClickListener action) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false);
        b.setOnClickListener(action); body.addView(b); return b;
    }
    Spinner currency(String caption, String selected) {
        label(caption, 15);
        Spinner s = new Spinner(this);
        ArrayAdapter<String> options = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Market.CODES);
        s.setAdapter(options); s.setSelection(Market.CODES.indexOf(selected)); body.addView(s); return s;
    }
    void navigate(int target) { remember(); period = target; render(); }
    @Override public void onBackPressed() { if (period != 0) navigate(0); else super.onBackPressed(); }
    static String fmt(BigDecimal x) { return x.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    void render() {
        ScrollView page = new ScrollView(this);
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(20),dp(20),dp(24)); page.addView(body); setContentView(page);
        label(period == 0 ? "Конвертер валют" : "Динамика за " + period + " дней", 27);
        status = label("", 14); updateStatus();
        if (period == 0) {
            label("Сумма", 15); input = new EditText(this); input.setSingleLine(true);
            input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setText(amount); body.addView(input);
            left = currency("Из валюты", from); right = currency("В валюту", to);
            convert = button("Конвертировать", v -> calculate());
            convert.setEnabled(market != null);
            output = label("", 22);
            android.text.TextWatcher watcher = new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                public void onTextChanged(CharSequence s,int start,int before,int count) {
                    output.setText("");
                    convert.setEnabled(market != null && s.toString().trim().length() > 0);
                }
                public void afterTextChanged(android.text.Editable s) {}
            };
            input.addTextChangedListener(watcher);
            convert.setEnabled(market != null && !amount.trim().isEmpty());
            AdapterView.OnItemSelectedListener changed = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> p) { output.setText(""); }
                public void onItemSelected(AdapterView<?> p, View v, int position, long id) { output.setText(""); }
            };
            left.setOnItemSelectedListener(changed); right.setOnItemSelectedListener(changed);
            button("Сравнение за 7 дней", v -> navigate(7));
            button("Сравнение за 30 дней", v -> navigate(30));
        } else {
            label("1 " + from + " в " + to, 18);
            if (market != null) {
                LocalDate end = LocalDate.now(ZoneOffset.UTC);
                TreeMap<LocalDate,BigDecimal> series = market.period(period, end, from, to);
                if (series.isEmpty()) label("За выбранный период публикаций нет",16);
                else {
                    Market.Stats s = new Market.Stats(series);
                    body.addView(new Chart(series), -1, dp(190));
                    label(series.firstKey() + " — " + series.lastKey() + "  ·  Публикаций: " + series.size(),14);
                    label("Минимум   " + fmt(s.min) + "\nМаксимум   " + fmt(s.max) + "\nСреднее   " + fmt(s.mean),17);
                    label(s.trend() + "   " + fmt(s.change) + " " + to + "   (" + fmt(s.percent) + "%)",18);
                }
            }
            button("К конвертеру", v -> navigate(0));
        }
        refresh = button("Обновить курсы", v -> load()); refresh.setEnabled(!busy);
    }

    void calculate() {
        remember();
        try {
            BigDecimal value = Market.amount(amount).multiply(market.rate(market.days.lastKey(),from,to));
            output.setText(fmt(value) + " " + to);
        } catch (IllegalArgumentException e) { output.setText(""); input.setError(e.getMessage()); }
    }

    void updateStatus() {
        String date = market == null ? "" : " · " + market.days.lastKey();
        status.setText("Европейский центральный банк" + date + "\n" + (busy ? "Обновление…" : note));
    }
    void load() {
        if (busy) return;
        busy = true; refresh.setEnabled(false); updateStatus();
        new Thread(() -> {
            Market loaded = null;
            String message;
            try {
                HttpURLConnection c = (HttpURLConnection)new URL(SOURCE).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(12000);
                try (InputStream stream = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = stream.read(buffer)) != -1) {
                        out.write(buffer,0,n);
                        if (out.size() > 2000000) throw new IOException("Ответ слишком большой");
                    }
                    byte[] bytes = out.toByteArray(); loaded = Market.parse(bytes);
                    boolean stored = prefs.edit().putString("xml", new String(bytes,"UTF-8")).commit();
                    message = stored ? "Курсы обновлены" : "Данные получены. Запись в кэш не удалась";
                } finally { c.disconnect(); }
            } catch (Exception e) {
                message = "Не удалось получить курсы. " + (market == null ? "Проверьте сеть и повторите запрос." : "Показаны сохранённые данные.");
            }
            final Market result = loaded; final String text = message;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                remember(); if (result != null) market = result;
                note = text; busy = false; render();
            });
        }).start();
    }

    final class Chart extends View {
        final TreeMap<LocalDate,BigDecimal> points;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Chart(TreeMap<LocalDate,BigDecimal> values) { super(MainActivity.this); points = values; setContentDescription("График курса " + from + " к " + to); }
        @Override protected void onDraw(Canvas canvas) {
            float pad = dp(12), width = getWidth()-2*pad, height = getHeight()-2*pad;
            double min = Collections.min(points.values()).doubleValue(), max = Collections.max(points.values()).doubleValue();
            long start = points.firstKey().toEpochDay(), span = Math.max(1, points.lastKey().toEpochDay()-start);
            float px=0, py=0; boolean first=true;
            paint.setColor(0xffdbe6e5); canvas.drawColor(0xfff4f8f7);
            for(int i=0;i<3;i++) canvas.drawLine(pad,pad+height*i/2,pad+width,pad+height*i/2,paint);
            paint.setColor(TEAL); paint.setStrokeWidth(dp(2));
            for(Map.Entry<LocalDate,BigDecimal> p:points.entrySet()) {
                float x=pad+width*(p.getKey().toEpochDay()-start)/span;
                float y=pad+height*(max==min ? 0.5f : (float)((max-p.getValue().doubleValue())/(max-min)));
                if(!first) canvas.drawLine(px,py,x,y,paint);
                canvas.drawCircle(x,y,dp(2),paint); px=x; py=y; first=false;
            }
        }
    }
}
