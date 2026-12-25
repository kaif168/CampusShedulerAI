package com.campusscheduler.ai.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PlatformUpdatesActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private Spinner spinnerUpdateType, spinnerAudience, spinnerSpecificCollege, spinnerRolePreset;
    private LinearLayout layoutSpecificCollege;
    private EditText etCustomEmails, etUpdateTitle, etUpdateMessage;
    private Button btnPublishUpdate;
    private ProgressBar progressPublish;
    private TextView tvHistoryCount, tvEmptyHistory;
    private ListView listViewUpdateHistory;

    private final List<String> historyLabels = new ArrayList<>();
    private final List<DocumentSnapshot> historyDocs = new ArrayList<>();
    private ArrayAdapter<String> historyAdapter;

    private final List<String> collegeIds = new ArrayList<>();
    private final List<String> collegeNames = new ArrayList<>();
    private ArrayAdapter<String> collegeAdapter;

    private User currentUser;

    private static final String[] CATEGORIES = {"GENERAL", "IMPORTANT", "URGENT", "SUBSCRIPTION_EXPIRING", "FEATURE", "MAINTENANCE"};
    private static final String[] SCOPES = {"All Registered Colleges", "Specific College"};
    private static final String[] ROLE_PRESETS = {
            "All Users (Admins + Teachers + Students)",
            "All Admins",
            "All Teachers",
            "All Students",
            "Admins + Teachers",
            "Teachers + Students",
            "Custom Emails"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_platform_updates);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);

        btnBack = findViewById(R.id.btnBack);
        spinnerUpdateType = findViewById(R.id.spinnerUpdateType);
        spinnerAudience = findViewById(R.id.spinnerAudience);
        spinnerSpecificCollege = findViewById(R.id.spinnerSpecificCollege);
        spinnerRolePreset = findViewById(R.id.spinnerRolePreset);
        layoutSpecificCollege = findViewById(R.id.layoutSpecificCollege);
        etCustomEmails = findViewById(R.id.etCustomEmails);
        etUpdateTitle = findViewById(R.id.etUpdateTitle);
        etUpdateMessage = findViewById(R.id.etUpdateMessage);
        btnPublishUpdate = findViewById(R.id.btnPublishUpdate);
        progressPublish = findViewById(R.id.progressPublish);
        tvHistoryCount = findViewById(R.id.tvHistoryCount);
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory);
        listViewUpdateHistory = findViewById(R.id.listViewUpdateHistory);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        setupSpinners();
        setupHistoryList();
        loadColleges();
        loadHistory();

        if (btnPublishUpdate != null) {
            btnPublishUpdate.setOnClickListener(v -> publishAnnouncement());
        }
    }

    private void setupSpinners() {
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, CATEGORIES);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerUpdateType.setAdapter(catAdapter);

        ArrayAdapter<String> scopeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, SCOPES);
        scopeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAudience.setAdapter(scopeAdapter);
        spinnerAudience.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                layoutSpecificCollege.setVisibility(pos == 1 ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        collegeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, collegeNames);
        collegeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSpecificCollege.setAdapter(collegeAdapter);

        ArrayAdapter<String> roleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ROLE_PRESETS);
        roleAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRolePreset.setAdapter(roleAdapter);
        spinnerRolePreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                etCustomEmails.setVisibility(pos == 6 ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupHistoryList() {
        historyAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, historyLabels);
        listViewUpdateHistory.setAdapter(historyAdapter);
        listViewUpdateHistory.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= historyDocs.size()) return;
            DocumentSnapshot doc = historyDocs.get(pos);
            String title = doc.getString("title");
            String msg = doc.getString("message");
            String cat = doc.getString("category");
            if (cat == null) cat = doc.getString("type");
            String preset = doc.getString("audiencePreset");
            if (preset == null) preset = doc.getString("audienceScope");
            long created = PlatformSyncHelper.safeLong(doc, "createdAt", "timestamp");
            String when = PlatformSyncHelper.formatTimestamp(created);

            new AlertDialog.Builder(this)
                    .setTitle(title != null ? title : "Announcement")
                    .setMessage("Category: " + (cat != null ? cat : "GENERAL") +
                            "\nAudience: " + (preset != null ? preset : "All Colleges") +
                            "\nPublished: " + when +
                            "\n\n" + (msg != null ? msg : ""))
                    .setPositiveButton("Close", null)
                    .show();
        });
    }

    private void loadColleges() {
        FirebaseHelper.getCollegesRef().get().addOnSuccessListener(snap -> {
            collegeIds.clear();
            collegeNames.clear();
            for (DocumentSnapshot d : snap.getDocuments()) {
                if (Boolean.TRUE.equals(d.getBoolean("deleted"))) continue;
                String cid = d.getString("id");
                if (cid == null || cid.trim().isEmpty()) cid = d.getId();
                String cname = d.getString("name");
                if (cname == null || cname.trim().isEmpty()) cname = cid;
                collegeIds.add(cid);
                collegeNames.add(cname);
            }
            collegeAdapter.notifyDataSetChanged();
        });
    }

    private void loadHistory() {
        FirebaseHelper.getAnnouncementsRef().get().addOnSuccessListener(annSnap -> {
            List<DocumentSnapshot> merged = new ArrayList<>(annSnap.getDocuments());
            FirebaseHelper.getPlatformUpdatesRef().get().addOnSuccessListener(updSnap -> {
                for (DocumentSnapshot u : updSnap.getDocuments()) {
                    boolean exists = false;
                    for (DocumentSnapshot m : merged) {
                        if (m.getId().equals(u.getId()) || m.getId().equals(u.getString("announcementId"))) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) merged.add(u);
                }
                Collections.sort(merged, (a, b) -> {
                    long tA = PlatformSyncHelper.safeLong(a, "createdAt", "timestamp");
                    long tB = PlatformSyncHelper.safeLong(b, "createdAt", "timestamp");
                    return Long.compare(tB, tA);
                });

                historyDocs.clear();
                historyLabels.clear();
                for (DocumentSnapshot doc : merged) {
                    historyDocs.add(doc);
                    String cat = PlatformSyncHelper.safeString(doc, "category", "type", "updateTypeCode");
                    String title = PlatformSyncHelper.safeString(doc, "title", "subject");
                    long ts = PlatformSyncHelper.safeLong(doc, "createdAt", "timestamp");
                    String when = PlatformSyncHelper.formatTimestamp(ts);
                    historyLabels.add("[" + (cat != null ? cat : "GENERAL") + "] " +
                            (title != null ? title : "Announcement") + "\n" + when);
                }
                historyAdapter.notifyDataSetChanged();
                tvHistoryCount.setText("Published Announcements History (" + historyDocs.size() + ")");
                tvEmptyHistory.setVisibility(historyDocs.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void publishAnnouncement() {
        String title = etUpdateTitle.getText().toString().trim();
        String message = etUpdateMessage.getText().toString().trim();
        if (title.isEmpty()) {
            etUpdateTitle.setError("Enter announcement title");
            return;
        }
        if (message.isEmpty()) {
            etUpdateMessage.setError("Enter announcement description");
            return;
        }

        String category = CATEGORIES[spinnerUpdateType.getSelectedItemPosition()];
        boolean specificCollege = spinnerAudience.getSelectedItemPosition() == 1;
        String scope = specificCollege ? "SPECIFIC_COLLEGE" : "ALL_COLLEGES";
        String targetCollegeId = null;
        String targetCollegeName = null;
        if (specificCollege) {
            int cIdx = spinnerSpecificCollege.getSelectedItemPosition();
            if (cIdx < 0 || cIdx >= collegeIds.size()) {
                Toast.makeText(this, "Please wait for colleges to load or select a college", Toast.LENGTH_SHORT).show();
                return;
            }
            targetCollegeId = collegeIds.get(cIdx);
            targetCollegeName = collegeNames.get(cIdx);
        }

        int roleIdx = spinnerRolePreset.getSelectedItemPosition();
        String presetCode;
        List<String> targetRoles = new ArrayList<>();
        switch (roleIdx) {
            case 1:
                presetCode = "ALL_ADMINS";
                targetRoles.add("COLLEGE_ADMIN");
                break;
            case 2:
                presetCode = "ALL_TEACHERS";
                targetRoles.add("TEACHER");
                break;
            case 3:
                presetCode = "ALL_STUDENTS";
                targetRoles.add("STUDENT");
                break;
            case 4:
                presetCode = "ADMINS_AND_TEACHERS";
                targetRoles.add("COLLEGE_ADMIN");
                targetRoles.add("TEACHER");
                break;
            case 5:
                presetCode = "TEACHERS_AND_STUDENTS";
                targetRoles.add("TEACHER");
                targetRoles.add("STUDENT");
                break;
            case 6:
                presetCode = "CUSTOM";
                targetRoles.addAll(Arrays.asList("COLLEGE_ADMIN", "TEACHER", "STUDENT"));
                break;
            default:
                presetCode = "ALL_USERS";
                targetRoles.addAll(Arrays.asList("COLLEGE_ADMIN", "TEACHER", "STUDENT"));
                break;
        }

        List<String> customEmails = new ArrayList<>();
        if (roleIdx == 6) {
            String raw = etCustomEmails.getText().toString().trim();
            if (raw.isEmpty()) {
                etCustomEmails.setError("Enter at least one recipient email");
                return;
            }
            for (String part : raw.split("[,;\\s]+")) {
                if (!part.trim().isEmpty()) customEmails.add(part.trim().toLowerCase());
            }
        }

        btnPublishUpdate.setEnabled(false);
        progressPublish.setVisibility(View.VISIBLE);

        PlatformSyncHelper.publishOwnerAnnouncement(
                title,
                message,
                category,
                scope,
                targetCollegeId,
                targetCollegeName,
                presetCode,
                targetRoles,
                customEmails,
                currentUser,
                (success, count, resultMsg) -> {
                    btnPublishUpdate.setEnabled(true);
                    progressPublish.setVisibility(View.GONE);
                    if (success) {
                        Toast.makeText(this, resultMsg, Toast.LENGTH_LONG).show();
                        etUpdateTitle.setText("");
                        etUpdateMessage.setText("");
                        etCustomEmails.setText("");
                        loadHistory();
                    } else {
                        Toast.makeText(this, "Failed: " + resultMsg, Toast.LENGTH_LONG).show();
                    }
                }
        );
    }
}
