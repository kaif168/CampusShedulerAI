package com.campusscheduler.ai.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.google.android.material.button.MaterialButton;

public class AboutActivity extends AppCompatActivity {

    private static final String[] FEATURES = {
            "✓  AI-Based Timetable Generation",
            "✓  College Administration",
            "✓  Faculty Management",
            "✓  Student Management",
            "✓  Academic Scheduling",
            "✓  Attendance Management",
            "✓  Examination Management",
            "✓  Teacher and Student Dashboards",
            "✓  Reports and Analytics",
            "✓  Notifications and Announcements",
            "✓  Android and Website Integration"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        ImageButton btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        TextView tvFeatures = findViewById(R.id.tvFeaturesList);
        if (tvFeatures != null) {
            tvFeatures.setText(String.join("\n", FEATURES));
        }

        TextView tvPhone = findViewById(R.id.tvContactPhone);
        if (tvPhone != null) {
            tvPhone.setText("Phone: " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE);
            tvPhone.setOnClickListener(v -> dialSupport());
        }

        MaterialButton btnCall = findViewById(R.id.btnCallSupport);
        if (btnCall != null) {
            btnCall.setOnClickListener(v -> dialSupport());
        }

        MaterialButton btnWhatsapp = findViewById(R.id.btnWhatsappSupport);
        if (btnWhatsapp != null) {
            btnWhatsapp.setOnClickListener(v -> openWhatsappSupport());
        }
    }

    private void dialSupport() {
        try {
            Intent dialIntent = new Intent(Intent.ACTION_DIAL,
                    Uri.parse("tel:" + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE));
            startActivity(dialIntent);
        } catch (Exception e) {
            Toast.makeText(this, "Contact: " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE, Toast.LENGTH_LONG).show();
        }
    }

    private void openWhatsappSupport() {
        try {
            Intent waIntent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/91" + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE));
            startActivity(waIntent);
        } catch (Exception e) {
            Toast.makeText(this, "WhatsApp not available. Call " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE, Toast.LENGTH_LONG).show();
        }
    }
}
