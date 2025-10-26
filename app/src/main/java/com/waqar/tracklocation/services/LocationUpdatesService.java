package com.waqar.tracklocation.services;
import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import com.google.android.gms.location.*;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.Timestamp;
import com.waqar.tracklocation.MainActivity;
import java.util.HashMap;
import java.util.Map;
public class LocationUpdatesService extends Service {
    public static final String ACTION_START_SERVICE = "START_SERVICE";
    public static final String ACTION_STOP_SERVICE = "STOP_SERVICE";
    private static final String TAG = "LocationUpdatesSvc";
    private static final int NOTIF_ID = 123456;
    private static final String CHANNEL_ID = "location_channel_01";

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private LocationRequest locationRequest;

    private FirebaseFirestore firestore;

    @Override
    public void onCreate() {
        super.onCreate();
        firestore = FirebaseFirestore.getInstance();

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        locationRequest = LocationRequest.create();
        locationRequest.setInterval(60_000); // 60s - adjust as required
        locationRequest.setFastestInterval(30_000);
        locationRequest.setPriority(Priority.PRIORITY_HIGH_ACCURACY);

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                for (Location location : locationResult.getLocations()) {
                    if (location != null) {
                        Log.d(TAG, "Location: " + location.getLatitude() + "," + location.getLongitude());
                        saveLocationToFirestore(location);
                    }
                }
            }
        };
    }
    private void saveLocationToFirestore(Location location) {
        try {
            Map<String, Object> doc = new HashMap<>();
            doc.put("latitude", location.getLatitude());
            doc.put("longitude", location.getLongitude());
            // Use server timestamp if you prefer server time:
            doc.put("timestamp", Timestamp.now()); // Firestore server-side timestamp alternative: FieldValue.serverTimestamp()
            // You can store under a collection named "locations"
            firestore.collection("locations")
                    .add(doc)
                    .addOnSuccessListener(documentReference -> Log.d(TAG, "Location saved: " + documentReference.getId()))
                    .addOnFailureListener(e -> Log.e(TAG, "Failed to save location", e));
        } catch (Exception e) {
            Log.e(TAG, "Exception saving location", e);
        }
    }
    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Location permission not granted, not starting updates");
            return;
        }
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
        Log.d(TAG, "Location updates started");
    }

    private void stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback);
        Log.d(TAG, "Location updates stopped");
    }

    private Notification createNotification() {
        createNotificationChannel();
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Tracking location")
                .setContentText("Location tracking is active")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW);

        return builder.build();
    }
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = "Location Tracking";
            String description = "Notifications for location tracking";
            int importance = NotificationManager.IMPORTANCE_LOW;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
            channel.setDescription(description);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_START_SERVICE.equals(action)) {
            Notification notification = createNotification();
            startForeground(NOTIF_ID, notification);
            startLocationUpdates();
            Log.d(TAG, "Service started in foreground");
            return START_STICKY;
        } else if (ACTION_STOP_SERVICE.equals(action)) {
            stopLocationUpdates();
            stopForeground(true);
            stopSelf();
            Log.d(TAG, "Service stopped");
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }
    @Override
    public void onDestroy() {
        super.onDestroy();
        stopLocationUpdates();
    }
    @Override
    public IBinder onBind(Intent intent) {
        return null; // not a bound service
    }
}