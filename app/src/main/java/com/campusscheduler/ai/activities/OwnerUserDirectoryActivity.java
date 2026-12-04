package com.campusscheduler.ai.activities;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.adapters.GenericAdapter;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OwnerUserDirectoryActivity extends AppCompatActivity {

    public static final String EXTRA_MODE = "mode";
    public static final String MODE_ADMINS = "ADMINS";
    public static final String MODE_TEACHERS = "TEACHERS";
    public static final String MODE_STUDENTS = "STUDENTS";

    private static class DirectoryRecord {
        String docId;
        String sourceCollection; // "users" | "faculty" | "students"
        String uid;
        String name;
        String email;
        String phone;
        String role;
        String collegeId;
        String collegeName;
        String departmentName;
        String usn;
        String designation;
        boolean active;
        boolean deleted;
        String accountStatus;
        long createdAt;
    }

    private ImageButton btnBack;
    private TextView tvDirectoryTitle, tvStatsSummary, tvEmptyState;
    private MaterialButton btnTabAdmins, btnTabTeachers, btnTabStudents;
    private EditText etSearchUser;
    private ProgressBar progressBar;
    private RecyclerView rvUsers;

    private String currentMode = MODE_ADMINS;
    private User ownerUser;
    private final Map<String, String> collegeNamesMap = new HashMap<>();
    private final List<DirectoryRecord> allRoleRecords = new ArrayList<>();
    private final List<DirectoryRecord> filteredRecords = new ArrayList<>();
    private GenericAdapter<DirectoryRecord> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_user_directory);

        ownerUser = LocalAuthManager.getCurrentLocalUser(this);
        String passed = getIntent().getStringExtra(EXTRA_MODE);
        if (passed != null && !passed.trim().isEmpty()) {
            currentMode = passed.trim().toUpperCase(Locale.ROOT);
        }

        btnBack = findViewById(R.id.btnBack);
        tvDirectoryTitle = findViewById(R.id.tvDirectoryTitle);
        tvStatsSummary = findViewById(R.id.tvStatsSummary);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        btnTabAdmins = findViewById(R.id.btnTabAdmins);
        btnTabTeachers = findViewById(R.id.btnTabTeachers);
        btnTabStudents = findViewById(R.id.btnTabStudents);
        etSearchUser = findViewById(R.id.etSearchUser);
        progressBar = findViewById(R.id.progressBar);
        rvUsers = findViewById(R.id.rvUsers);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        if (btnTabAdmins != null) btnTabAdmins.setOnClickListener(v -> switchMode(MODE_ADMINS));
        if (btnTabTeachers != null) btnTabTeachers.setOnClickListener(v -> switchMode(MODE_TEACHERS));
        if (btnTabStudents != null) btnTabStudents.setOnClickListener(v -> switchMode(MODE_STUDENTS));

        if (etSearchUser != null) {
            etSearchUser.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applySearchFilter(); }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        if (rvUsers != null) {
            rvUsers.setLayoutManager(new LinearLayoutManager(this));
            adapter = new GenericAdapter<>(filteredRecords, (rec, holder) -> {
                String statusBadge = rec.deleted ? "[ARCHIVED]" : (rec.active ? "[ACTIVE]" : "[DEACTIVATED]");
                holder.setText(R.id.tvTitle, (rec.name != null ? rec.name : "Unnamed") + "  " + statusBadge);
                StringBuilder sub = new StringBuilder();
                sub.append(rec.email != null ? rec.email : "No email");
                if (rec.collegeName != null && !rec.collegeName.isEmpty()) {
                    sub.append("\nCollege: ").append(rec.collegeName);
                }
                if (rec.departmentName != null && !rec.departmentName.isEmpty()) {
                    sub.append("  •  Dept: ").append(rec.departmentName);
                }
                if (rec.usn != null && !rec.usn.isEmpty()) {
                    sub.append("  •  USN: ").append(rec.usn);
                }
                if (rec.phone != null && !rec.phone.isEmpty()) {
                    sub.append("\nPhone: ").append(rec.phone);
                }
                holder.setText(R.id.tvSubtitle, sub.toString());
                holder.itemView.setOnClickListener(v -> showRecordActionsDialog(rec));
            }, R.layout.item_generic);
            rvUsers.setAdapter(adapter);
        }

        updateTabHeaderUI();
        loadDirectory();
    }

    private void switchMode(String mode) {
        currentMode = mode;
        updateTabHeaderUI();
        loadDirectory();
    }

    private void updateTabHeaderUI() {
        String label = MODE_ADMINS.equals(currentMode) ? "College Admin Management"
                : MODE_TEACHERS.equals(currentMode) ? "Teacher / Faculty Management"
                : "Student Management";
        if (tvDirectoryTitle != null) tvDirectoryTitle.setText(label);
    }

    private void loadDirectory() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        if (tvEmptyState != null) tvEmptyState.setVisibility(View.GONE);

        Task<QuerySnapshot> collegesTask = FirebaseHelper.getCollegesRef().get();
        Task<QuerySnapshot> usersTask = FirebaseHelper.getUsersRef().get();
        Task<QuerySnapshot> extraTask = MODE_TEACHERS.equals(currentMode)
                ? FirebaseHelper.getFacultyRef().get()
                : (MODE_STUDENTS.equals(currentMode) ? FirebaseHelper.getStudentsRef().get() : null);

        List<Task<?>> allTasks = new ArrayList<>();
        allTasks.add(collegesTask);
        allTasks.add(usersTask);
        if (extraTask != null) allTasks.add(extraTask);

        Tasks.whenAllComplete(allTasks).addOnSuccessListener(tasks -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            collegeNamesMap.clear();
            if (collegesTask.isSuccessful() && collegesTask.getResult() != null) {
                for (DocumentSnapshot d : collegesTask.getResult().getDocuments()) {
                    String cid = d.getString("id");
                    if (cid == null || cid.isEmpty()) cid = d.getId();
                    String cname = d.getString("name");
                    if (cname != null) collegeNamesMap.put(cid, cname);
                }
            }

            Map<String, DirectoryRecord> merged = new LinkedHashMap<>();

            if (usersTask.isSuccessful() && usersTask.getResult() != null) {
                for (DocumentSnapshot d : usersTask.getResult().getDocuments()) {
                    String normRole = PlatformSyncHelper.normalizeRole(d.getString("role"));
                    boolean matches = (MODE_ADMINS.equals(currentMode) && "COLLEGE_ADMIN".equals(normRole))
                            || (MODE_TEACHERS.equals(currentMode) && "TEACHER".equals(normRole))
                            || (MODE_STUDENTS.equals(currentMode) && "STUDENT".equals(normRole));
                    if (!matches) continue;
                    DirectoryRecord r = parseDoc(d, "users");
                    String key = !r.email.isEmpty() ? r.email : r.docId;
                    merged.put(key, r);
                }
            }

            if (extraTask != null && extraTask.isSuccessful() && extraTask.getResult() != null) {
                String src = MODE_TEACHERS.equals(currentMode) ? "faculty" : "students";
                for (DocumentSnapshot d : extraTask.getResult().getDocuments()) {
                    DirectoryRecord r = parseDoc(d, src);
                    String key = !r.email.isEmpty() ? r.email : r.docId;
                    if (!merged.containsKey(key)) {
                        merged.put(key, r);
                    }
                }
            }

            allRoleRecords.clear();
            allRoleRecords.addAll(merged.values());
            applySearchFilter();
        }).addOnFailureListener(e -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Error loading users: " + e.getMessage(), Toast.LENGTH_LONG).show();
        });
    }

    private DirectoryRecord parseDoc(DocumentSnapshot d, String sourceCollection) {
        DirectoryRecord r = new DirectoryRecord();
        r.docId = d.getId();
        r.sourceCollection = sourceCollection;
        r.uid = d.getString("uid") != null ? d.getString("uid") : d.getId();
        r.name = d.getString("name") != null ? d.getString("name") : "User";
        String em = d.getString("email");
        r.email = em != null ? em.trim().toLowerCase(Locale.ROOT) : "";
        r.phone = d.getString("phone") != null ? d.getString("phone") : "";
        r.role = d.getString("role") != null ? d.getString("role") : currentMode;
        r.collegeId = d.getString("collegeId") != null ? d.getString("collegeId") : "";
        String cname = d.getString("collegeName");
        if (cname == null || cname.trim().isEmpty()) {
            cname = collegeNamesMap.get(r.collegeId);
        }
        r.collegeName = cname != null ? cname : r.collegeId;
        String dname = d.getString("departmentName");
        if (dname == null || dname.isEmpty()) dname = d.getString("departmentId");
        r.departmentName = dname != null ? dname : "";
        r.usn = d.getString("usn") != null ? d.getString("usn") : "";
        r.designation = d.getString("designation") != null ? d.getString("designation") : "";
        Boolean act = d.getBoolean("active");
        r.active = act == null || act;
        r.deleted = Boolean.TRUE.equals(d.getBoolean("deleted"));
        String accStatus = d.getString("accountStatus");
        r.accountStatus = accStatus != null ? accStatus : (r.deleted ? "ARCHIVED" : (r.active ? "ACTIVE" : "DEACTIVATED"));
        if ("DEACTIVATED".equalsIgnoreCase(r.accountStatus) || r.deleted) {
            r.active = false;
        }
        Long cAt = d.getLong("createdAt");
        r.createdAt = cAt != null ? cAt : 0L;
        return r;
    }

    private void applySearchFilter() {
        String q = etSearchUser != null ? etSearchUser.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        filteredRecords.clear();
        int activeCount = 0;
        int inactiveCount = 0;
        for (DirectoryRecord r : allRoleRecords) {
            if (r.active && !r.deleted) activeCount++; else inactiveCount++;
            if (q.isEmpty()) {
                filteredRecords.add(r);
            } else {
                String hay = (r.name + " " + r.email + " " + r.collegeName + " " + r.departmentName + " " + r.usn + " " + r.phone).toLowerCase(Locale.ROOT);
                if (hay.contains(q)) filteredRecords.add(r);
            }
        }
        if (tvStatsSummary != null) {
            tvStatsSummary.setText("Showing " + filteredRecords.size() + " of " + allRoleRecords.size() +
                    "  •  Active: " + activeCount + "  •  Deactivated/Archived: " + inactiveCount);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (tvEmptyState != null) {
            tvEmptyState.setVisibility(filteredRecords.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void showRecordActionsDialog(DirectoryRecord rec) {
        String toggleLabel = rec.active && !rec.deleted ? "Deactivate Account" : "Reactivate Account";
        String[] actions = {
                "View Full Details",
                "Edit User Profile",
                toggleLabel,
                "Archive / Safe Delete Account"
        };
        new AlertDialog.Builder(this)
                .setTitle(rec.name)
                .setItems(actions, (d, which) -> {
                    if (which == 0) showViewDetails(rec);
                    else if (which == 1) showEditDialog(rec);
                    else if (which == 2) toggleAccountActive(rec, !(rec.active && !rec.deleted));
                    else confirmArchiveUser(rec);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showViewDetails(DirectoryRecord rec) {
        new AlertDialog.Builder(this)
                .setTitle(rec.name)
                .setMessage("Email: " + rec.email +
                        "\nRole: " + rec.role +
                        "\nAccount Status: " + rec.accountStatus +
                        "\nCollege: " + rec.collegeName + " (" + rec.collegeId + ")" +
                        "\nDepartment: " + (rec.departmentName.isEmpty() ? "N/A" : rec.departmentName) +
                        (rec.usn.isEmpty() ? "" : "\nUSN: " + rec.usn) +
                        (rec.designation.isEmpty() ? "" : "\nDesignation: " + rec.designation) +
                        "\nPhone: " + (rec.phone.isEmpty() ? "N/A" : rec.phone) +
                        "\nSource Collection: " + rec.sourceCollection +
                        "\nDocument ID: " + rec.docId +
                        "\nCreated: " + PlatformSyncHelper.formatTimestamp(rec.createdAt))
                .setPositiveButton("Close", null)
                .show();
    }

    private void showEditDialog(DirectoryRecord rec) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        EditText etName = new EditText(this);
        etName.setHint("Full Name");
        etName.setText(rec.name);
        layout.addView(etName);

        EditText etPhone = new EditText(this);
        etPhone.setHint("Phone Number");
        etPhone.setText(rec.phone);
        layout.addView(etPhone);

        EditText etDept = new EditText(this);
        etDept.setHint("Department Name");
        etDept.setText(rec.departmentName);
        layout.addView(etDept);

        new AlertDialog.Builder(this)
                .setTitle("Edit " + rec.name)
                .setView(layout)
                .setPositiveButton("Save Changes", (d, w) -> {
                    String newName = etName.getText().toString().trim();
                    String newPhone = etPhone.getText().toString().trim();
                    String newDept = etDept.getText().toString().trim();
                    if (newName.isEmpty()) {
                        Toast.makeText(this, "Name is required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("name", newName);
                    updates.put("phone", newPhone);
                    updates.put("departmentName", newDept);
                    updates.put("updatedAt", System.currentTimeMillis());

                    FirebaseHelper.getFirestore().collection(rec.sourceCollection).document(rec.docId)
                            .update(updates)
                            .addOnSuccessListener(unused -> {
                                PlatformSyncHelper.writeAuditLog(
                                        "EDIT_USER",
                                        ownerUser != null ? ownerUser.getUid() : "OWNER",
                                        ownerUser != null ? ownerUser.getEmail() : "owner",
                                        "USER",
                                        rec.docId,
                                        rec.email,
                                        "Updated profile name/phone/department from Android Owner Directory"
                                );
                                Toast.makeText(this, "User updated successfully.", Toast.LENGTH_SHORT).show();
                                loadDirectory();
                            })
                            .addOnFailureListener(e -> Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toggleAccountActive(DirectoryRecord rec, boolean makeActive) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("active", makeActive);
        updates.put("deleted", false);
        updates.put("accountStatus", makeActive ? "ACTIVE" : "DEACTIVATED");
        updates.put("updatedAt", System.currentTimeMillis());

        FirebaseHelper.getFirestore().collection(rec.sourceCollection).document(rec.docId)
                .update(updates)
                .addOnSuccessListener(unused -> {
                    PlatformSyncHelper.writeAuditLog(
                            makeActive ? "REACTIVATE_USER" : "DEACTIVATE_USER",
                            ownerUser != null ? ownerUser.getUid() : "OWNER",
                            ownerUser != null ? ownerUser.getEmail() : "owner",
                            "USER",
                            rec.docId,
                            rec.email,
                            (makeActive ? "Reactivated " : "Deactivated ") + rec.role + " account"
                    );
                    Toast.makeText(this, makeActive ? "Account reactivated." : "Account deactivated.", Toast.LENGTH_SHORT).show();
                    loadDirectory();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Operation failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void confirmArchiveUser(DirectoryRecord rec) {
        new AlertDialog.Builder(this)
                .setTitle("Safe Archive / Delete User")
                .setMessage("Archive " + rec.name + " (" + rec.email + ")?\n\nThis revokes login access immediately while safely preserving historical attendance, exam, and timetable records.")
                .setPositiveButton("Archive Account", (d, w) -> {
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("active", false);
                    updates.put("deleted", true);
                    updates.put("accountStatus", "ARCHIVED");
                    updates.put("archivedAt", System.currentTimeMillis());

                    FirebaseHelper.getFirestore().collection(rec.sourceCollection).document(rec.docId)
                            .update(updates)
                            .addOnSuccessListener(unused -> {
                                PlatformSyncHelper.writeAuditLog(
                                        "ARCHIVE_USER",
                                        ownerUser != null ? ownerUser.getUid() : "OWNER",
                                        ownerUser != null ? ownerUser.getEmail() : "owner",
                                        "USER",
                                        rec.docId,
                                        rec.email,
                                        "Safely archived user preserving academic records"
                                );
                                Toast.makeText(this, "Account archived safely.", Toast.LENGTH_SHORT).show();
                                loadDirectory();
                            })
                            .addOnFailureListener(e -> Toast.makeText(this, "Archive failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
