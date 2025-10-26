package com.waqar.tracklocation;
import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.FirebaseFirestore;
import com.waqar.tracklocation.services.LocationUpdatesService;
public class MainActivity extends AppCompatActivity {
    private TextView tvStatus;
    private final String[] foregroundPerms = new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    // For Android 12+ you might want to include approximate/background semantics; but ACCESS_FINE is core.
    // Permission launchers
    private ActivityResultLauncher<String[]> requestLocationLauncher;
    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Button btnStart = findViewById(R.id.btnStart);
        Button btnStop = findViewById(R.id.btnStop);
        tvStatus = findViewById(R.id.tvStatus);
        // ✅ Step 1: Show last location from Firestore when the app opens
        FirebaseFirestore.getInstance()
                .collection("locations")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(1)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (!snapshots.isEmpty()) {
                        com.google.firebase.firestore.DocumentSnapshot doc = snapshots.getDocuments().get(0);
                        Double lat = doc.getDouble("latitude");
                        Double lon = doc.getDouble("longitude");
                        if (lat != null && lon != null) {
                            tvStatus.setText("Last Location: " + lat + ", " + lon);
                        }
                    } else {
                        tvStatus.setText("No previous location found.");
                    }
                })
                .addOnFailureListener(e -> tvStatus.setText("Failed to load last location."));
        // ✅ Step 2: Continue with your existing permission launcher and button setup
        requestLocationLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                    if (Boolean.TRUE.equals(fine)) {
                        if (requiresBackgroundPermission() && !hasBackgroundLocationPermission()) {
                            requestBackgroundPermission();
                        } else {
                            startLocationService();
                        }
                    } else {
                        Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show();
                    }
                });
        btnStart.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                requestLocationLauncher.launch(foregroundPerms);
                return;
            }
            if (requiresBackgroundPermission() &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            != PackageManager.PERMISSION_GRANTED) {
                requestBackgroundPermission();
                return;
            }
            startLocationService();
        });
        btnStop.setOnClickListener(v -> stopLocationService());
    }
    private boolean requiresBackgroundPermission() {
        // For Android 10 (API 29) and above background permission is required
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
    }
    private boolean hasBackgroundLocationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return true; // Older Android versions don’t need it
        }
        return ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private void requestBackgroundPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Request background permission using activity result contracts or show rationale
            if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
                Toast.makeText(this, "Background location permission required to track location in background.", Toast.LENGTH_LONG).show();
            }
            requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, 1001);
        } else {
            startLocationService();
        }
    }
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == 1001) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationService();
            } else {
                Toast.makeText(this, "Background location permission denied. You can enable it in settings.", Toast.LENGTH_LONG).show();
                // Optionally send user to settings:
                // startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            }
        } else {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        }
    }
    @SuppressLint("SetTextI18n")
    private void startLocationService() {
        Intent intent = new Intent(this, LocationUpdatesService.class);
        intent.setAction(LocationUpdatesService.ACTION_START_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, intent);
        } else {
            startService(intent);
        }
        tvStatus.setText("Service started");
    }
    @SuppressLint("SetTextI18n")
    private void stopLocationService() {
        Intent intent = new Intent(this, LocationUpdatesService.class);
        intent.setAction(LocationUpdatesService.ACTION_STOP_SERVICE);
        startService(intent); // service will stop itself
        tvStatus.setText("Service stopped");
    }
}