package com.example.offlinetts;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.InputType;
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
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int CREATE_FILE_REQUEST_CODE = 4040;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LinearLayout rootContainer;
    private EditText etInputText;
    private EditText etFileName;
    private TextView tvWordCount;
    private TextView tvStatus;
    private Button btnPlayPreview;
    private Button btnExportAudio;

    private TextToSpeech tts;
    private boolean isTtsReady = false;
    private boolean isPlaying = false;
    private float speechRate = 1.0f;
    private float speechPitch = 1.0f;

    private boolean isMainScreen = false;
    private String textToProcess = "";
    private Uri targetUserUri;
    private File tempWavFile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        // تم پس‌زمینه زرد به قرمز حرفه‌ای
        scrollView.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFC107, 0xFFFF5722, 0xFFB71C1C}
        ));

        rootContainer = new LinearLayout(this);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.setGravity(Gravity.CENTER);
        rootContainer.setPadding(dp(20), dp(20), dp(20), dp(20));

        scrollView.addView(rootContainer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        setContentView(scrollView);

        renderLoginView();
        initTextToSpeech();
    }

    private void initTextToSpeech() {
        tts = new TextToSpeech(this, this);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                mainHandler.post(() -> {
                    if ("TTS_PLAY".equals(utteranceId)) {
                        isPlaying = true;
                        if (btnPlayPreview != null) btnPlayPreview.setText("توقف پخش ⏹");
                    }
                });
            }

            @Override
            public void onDone(String utteranceId) {
                mainHandler.post(() -> {
                    if ("TTS_PLAY".equals(utteranceId)) {
                        isPlaying = false;
                        if (btnPlayPreview != null) btnPlayPreview.setText("پیش‌شنوایی (پخش صدا) ▶");
                    }
                });

                if ("TTS_SAVE".equals(utteranceId)) {
                    copyTempFileToUserStorage();
                }
            }

            @Override
            public void onError(String utteranceId) {
                mainHandler.post(() -> {
                    isPlaying = false;
                    setExportLoading(false);
                    if (btnPlayPreview != null) btnPlayPreview.setText("پیش‌شنوایی (پخش صدا) ▶");
                    showToast("خطا در خواندن یا پردازش صوت!");
                });
            }
        });
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            Locale persian = new Locale("fa", "IR");
            int langResult = tts.setLanguage(persian);

            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }

            // انتخاب اولویت صدای آفلاین
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice v : voices) {
                    if (v.getLocale() != null && "fa".equalsIgnoreCase(v.getLocale().getLanguage())) {
                        if (!v.isNetworkConnectionRequired()) {
                            tts.setVoice(v);
                            break;
                        }
                    }
                }
            }
            isTtsReady = true;
        } else {
            showToast("راه‌اندازی موتور صوتی ناموفق بود!");
        }
    }

    // ==========================================
    // ۱ و ۲. صفحه ورود زرد و قرمز
    // ==========================================
    private void renderLoginView() {
        isMainScreen = false;
        rootContainer.removeAllViews();

        LinearLayout card = createCardLayout();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(24), dp(36), dp(24), dp(36));

        TextView iconTv = new TextView(this);
        iconTv.setText("🎙️");
        iconTv.setTextSize(48);
        iconTv.setGravity(Gravity.CENTER);
        card.addView(iconTv);

        TextView title = new TextView(this);
        title.setText("صدا ساز هوشمند");
        title.setTextSize(28);
        title.setTextColor(0xFFB71C1C);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, dp(4));
        card.addView(title);

        TextView subTitle = new TextView(this);
        subTitle.setText("تبدیل حرفه‌ای متن به فایل صوتی آفلاین");
        subTitle.setTextSize(14);
        subTitle.setTextColor(0xFF616161);
        subTitle.setGravity(Gravity.CENTER);
        subTitle.setPadding(0, 0, 0, dp(30));
        card.addView(subTitle);

        Button btnEnter = createModernButton("ورود به برنامه  ➜", 0xFFD32F2F, Color.WHITE);
        btnEnter.setOnClickListener(v -> renderMainView());
        card.addView(btnEnter, matchWidth());

        rootContainer.addView(card, matchWidth());
    }

    // ==========================================
    // ۳ و ۴ و ۵. صفحه اصلی با تمام امکانات
    // ==========================================
    private void renderMainView() {
        isMainScreen = true;
        rootContainer.removeAllViews();

        LinearLayout card = createCardLayout();
        card.setPadding(dp(20), dp(20), dp(20), dp(20));

        TextView header = new TextView(this);
        header.setText("متن خود را بنویسید");
        header.setTextSize(20);
        header.setTextColor(0xFFB71C1C);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setGravity(Gravity.RIGHT);
        card.addView(header, matchWidth());

        // کادر متن در میانه صفحه (مشخصه ۴)
        etInputText = new EditText(this);
        etInputText.setHint("متن فارسی یا انگلیسی دلخواه خود را در اینجا بنویسید یا الصاق (Paste) کنید...");
        etInputText.setHintTextColor(0xFF9E9E9E);
        etInputText.setTextColor(0xFF212121);
        etInputText.setTextSize(16);
        etInputText.setGravity(Gravity.TOP | Gravity.RIGHT);
        etInputText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etInputText.setMinLines(6);
        etInputText.setPadding(dp(14), dp(14), dp(14), dp(14));

        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(0xFFF5F5F5);
        inputBg.setCornerRadius(dp(14));
        inputBg.setStroke(dp(1), 0xFFFFCA28);
        etInputText.setBackground(inputBg);

        LinearLayout.LayoutParams etParams = matchWidth();
        etParams.topMargin = dp(12);
        card.addView(etInputText, etParams);

        // آمار شمارش کلمات و حروف + دکمه پاکسازی
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setPadding(0, dp(6), 0, dp(12));

        Button btnClear = new Button(this);
        btnClear.setText("پاک کردن");
        btnClear.setTextSize(12);
        btnClear.setTextColor(0xFFD32F2F);
        btnClear.setBackgroundColor(Color.TRANSPARENT);
        btnClear.setOnClickListener(v -> etInputText.setText(""));
        statsRow.addView(btnClear);

        tvWordCount = new TextView(this);
        tvWordCount.setText("تعداد حروف: ۰  |  کلمات: ۰");
        tvWordCount.setTextColor(0xFF757575);
        tvWordCount.setTextSize(12);
        tvWordCount.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tvCountParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        statsRow.addView(tvWordCount, tvCountParams);

        card.addView(statsRow, matchWidth());

        etInputText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateTextStats(s.toString());
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        // تنظیمات سرعت خواندن
        TextView speedLabel = new TextView(this);
        speedLabel.setText("سرعت خواندن گوینده:");
        speedLabel.setTextSize(13);
        speedLabel.setTextColor(0xFF424242);
        speedLabel.setGravity(Gravity.RIGHT);
        card.addView(speedLabel, matchWidth());

        SeekBar speedBar = new SeekBar(this);
        speedBar.setMax(20);
        speedBar.setProgress(10); // پیش‌فرض ۱.۰
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speechRate = Math.max(0.4f, progress / 10.0f);
                if (tts != null) tts.setSpeechRate(speechRate);
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        card.addView(speedBar, matchWidth());

        // کادر نام فایل صوتی
        etFileName = new EditText(this);
        etFileName.setHint("نام فایل صوتی خروجی (مثلاً: voice_audio)");
        etFileName.setHintTextColor(0xFFAAAAAA);
        etFileName.setTextColor(0xFF212121);
        etFileName.setTextSize(14);
        etFileName.setText("speech_audio");
        etFileName.setSingleLine(true);
        etFileName.setGravity(Gravity.RIGHT);
        etFileName.setPadding(dp(12), dp(10), dp(12), dp(10));

        GradientDrawable nameBg = new GradientDrawable();
        nameBg.setColor(0xFFFAFAFA);
        nameBg.setCornerRadius(dp(10));
        nameBg.setStroke(dp(1), 0xFFE0E0E0);
        etFileName.setBackground(nameBg);

        LinearLayout.LayoutParams nameParams = matchWidth();
        nameParams.topMargin = dp(14);
        nameParams.bottomMargin = dp(14);
        card.addView(etFileName, nameParams);

        // دکمه پیش‌شنوایی (Play / Preview)
        btnPlayPreview = createModernButton("پیش‌شنوایی (پخش صدا) ▶", 0xFFFFB300, 0xFF3E2723);
        btnPlayPreview.setOnClickListener(v -> togglePlayPreview());
        card.addView(btnPlayPreview, matchWidth());

        View btnSpace = new View(this);
        card.addView(btnSpace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));

        // کلید دریافت فایل صوتی (مشخصه ۵ و ۶)
        btnExportAudio = createModernButton("دریافت فایل صوتی 💾", 0xFFD32F2F, Color.WHITE);
        btnExportAudio.setOnClickListener(v -> startExportFlow());
        card.addView(btnExportAudio, matchWidth());

        tvStatus = new TextView(this);
        tvStatus.setTextSize(13);
        tvStatus.setTextColor(0xFF2E7D32);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, dp(12), 0, 0);
        card.addView(tvStatus, matchWidth());

        rootContainer.addView(card, matchWidth());
    }

    private void updateTextStats(String text) {
        int charCount = text.length();
        String trimmed = text.trim();
        int wordCount = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        if (tvWordCount != null) {
            tvWordCount.setText("تعداد حروف: " + charCount + "  |  کلمات: " + wordCount);
        }
    }

    private void togglePlayPreview() {
        String text = etInputText.getText().toString().trim();
        if (text.isEmpty()) {
            showToast("لطفاً ابتدا متنی بنویسید!");
            return;
        }

        if (isPlaying) {
            if (tts != null) tts.stop();
            isPlaying = false;
            btnPlayPreview.setText("پیش‌شنوایی (پخش صدا) ▶");
            return;
        }

        if (tts != null && isTtsReady) {
            tts.setSpeechRate(speechRate);
            tts.setPitch(speechPitch);
            Bundle params = new Bundle();
            params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "TTS_PLAY");
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "TTS_PLAY");
        }
    }

    private void startExportFlow() {
        String text = etInputText.getText().toString().trim();
        if (text.isEmpty()) {
            showToast("لطفاً ابتدا متنی بنویسید!");
            return;
        }

        if (!isTtsReady || tts == null) {
            showToast("موتور صوتی در دسترس نیست!");
            return;
        }

        textToProcess = text;
        String fileName = etFileName.getText().toString().trim();
        if (fileName.isEmpty()) {
            fileName = "audio_tts";
        }
        if (!fileName.endsWith(".wav")) {
            fileName += ".wav";
        }

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/wav");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);

        try {
            startActivityForResult(intent, CREATE_FILE_REQUEST_CODE);
        } catch (Exception e) {
            showToast("برنامه مدیریت فایل باز نشد!");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == CREATE_FILE_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            targetUserUri = data.getData();
            if (targetUserUri != null) {
                setExportLoading(true);
                tempWavFile = new File(getCacheDir(), "final_voice.wav");

                tts.setSpeechRate(speechRate);
                tts.setPitch(speechPitch);

                Bundle params = new Bundle();
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "TTS_SAVE");

                int res = tts.synthesizeToFile(textToProcess, params, tempWavFile, "TTS_SAVE");
                if (res != TextToSpeech.SUCCESS) {
                    setExportLoading(false);
                    showToast("خطا در سنتز و ایجاد فایل صوت!");
                }
            }
        }
    }

    private void copyTempFileToUserStorage() {
        new Thread(() -> {
            boolean success = false;
            try (InputStream in = new FileInputStream(tempWavFile);
                 OutputStream out = getContentResolver().openOutputStream(targetUserUri)) {
                if (out != null) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = in.read(buf)) != -1) {
                        out.write(buf, 0, len);
                    }
                    out.flush();
                    success = true;
                }
            } catch (Exception ignored) {
                success = false;
            }

            final boolean saved = success;
            mainHandler.post(() -> {
                setExportLoading(false);
                if (saved) {
                    if (tvStatus != null) {
                        tvStatus.setText("✓ فایل صوتی با موفقیت در پوشه ذخیره شد.");
                    }
                    showToast("فایل صوتی با موفقیت در پوشه ذخیره شد!");
                } else {
                    if (tvStatus != null) {
                        tvStatus.setText("✗ ذخیره‌سازی ناموفق بود.");
                    }
                    showToast("خطا در ذخیره فایل!");
                }
            });
        }).start();
    }

    private void setExportLoading(boolean loading) {
        if (btnExportAudio != null) {
            btnExportAudio.setEnabled(!loading);
            btnExportAudio.setText(loading ? "در حال ایجاد فایل صوتی..." : "دریافت فایل صوتی 💾");
        }
        if (tvStatus != null && loading) {
            tvStatus.setText("در حال تبدیل متن به گفتار و ذخیره‌سازی فایل...");
        }
    }

    private LinearLayout createCardLayout() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(22));
        bg.setElevation(dp(8));
        card.setBackground(bg);
        return card;
    }

    private Button createModernButton(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(16);
        btn.setTextColor(textColor);
        btn.setTypeface(Typeface.DEFAULT_BOLD);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(18));
        btn.setBackground(bg);
        btn.setPadding(dp(18), dp(12), dp(18), dp(12));
        return btn;
    }

    private LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showToast(String msg) {
        mainHandler.post(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show());
    }

    @Override
    public void onBackPressed() {
        if (isMainScreen) {
            if (tts != null) tts.stop();
            renderLoginView();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {}
        }
        super.onDestroy();
    }
}
