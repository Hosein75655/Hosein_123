package com.example.offlinetts;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextToSpeech tts;
    private boolean isTtsReady = false;

    private LinearLayout loginLayout;
    private LinearLayout mainLayout;

    private EditText etInputText;
    private EditText etFileName;
    private TextView tvCharCount;
    private TextView tvSpeedLabel;
    private SeekBar sbSpeed;
    private Button btnPreview;
    private Button btnStop;
    private Button btnClear;
    private Button btnSaveAudio;
    private TextView tvStatus;

    private float currentSpeed = 1.0f;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private static final int COLOR_YELLOW = Color.parseColor("#FFD600");
    private static final int COLOR_RED = Color.parseColor("#D50000");
    private static final int COLOR_DARK_RED = Color.parseColor("#B71C1C");
    private static final int COLOR_BG = Color.parseColor("#FFFDE7");
    private static final int COLOR_TEXT_DARK = Color.parseColor("#212121");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        initTTS();

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        rootLayout.setBackgroundColor(COLOR_BG);

        buildLoginView();
        buildMainView();

        rootLayout.addView(loginLayout);
        rootLayout.addView(mainLayout);

        setContentView(rootLayout);
    }

    private void initTTS() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                Locale persian = new Locale("fa", "IR");
                int result = tts.setLanguage(persian);
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                isTtsReady = true;
            } else {
                Toast.makeText(MainActivity.this, "خطا در بارگذاری موتور گفتار", Toast.LENGTH_SHORT).show();
            }
        });

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                mainHandler.post(() -> tvStatus.setText("وضعیت: در حال پخش یا ذخیره..."));
            }

            @Override
            public void onDone(String utteranceId) {
                mainHandler.post(() -> {
                    if ("PREVIEW".equals(utteranceId)) {
                        tvStatus.setText("وضعیت: پایان پیش‌شنوایی");
                    } else if ("SAVE_AUDIO".equals(utteranceId)) {
                        tvStatus.setText("وضعیت: فایل با موفقیت ذخیره شد");
                    }
                });
            }

            @Override
            public void onError(String utteranceId) {
                mainHandler.post(() -> tvStatus.setText("وضعیت: خطا در اجرای عملیات"));
            }
        });
    }

    private void buildLoginView() {
        loginLayout = new LinearLayout(this);
        loginLayout.setOrientation(LinearLayout.VERTICAL);
        loginLayout.setGravity(Gravity.CENTER);
        loginLayout.setPadding(dp(24), dp(24), dp(24), dp(24));
        loginLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("مبدل متن به گفتار");
        tvTitle.setTextSize(26);
        tvTitle.setTextColor(COLOR_RED);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(0, 0, 0, dp(8));

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setText("تبدیل سریع متن آفلاین به صوت");
        tvSubtitle.setTextSize(14);
        tvSubtitle.setTextColor(COLOR_TEXT_DARK);
        tvSubtitle.setGravity(Gravity.CENTER);
        tvSubtitle.setPadding(0, 0, 0, dp(32));

        Button btnEnter = createStyledButton("ورود به برنامه", COLOR_YELLOW, COLOR_DARK_RED);
        btnEnter.setOnClickListener(v -> {
            loginLayout.setVisibility(View.GONE);
            mainLayout.setVisibility(View.VISIBLE);
        });

        loginLayout.addView(tvTitle);
        loginLayout.addView(tvSubtitle);
        loginLayout.addView(btnEnter);
    }

    private void buildMainView() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dp(20), dp(20), dp(20), dp(20));
        mainLayout.setVisibility(View.GONE);

        TextView tvHeader = new TextView(this);
        tvHeader.setText("تبدیل متن به فایل صوتی");
        tvHeader.setTextSize(20);
        tvHeader.setTextColor(COLOR_RED);
        tvHeader.setGravity(Gravity.CENTER);
        tvHeader.setPadding(0, dp(8), 0, dp(16));
        mainLayout.addView(tvHeader);

        etInputText = new EditText(this);
        etInputText.setHint("متن مورد نظر خود را اینجا وارد کنید...");
        etInputText.setLines(5);
        etInputText.setGravity(Gravity.TOP | Gravity.START);
        etInputText.setPadding(dp(12), dp(12), dp(12), dp(12));
        etInputText.setBackground(createBoxDrawable(Color.WHITE, COLOR_RED, 2, 8));
        etInputText.setTextColor(COLOR_TEXT_DARK);
        mainLayout.addView(etInputText);

        tvCharCount = new TextView(this);
        tvCharCount.setText("تعداد حروف: 0 | تعداد کلمات: 0");
        tvCharCount.setTextSize(12);
        tvCharCount.setTextColor(Color.GRAY);
        tvCharCount.setPadding(0, dp(6), 0, dp(14));
        mainLayout.addView(tvCharCount);

        etInputText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateTextCounts(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        etFileName = new EditText(this);
        etFileName.setHint("نام فایل خروجی (اختیاری)");
        etFileName.setSingleLine(true);
        etFileName.setPadding(dp(12), dp(10), dp(12), dp(10));
        etFileName.setBackground(createBoxDrawable(Color.WHITE, COLOR_YELLOW, 2, 8));
        etFileName.setTextColor(COLOR_TEXT_DARK);
        mainLayout.addView(etFileName);

        tvSpeedLabel = new TextView(this);
        tvSpeedLabel.setText("سرعت خواندن: 1.0x");
        tvSpeedLabel.setTextColor(COLOR_TEXT_DARK);
        tvSpeedLabel.setPadding(0, dp(14), 0, dp(4));
        mainLayout.addView(tvSpeedLabel);

        sbSpeed = new SeekBar(this);
        sbSpeed.setMax(20);
        sbSpeed.setProgress(10);
        sbSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float val = 0.5f + (progress / 20.0f) * 1.5f;
                currentSpeed = Math.round(val * 10.0f) / 10.0f;
                tvSpeedLabel.setText("سرعت خواندن: " + currentSpeed + "x");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        mainLayout.addView(sbSpeed);

        LinearLayout playControls = new LinearLayout(this);
        playControls.setOrientation(LinearLayout.HORIZONTAL);
        playControls.setGravity(Gravity.CENTER);
        playControls.setPadding(0, dp(12), 0, dp(12));

        btnPreview = createStyledButton("پیش‌شنوایی", COLOR_YELLOW, COLOR_DARK_RED);
        btnStop = createStyledButton("توقف", COLOR_RED, Color.WHITE);
        btnClear = createStyledButton("پاک کردن", Color.LTGRAY, COLOR_TEXT_DARK);

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        btnParams.setMargins(dp(4), 0, dp(4), 0);
        btnPreview.setLayoutParams(btnParams);
        btnStop.setLayoutParams(btnParams);
        btnClear.setLayoutParams(btnParams);

        playControls.addView(btnPreview);
        playControls.addView(btnStop);
        playControls.addView(btnClear);
        mainLayout.addView(playControls);

        btnSaveAudio = createStyledButton("دریافت فایل صوتی", COLOR_RED, COLOR_YELLOW);
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        saveParams.setMargins(0, dp(6), 0, dp(16));
        btnSaveAudio.setLayoutParams(saveParams);
        mainLayout.addView(btnSaveAudio);

        tvStatus = new TextView(this);
        tvStatus.setText("وضعیت: آماده");
        tvStatus.setTextColor(COLOR_TEXT_DARK);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, dp(4), 0, dp(24));
        mainLayout.addView(tvStatus);

        setupActions();
    }

    private void updateTextCounts(String text) {
        int chars = text.length();
        String trimmed = text.trim();
        int words = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        tvCharCount.setText("تعداد حروف: " + chars + " | تعداد کلمات: " + words);
    }

    private void setupActions() {
        btnPreview.setOnClickListener(v -> {
            String text = etInputText.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "لطفاً ابتدا متنی بنویسید", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!isTtsReady) {
                Toast.makeText(this, "موتور صوتی هنوز آماده نیست", Toast.LENGTH_SHORT).show();
                return;
            }
            tts.setSpeechRate(currentSpeed);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "PREVIEW");
        });

        btnStop.setOnClickListener(v -> {
            if (tts != null && tts.isSpeaking()) {
                tts.stop();
                tvStatus.setText("وضعیت: متوقف شد");
            }
        });

        btnClear.setOnClickListener(v -> {
            etInputText.setText("");
            etFileName.setText("");
            tvStatus.setText("وضعیت: متن پاک شد");
        });

        btnSaveAudio.setOnClickListener(v -> saveTextToAudioFile());
    }

    private void saveTextToAudioFile() {
        String text = etInputText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "متنی برای تبدیل وجود ندارد", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!isTtsReady) {
            Toast.makeText(this, "موتور صوتی آماده نیست", Toast.LENGTH_SHORT).show();
            return;
        }

        String rawName = etFileName.getText().toString().trim();
        if (rawName.isEmpty()) {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            rawName = "Audio_" + timeStamp;
        }
        final String finalName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");

        tts.setSpeechRate(currentSpeed);

        File tempFile = new File(getExternalFilesDir(null), finalName + ".wav");

        HashMap<String, String> params = new HashMap<>();
        params.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "SAVE_AUDIO");

        int res = tts.synthesizeToFile(text, params, tempFile.getAbsolutePath());
        if (res == TextToSpeech.SUCCESS) {
            tvStatus.setText("وضعیت: در حال تولید و انتقال فایل صوتی...");
            mainHandler.postDelayed(() -> copyToMusicFolder(tempFile, finalName + ".wav"), 2500);
        } else {
            Toast.makeText(this, "خطا در ایجاد فایل صوتی", Toast.LENGTH_SHORT).show();
        }
    }

    private void copyToMusicFolder(File srcFile, String outName) {
        if (!srcFile.exists()) {
            tvStatus.setText("وضعیت: فایل صوتی تولید نشد (توسط موتور پشتیبانی نشد)");
            return;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, outName);
                values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/OfflineTTS");

                Uri uri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    try (OutputStream out = getContentResolver().openOutputStream(uri);
                         FileInputStream in = new FileInputStream(srcFile)) {
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                        }
                    }
                    tvStatus.setText("ذخیره شد در: Music/OfflineTTS/" + outName);
                    Toast.makeText(this, "فایل در پوشه Music ذخیره شد", Toast.LENGTH_LONG).show();
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "OfflineTTS");
                if (!dir.exists()) dir.mkdirs();
                File dst = new File(dir, outName);

                try (FileInputStream in = new FileInputStream(srcFile);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                }
                tvStatus.setText("ذخیره شد: " + dst.getAbsolutePath());
                Toast.makeText(this, "فایل صوتی ذخیره شد", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            tvStatus.setText("خطا در انتقال فایل صوتی");
        }
    }

    private Button createStyledButton(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(textColor);
        btn.setTextSize(15);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(10));
        btn.setBackground(bg);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            btn.setElevation(dp(4));
        }

        btn.setPadding(dp(16), dp(10), dp(16), dp(10));
        return btn;
    }

    private GradientDrawable createBoxDrawable(int bgColor, int strokeColor, int strokeDp, int cornerDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(cornerDp));
        gd.setStroke(dp(strokeDp), strokeColor);
        return gd;
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return (int) (value * density + 0.5f);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
