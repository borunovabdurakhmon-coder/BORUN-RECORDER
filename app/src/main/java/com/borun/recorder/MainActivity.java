package com.borun.recorder;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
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
    private boolean isRecording = false;
    private boolean isPaused = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        return b;
    }

    private void buildScreen() {
        int ink = 0xFF172033;
        int muted = 0xFF687386;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(18));
        root.setBackgroundColor(0xFFF4F7FB);

        TextView title = text("BORUN RECORDER", 27, ink);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = text("Простой и удобный диктофон", 14, muted);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.bottomMargin = dp(22);
        root.addView(subtitle, subParams);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        panel.setBackgroundColor(0xFFFFFFFF);

        status = text("Готов к записи", 17, ink);
        status.setGravity(Gravity.CENTER);
        panel.addView(status, new LinearLayout.LayoutParams(-1, dp(42)));

        startButton = button("●  Начать запись");
        pauseButton = button("Ⅱ  Пауза");
        stopButton = button("■  Завершить и сохранить");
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

    private void beginRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
            return;
        }
        try {
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(new Date());
            currentFile = new File(recordingsDir, "BORUN_" + stamp + ".m4a");
            if (Build.VERSION.SDK_INT >= 31) recorder = new MediaRecorder(this);
            else recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setAudioSamplingRate(44100);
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
                pauseButton.setText("▶  Продолжить");
                status.setText("Ⅱ Пауза");
                status.setTextColor(0xFF687386);
            } else {
                recorder.resume();
                isPaused = false;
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
        releaseRecorder();
        isRecording = false;
        isPaused = false;
        status.setText("Готов к записи");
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
        File[] files = recordingsDir.listFiles((dir, name) -> name.endsWith(".m4a"));
        if (files == null || files.length == 0) {
            TextView empty = text("Пока нет записей. Нажми «Начать запись».", 14, 0xFF687386);
            empty.setPadding(dp(8), dp(16), dp(8), dp(16));
            recordingsList.addView(empty);
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File file : files) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(12), dp(8), dp(12), dp(8));
            item.setBackgroundColor(0xFFFFFFFF);
            TextView name = text(file.getName(), 14, 0xFF172033);
            item.addView(name);
            LinearLayout actions = new LinearLayout(this);
            Button play = button("▶  Слушать");
            Button delete = button("Удалить");
            actions.addView(play, new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(delete, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(actions);
            play.setOnClickListener(v -> playRecording(file));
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

    private void playRecording(File file) {
        stopPlayback();
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(mp -> stopPlayback());
            player.prepare();
            player.start();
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
        if (isRecording) {
            try { recorder.stop(); } catch (Exception ignored) {}
            releaseRecorder();
        }
        stopPlayback();
        super.onDestroy();
    }
}
