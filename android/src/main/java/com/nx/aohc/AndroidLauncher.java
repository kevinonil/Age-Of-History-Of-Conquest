package com.nx.aohc;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

public class AndroidLauncher extends AndroidApplication {

    private static final String TAG = "AOHC";
    private static final String CRASH_FILE = "aohc-crash-report.txt";
    private Thread.UncaughtExceptionHandler previousExceptionHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashHandler();

        File previousCrash = new File(getFilesDir(), CRASH_FILE);
        if (previousCrash.isFile()) {
            showPreviousCrash(previousCrash);
        } else {
            startGame();
        }
    }

    private void installCrashHandler() {
        previousExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            saveCrashReport(thread, throwable);
            if (previousExceptionHandler != null) {
                previousExceptionHandler.uncaughtException(thread, throwable);
            } else {
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }

    private void saveCrashReport(Thread thread, Throwable throwable) {
        StringWriter stackTrace = new StringWriter();
        throwable.printStackTrace(new PrintWriter(stackTrace));

        String report = "Age Of History Of Conquest - Crash Report\n"
                + "Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Thread: " + thread.getName() + "\n\n"
                + stackTrace;

        try (FileOutputStream output = new FileOutputStream(new File(getFilesDir(), CRASH_FILE))) {
            output.write(report.getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        } catch (Exception fileError) {
            Log.e(TAG, "Could not save crash report", fileError);
        }
        Log.e(TAG, "Uncaught game exception", throwable);
    }

    private String readReport(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toString("UTF-8");
        }
    }

    private void showPreviousCrash(File reportFile) {
        String report;
        try {
            report = readReport(reportFile);
        } catch (Exception error) {
            report = "A previous crash was detected, but its report could not be read.\n" + error;
        }

        final String reportToCopy = report;
        String preview = report.length() > 3500
                ? report.substring(0, 3500) + "\n\n... Copy the report for the complete details."
                : report;

        new AlertDialog.Builder(this)
                .setTitle("Previous startup error")
                .setMessage(preview)
                .setPositiveButton("Copy report", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("AOHC crash report", reportToCopy));
                        Toast.makeText(this, "Crash report copied. Paste it into ChatGPT.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Continue", (dialog, which) -> {
                    if (!reportFile.delete()) {
                        Log.w(TAG, "Could not delete previous crash report");
                    }
                    startGame();
                })
                .setCancelable(false)
                .show();
    }

    private void startGame() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        AndroidApplicationConfiguration configuration = new AndroidApplicationConfiguration();
        configuration.useAccelerometer = false;
        configuration.useCompass = false;
        configuration.useImmersiveMode = true;
        configuration.numSamples = 0;

        try {
            initialize(new AgeOfHistoryOfConquest(new AndroidPlatformBridge(this)), configuration);
        } catch (Throwable error) {
            saveCrashReport(Thread.currentThread(), error);
            showPreviousCrash(new File(getFilesDir(), CRASH_FILE));
        }
    }
}
