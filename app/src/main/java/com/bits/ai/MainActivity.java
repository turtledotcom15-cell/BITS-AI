package com.bits.ai;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int SPEECH_REQUEST = 42;
    private TextView status;
    private TextToSpeech tts;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        tts = new TextToSpeech(this, result -> { if (result == TextToSpeech.SUCCESS) tts.setLanguage(Locale.getDefault()); });
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(28, 28, 28, 28);
        TextView title = new TextView(this); title.setText("BITS AI"); title.setTextSize(34); title.setGravity(Gravity.CENTER);
        TextView sub = new TextView(this); sub.setText("Your tablet voice assistant • Starter edition"); sub.setTextSize(16); sub.setGravity(Gravity.CENTER);
        status = new TextView(this); status.setText("Tap the microphone button and speak a command."); status.setTextSize(17); status.setGravity(Gravity.CENTER);
        Button talk = new Button(this); talk.setText("TALK TO BITS AI"); talk.setOnClickListener(v -> listen());
        Button settings = new Button(this); settings.setText("OPEN TABLET SETTINGS"); settings.setOnClickListener(v -> startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)));
        Button help = new Button(this); help.setText("WHAT CAN I DO?"); help.setOnClickListener(v -> { status.setText("Try: open YouTube, open Settings, open Chrome, volume up, volume down, or open Netflix."); speak("Try saying open YouTube, open Settings, open Chrome, volume up, volume down, or open Netflix."); });
        layout.addView(title); layout.addView(sub); layout.addView(status); layout.addView(talk); layout.addView(settings); layout.addView(help);
        setContentView(layout);
    }

    private void listen() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to BITS AI");
        try { startActivityForResult(intent, SPEECH_REQUEST); }
        catch (Exception e) { status.setText("Speech recognition isn't available on this tablet."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SPEECH_REQUEST && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) runCommand(matches.get(0));
        }
    }

    private void runCommand(String raw) {
        String command = raw.toLowerCase(Locale.ROOT).trim();
        status.setText("You said: " + raw);
        if (command.contains("open youtube")) openApp("com.google.android.youtube", "YouTube");
        else if (command.contains("open netflix")) openApp("com.netflix.mediaclient", "Netflix");
        else if (command.contains("open chrome")) openApp("com.android.chrome", "Chrome");
        else if (command.contains("open settings")) { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); speak("Opening settings"); }
        else if (command.contains("volume up")) { ((android.media.AudioManager)getSystemService(AUDIO_SERVICE)).adjustVolume(android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); speak("Volume up"); }
        else if (command.contains("volume down")) { ((android.media.AudioManager)getSystemService(AUDIO_SERVICE)).adjustVolume(android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); speak("Volume down"); }
        else { status.setText("I heard: " + raw + "\nI don't know that command yet."); speak("I heard you, but I don't know that command yet."); }
    }
    private void openApp(String pkg, String name) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) { startActivity(launch); speak("Opening " + name); }
        else { status.setText(name + " isn't installed on this tablet."); speak(name + " is not installed."); }
    }
    private void speak(String text) { if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bits-speech"); }
    @Override protected void onDestroy() { if (tts != null) { tts.stop(); tts.shutdown(); } super.onDestroy(); }
}
