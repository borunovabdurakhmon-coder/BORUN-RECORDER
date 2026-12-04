package com.borun.recorder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;
import android.text.Editable;
import android.text.TextWatcher;
import androidx.core.content.FileProvider;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.media.PlaybackParams;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaMetadataRetriever;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.graphics.Paint;
import android.os.Handler;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQUEST_MIC = 41;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private File recordingsDir;
    private File currentFile;
    private TextView status;
    private LinearLayout recordingsList;
    private Button pauseButton;
    private Button stopButton;
    private Button startButton;
    private WaveformView waveformView;
    private final Handler waveformHandler = new Handler();
    private final Runnable waveformTask = new Runnable() {
        @Override public void run() {
            if (isRecording && !isPaused && recorder != null && waveformView != null) {
                try {
                    int amplitude = recorder.getMaxAmplitude();
                    float level = amplitude <= 0 ? 0.04f : Math.min(1f, (float)(Math.log10(amplitude + 1) / 4.8));
                    waveformView.addLevel(level);
                } catch (RuntimeException ignored) { waveformView.addLevel(0.03f); }
                waveformHandler.postDelayed(this, 90);
            }
        }
    };
    private boolean isRecording = false;
    private boolean isPaused = false;
    private SharedPreferences settings;
    private boolean darkTheme;
    private int quality; // 0 = standard, 1 = high
    private int format;  // 0 = M4A, 1 = 3GP
    private boolean showFavoritesOnly = false;
    private String searchQuery = "";
    private float playbackSpeed = 1.0f;
    private String selectedFolder = "Все папки";
    private static final String[] FOLDERS = {"Без папки", "Учёба", "Личное", "Работа"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = getSharedPreferences("borun_settings", MODE_PRIVATE);
        darkTheme = settings.getBoolean("dark_theme", false);
        quality = settings.getInt("quality", 1);
        format = settings.getInt("format", 0);
        recordingsDir = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "BORUN_RECORDER");
        if (!recordingsDir.exists()) recordingsDir.mkdirs();
        buildScreen();
        refreshRecordings();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(darkTheme ? 0xFFF2F4F8 : 0xFF172033);
        b.setBackground(rounded(darkTheme ? 0xFF344258 : 0xFFE7EDF6, 14));
        return b;
    }

    private void buildScreen() {
        int ink = darkTheme ? 0xFFF2F4F8 : 0xFF172033;
        int muted = darkTheme ? 0xFFB0BAC9 : 0xFF687386;
        int background = darkTheme ? 0xFF121826 : 0xFFF4F7FB;
        int panelColor = darkTheme ? 0xFF202B3C : 0xFFFFFFFF;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(18));
        root.setBackgroundColor(background);

        TextView title = text("BORUN RECORDER", 27, ink);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = text("Простой и удобный диктофон", 14, muted);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.bottomMargin = dp(22);
        root.addView(subtitle, subParams);

        Button settingsButton = button("⚙  Настройки");
        LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(-1, -2);
        settingsParams.bottomMargin = dp(12);
        root.addView(settingsButton, settingsParams);
        settingsButton.setOnClickListener(v -> showSettings());

        EditText searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setHint("Поиск записей по имени");
        searchInput.setText(searchQuery);
        searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchInput.setBackground(rounded(darkTheme ? 0xFF202B3C : 0xFFFFFFFF, 14));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, -2);
        searchParams.bottomMargin = dp(12);
        root.addView(searchInput, searchParams);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchQuery = value.toString().trim().toLowerCase(Locale.ROOT);
                refreshRecordings();
            }
            @Override public void afterTextChanged(Editable value) {}
        });

        Button statsButton = button("Статистика записей");
        statsButton.setOnClickListener(v -> showStatistics());
        LinearLayout.LayoutParams statsParams = new LinearLayout.LayoutParams(-1, -2);
        statsParams.bottomMargin = dp(10);
        root.addView(statsButton, statsParams);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        panel.setBackground(rounded(panelColor, 22));

        status = text("●  ГОТОВ К ЗАПИСИ", 16, ink);
        status.setGravity(Gravity.CENTER);
        panel.addView(status, new LinearLayout.LayoutParams(-1, dp(42)));

        startButton = button("●  Начать запись");
        startButton.setTextColor(darkTheme ? 0xFFFFFFFF : 0xFFFFFFFF);
        startButton.setBackground(rounded(0xFF1976D2, 18));
        pauseButton = button("Ⅱ  Пауза");
        pauseButton.setBackground(rounded(darkTheme ? 0xFF344258 : 0xFFE7EDF6, 18));
        stopButton = button("■  Завершить и сохранить");
        stopButton.setTextColor(0xFFFFFFFF);
        stopButton.setBackground(rounded(0xFF455A64, 18));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(8);
        panel.addView(startButton, bp);
        panel.addView(pauseButton, bp);
        panel.addView(stopButton, bp);
        pauseButton.setEnabled(false);
        stopButton.setEnabled(false);
        startButton.setOnClickListener(v -> beginRecording());
        pauseButton.setOnClickListener(v -> togglePause());
        stopButton.setOnClickListener(v -> finishRecording());
        root.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        Button filterButton = button(showFavoritesOnly ? "★  Избранное (показать все)" : "☰  Все записи (показать избранное)");
        filterButton.setOnClickListener(v -> { showFavoritesOnly = !showFavoritesOnly; buildScreen(); refreshRecordings(); });
        LinearLayout.LayoutParams filterParams = new LinearLayout.LayoutParams(-1, -2);
        filterParams.topMargin = dp(12);
        root.addView(filterButton, filterParams);

        waveformView = new WaveformView();
        waveformView.setBackground(rounded(darkTheme ? 0xFF202B3C : 0xFFEAF0F8, 16));
        root.addView(waveformView, new LinearLayout.LayoutParams(-1, dp(66)));

        Button folderFilter = button("📁  Папка: " + selectedFolder);
        folderFilter.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Фильтр папок")
                .setItems(new String[]{"Все папки", "Без папки", "Учёба", "Личное", "Работа"}, (d, which) -> {
                    selectedFolder = new String[]{"Все папки", "Без папки", "Учёба", "Личное", "Работа"}[which];
                    buildScreen(); refreshRecordings();
                }).show());
        root.addView(folderFilter, new LinearLayout.LayoutParams(-1, -2));

        TextView heading = text("Мои записи", 20, ink);
        heading.setTypeface(null, 1);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(22);
        hp.bottomMargin = dp(8);
        root.addView(heading, hp);

        ScrollView scroll = new ScrollView(this);
        recordingsList = new LinearLayout(this);
        recordingsList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(recordingsList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView footer = text("Записи хранятся на этом устройстве.", 12, muted);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private class WaveformView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] levels = new float[40];
        private int next = 0;

        WaveformView() {
            super(MainActivity.this);
            paint.setColor(0xFF2196F3);
            paint.setStrokeCap(Paint.Cap.ROUND);
            Arrays.fill(levels, 0.035f);
        }

        void reset() {
            Arrays.fill(levels, 0.035f);
            next = 0;
            invalidate();
        }

        void addLevel(float level) {
            levels[next] = Math.max(0.025f, Math.min(1f, level));
            next = (next + 1) % levels.length;
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float centerY = getHeight() / 2f;
            float slot = getWidth() / (float) levels.length;
            paint.setStrokeWidth(Math.max(dp(2), slot * 0.48f));
            for (int i = 0; i < levels.length; i++) {
                int index = (next + i) % levels.length;
                float barHeight = dp(4) + levels[index] * getHeight() * 0.82f;
                float x = slot * i + slot / 2f;
                canvas.drawLine(x, centerY - barHeight / 2f, x, centerY + barHeight / 2f, paint);
            }
        }
    }

    private void showStatistics() {
        File[] files = recordingsDir.listFiles((dir, name) -> name.endsWith(".m4a") || name.endsWith(".3gp"));
        int count = files == null ? 0 : files.length;
        long totalBytes = 0L;
        long newest = 0L;
        if (files != null) {
            for (File file : files) {
                totalBytes += file.length();
                newest = Math.max(newest, file.lastModified());
            }
        }
        String sizeText;
        if (totalBytes >= 1024L * 1024L) {
            sizeText = String.format(Locale.getDefault(), "%.1f МБ", totalBytes / (1024.0 * 1024.0));
        } else {
            sizeText = String.format(Locale.getDefault(), "%.0f КБ", totalBytes / 1024.0);
        }
        String newestText = newest == 0L ? "Пока нет записей" :
                new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date(newest));
        new AlertDialog.Builder(this)
                .setTitle("Статистика BORUN RECORDER")
                .setMessage("Всего записей: " + count + "\nОбщий размер: " + sizeText +
                        "\nПоследняя запись: " + newestText)
                .setPositiveButton("Понятно", null)
                .show();
    }

    private void showSettings() {
        String[] items = {
                "Тема: " + (darkTheme ? "Тёмная" : "Светлая"),
                "Качество: " + (quality == 1 ? "Высокое" : "Стандартное"),
                "Формат: " + (format == 0 ? "M4A" : "3GP")
        };
        new AlertDialog.Builder(this)
                .setTitle("Настройки BORUN RECORDER")
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        darkTheme = !darkTheme;
                        settings.edit().putBoolean("dark_theme", darkTheme).apply();
                        buildScreen();
                        refreshRecordings();
                    } else if (which == 1) {
                        String[] choices = {"Стандартное", "Высокое"};
                        new AlertDialog.Builder(this).setTitle("Качество звука")
                                .setSingleChoiceItems(choices, quality, (d, selected) -> {
                                    quality = selected;
                                    settings.edit().putInt("quality", quality).apply();
                                    d.dismiss();
                                    showSettings();
                                }).setNegativeButton("Закрыть", null).show();
                    } else {
                        String[] choices = {"M4A (рекомендуется)", "3GP (экономит место)"};
                        new AlertDialog.Builder(this).setTitle("Формат записи")
                                .setSingleChoiceItems(choices, format, (d, selected) -> {
                                    format = selected;
                                    settings.edit().putInt("format", format).apply();
                                    d.dismiss();
                                    showSettings();
                                }).setNegativeButton("Закрыть", null).show();
                    }
                }).setNegativeButton("Закрыть", null).show();
    }

    private void beginRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
            return;
        }
        try {
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(new Date());
            String extension = format == 0 ? ".m4a" : ".3gp";
            currentFile = new File(recordingsDir, "BORUN_" + stamp + extension);
            if (Build.VERSION.SDK_INT >= 31) recorder = new MediaRecorder(this);
            else recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            if (format == 0) {
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            } else {
                recorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
            }
            recorder.setAudioEncodingBitRate(format == 1 ? 12200 : (quality == 1 ? 128000 : 64000));
            recorder.setAudioSamplingRate(format == 1 ? 8000 : (quality == 1 ? 44100 : 22050));
            recorder.setOutputFile(currentFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            isRecording = true;
            isPaused = false;
            status.setText("●");
            status.setTextColor(0xFFD32F2F);
            pauseButton.setText("Ⅱ  Пауза");
            pauseButton.setEnabled(true);
            setRecordingButtons(true);
            if (waveformView != null) waveformView.reset();
            waveformHandler.removeCallbacks(waveformTask);
            waveformHandler.post(waveformTask);
        } catch (Exception e) {
            releaseRecorder();
            status.setText("Не удалось начать запись");
            Toast.makeText(this, "Проверь разрешение на микрофон", Toast.LENGTH_LONG).show();
        }
    }

    private void togglePause() {
        if (!isRecording || recorder == null) return;
        if (Build.VERSION.SDK_INT < 24) {
            Toast.makeText(this, "Пауза не поддерживается этой версией Android", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (!isPaused) {
                recorder.pause();
                isPaused = true;
                waveformHandler.removeCallbacks(waveformTask);
                pauseButton.setText("▶  Продолжить");
                status.setText("Ⅱ Пауза");
                status.setTextColor(0xFF687386);
            } else {
                recorder.resume();
                isPaused = false;
                waveformHandler.removeCallbacks(waveformTask);
                waveformHandler.post(waveformTask);
                pauseButton.setText("Ⅱ  Пауза");
                status.setText("●");
                status.setTextColor(0xFFD32F2F);
            }
        } catch (RuntimeException e) {
            Toast.makeText(this, "Не удалось изменить состояние записи", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishRecording() {
        if (!isRecording) return;
        try {
            recorder.stop();
            Toast.makeText(this, "Запись сохранена", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) {
            if (currentFile != null) currentFile.delete();
            Toast.makeText(this, "Запись слишком короткая и не сохранена", Toast.LENGTH_SHORT).show();
        }
        waveformHandler.removeCallbacks(waveformTask);
        if (waveformView != null) waveformView.addLevel(0.02f);
        releaseRecorder();
        isRecording = false;
        isPaused = false;
        status.setText("●  ГОТОВ К ЗАПИСИ");
        status.setTextColor(0xFF172033);
        pauseButton.setText("Ⅱ  Пауза");
        setRecordingButtons(false);
        refreshRecordings();
    }

    private void setRecordingButtons(boolean active) {
        pauseButton.setEnabled(active);
        stopButton.setEnabled(active);
        startButton.setEnabled(!active);
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.reset(); } catch (Exception ignored) {}
            try { recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
    }

    private void refreshRecordings() {
        if (recordingsList == null) return;
        recordingsList.removeAllViews();
        File[] files = recordingsDir.listFiles((dir, name) -> name.endsWith(".m4a") || name.endsWith(".3gp"));
        if (files == null || files.length == 0) {
            TextView empty = text("Пока нет записей. Нажми «Начать запись».", 14, 0xFF687386);
            empty.setPadding(dp(8), dp(16), dp(8), dp(16));
            recordingsList.addView(empty);
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        Set<String> favorites = new HashSet<>(settings.getStringSet("favorites", new HashSet<>()));
        for (File file : files) {
            String folder = settings.getString("folder_" + file.getName(), "Без папки");
            if (!selectedFolder.equals("Все папки") && !selectedFolder.equals(folder)) continue;
            if (showFavoritesOnly && !favorites.contains(file.getName())) continue;
            if (!searchQuery.isEmpty() && !file.getName().toLowerCase(Locale.ROOT).contains(searchQuery)) continue;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(12), dp(8), dp(12), dp(8));
            item.setBackground(rounded(darkTheme ? 0xFF202B3C : 0xFFFFFFFF, 16));
            TextView name = text(file.getName(), 14, 0xFF172033);
            item.addView(name);
            LinearLayout actions = new LinearLayout(this);
            Button play = button("▶  Слушать");
            Button favorite = button(favorites.contains(file.getName()) ? "★" : "☆");
            Button speed = button("1×");
            Button folderButton = button("📁");
            Button trim = button("✂");
            Button rename = button("✎  Имя");
            Button share = button("↗  Поделиться");
            Button delete = button("Удалить");
            actions.addView(favorite, new LinearLayout.LayoutParams(0, -2, 0.6f));
            actions.addView(play, new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(speed, new LinearLayout.LayoutParams(0, -2, 0.6f));
            actions.addView(folderButton, new LinearLayout.LayoutParams(0, -2, 0.6f));
            actions.addView(trim, new LinearLayout.LayoutParams(0, -2, 0.6f));
            actions.addView(rename, new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(share, new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(delete, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(actions);
            favorite.setOnClickListener(v -> toggleFavorite(file));
            play.setOnClickListener(v -> playRecording(file));
            speed.setOnClickListener(v -> choosePlaybackSpeed(file));
            folderButton.setOnClickListener(v -> chooseFolder(file));
            trim.setOnClickListener(v -> showTrimDialog(file));
            rename.setOnClickListener(v -> renameRecording(file));
            share.setOnClickListener(v -> shareRecording(file));
            delete.setOnClickListener(v -> {
                if (file.equals(currentFile) && isRecording) {
                    Toast.makeText(this, "Сначала заверши текущую запись", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (file.delete()) {
                    Toast.makeText(this, "Запись удалена", Toast.LENGTH_SHORT).show();
                    refreshRecordings();
                }
            });
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
            ip.bottomMargin = dp(8);
            recordingsList.addView(item, ip);
        }
    }

    private void showTrimDialog(File file) {
        if (!file.getName().endsWith(".m4a")) {
            Toast.makeText(this, "Обрезка пока доступна только для M4A", Toast.LENGTH_LONG).show();
            return;
        }
        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        long durationMs;
        try {
            metadata.setDataSource(file.getAbsolutePath());
            durationMs = Long.parseLong(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось определить длительность записи", Toast.LENGTH_SHORT).show();
            return;
        } finally {
            try { metadata.release(); } catch (Exception ignored) {}
        }
        EditText startInput = new EditText(this);
        startInput.setHint("Начало в секундах (например, 5)");
        startInput.setInputType( android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText endInput = new EditText(this);
        endInput.setHint("Конец в секундах (например, 20)");
        endInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(8), dp(20), dp(4));
        fields.addView(startInput);
        fields.addView(endInput);
        new AlertDialog.Builder(this).setTitle("Обрезать M4A · длительность " + (durationMs / 1000) + " сек.")
                .setMessage("Укажи начало и конец. Исходная запись останется без изменений.")
                .setView(fields)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Создать фрагмент", (dialog, which) -> {
                    try {
                        double startSec = Double.parseDouble(startInput.getText().toString().trim());
                        double endSec = Double.parseDouble(endInput.getText().toString().trim());
                        long startUs = (long)(startSec * 1000000);
                        long endUs = (long)(endSec * 1000000);
                        if (startSec < 0 || endSec <= startSec || endUs > durationMs * 1000L) {
                            Toast.makeText(this, "Проверь границы фрагмента", Toast.LENGTH_LONG).show();
                            return;
                        }
                        trimM4a(file, startUs, endUs);
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Введи время в секундах", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void trimM4a(File source, long startUs, long endUs) {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        File output = new File(recordingsDir, "BORUN_CUT_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date()) + ".m4a");
        boolean muxerStarted = false;
        try {
            extractor.setDataSource(source.getAbsolutePath());
            int audioTrack = -1;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    break;
                }
            }
            if (audioTrack < 0) throw new IOException("Audio track missing");
            extractor.selectTrack(audioTrack);
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            MediaFormat inputFormat = extractor.getTrackFormat(audioTrack);
            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outputTrack = muxer.addTrack(inputFormat);
            muxer.start();
            muxerStarted = true;
            ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
            android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
            long firstPts = -1;
            while (true) {
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) break;
                long pts = extractor.getSampleTime();
                if (pts < 0 || pts > endUs) break;
                if (firstPts < 0) firstPts = pts;
                info.set(0, size, Math.max(0, pts - firstPts), extractor.getSampleFlags());
                muxer.writeSampleData(outputTrack, buffer, info);
                extractor.advance();
            }
            muxer.stop();
            muxerStarted = false;
            if (output.length() == 0) throw new IOException("Empty output");
            Toast.makeText(this, "Фрагмент сохранён: " + output.getName(), Toast.LENGTH_LONG).show();
            refreshRecordings();
        } catch (Exception e) {
            if (output.exists()) output.delete();
            Toast.makeText(this, "Не удалось обрезать эту запись", Toast.LENGTH_LONG).show();
        } finally {
            if (muxer != null) {
                if (muxerStarted) try { muxer.stop(); } catch (Exception ignored) {}
                try { muxer.release(); } catch (Exception ignored) {}
            }
            try { extractor.release(); } catch (Exception ignored) {}
        }
    }

    private void chooseFolder(File file) {
        String current = settings.getString("folder_" + file.getName(), "Без папки");
        int checked = Arrays.asList(FOLDERS).indexOf(current);
        new AlertDialog.Builder(this).setTitle("Переместить в папку")
                .setSingleChoiceItems(FOLDERS, Math.max(0, checked), (dialog, which) -> {
                    settings.edit().putString("folder_" + file.getName(), FOLDERS[which]).apply();
                    dialog.dismiss(); refreshRecordings();
                }).setNegativeButton("Отмена", null).show();
    }

    private void toggleFavorite(File file) {
        Set<String> favorites = new HashSet<>(settings.getStringSet("favorites", new HashSet<>()));
        if (!favorites.add(file.getName())) favorites.remove(file.getName());
        settings.edit().putStringSet("favorites", favorites).apply();
        refreshRecordings();
    }

    private void choosePlaybackSpeed(File file) {
        String[] choices = {"0.5×", "0.75×", "1×", "1.25×", "1.5×", "2×"};
        float[] values = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
        new AlertDialog.Builder(this).setTitle("Скорость воспроизведения")
                .setSingleChoiceItems(choices, -1, (dialog, which) -> {
                    playbackSpeed = values[which];
                    if (player != null) {
                        try { player.setPlaybackParams(player.getPlaybackParams().setSpeed(playbackSpeed)); }
                        catch (Exception ignored) {}
                    }
                    playRecording(file);
                    dialog.dismiss();
                }).setNegativeButton("Отмена", null).show();
    }

    private void renameRecording(File file) {
        if (isRecording && file.equals(currentFile)) {
            Toast.makeText(this, "Сначала заверши текущую запись", Toast.LENGTH_SHORT).show();
            return;
        }
        String oldName = file.getName();
        int dot = oldName.lastIndexOf('.');
        String baseName = dot > 0 ? oldName.substring(0, dot) : oldName;
        String extension = dot > 0 ? oldName.substring(dot) : "";
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(baseName);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this).setTitle("Переименовать запись")
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.contains("/") || newName.contains("\\") || newName.contains(".")) {
                        Toast.makeText(this, "Введи простое имя без точки и слэша", Toast.LENGTH_LONG).show();
                        return;
                    }
                    File target = new File(recordingsDir, newName + extension);
                    if (target.exists()) {
                        Toast.makeText(this, "Файл с таким именем уже есть", Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (file.renameTo(target)) {
                        if (file.equals(currentFile)) currentFile = target;
                        Toast.makeText(this, "Название изменено", Toast.LENGTH_SHORT).show();
                        refreshRecordings();
                    } else {
                        Toast.makeText(this, "Не удалось переименовать файл", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void shareRecording(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(file.getName().endsWith(".3gp") ? "audio/3gpp" : "audio/mp4");
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Поделиться записью"));
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось подготовить запись к отправке", Toast.LENGTH_LONG).show();
        }
    }

    private void playRecording(File file) {
        stopPlayback();
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(mp -> stopPlayback());
            player.prepare();
            player.start();
            if (Build.VERSION.SDK_INT >= 23 && playbackSpeed != 1f) player.setPlaybackParams(new PlaybackParams().setSpeed(playbackSpeed));
            Toast.makeText(this, "Воспроизведение", Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            stopPlayback();
            Toast.makeText(this, "Не удалось открыть запись", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPlayback() {
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_MIC && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            beginRecording();
        } else if (requestCode == REQUEST_MIC) {
            Toast.makeText(this, "Для записи нужно разрешить доступ к микрофону", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        waveformHandler.removeCallbacks(waveformTask);
        if (isRecording) {
            try { recorder.stop(); } catch (Exception ignored) {}
            releaseRecorder();
        }
        stopPlayback();
        super.onDestroy();
    }
}
