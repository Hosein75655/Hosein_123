package com.example.offlinetts;

import android.app.Activity;
import android.content.ContentValues;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private EditText etText;
    private EditText etFileName;
    private TextView tvStatus;
    private TextView tvCharCount;
    private TextView tvWordCount;
    private Button btnGenerate;
    private Button btnPlayAudio;
    private Button btnDownloadAudio;
    private Button btnClear;

    private MediaPlayer mediaPlayer;
    private File tempAudioFile;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isGenerating = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupUI();
    }

    private void setupUI() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.parseColor("#FFFDF0")); // زرد بسیار ملایم

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        // عنوان بالا
        TextView tvTitle = new TextView(this);
        tvTitle.setText("تبدیل متن به گفتار آنلاین (فارسی)");
        tvTitle.setTextSize(20);
        tvTitle.setTextColor(Color.parseColor("#B71C1C")); // قرمز تیره
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(0, 0, 0, dp(16));
        root.addView(tvTitle);

        // کادر ورودی متن
        etText = new EditText(this);
        etText.setHint("متن فارسی خود را اینجا بنویسید...");
        etText.setGravity(Gravity.TOP | Gravity.RIGHT);
        etText.setMinLines(5);
        etText.setTextColor(Color.BLACK);
        etText.setBackground(createBoxDrawable(Color.WHITE, Color.parseColor("#EF5350")));
        etText.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.addView(etText);

        // شمارنده حروف و کلمات
        LinearLayout counterLayout = new LinearLayout(this);
        counterLayout.setOrientation(LinearLayout.HORIZONTAL);
        counterLayout.setGravity(Gravity.RIGHT);
        counterLayout.setPadding(0, dp(6), 0, dp(12));

        tvCharCount = new TextView(this);
        tvCharCount.setText("حروف: ۰");
        tvCharCount.setTextColor(Color.DKGRAY);
        tvCharCount.setTextSize(12);

        tvWordCount = new TextView(this);
        tvWordCount.setText("  |  کلمات: ۰");
        tvWordCount.setTextColor(Color.DKGRAY);
        tvWordCount.setTextSize(12);

        counterLayout.addView(tvCharCount);
        counterLayout.addView(tvWordCount);
        root.addView(counterLayout);

        etText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateCounts(s.toString());
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        // فیلد نام فایل
        etFileName = new EditText(this);
        etFileName.setHint("نام فایل صوتی (مثلاً: voice1)");
        etFileName.setGravity(Gravity.RIGHT);
        etFileName.setTextColor(Color.BLACK);
        etFileName.setBackground(createBoxDrawable(Color.WHITE, Color.parseColor("#FFCA28")));
        etFileName.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(etFileName);

        // وضعیت
        tvStatus = new TextView(this);
        tvStatus.setText("وضعیت: آماده دریافت متن (اینترنت را متصل کنید)");
        tvStatus.setTextSize(13);
        tvStatus.setTextColor(Color.parseColor("#C62828"));
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, dp(14), 0, dp(14));
        root.addView(tvStatus);

        // دکمه تولید فایل صوتی
        btnGenerate = createStyledButton("تولید فایل صوتی آنلاین", Color.parseColor("#D32F2F"), Color.WHITE);
        root.addView(btnGenerate);

        // دکمه پخش صدای تولید شده
        btnPlayAudio = createStyledButton("▶ شنیدن صدای تولید شده", Color.parseColor("#F57F17"), Color.WHITE);
        btnPlayAudio.setVisibility(View.GONE);
        root.addView(btnPlayAudio);

        // دکمه ذخیره / دانلود فایل
        btnDownloadAudio = createStyledButton("⬇ ذخیره در حافظه گوشی (دانلود)", Color.parseColor("#2E7D32"), Color.WHITE);
        btnDownloadAudio.setVisibility(View.GONE);
        root.addView(btnDownloadAudio);

        // دکمه پاک کردن متن
        btnClear = createStyledButton("پاک کردن متن", Color.parseColor("#EEEEEE"), Color.parseColor("#333333"));
        root.addView(btnClear);

        scrollView.addView(root);
        setContentView(scrollView);

        // لیسنرها
        btnGenerate.setOnClickListener(v -> generateOnlineAudio());
        btnPlayAudio.setOnClickListener(v -> playGeneratedAudio());
        btnDownloadAudio.setOnClickListener(v -> saveAudioToDevice());
        btnClear.setOnClickListener(v -> {
            etText.setText("");
            stopPlayback();
            btnPlayAudio.setVisibility(View.GONE);
            btnDownloadAudio.setVisibility(View.GONE);
            tvStatus.setText("وضعیت: متن پاک شد.");
        });
    }

    private void updateCounts(String text) {
        int chars = text.length();
        String trimmed = text.trim();
        int words = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        tvCharCount.setText("حروف: " + chars);
        tvWordCount.setText("  |  کلمات: " + words);
    }

    private void generateOnlineAudio() {
        if (isGenerating) return;

        String text = etText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "لطفاً متنی برای تبدیل وارد کنید", Toast.LENGTH_SHORT).show();
            return;
        }

        stopPlayback();
        btnPlayAudio.setVisibility(View.GONE);
        btnDownloadAudio.setVisibility(View.GONE);
        isGenerating = true;
        btnGenerate.setEnabled(false);
        tvStatus.setText("وضعیت: در حال اتصال و دریافت فایل صوتی باکیفیت...");

        // درخواست آنلاین در Thread پس‌زمینه
        new Thread(() -> {
            boolean success = false;
            try {
                // استفاده از سرویس آنلاین Google TTS با زبان فارسی fa-IR
                String encodedText = URLEncoder.encode(text, "UTF-8");
                String urlString = "https://translate.google.com/translate_tts?ie=UTF-8&q=" 
                                   + encodedText + "&tl=fa&client=tw-ob";

                URL url = new URL(urlString);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);

                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    tempAudioFile = new File(getCacheDir(), "preview_audio.mp3");
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream out = new FileOutputStream(tempAudioFile)) {
                        byte[] buffer = new byte[4096];
                        int bytesRead;
                        while ((bytesRead = in.read(buffer)) != -1) {
                            out.write(buffer, 0, bytesRead);
                        }
                    }
                    if (tempAudioFile.exists() && tempAudioFile.length() > 0) {
                        success = true;
                    }
                }
                conn.disconnect();
            } catch (Exception e) {
                success = false;
            }

            final boolean isOk = success;
            mainHandler.post(() -> {
                isGenerating = false;
                btnGenerate.setEnabled(true);
                if (isOk) {
                    tvStatus.setText("وضعیت: صدا با موفقیت ساخته شد! می‌توانید گوش دهید یا دانلود کنید.");
                    btnPlayAudio.setVisibility(View.VISIBLE);
                    btnDownloadAudio.setVisibility(View.VISIBLE);
                } else {
                    tvStatus.setText("خطا: ارتباط برقرار نشد. لطفاً اینترنت خود را چک کنید.");
                    Toast.makeText(MainActivity.this, "خطا در دریافت صدا. اینترنت را بررسی کنید.", Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void playGeneratedAudio() {
        if (tempAudioFile == null || !tempAudioFile.exists()) {
            Toast.makeText(this, "فایل صوتی آماده نیست", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            stopPlayback();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(tempAudioFile.getAbsolutePath());
            mediaPlayer.setOnCompletionListener(mp -> {
                tvStatus.setText("وضعیت: پخش صدا به پایان رسید.");
                btnPlayAudio.setText("▶ شنیدن دوباره");
            });
            mediaPlayer.prepare();
            mediaPlayer.start();
            tvStatus.setText("وضعیت: در حال پخش صدای تولید شده...");
            btnPlayAudio.setText("⏸ توقف پخش");
            btnPlayAudio.setOnClickListener(v -> stopPlayback());
        } catch (Exception e) {
            Toast.makeText(this, "خطا در پخش فایل صوتی", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPlayback() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
        btnPlayAudio.setText("▶ شنیدن صدای تولید شده");
        btnPlayAudio.setOnClickListener(v -> playGeneratedAudio());
    }

    private void saveAudioToDevice() {
        if (tempAudioFile == null || !tempAudioFile.exists()) {
            Toast.makeText(this, "فایل صوتی برای ذخیره وجود ندارد", Toast.LENGTH_SHORT).show();
            return;
        }

        String rawName = etFileName.getText().toString().trim();
        if (rawName.isEmpty()) {
            rawName = "persian_voice_" + System.currentTimeMillis();
        }
        if (!rawName.toLowerCase().endsWith(".mp3")) {
            rawName = rawName + ".mp3";
        }
        final String finalFileName = rawName;

        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Audio.Media.DISPLAY_NAME, finalFileName);
            values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC);
            }

            Uri uri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
            if (uri != null) {
                try (InputStream in = new java.io.FileInputStream(tempAudioFile);
                     OutputStream out = getContentResolver().openOutputStream(uri)) {
                    byte[] buf = new byte[4096];
                    int len;
                    while ((len = in.read(buf)) > 0) {
                        out.write(buf, 0, len);
                    }
                }
                Toast.makeText(this, "فایل در پوشه Music با نام " + finalFileName + " ذخیره شد ✅", Toast.LENGTH_LONG).show();
                tvStatus.setText("وضعیت: ذخیره شد (" + finalFileName + ")");
            } else {
                Toast.makeText(this, "خطا در ایجاد فایل در حافظه", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "خطا در ذخیره فایل: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPlayback();
    }

    private Button createStyledButton(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(textColor);
        btn.setTextSize(14);

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(8));
        btn.setBackground(gd);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(6), 0, dp(6));
        btn.setLayoutParams(params);
        return btn;
    }

    private GradientDrawable createBoxDrawable(int bgColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setStroke(dp(1), strokeColor);
        gd.setCornerRadius(dp(8));
        return gd;
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
