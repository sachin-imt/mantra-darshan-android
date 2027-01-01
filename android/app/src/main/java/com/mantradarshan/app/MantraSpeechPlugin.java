package com.mantradarshan.app;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.util.ArrayList;

/**
 * Pure-Java Capacitor plugin for native Android SpeechRecognizer.
 * Uses hi-IN / en-IN with offline preference for instant, low-RAM chanting recognition.
 */
@CapacitorPlugin(
    name = "MantraSpeech",
    permissions = {
        @Permission(strings = { Manifest.permission.RECORD_AUDIO }, alias = "microphone")
    }
)
public class MantraSpeechPlugin extends Plugin {
    private static final String PREFS_LIFETIME = "mantra_darshan_lifetime_prefs";
    private static final String KEY_JAPA_LEDGER = "japa_lifetime_ledger";

    private SpeechRecognizer recognizer;
    private PluginCall activeCall;
    private String latestTranscript = "";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable timeoutRunnable;

    @PluginMethod
    public void checkMicPermission(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", hasPermission(Manifest.permission.RECORD_AUDIO));
        call.resolve(ret);
    }

    @PluginMethod
    public void requestMicPermission(PluginCall call) {
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            JSObject ret = new JSObject();
            ret.put("granted", true);
            call.resolve(ret);
            return;
        }
        requestPermissionForAlias("microphone", call, "requestMicOnlyCallback");
    }

    @PermissionCallback
    private void requestMicOnlyCallback(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", hasPermission(Manifest.permission.RECORD_AUDIO));
        call.resolve(ret);
    }

    @PluginMethod
    public void listenOnce(PluginCall call) {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            requestPermissionForAlias("microphone", call, "micPermissionCallback");
            return;
        }
        startCapture(call);
    }

    @PermissionCallback
    private void micPermissionCallback(PluginCall call) {
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            startCapture(call);
        } else {
            call.reject("Microphone permission denied");
        }
    }

    @PluginMethod
    public void getDeviceCapabilities(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("platform", "android");
        ret.put("container", "native");
        try {
            ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                ret.put("availMemBytes", mi.availMem);
                ret.put("totalMemBytes", mi.totalMem);
                ret.put("lowMemory", mi.lowMemory);
            }
        } catch (Exception ignored) {}
        try {
            StatFs stat = new StatFs(getContext().getFilesDir().getAbsolutePath());
            ret.put("freeDiskBytes", stat.getAvailableBytes());
        } catch (Exception ignored) {}
        call.resolve(ret);
    }

    @PluginMethod
    public void getInstallInfo(PluginCall call) {
        JSObject ret = new JSObject();
        String installer = "";
        try {
            PackageManager pm = getContext().getPackageManager();
            String pkg = getContext().getPackageName();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                InstallSourceInfo info = pm.getInstallSourceInfo(pkg);
                if (info != null && info.getInstallingPackageName() != null) {
                    installer = info.getInstallingPackageName();
                }
            } else {
                @SuppressWarnings("deprecation")
                String legacy = pm.getInstallerPackageName(pkg);
                if (legacy != null) installer = legacy;
            }
        } catch (Exception ignored) {}
        ret.put("installer", installer);
        ret.put("isPlayStore", "com.android.vending".equals(installer));
        call.resolve(ret);
    }

    @PluginMethod
    public void getLifetimeJapaLedger(PluginCall call) {
        JSObject ret = new JSObject();
        try {
            SharedPreferences prefs = getContext().getSharedPreferences(PREFS_LIFETIME, Context.MODE_PRIVATE);
            ret.put("raw", prefs.getString(KEY_JAPA_LEDGER, ""));
        } catch (Exception e) {
            ret.put("raw", "");
        }
        call.resolve(ret);
    }

    @PluginMethod
    public void saveLifetimeJapaLedger(PluginCall call) {
        String raw = call.getString("raw", "");
        try {
            SharedPreferences prefs = getContext().getSharedPreferences(PREFS_LIFETIME, Context.MODE_PRIVATE);
            prefs.edit().putString(KEY_JAPA_LEDGER, raw).apply();
            JSObject ret = new JSObject();
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception e) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        mainHandler.post(() -> {
            finishCapture(null);
            call.resolve();
        });
    }

    private void startCapture(PluginCall call) {
        mainHandler.post(() -> {
            teardown();
            activeCall = call;
            latestTranscript = "";

            long durationMs = (long) ((call.getDouble("durationSec", 7.0)) * 1000.0);
            String locale = call.getString("locale", "hi-IN");
            boolean preferOffline = call.getBoolean("preferOffline", true);

            if (!SpeechRecognizer.isRecognitionAvailable(getContext())) {
                finishCapture("Android speech recognition unavailable on this device");
                return;
            }

            recognizer = SpeechRecognizer.createSpeechRecognizer(getContext());
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    finishCapture(latestTranscript.isEmpty() ? "Speech error " + error : null);
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list = results != null
                        ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        : null;
                    if (list != null && !list.isEmpty()) {
                        latestTranscript = String.join(" · ", list);
                    }
                    finishCapture(null);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> list = partialResults != null
                        ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        : null;
                    if (list != null && !list.isEmpty()) {
                        latestTranscript = list.get(0);
                    }
                }

                @Override public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline);

            recognizer.startListening(intent);
            timeoutRunnable = () -> finishCapture(null);
            mainHandler.postDelayed(timeoutRunnable, durationMs);
        });
    }

    private void finishCapture(String errorMsg) {
        if (activeCall == null) return;
        PluginCall call = activeCall;
        String transcript = latestTranscript.trim();
        activeCall = null;
        teardown();

        if (errorMsg != null && transcript.isEmpty()) {
            call.reject(errorMsg);
        } else {
            JSObject ret = new JSObject();
            ret.put("transcript", transcript);
            ret.put("engine", "android_speech");
            call.resolve(ret);
        }
    }

    private void teardown() {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }
        try {
            if (recognizer != null) {
                recognizer.stopListening();
                recognizer.cancel();
                recognizer.destroy();
            }
        } catch (Exception ignored) {}
        recognizer = null;
    }
}
