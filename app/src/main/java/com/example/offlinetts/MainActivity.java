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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String TTS_ENDPOINT =
            "https://translate.google.com/translate_tts";

    // محدودیت تقریبی سرویس غیررسمی برای هر درخواست.
    private static final int MAX_CHARS_PER_REQUEST = 180;
    private static final int MAX_AUDIO_BYTES = 20 * 1024 * 1024;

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
    private volatile boolean isGenerating = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupUI();
    }

    private void setupUI() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.parseColor("#FFFDF0"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("تبدیل متن به گفتار آنلاین (فارسی)");
        tvTitle.setTextSize(20);
        tvTitle.setTextColor(Color.parseColor("#B71C1C"));
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(0, 0, 0, dp(16));
        root.addView(tvTitle);

        etText = new EditText(this);
        etText.setHint("متن فارسی خود را اینجا بنویسید...");
        etText.setGravity(Gravity.TOP | Gravity.RIGHT);
        etText.setMinLines(5);
        etText.setTextColor(Color.BLACK);
        etText.setBackground(
                createBoxDrawable(Color.WHITE, Color.parseColor("#EF5350")));
        etText.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.addView(etText);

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
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                updateCounts(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        etFileName = new EditText(this);
        etFileName.setHint("نام فایل صوتی (مثلاً: voice1)");
        etFileName.setGravity(Gravity.RIGHT);
        etFileName.setTextColor(Color.BLACK);
        etFileName.setBackground(
                createBoxDrawable(Color.WHITE, Color.parseColor("#FFCA28")));
        etFileName.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(etFileName);

        tvStatus = new TextView(this);
        tvStatus.setText("وضعیت: آماده");
        tvStatus.setTextSize(13);
        tvStatus.setTextColor(Color.parseColor("#C62828"));
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, dp(14), 0, dp(14));
        root.addView(tvStatus);

        btnGenerate = createStyledButton(
                "تولید فایل صوتی آنلاین",
                Color.parseColor("#D32F2F"),
                Color.WHITE
        );
        root.addView(btnGenerate);

        btnPlayAudio = createStyledButton(
                "▶ شنیدن صدای تولید شده",
                Color.parseColor("#F57F17"),
                Color.WHITE
        );
        btnPlayAudio.setVisibility(View.GONE);
        root.addView(btnPlayAudio);

        btnDownloadAudio = createStyledButton(
                "⬇ ذخیره در حافظه گوشی",
                Color.parseColor("#2E7D32"),
                Color.WHITE
        );
        btnDownloadAudio.setVisibility(View.GONE);
        root.addView(btnDownloadAudio);

        btnClear = createStyledButton(
                "پاک کردن متن",
                Color.parseColor("#EEEEEE"),
                Color.parseColor("#333333")
        );
        root.addView(btnClear);

        scrollView.addView(root);
        setContentView(scrollView);

        btnGenerate.setOnClickListener(v -> generateOnlineAudio());
        btnPlayAudio.setOnClickListener(v -> playGeneratedAudio());
        btnDownloadAudio.setOnClickListener(v -> saveAudioToDevice());

        btnClear.setOnClickListener(v -> {
            if (isGenerating) {
                Toast.makeText(
                        MainActivity.this,
                        "در حال ساخت فایل است؛ کمی صبر کنید.",
                        Toast.LENGTH_SHORT
                ).show();
                return;
            }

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
        if (isGenerating) {
            return;
        }

        final String text = etText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(
                    this,
                    "لطفاً متنی برای تبدیل وارد کنید",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        stopPlayback();
        btnPlayAudio.setVisibility(View.GONE);
        btnDownloadAudio.setVisibility(View.GONE);

        isGenerating = true;
        btnGenerate.setEnabled(false);
        tvStatus.setText("وضعیت: در حال دریافت صدا...");

        new Thread(() -> {
            File generatedFile = null;
            String errorMessage = null;

            try {
                generatedFile = downloadSpeechToTempFile(text);
            } catch (Exception e) {
                errorMessage = getReadableError(e);
            }

            final File resultFile = generatedFile;
            final String resultError = errorMessage;

            mainHandler.post(() -> {
                isGenerating = false;
                btnGenerate.setEnabled(true);

                if (isFinishing() || isDestroyed()) {
                    if (resultFile != null) {
                        // فایل موقت در onDestroy پاک‌سازی می‌شود.
                        tempAudioFile = resultFile;
                    }
                    return;
                }

                if (resultFile != null && resultFile.exists()
                        && resultFile.length() > 0) {
                    deleteTempAudioFile();
                    tempAudioFile = resultFile;

                    tvStatus.setText(
                            "وضعیت: فایل آماده است؛ می‌توانید گوش دهید یا ذخیره کنید."
                    );
                    btnPlayAudio.setVisibility(View.VISIBLE);
                    btnDownloadAudio.setVisibility(View.VISIBLE);
                } else {
                    tvStatus.setText("خطا: " + resultError);
                    Toast.makeText(
                            MainActivity.this,
                            resultError,
                            Toast.LENGTH_LONG
                    ).show();
                }
            });
        }, "PersianTtsDownload").start();
    }

    private File downloadSpeechToTempFile(String text) throws Exception {
        List<String> chunks = splitText(text, MAX_CHARS_PER_REQUEST);
        if (chunks.isEmpty()) {
            throw new IOException("متنی برای تبدیل وجود ندارد.");
        }

        File outputFile = File.createTempFile(
                "persian_tts_",
                ".mp3",
                getCacheDir()
        );

        boolean completed = false;
        try (FileOutputStream out = new FileOutputStream(outputFile)) {
            int totalBytes = 0;

            for (String chunk : chunks) {
                byte[] audioPart = requestAudioChunk(chunk);
                totalBytes += audioPart.length;

                if (totalBytes > MAX_AUDIO_BYTES) {
                    throw new IOException(
                            "حجم فایل صوتی بیش از حد مجاز است."
                    );
                }

                out.write(audioPart);
            }

            out.flush();

            if (outputFile.length() == 0) {
                throw new IOException("سرویس فایل صوتی خالی برگرداند.");
            }

            completed = true;
            return outputFile;
        } finally {
            if (!completed && outputFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outputFile.delete();
            }
        }
    }

    private byte[] requestAudioChunk(String text) throws Exception {
        HttpURLConnection connection = null;

        try {
            String encodedText = URLEncoder.encode(text, "UTF-8");
            String urlString = TTS_ENDPOINT
                    + "?ie=UTF-8"
                    + "&client=tw-ob"
                    + "&tl=fa"
                    + "&q=" + encodedText;

            connection = (HttpURLConnection) new URL(urlString).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome Mobile Safari/537.36"
            );
            connection.setRequestProperty("Accept", "audio/mpeg,audio/*;q=0.9");

            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                String message = readErrorBody(connection);
                throw new HttpStatusException(responseCode, message);
            }

            String contentType = connection.getContentType();
            if (contentType != null) {
                String normalized = contentType.toLowerCase(Locale.US);
                if (normalized.contains("text/html")
                        || normalized.contains("application/json")
                        || normalized.contains("text/plain")) {
                    String body = readTextBody(connection.getInputStream());
                    throw new IOException(
                            "سرویس به‌جای صدا پاسخ متنی فرستاد"
                                    + (body.isEmpty() ? "." : ": " + body)
                    );
                }
            }

            byte[] bytes;
            try (InputStream in = connection.getInputStream()) {
                bytes = readLimited(in, MAX_AUDIO_BYTES);
            }

            if (!looksLikeAudio(bytes)) {
                throw new IOException(
                        "پاسخ سرویس فایل صوتی معتبر به نظر نمی‌رسد."
                );
            }

            return bytes;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private List<String> splitText(String text, int maxChars) {
        List<String> result = new ArrayList<>();
        String normalized = text.replace('\r', '\n').trim();

        while (!normalized.isEmpty()) {
            if (normalized.length() <= maxChars) {
                result.add(normalized);
                break;
            }

            int end = findChunkBoundary(normalized, maxChars);
            String chunk = normalized.substring(0, end).trim();

            if (chunk.isEmpty()) {
                // پیشگیری از حلقه بی‌نهایت در متن‌های غیرعادی
                end = Math.min(maxChars, normalized.length());
                chunk = normalized.substring(0, end).trim();
            }

            if (!chunk.isEmpty()) {
                result.add(chunk);
            }

            normalized = normalized.substring(end).trim();
        }

        return result;
    }

    private int findChunkBoundary(String text, int maxChars) {
        int limit = Math.min(maxChars, text.length());

        for (int i = limit; i > Math.max(0, limit / 2); i--) {
            char c = text.charAt(i - 1);
            if (c == '\n' || c == '.' || c == '؟' || c == '!'
                    || c == '؛' || c == '،' || c == ' ' || c == '\t') {
                return i;
            }
        }

        return limit;
    }

    private byte[] readLimited(InputStream input, int maxBytes)
            throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int count;

        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > maxBytes) {
                throw new IOException("پاسخ صوتی بیش از حد بزرگ است.");
            }
            output.write(buffer, 0, count);
        }

        return output.toByteArray();
    }

    private boolean looksLikeAudio(byte[] data) {
        if (data == null || data.length < 4) {
            return false;
        }

        // MP3 معمولاً با ID3 یا فریم MPEG شروع می‌شود.
        boolean hasId3 = data.length >= 3
                && data[0] == 'I'
                && data[1] == 'D'
                && data[2] == '3';

        boolean hasMpegFrame = data.length >= 2
                && (data[0] & 0xFF) == 0xFF
                && ((data[1] & 0xE0) == 0xE0);

        return hasId3 || hasMpegFrame;
    }

    private String readErrorBody(HttpURLConnection connection) {
        InputStream errorStream = connection.getErrorStream();
        if (errorStream == null) {
            return "";
        }

        try {
            String body = readTextBody(errorStream);
            if (body.length() > 240) {
                body = body.substring(0, 240);
            }
            return body.replace('\n', ' ').trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private String readTextBody(InputStream input) throws IOException {
        try (InputStream in = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int count;
            int total = 0;

            while ((count = in.read(buffer)) != -1 && total < 4096) {
                int toWrite = Math.min(count, 4096 - total);
                output.write(buffer, 0, toWrite);
                total += toWrite;
            }

            return new String(output.toByteArray(), StandardCharsets.UTF_8)
                    .replaceAll("\\s+", " ")
                    .trim();
        }
    }

    private String getReadableError(Exception exception) {
        if (exception instanceof HttpStatusException) {
            HttpStatusException httpError = (HttpStatusException) exception;
            return "سرویس درخواست را نپذیرفت (HTTP "
                    + httpError.statusCode
                    + "). ممکن است سرویس محدودیت گذاشته یا نشانی آن تغییر کرده باشد.";
        }

        if (exception instanceof java.net.UnknownHostException) {
            return "نام سرور پیدا نشد؛ اتصال اینترنت یا دسترسی به این سرویس را بررسی کنید.";
        }

        if (exception instanceof java.net.SocketTimeoutException) {
            return "پاسخ سرویس دیر رسید. کمی بعد دوباره تلاش کنید.";
        }

        if (exception instanceof IOException) {
            String message = exception.getMessage();
            return message == null || message.trim().isEmpty()
                    ? "دریافت یا بررسی فایل صوتی ناموفق بود."
                    : message;
        }

        return "ساخت فایل ناموفق بود: "
                + exception.getClass().getSimpleName();
    }

    private void playGeneratedAudio() {
        if (tempAudioFile == null || !tempAudioFile.exists()) {
            Toast.makeText(
                    this,
                    "فایل صوتی آماده نیست",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        stopPlayback();

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(tempAudioFile.getAbsolutePath());

            mediaPlayer.setOnCompletionListener(mp -> {
                releasePlayer();
                tvStatus.setText("وضعیت: پخش صدا به پایان رسید.");
                btnPlayAudio.setText("▶ شنیدن دوباره");
                btnPlayAudio.setOnClickListener(
                        v -> playGeneratedAudio()
                );
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                releasePlayer();
                tvStatus.setText("خطا: پخش فایل صوتی ناموفق بود.");
                Toast.makeText(
                        MainActivity.this,
                        "پخش فایل صوتی ناموفق بود.",
                        Toast.LENGTH_SHORT
                ).show();
                btnPlayAudio.setText("▶ شنیدن صدای تولید شده");
                btnPlayAudio.setOnClickListener(
                        v -> playGeneratedAudio()
                );
                return true;
            });

            mediaPlayer.prepare();
            mediaPlayer.start();

            tvStatus.setText("وضعیت: در حال پخش...");
            btnPlayAudio.setText("⏹ توقف پخش");
            btnPlayAudio.setOnClickListener(v -> stopPlayback());
        } catch (Exception e) {
            releasePlayer();
            btnPlayAudio.setText("▶ شنیدن صدای تولید شده");
            btnPlayAudio.setOnClickListener(v -> playGeneratedAudio());
            Toast.makeText(
                    this,
                    "خطا در پخش فایل صوتی",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void stopPlayback() {
        releasePlayer();
        if (btnPlayAudio != null) {
            btnPlayAudio.setText("▶ شنیدن صدای تولید شده");
            btnPlayAudio.setOnClickListener(v -> playGeneratedAudio());
        }
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.setOnCompletionListener(null);
                mediaPlayer.setOnErrorListener(null);
                mediaPlayer.reset();
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    private void saveAudioToDevice() {
        if (tempAudioFile == null || !tempAudioFile.exists()
                || tempAudioFile.length() == 0) {
            Toast.makeText(
                    this,
                    "فایل صوتی برای ذخیره وجود ندارد",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        String rawName = etFileName.getText().toString().trim();
        if (rawName.isEmpty()) {
            rawName = "persian_voice_" + System.currentTimeMillis();
        }

        rawName = rawName.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (!rawName.toLowerCase(Locale.US).endsWith(".mp3")) {
            rawName += ".mp3";
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.Audio.Media.DISPLAY_NAME, rawName);
        values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_MUSIC
            );
            values.put(MediaStore.Audio.Media.IS_PENDING, 1);
        }

        Uri uri = null;

        try {
            uri = getContentResolver().insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    values
            );

            if (uri == null) {
                throw new IOException("ساخت فایل در پوشه Music ناموفق بود.");
            }

            try (InputStream in = new FileInputStream(tempAudioFile);
                 OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    throw new IOException("باز کردن فایل مقصد ناموفق بود.");
                }

                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }
                out.flush();
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues finishedValues = new ContentValues();
                finishedValues.put(MediaStore.Audio.Media.IS_PENDING, 0);
                getContentResolver().update(uri, finishedValues, null, null);
            }

            tvStatus.setText("وضعیت: فایل در پوشه Music ذخیره شد.");
            Toast.makeText(
                    this,
                    "فایل در پوشه Music ذخیره شد: " + rawName,
                    Toast.LENGTH_LONG
            ).show();
        } catch (Exception e) {
            if (uri != null) {
                try {
                    getContentResolver().delete(uri, null, null);
                } catch (Exception ignored) {
                }
            }

            String message = e.getMessage();
            Toast.makeText(
                    this,
                    "ذخیره فایل ناموفق بود"
                            + (message == null ? "." : ": " + message),
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void deleteTempAudioFile() {
        if (tempAudioFile != null && tempAudioFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            tempAudioFile.delete();
        }
        tempAudioFile = null;
    }

    @Override
    protected void onDestroy() {
        stopPlayback();
        deleteTempAudioFile();
        super.onDestroy();
    }

    private Button createStyledButton(
            String text,
            int bgColor,
            int textColor
    ) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(textColor);
        button.setTextSize(14);

        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(bgColor);
        drawable.setCornerRadius(dp(8));
        button.setBackground(drawable);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(6), 0, dp(6));
        button.setLayoutParams(params);

        return button;
    }

    private GradientDrawable createBoxDrawable(
            int backgroundColor,
            int strokeColor
    ) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(backgroundColor);
        drawable.setStroke(dp(1), strokeColor);
        drawable.setCornerRadius(dp(8));
        return drawable;
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    private static final class HttpStatusException extends IOException {
        final int statusCode;

        HttpStatusException(int statusCode, String body) {
            super(body == null || body.isEmpty()
                    ? "HTTP " + statusCode
                    : body);
            this.statusCode = statusCode;
        }
    }
}
