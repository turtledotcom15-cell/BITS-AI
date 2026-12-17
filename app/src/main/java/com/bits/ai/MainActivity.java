package com.bits.ai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.content.Intent;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

// Lightweight local-network device discovery and manual device registry for BITS. Android 7+ compatible.
public class MainActivity extends Activity {
    private static final String PREFS = "bits_devices";
    private static final String KEY_DEVICES = "saved_devices";
    private static final int BG = 0xFF0B1220;
    private static final int PANEL = 0xFF172338;
    private static final int ACCENT = 0xFF45A6FF;
    private static final int MUTED = 0xFF9EACC2;

    private LinearLayout root;
    private LinearLayout deviceList;
    private TextView status;
    private Button scanButton;
    private final ExecutorService scanner = Executors.newFixedThreadPool(24);
    private final List<Device> devices = new ArrayList<>();
    private volatile boolean scanning = false;
    private static final int SPEECH_REQUEST = 42;
    private TextToSpeech tts;

    private static class Device {
        String name;
        String ip;
        int port;
        boolean automatic;

        Device(String name, String ip, int port, boolean automatic) {
            this.name = name;
            this.ip = ip;
            this.port = port;
            this.automatic = automatic;
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        tts = new TextToSpeech(this, result -> { if (result == TextToSpeech.SUCCESS) tts.setLanguage(Locale.getDefault()); });
        loadDevices();
        buildScreen();
        renderDevices();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(24));
        root.setBackgroundColor(BG);
        scroll.addView(root);

        TextView brand = text("BITS", 32, 0xFFFFFFFF, true);
        root.addView(brand);
        TextView subtitle = text("UNIVERSAL DEVICE CONTROLLER", 12, ACCENT, true);
        subtitle.setPadding(0, dp(2), 0, dp(16));
        root.addView(subtitle);

        TextView intro = text("Your devices. One dashboard.", 19, 0xFFFFFFFF, true);
        root.addView(intro);
        TextView explain = text("Find compatible devices on your home Wi-Fi or add a device by IP address.", 14, MUTED, false);
        explain.setPadding(0, dp(6), 0, dp(16));
        root.addView(explain);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        scanButton = button("SCAN WI-FI");
        scanButton.setOnClickListener(v -> discoverDevices());
        Button add = button("+ ADD DEVICE");
        add.setOnClickListener(v -> showAddDialog());
        actions.addView(scanButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        addParams.leftMargin = dp(8);
        actions.addView(add, addParams);
        root.addView(actions);

        Button voice = button("🎙 TALK TO BITS AI");
        voice.setOnClickListener(v -> listen());
        LinearLayout.LayoutParams voiceParams = new LinearLayout.LayoutParams(-1, dp(46));
        voiceParams.topMargin = dp(8);
        root.addView(voice, voiceParams);

        status = text("Ready. Automatic discovery checks your local Wi-Fi subnet for common device services.", 13, MUTED, false);
        status.setPadding(0, dp(14), 0, dp(16));
        root.addView(status);

        TextView section = text("SAVED DEVICES", 13, ACCENT, true);
        section.setPadding(0, dp(8), 0, dp(10));
        root.addView(section);

        deviceList = new LinearLayout(this);
        deviceList.setOrientation(LinearLayout.VERTICAL);
        root.addView(deviceList);

        TextView note = text("Discovery is best-effort: devices that hide their network services may not appear automatically. Add those manually. Actual controls depend on each device's supported network interface.", 12, MUTED, false);
        note.setPadding(0, dp(18), 0, 0);
        root.addView(note);

        setContentView(scroll);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextSize(12);
        b.setTextColor(0xFFFFFFFF);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        return b;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }


    private void listen() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say: scan devices, add device, or help");
        try {
            startActivityForResult(intent, SPEECH_REQUEST);
        } catch (Exception e) {
            status.setText("Speech recognition is not available on this tablet.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SPEECH_REQUEST && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String command = matches.get(0).toLowerCase(Locale.ROOT);
                if (command.contains("scan") || command.contains("discover")) {
                    speak("Starting device discovery");
                    discoverDevices();
                } else if (command.contains("add")) {
                    speak("Opening manual device setup");
                    showAddDialog();
                } else {
                    status.setText("Voice commands: say scan devices, add device, or help.");
                    speak("You can say scan devices or add device. Device actions will be added after each device integration is configured.");
                }
            }
        }
    }

