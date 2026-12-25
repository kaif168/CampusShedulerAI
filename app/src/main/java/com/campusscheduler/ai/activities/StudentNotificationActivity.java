package com.campusscheduler.ai.activities;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.adapters.GenericAdapter;
import com.campusscheduler.ai.models.NotificationItem;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class StudentNotificationActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private MaterialButton btnClearAll, btnMarkAllRead, btnFilterAll, btnFilterUnread, btnFilterImportant;
    private ProgressBar progressBar;
    private TextView tvEmptyState, tvNotificationTitle;
    private RecyclerView rvNotifications;
    private GenericAdapter<NotificationItem> adapter;
    private final List<NotificationItem> allMatchedList = new ArrayList<>();
    private final List<NotificationItem> filteredList = new ArrayList<>();
    private final Set<String> readIds = new HashSet<>();
    private String activeFilter = "ALL";
    private User currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_notification);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);
        String safeCollegeId = LocalAuthManager.getSafeCollegeId(this, getIntent());
        if (currentUser == null) {
            currentUser = new User();
            currentUser.setCollegeId(safeCollegeId);
            currentUser.setRole("STUDENT");
            if (FirebaseHelper.getAuth().getCurrentUser() != null) {
                currentUser.setUid(FirebaseHelper.getAuth().getCurrentUser().getUid());
                currentUser.setEmail(FirebaseHelper.getAuth().getCurrentUser().getEmail());
            }
        } else {
            if (currentUser.getCollegeId() == null || currentUser.getCollegeId().trim().isEmpty()) {
                currentUser.setCollegeId(safeCollegeId);
            }
            if ((currentUser.getUid() == null || currentUser.getUid().trim().isEmpty())
                    && FirebaseHelper.getAuth().getCurrentUser() != null) {
                currentUser.setUid(FirebaseHelper.getAuth().getCurrentUser().getUid());
            }
        }

        btnBack = findViewById(R.id.btnBack);
        btnClearAll = findViewById(R.id.btnClearAll);
        btnMarkAllRead = findViewById(R.id.btnMarkAllRead);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterUnread = findViewById(R.id.btnFilterUnread);
        btnFilterImportant = findViewById(R.id.btnFilterImportant);
        progressBar = findViewById(R.id.progressBar);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        tvNotificationTitle = findViewById(R.id.tvNotificationTitle);
        rvNotifications = findViewById(R.id.rvNotifications);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        if (btnClearAll != null) btnClearAll.setOnClickListener(v -> confirmClearAllNotifications());
        if (btnMarkAllRead != null) btnMarkAllRead.setOnClickListener(v -> markAllRead());

        if (btnFilterAll != null) btnFilterAll.setOnClickListener(v -> { activeFilter = "ALL"; applyFilter(); });
        if (btnFilterUnread != null) btnFilterUnread.setOnClickListener(v -> { activeFilter = "UNREAD"; applyFilter(); });
        if (btnFilterImportant != null) btnFilterImportant.setOnClickListener(v -> { activeFilter = "IMPORTANT"; applyFilter(); });

        updateRoleTitle();

        if (rvNotifications != null) {
            rvNotifications.setLayoutManager(new LinearLayoutManager(this));
            adapter = new GenericAdapter<>(filteredList, (item, holder) -> {
                String cat = item.getCategory() != null ? item.getCategory().toUpperCase() : "GENERAL";
                String badge = item.isRead() ? "[Read]" : "[UNREAD]";
                holder.setText(R.id.tvTitle, badge + " " + (item.getTitle() != null ? item.getTitle() : "Academic Notification"));
                String formattedWhen = PlatformSyncHelper.formatTimestamp(PlatformSyncHelper.parseTimestampMs(item));
                String msg = item.getMessage() != null ? item.getMessage() : "";
                holder.setText(R.id.tvSubtitle, msg + "\n\nCategory: " + cat + "  •  " + formattedWhen
                        + (item.isRead() ? "\nStatus: Read" : "\n(Tap to open or mark read)"));
                holder.itemView.setOnClickListener(v -> openNotificationDetail(item));
            }, R.layout.item_generic);
            rvNotifications.setAdapter(adapter);
        }

        loadNotifications();
    }

    private void updateRoleTitle() {
        String role = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "");
        if (tvNotificationTitle == null) return;
        switch (role) {
            case "OFFICIAL_OWNER":
                tvNotificationTitle.setText("Owner Broadcast History");
                break;
            case "COLLEGE_ADMIN":
                tvNotificationTitle.setText("Admin Notifications");
                break;
            case "TEACHER":
                tvNotificationTitle.setText("Teacher Notifications");
                break;
            default:
                tvNotificationTitle.setText("Student Notifications");
                break;
        }
    }

    private void persistNotificationRead(NotificationItem item) {
        if (item == null || item.isRead()) return;
        PlatformSyncHelper.markNotificationRead(currentUser, item, (success, errorMsg) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (success) {
                item.setRead(true);
                String keyId = item.getAnnouncementId() != null && !item.getAnnouncementId().isEmpty()
                        ? item.getAnnouncementId() : item.getId();
                if (keyId != null) readIds.add(keyId);
                if (item.getId() != null) readIds.add(item.getId());
                applyFilter();
                Toast.makeText(this, "Marked as Read", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Failed to save read status: " + (errorMsg != null ? errorMsg : "Firestore error"), Toast.LENGTH_LONG).show();
            }
        }));
    }

    private Class<?> resolveTargetDestination(NotificationItem item) {
        if (item == null) return null;
        String tType = item.getTargetType() != null ? item.getTargetType().toUpperCase(java.util.Locale.ROOT) : "";
        String text = ((item.getType() != null ? item.getType() : "") + " "
                + (item.getTitle() != null ? item.getTitle() : "")).toLowerCase(java.util.Locale.ROOT);
        String role = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "");
        if ("MEDICAL_CLAIM".equals(tType) || text.contains("medical")) return MedicalAttendanceClaimActivity.class;
        if ("CLASS_TEACHER_MAPPING".equals(tType) && "COLLEGE_ADMIN".equals(role)) return SectionActivity.class;
        if (text.contains("feedback")) return FeedbackSupportActivity.class;
        if (text.contains("profile")) return ProfileChangeRequestActivity.class;
        if (text.contains("registration") && "COLLEGE_ADMIN".equals(role)) return AdminRegistrationRequestsActivity.class;
        return null;
    }

    private void openNotificationDetail(NotificationItem item) {
        if (item == null) return;
        if (!item.isRead()) {
            persistNotificationRead(item);
        }
        String cat = item.getCategory() != null ? item.getCategory() : "GENERAL";
        String sender = item.getSenderName() != null ? item.getSenderName() : "CampusSchedulerAI System";
        String when = PlatformSyncHelper.formatTimestamp(PlatformSyncHelper.parseTimestampMs(item));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(item.getTitle() != null ? item.getTitle() : "Notification Details")
                .setMessage("Category: " + cat + "\nFrom: " + sender + "\nDate: " + when +
                        "\n\n" + (item.getMessage() != null ? item.getMessage() : ""))
                .setPositiveButton("Close", null);
        if (!item.isRead()) {
            builder.setNeutralButton("Mark as Read", (d, w) -> persistNotificationRead(item));
        }
        Class<?> targetDest = resolveTargetDestination(item);
        if (targetDest != null) {
            builder.setNegativeButton("Open Related Screen", (d, w) -> {
                android.content.Intent intent = new android.content.Intent(this, targetDest);
                String role = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "");
                if (targetDest == FeedbackSupportActivity.class && ("OFFICIAL_OWNER".equals(role) || "COLLEGE_ADMIN".equals(role))) {
                    String titleLower = item.getTitle() != null ? item.getTitle().toLowerCase(java.util.Locale.ROOT) : "";
                    if (titleLower.contains("new ") || titleLower.contains("escalated")) {
                        intent.putExtra(FeedbackSupportActivity.EXTRA_MANAGE_MODE, true);
                    }
                } else if (targetDest == MedicalAttendanceClaimActivity.class) {
                    if ("TEACHER".equals(role)) {
                        intent.putExtra(MedicalAttendanceClaimActivity.EXTRA_MODE, MedicalAttendanceClaimActivity.MODE_TEACHER);
                    } else if ("COLLEGE_ADMIN".equals(role) || "OFFICIAL_OWNER".equals(role)) {
                        intent.putExtra(MedicalAttendanceClaimActivity.EXTRA_MODE, MedicalAttendanceClaimActivity.MODE_ADMIN);
                    } else {
                        intent.putExtra(MedicalAttendanceClaimActivity.EXTRA_MODE, MedicalAttendanceClaimActivity.MODE_STUDENT);
                    }
                    if (item.getTargetId() != null && !item.getTargetId().isEmpty()) {
                        intent.putExtra(MedicalAttendanceClaimActivity.EXTRA_CLAIM_ID, item.getTargetId());
                    }
                }
                startActivity(intent);
            });
        }
        builder.show();
    }

    private void markAllRead() {
        List<NotificationItem> unread = new ArrayList<>();
        for (NotificationItem item : allMatchedList) {
            if (!item.isRead()) unread.add(item);
        }
        if (unread.isEmpty()) {
            Toast.makeText(this, "No unread notifications.", Toast.LENGTH_SHORT).show();
            return;
        }
        final int total = unread.size();
        final int[] completed = {0};
        final int[] succeeded = {0};
        final String[] lastErr = {null};
        for (NotificationItem item : unread) {
            PlatformSyncHelper.markNotificationRead(currentUser, item, (ok, err) -> runOnUiThread(() -> {
                completed[0]++;
                if (ok) {
                    succeeded[0]++;
                    item.setRead(true);
                    String keyId = item.getAnnouncementId() != null && !item.getAnnouncementId().isEmpty()
                            ? item.getAnnouncementId() : item.getId();
                    if (keyId != null) readIds.add(keyId);
                    if (item.getId() != null) readIds.add(item.getId());
                } else {
                    lastErr[0] = err;
                }
                if (completed[0] >= total) {
                    applyFilter();
                    if (lastErr[0] != null && succeeded[0] < total) {
                        Toast.makeText(this, "Marked " + succeeded[0] + "/" + total + " read. Error: " + lastErr[0], Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "All notifications marked as read.", Toast.LENGTH_SHORT).show();
                    }
                }
            }));
        }
    }

    private void confirmClearAllNotifications() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Notifications")
                .setMessage("Clear displayed notifications? Future announcements will still appear.")
                .setPositiveButton("Clear All", (dialog, which) -> {
                    long now = System.currentTimeMillis();
                    String uid = currentUser != null && currentUser.getUid() != null ? currentUser.getUid() : "default";
                    String email = currentUser != null && currentUser.getEmail() != null ? currentUser.getEmail().trim().toLowerCase() : "";
                    SharedPreferences sp = getSharedPreferences("campus_notifs", MODE_PRIVATE);
                    SharedPreferences.Editor editor = sp.edit();
                    editor.putLong("cleared_time_" + uid, now);
                    if (!email.isEmpty()) editor.putLong("cleared_time_" + email, now);
                    editor.apply();

                    allMatchedList.clear();
                    filteredList.clear();
                    applyFilter();
                    Toast.makeText(this, "Notifications cleared.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadNotifications() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        if (tvEmptyState != null) tvEmptyState.setVisibility(View.GONE);

        String uid = currentUser != null && currentUser.getUid() != null ? currentUser.getUid() : "default";
        String email = currentUser != null && currentUser.getEmail() != null ? currentUser.getEmail().trim().toLowerCase() : "";
        SharedPreferences sp = getSharedPreferences("campus_notifs", MODE_PRIVATE);
        long lastCleared = Math.max(sp.getLong("cleared_time_" + uid, 0),
                !email.isEmpty() ? sp.getLong("cleared_time_" + email, 0) : 0);

        Task<QuerySnapshot> notifTask = FirebaseHelper.getNotificationsRef().get();
        Task<QuerySnapshot> annTask = FirebaseHelper.getAnnouncementsRef().get();
        Task<QuerySnapshot> updTask = FirebaseHelper.getPlatformUpdatesRef().get();
        Task<QuerySnapshot> readTask = FirebaseHelper.getUserNotificationsRef()
                .whereEqualTo("userUid", uid).get();

        Tasks.whenAllComplete(notifTask, annTask, updTask, readTask).addOnSuccessListener(tasks -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            readIds.clear();
            if (readTask.isSuccessful() && readTask.getResult() != null) {
                for (DocumentSnapshot r : readTask.getResult().getDocuments()) {
                    if (Boolean.TRUE.equals(r.getBoolean("read"))) {
                        String nid = r.getString("notificationId");
                        if (nid != null) readIds.add(nid);
                    }
                }
            }

            Map<String, NotificationItem> deduped = new LinkedHashMap<>();

            // Gather from all three sources so Web + Android broadcasts never get missed
            List<DocumentSnapshot> candidates = new ArrayList<>();
            if (notifTask.isSuccessful() && notifTask.getResult() != null) {
                candidates.addAll(notifTask.getResult().getDocuments());
            }
            if (annTask.isSuccessful() && annTask.getResult() != null) {
                candidates.addAll(annTask.getResult().getDocuments());
            }
            if (updTask.isSuccessful() && updTask.getResult() != null) {
                candidates.addAll(updTask.getResult().getDocuments());
            }

            for (DocumentSnapshot doc : candidates) {
                try {
                    if (!PlatformSyncHelper.doesNotificationMatchUser(doc, currentUser)) continue;
                    NotificationItem item = PlatformSyncHelper.buildSafeNotificationItem(doc);
                    if (item == null) continue;
                    long ts = PlatformSyncHelper.parseTimestampMs(item);
                    if (ts > 0 && ts <= lastCleared) continue;

                    String dedupKey = item.getAnnouncementId() != null && !item.getAnnouncementId().trim().isEmpty()
                            ? item.getAnnouncementId().trim() : item.getId();
                    if (dedupKey != null && !deduped.containsKey(dedupKey)) {
                        item.setRead(readIds.contains(dedupKey) || (item.getId() != null && readIds.contains(item.getId())));
                        deduped.put(dedupKey, item);
                    }
                } catch (Exception ignored) {
                    // Never allow one malformed document to crash the Notification Center
                }
            }

            allMatchedList.clear();
            allMatchedList.addAll(deduped.values());
            Collections.sort(allMatchedList, (a, b) -> Long.compare(
                    PlatformSyncHelper.parseTimestampMs(b),
                    PlatformSyncHelper.parseTimestampMs(a)));
            applyFilter();
        }).addOnFailureListener(e -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            if (tvEmptyState != null) {
                tvEmptyState.setVisibility(View.VISIBLE);
                tvEmptyState.setText("Unable to refresh notifications right now.");
            }
        });
    }

    private void applyFilter() {
        filteredList.clear();
        int unreadCount = 0;
        for (NotificationItem item : allMatchedList) {
            if (!item.isRead()) unreadCount++;
            String cat = item.getCategory() != null ? item.getCategory().toUpperCase() : "GENERAL";
            if ("UNREAD".equals(activeFilter)) {
                if (!item.isRead()) filteredList.add(item);
            } else if ("IMPORTANT".equals(activeFilter)) {
                if ("IMPORTANT".equals(cat) || "URGENT".equals(cat)) filteredList.add(item);
            } else {
                filteredList.add(item);
            }
        }
        if (btnFilterUnread != null) {
            btnFilterUnread.setText("Unread (" + unreadCount + ")");
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (tvEmptyState != null) {
            tvEmptyState.setVisibility(filteredList.isEmpty() ? View.VISIBLE : View.GONE);
            if (filteredList.isEmpty()) {
                tvEmptyState.setText("No notifications match the selected filter.");
            }
        }
    }
}
