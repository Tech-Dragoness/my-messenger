package com.example.mymessenger;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import de.hdodenhof.circleimageview.CircleImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CallActivity extends AppCompatActivity {
    private static final String TAG = "CallActivity";
    private static final int VIBRATE_PERMISSION_CODE = 100;
    private static final long CALL_TIMEOUT_MS = 30000; // 30 seconds

    private TextView contactName, callStatus, callTimer;
    private CircleImageView profilePicture;
    private ImageButton switchButton, acceptButton, rejectButton, endButton;
    private ChatDatabase db;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private Vibrator vibrator;
    private Ringtone ringtone;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private Handler timerHandler = new Handler(Looper.getMainLooper());
    private long callStartTime;
    private long callDuration;
    private long ringDuration;
    private boolean isCaller;
    private boolean isCallAccepted;
    private String currentPersona;
    private int initiatorId;
    private int otherId;
    private Persona initiatorPersona;
    private Persona otherPersona;
    private Runnable timerRunnable;
    private Runnable timeoutRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_call);

        contactName = findViewById(R.id.contactName);
        profilePicture = findViewById(R.id.profilePicture);
        callStatus = findViewById(R.id.callStatus);
        callTimer = findViewById(R.id.callTimer);
        switchButton = findViewById(R.id.switchButton);
        acceptButton = findViewById(R.id.acceptButton);
        rejectButton = findViewById(R.id.rejectButton);
        endButton = findViewById(R.id.endButton);

        db = ChatDatabase.getDatabase(this);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        initiatorId = getIntent().getIntExtra("INITIATOR_ID", -1);
        otherId = getIntent().getIntExtra("OTHER_ID", -1);
        isCaller = getIntent().getBooleanExtra("IS_CALLER", false);
        isCaller = false; // TEMPORARY: Force receiver for ringtone testing
        currentPersona = "contact"; // Start with receiver's persona

        Log.d(TAG, "onCreate: initiatorId=" + initiatorId + ", otherId=" + otherId + ", isCaller=" + isCaller +
                ", currentPersona=" + currentPersona + ", intentExtras=" + getIntent().getExtras());
        Log.d(TAG, "Device: isEmulator=" + isEmulator());
        Log.d(TAG, "Ringer volume: " + audioManager.getStreamVolume(AudioManager.STREAM_RING) +
                ", max=" + audioManager.getStreamMaxVolume(AudioManager.STREAM_RING));
        Log.d(TAG, "Ringer mode: " + audioManager.getRingerMode() + " (2=normal, 1=vibrate, 0=silent)");

        loadPersonas();
        setupButtons();
        initializeCallState();
    }

    private boolean isEmulator() {
        return Build.FINGERPRINT.startsWith("generic") || Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("Emulator") || Build.MODEL.contains("Android SDK built for x86") ||
                Build.MANUFACTURER.contains("Genymotion");
    }

    private void loadPersonas() {
        Log.d(TAG, "Loading personas...");
        executor.execute(() -> {
            initiatorPersona = db.chatDao().getPersonaById(initiatorId);
            otherPersona = db.chatDao().getPersonaById(otherId);
            Log.d(TAG, "Personas loaded: initiator=" + (initiatorPersona != null ? initiatorPersona.name : "null") +
                    ", other=" + (otherPersona != null ? otherPersona.name : "null"));
            runOnUiThread(() -> updateUI());
        });
    }

    private void setupButtons() {
        Log.d(TAG, "Setting up button listeners");
        switchButton.setOnClickListener(v -> switchPersona());
        acceptButton.setOnClickListener(v -> acceptCall());
        rejectButton.setOnClickListener(v -> endCall("cut"));
        endButton.setOnClickListener(v -> endCall(isCallAccepted ? "call" : "missed"));
    }

    private void initializeCallState() {
        callStartTime = System.currentTimeMillis();
        Log.d(TAG, "Initializing call state: callStartTime=" + callStartTime);
        callStatus.setText("Incoming call...");
        initializeRingtone();
        Log.d(TAG, "Ringtone play condition: !isCaller=" + !isCaller +
                ", currentPersona=contact=" + currentPersona.equals("contact") +
                ", ringtone=" + (ringtone == null ? "null" : "not null"));
        if (!isCaller && currentPersona.equals("contact") && ringtone != null) {
            requestAudioFocus();
            try {
                Log.d(TAG, "Attempting to play ringtone");
                ringtone.play();
                Log.d(TAG, "Ringtone started for receiver, uri=" + RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) +
                        ", isPlaying=" + ringtone.isPlaying());
            } catch (Exception e) {
                Log.e(TAG, "Error playing ringtone: " + e.getMessage());
            }
            // Start timeout for receiver
            timeoutRunnable = () -> {
                if (!isCallAccepted) {
                    Log.d(TAG, "Call timed out after " + CALL_TIMEOUT_MS + "ms, ending as missed");
                    endCall("missed");
                }
            };
            timerHandler.postDelayed(timeoutRunnable, CALL_TIMEOUT_MS);
            Log.d(TAG, "Timeout scheduled for " + CALL_TIMEOUT_MS + "ms");
        } else {
            Log.d(TAG, "Ringtone not started: isCaller=" + isCaller + ", currentPersona=" + currentPersona +
                    ", ringtone=" + (ringtone == null ? "null" : "not null"));
        }
        setButtonVisibility(true, true, false);
        Log.d(TAG, "Initial UI state: callStatus=" + callStatus.getText() +
                ", currentPersona=" + currentPersona +
                ", acceptButton=" + (acceptButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE") +
                ", rejectButton=" + (rejectButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE") +
                ", endButton=" + (endButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE"));
    }

    private void initializeRingtone() {
        Log.d(TAG, "Initializing ringtone...");
        try {
            Uri ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            Log.d(TAG, "Trying default ringtone URI: " + ringtoneUri);
            ringtone = RingtoneManager.getRingtone(this, ringtoneUri);
            if (ringtone == null) {
                Log.w(TAG, "Default ringtone not available, trying notification sound");
                ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                Log.d(TAG, "Trying notification sound URI: " + ringtoneUri);
                ringtone = RingtoneManager.getRingtone(this, ringtoneUri);
            }
            if (ringtone == null) {
                Log.w(TAG, "Notification sound not available, trying raw resource");
                ringtoneUri = Uri.parse("android.resource://" + getPackageName() + "/raw/ringtone");
                Log.d(TAG, "Trying raw resource URI: " + ringtoneUri);
                ringtone = RingtoneManager.getRingtone(this, ringtoneUri);
            }
            if (ringtone != null) {
                ringtone.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                Log.d(TAG, "Ringtone audio attributes set");
            } else {
                Log.e(TAG, "Failed to initialize ringtone: all sources null");
            }
            Log.d(TAG, "Ringtone initialized: " + (ringtone != null ? "success" : "failed") +
                    ", uri=" + (ringtoneUri != null ? ringtoneUri.toString() : "null"));
        } catch (Exception e) {
            Log.e(TAG, "Error initializing ringtone: " + e.getMessage());
            ringtone = null;
        }
    }

    private void requestAudioFocus() {
        Log.d(TAG, "Requesting audio focus...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChange -> {
                        Log.d(TAG, "Audio focus changed: " + focusChange);
                        if (focusChange == AudioManager.AUDIOFOCUS_LOSS && ringtone != null && ringtone.isPlaying()) {
                            ringtone.stop();
                            Log.d(TAG, "Ringtone stopped due to focus loss");
                        }
                    })
                    .build();
            int result = audioManager.requestAudioFocus(focusRequest);
            Log.d(TAG, "Audio focus request result: " + (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ? "granted" :
                    result == AudioManager.AUDIOFOCUS_REQUEST_FAILED ? "failed" : "delayed"));
        } else {
            int result = audioManager.requestAudioFocus(focusChange -> {
                Log.d(TAG, "Audio focus changed (pre-API 26): " + focusChange);
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS && ringtone != null && ringtone.isPlaying()) {
                    ringtone.stop();
                    Log.d(TAG, "Ringtone stopped due to focus loss");
                }
            }, AudioManager.STREAM_RING, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            Log.d(TAG, "Audio focus request result: " + (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ? "granted" : "failed"));
        }
    }

    private void abandonAudioFocus() {
        Log.d(TAG, "Abandoning audio...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
            Log.d(TAG, "Audio focus abandoned.");
        } else {
            audioManager.abandonAudioFocus(null);
            Log.d(TAG, "Abandon audio focus (old API).");
        }
    }

    private void setButtonVisibility(boolean acceptVisible, boolean rejectVisible, boolean endVisible) {
        Log.d(TAG, "Setting up button visibility: accept=" + acceptVisible + ", reject=" + rejectVisible + ", end=" + endVisible);
        acceptButton.setVisibility(acceptVisible ? View.VISIBLE : View.GONE);
        rejectButton.setVisibility(rejectVisible ? View.VISIBLE : View.GONE);
        endButton.setVisibility(endVisible ? View.VISIBLE : View.GONE);
    }

    private void switchPersona() {
        currentPersona = currentPersona.equals("user") ? "contact" : "user";
        Log.d(TAG, "Switching to persona: " + currentPersona + ", isCaller=false, isCallAccepted=true");
        if (!isCallAccepted) {
            if (!isCaller && currentPersona.equals("contact")) {
                if (ringtone == null) {
                    initializeRingtone();
                    Log.d(TAG, "Ringtone reinitialized for contact persona");
                }
                if (ringtone != null && !ringtone.isPlaying()) {
                    requestAudioFocus();
                    try {
                        Log.d(TAG, "Attempting to play ringtone on switch");
                        ringtone.play();
                        Log.d(TAG, "Ringtone started for contact persona, uri=" + RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) +
                                ", isPlaying=" + ringtone.isPlaying());
                    } catch (Exception e) {
                        Log.e(TAG, "Error playing ringtone on switch: " + e.getMessage());
                    }
                } else if (ringtone == null) {
                    Log.w(TAG, "Ringtone null, cannot play");
                } else {
                    Log.d(TAG, "Ringtone already playing or not needed");
                }
            } else {
                if (ringtone != null && ringtone.isPlaying()) {
                    ringtone.stop();
                    abandonAudioFocus();
                    Log.d(TAG, "Ringtone stopped for user persona or caller");
                }
            }
        }
        updateUI();
    }

    private void acceptCall() {
        isCallAccepted = true;
        callStartTime = System.currentTimeMillis();
        Log.d(TAG, "Call accepted, timer reset: callStartTime=" + callStartTime);
        callStatus.setText("Call in progress...");
        setButtonVisibility(false, false, true);
        if (vibrator != null) {
            vibrator.cancel();
            Log.d(TAG, "Vibration canceled on accept");
        }
        if (ringtone != null && ringtone.isPlaying()) {
            ringtone.stop();
            abandonAudioFocus();
            Log.d(TAG, "Ringtone stopped on accept");
        }
        if (timeoutRunnable != null) {
            timerHandler.removeCallbacks(timeoutRunnable);
            Log.d(TAG, "Timeout canceled on accept");
        }
        startTimer();
        updateUI();
    }

    private void endCall(String status) {
        Log.d(TAG, "Ending call with status: " + status + ", isCallAccepted=" + isCallAccepted + ", isCaller=" + isCaller);
        if (vibrator != null) {
            vibrator.cancel();
            Log.d(TAG, "Vibration canceled");
        }
        if (ringtone != null && ringtone.isPlaying()) {
            ringtone.stop();
            abandonAudioFocus();
            Log.d(TAG, "Ringtone stopped");
        }
        if (timeoutRunnable != null) {
            timerHandler.removeCallbacks(timeoutRunnable);
            Log.d(TAG, "Timeout canceled");
        }
        timerHandler.removeCallbacks(timerRunnable);
        if (isCallAccepted) {
            callDuration = (System.currentTimeMillis() - callStartTime) / 1000;
            ringDuration = 0;
        } else {
            ringDuration = (System.currentTimeMillis() - callStartTime) / 1000;
            callDuration = 0;
        }
        executor.execute(() -> {
            CallRecord callRecord = new CallRecord(initiatorId, callStartTime, callDuration, ringDuration, status);
            db.chatDao().insertCallRecord(callRecord);
            Log.d(TAG, "Call record saved: status=" + status + ", duration=" + callDuration + ", ringDuration=" + ringDuration);
        });
        Intent resultIntent = new Intent();
        resultIntent.putExtra("CALL_ENDED", true);
        setResult(RESULT_OK, resultIntent);
        Log.d(TAG, "Sending result to ChatActivity: CALL_ENDED=true");
        finish();
    }

    private void startTimer() {
        Log.d(TAG, "Starting call timer");
        callTimer.setVisibility(View.VISIBLE);
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                callDuration = (System.currentTimeMillis() - callStartTime) / 1000;
                int minutes = (int) (callDuration / 60);
                int seconds = (int) (callDuration % 60);
                callTimer.setText(String.format("%02d:%02d", minutes, seconds));
                timerHandler.postDelayed(this, 1000);
            }
        };
        timerHandler.post(timerRunnable);
    }

    private void updateUI() {
        Log.d(TAG, "Updating UI: persona=" + currentPersona + ", isCaller=" + isCaller +
                ", isCallAccepted=" + isCallAccepted);
        Persona displayPersona = currentPersona.equals("user") ? initiatorPersona : otherPersona;
        String displayName = displayPersona != null && displayPersona.name != null ? displayPersona.name : "Unknown";
        String displayProfilePicUri = displayPersona != null ? displayPersona.profilePicUri : null;

        contactName.setText(displayName);
        if (displayProfilePicUri != null) {
            profilePicture.setImageURI(Uri.parse(displayProfilePicUri));
        } else {
            profilePicture.setImageResource(android.R.drawable.ic_menu_gallery);
        }

        if (!isCallAccepted) {
            callStatus.setText(currentPersona.equals("contact") ? "Incoming call..." : "Waiting for response...");
            setButtonVisibility(currentPersona.equals("contact"), currentPersona.equals("contact"), !currentPersona.equals("contact"));
        } else {
            callStatus.setText("Call in progress...");
            setButtonVisibility(false, false, true);
        }

        Log.d(TAG, "UI updated: name=" + displayName + ", profilePicUri=" + displayProfilePicUri +
                ", callStatus=" + callStatus.getText() +
                ", acceptButton=" + (acceptButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE") +
                ", rejectButton=" + (rejectButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE") +
                ", endButton=" + (endButton.getVisibility() == View.VISIBLE ? "VISIBLE" : "GONE"));
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG, "onDestroy: Cleaning up resources");
        if (vibrator != null) {
            vibrator.cancel();
            Log.d(TAG, "Vibration canceled in onDestroy");
        }
        if (ringtone != null && ringtone.isPlaying()) {
            ringtone.stop();
            abandonAudioFocus();
            Log.d(TAG, "Ringtone stopped in onDestroy");
        }
        if (timeoutRunnable != null) {
            timerHandler.removeCallbacks(timeoutRunnable);
            Log.d(TAG, "Timeout canceled in onDestroy");
        }
        timerHandler.removeCallbacks(timerRunnable);
        executor.shutdown();
        super.onDestroy();
    }
}