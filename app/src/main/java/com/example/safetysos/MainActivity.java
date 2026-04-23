package com.example.safetysos;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private Button btnSOS, btnManageContacts, btnProfile;
    private TextView statusText;
    private FusedLocationProviderClient fusedLocationClient;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnSOS = findViewById(R.id.btnSOS);
        btnManageContacts = findViewById(R.id.btnManageContacts);
        btnProfile = findViewById(R.id.btnProfile);
        statusText = findViewById(R.id.statusText);
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        prefs = getSharedPreferences("AppPrefs", MODE_PRIVATE);

        btnSOS.setOnClickListener(v -> triggerSOS());
        btnManageContacts.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, ContactActivity.class)));
        btnProfile.setOnClickListener(v -> logout());
    }

    private void triggerSOS() {
        boolean hasLocation = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasSms = ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;

        if (!hasLocation || !hasSms) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.SEND_SMS
            }, 1);
            return;
        }

        statusText.setText("Status: Capturing Location...");
        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                sendSOSAlert(location);
            } else {
                statusText.setText("Status: Location Error");
                Toast.makeText(MainActivity.this, "Unable to get current location", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void sendSOSAlert(Location location) {
        JSONObject json = new JSONObject();
        try {
            json.put("latitude", location.getLatitude());
            json.put("longitude", location.getLongitude());
        } catch (JSONException e) {
            e.printStackTrace();
        }

        String token = prefs.getString("token", "");
        ApiClient.post("/trigger-sos", json, token, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(String response) {
                try {
                    JSONObject resJson = new JSONObject(response);
                    String mapsLink = resJson.getString("maps_link");
                    JSONArray notifiedContacts = resJson.getJSONArray("notified_contacts");
                    
                    if (notifiedContacts.length() == 0) {
                        runOnUiThread(() -> Toast.makeText(MainActivity.this, "No contacts found to notify!", Toast.LENGTH_LONG).show());
                    }

                    String message = "SOS! I need help. My location: " + mapsLink;
                    
                    final int contactCount = notifiedContacts.length();
                    // Send SMS to contacts
                    for (int i = 0; i < notifiedContacts.length(); i++) {
                        JSONObject c = notifiedContacts.getJSONObject(i);
                        String phone = c.getString("phone");
                        sendSMS(phone, message);
                    }

                    runOnUiThread(() -> {
                        statusText.setText("Status: SOS Alert Sent!");
                        Toast.makeText(MainActivity.this, "SOS Alert sent to " + contactCount + " contacts", Toast.LENGTH_LONG).show();
                        
                        // Start continuous location tracking
                        Intent serviceIntent = new Intent(MainActivity.this, LocationService.class);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(serviceIntent);
                        } else {
                            startService(serviceIntent);
                        }
                    });
                } catch (JSONException e) {
                    onFailure("Error parsing SOS response");
                }
            }

            @Override
            public void onFailure(String error) {
                runOnUiThread(() -> statusText.setText("Status: SOS Alert Failed"));
            }
        });
    }

    private void sendSMS(String phoneNumber, String message) {
        try {
            // Remove any non-digit characters except +
            String finalPhone = phoneNumber.replaceAll("[^0-9+]", "");
            
            // Prepend +91 if country code is missing (for India)
            if (!finalPhone.startsWith("+") && finalPhone.length() == 10) {
                finalPhone = "+91" + finalPhone;
            } else if (!finalPhone.startsWith("+") && finalPhone.length() == 12 && finalPhone.startsWith("91")) {
                finalPhone = "+" + finalPhone;
            }

            final String sendTo = finalPhone;
            runOnUiThread(() -> Toast.makeText(this, "Sending SOS to: " + sendTo, Toast.LENGTH_SHORT).show());

            SmsManager smsManager;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                smsManager = this.getSystemService(SmsManager.class);
            } else {
                smsManager = SmsManager.getDefault();
            }
            
            if (smsManager != null) {
                ArrayList<String> parts = smsManager.divideMessage(message);
                smsManager.sendMultipartTextMessage(sendTo, null, parts, null, null);
                runOnUiThread(() -> Toast.makeText(this, "SMS Sent to " + sendTo, Toast.LENGTH_SHORT).show());
            } else {
                runOnUiThread(() -> Toast.makeText(this, "SMS Manager not available", Toast.LENGTH_SHORT).show());
            }
        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(this, "Error sending SMS: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                triggerSOS();
            } else {
                Toast.makeText(this, "Permissions are required for SOS to work", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void logout() {
        String username = prefs.getString("username", "User");
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage(username + ", do you want to logout?")
                .setPositiveButton("Logout", (dialog, which) -> {
                    prefs.edit().remove("token").remove("username").apply();
                    startActivity(new Intent(MainActivity.this, LoginActivity.class));
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