    private void speak(String message) {
        if (tts != null) tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "bits-voice");
    }

    private void loadDevices() {
        devices.clear();
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_DEVICES, "[]");
        try {
            JSONArray array = new JSONArray(saved);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                devices.add(new Device(o.optString("name", "Device"), o.optString("ip", ""), o.optInt("port", 0), o.optBoolean("automatic", false)));
            }
        } catch (Exception ignored) { }
    }

    private void saveDevices() {
        JSONArray array = new JSONArray();
        try {
            for (Device d : devices) {
                JSONObject o = new JSONObject();
                o.put("name", d.name);
                o.put("ip", d.ip);
                o.put("port", d.port);
                o.put("automatic", d.automatic);
                array.put(o);
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_DEVICES, array.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void renderDevices() {
        if (deviceList == null) return;
        deviceList.removeAllViews();
        if (devices.isEmpty()) {
            TextView empty = text("No devices saved yet. Tap SCAN WI-FI or + ADD DEVICE.", 14, MUTED, false);
            empty.setPadding(dp(14), dp(18), dp(14), dp(18));
            empty.setBackgroundColor(PANEL);
            deviceList.addView(empty);
            return;
        }
        Collections.sort(devices, Comparator.comparing((Device d) -> d.name.toLowerCase(Locale.ROOT)));
        for (final Device d : devices) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackgroundColor(PANEL);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = dp(9);
            deviceList.addView(card, cp);

            TextView name = text(d.name, 17, 0xFFFFFFFF, true);
            card.addView(name);
            String source = d.automatic ? "AUTO-DISCOVERED" : "MANUALLY ADDED";
            TextView details = text(d.ip + (d.port > 0 ? "  •  port " + d.port : "") + "  •  " + source, 12, MUTED, false);
            details.setPadding(0, dp(4), 0, dp(10));
            card.addView(details);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button test = button("TEST");
            test.setOnClickListener(v -> testDevice(d));
            row.addView(test, new LinearLayout.LayoutParams(0, dp(42), 1));
            if (d.port == 80 || d.port == 8080 || d.port == 8008) {
                Button open = button("OPEN");
                open.setOnClickListener(v -> openDevice(d));
                LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, dp(42), 1);
                op.leftMargin = dp(6);
                row.addView(open, op);
            }
            Button remove = button("REMOVE");
            remove.setOnClickListener(v -> {
                devices.remove(d);
                saveDevices();
                renderDevices();
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(42), 1);
            rp.leftMargin = dp(6);
            row.addView(remove, rp);
            card.addView(row);
        }
    }

    private void showAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Device name (e.g. Samsung TV)");
        form.addView(name);
        EditText ip = new EditText(this);
        ip.setSingleLine(true);
        ip.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        ip.setHint("IP address (e.g. 192.168.1.20)");
        form.addView(ip);
        EditText port = new EditText(this);
        port.setSingleLine(true);
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        port.setHint("Web/control port (optional, e.g. 80)");
        form.addView(port);

        new AlertDialog.Builder(this)
                .setTitle("Add a device")
                .setMessage("Use the device's local IP address. Leave port blank if unknown.")
                .setView(form)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SAVE", (dialog, which) -> {
                    String n = name.getText().toString().trim();
                    String address = ip.getText().toString().trim();
                    String p = port.getText().toString().trim();
                    if (n.isEmpty() || !validIp(address)) {
                        Toast.makeText(this, "Enter a name and valid IPv4 address.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    int portNumber = 0;
                    try { if (!p.isEmpty()) portNumber = Integer.parseInt(p); } catch (Exception ignored) { }
                    if (portNumber < 0 || portNumber > 65535) {
                        Toast.makeText(this, "Port must be between 1 and 65535.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    upsert(new Device(n, address, portNumber, false));
                    status.setText("Saved " + n + ". You can test its connection now.");
                }).show();
    }

    private boolean validIp(String ip) {
        if (ip == null || !ip.matches("([0-9]{1,3}\\.){3}[0-9]{1,3}")) return false;
        String[] parts = ip.split("\\.");
        for (String part : parts) {
            try { int n = Integer.parseInt(part); if (n < 0 || n > 255) return false; }
            catch (Exception e) { return false; }
        }
        return true;
    }

    private void upsert(Device d) {
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i).ip.equals(d.ip)) {
                devices.set(i, d);
                saveDevices();
                renderDevices();
                return;
            }
        }
        devices.add(d);
        saveDevices();
        renderDevices();
    }

    private void discoverDevices() {
        if (scanning) return;
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi == null || !wifi.isWifiEnabled()) {
            status.setText("Turn on Wi-Fi and connect to your home network first.");
            return;
        }
        DhcpInfo dhcp = wifi.getDhcpInfo();
        if (dhcp == null || dhcp.ipAddress == 0) {
            status.setText("Couldn't read the Wi-Fi network address. Check that you're connected to Wi-Fi.");
            return;
        }

        int ip = Integer.reverseBytes(dhcp.ipAddress);
        int mask = Integer.reverseBytes(dhcp.netmask);
        int prefix = Integer.bitCount(mask);
        if (prefix < 24) mask = 0xFFFFFF00; // Limit broad networks to the tablet's /24 segment.
        final int network = ip & mask;
        final int first = network + 1;
        final int last = (network | ~mask) - 1;
        final String ownIp = ipv4(ip);
        final int expectedHosts = Math.max(0, Math.min(254, last - first + 1) - (ip >= first && ip <= last ? 1 : 0));
        if (expectedHosts == 0) {
            status.setText("No other addresses are available to scan on this Wi-Fi segment.");
            return;
        }

        scanning = true;
        scanButton.setEnabled(false);
        status.setText("Scanning your local Wi-Fi segment for common device services…");
        final AtomicInteger checked = new AtomicInteger(0);
        final AtomicInteger found = new AtomicInteger(0);
        final List<Device> discovered = Collections.synchronizedList(new ArrayList<Device>());

        for (int host = first; host <= last && host - first < 254; host++) {
            final int candidate = host;
            final String address = ipv4(candidate);
            if (address.equals(ownIp)) continue;
            scanner.execute(() -> {
                int openPort = findServicePort(address);
                if (openPort > 0) {
                    String label = guessName(openPort);
                    discovered.add(new Device(label, address, openPort, true));
                    found.incrementAndGet();
                }
                int done = checked.incrementAndGet();
                if (done % 20 == 0) {
                    runOnUiThread(() -> status.setText("Scanning… checked " + done + " addresses; found " + found.get() + " possible devices."));
                }
                if (done >= expectedHosts) {
                    runOnUiThread(() -> finishScan(discovered));
                }
            });
        }
    }

    private int findServicePort(String address) {
        int[] ports = {8008, 8009, 8060, 5555, 8080, 80, 8000, 7000};
        for (int port : ports) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(address, port), 220);
                return port;
            } catch (Exception ignored) {
            } finally {
                try { socket.close(); } catch (Exception ignored) { }
            }
        }
        return 0;
    }

    private String guessName(int port) {
        if (port == 8008 || port == 8009) return "Google Cast device";
        if (port == 8060) return "Roku device";
        if (port == 5555) return "Android device (ADB service)";
        if (port == 7000) return "AirPlay-compatible device";
        return "Network device";
    }

    private void finishScan(List<Device> found) {
        int added = 0;
        synchronized (found) {
            for (Device d : found) {
                boolean exists = false;
                for (Device saved : devices) if (saved.ip.equals(d.ip)) { exists = true; break; }
                if (!exists) { devices.add(d); added++; }
            }
        }
        saveDevices();
        renderDevices();
        scanning = false;
        scanButton.setEnabled(true);
        status.setText("Scan complete. Found " + found.size() + " possible devices; added " + added + " new device(s). Devices that don't expose these services can be added manually.");
    }

    private String ipv4(int value) {
        return ((value >> 24) & 255) + "." + ((value >> 16) & 255) + "." + ((value >> 8) & 255) + "." + (value & 255);
    }

    private void testDevice(Device d) {
        status.setText("Testing " + d.name + "…");
        scanner.execute(() -> {
            boolean reachable = false;
            if (d.port > 0) {
                Socket socket = new Socket();
                try {
                    socket.connect(new InetSocketAddress(d.ip, d.port), 1200);
                    reachable = true;
                } catch (Exception ignored) {
                } finally {
                    try { socket.close(); } catch (Exception ignored) { }
                }
            } else {
                try { reachable = InetAddress.getByName(d.ip).isReachable(1200); }
                catch (Exception ignored) { }
            }
            final boolean result = reachable;
            runOnUiThread(() -> status.setText(result ? d.name + " responded at " + d.ip + "." : "No response from " + d.ip + ". It may be asleep or block network checks."));
        });
    }

    private void openDevice(Device d) {
        try {
            String scheme = d.port == 443 ? "https" : "http";
            String url = scheme + "://" + d.ip + (d.port == 80 ? "" : ":" + d.port);
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "No browser available to open this device.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        scanner.shutdownNow();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
