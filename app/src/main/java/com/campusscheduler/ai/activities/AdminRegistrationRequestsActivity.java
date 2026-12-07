package com.campusscheduler.ai.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.adapters.GenericAdapter;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.UIUtils;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminRegistrationRequestsActivity extends AppCompatActivity {

    private static final String TAB_PENDING_TEACHERS = "PENDING_TEACHERS";
    private static final String TAB_PENDING_STUDENTS = "PENDING_STUDENTS";
    private static final String TAB_APPROVED = "APPROVED";
    private static final String TAB_REJECTED = "REJECTED";

    private ImageButton btnBack;
    private Button btnTabPendingTeachers, btnTabPendingStudents, btnTabApprovedUsers, btnTabRejectedUsers;
    private ProgressBar progressRequests;
    private TextView tvEmptyRequests, tvRegCollegeSubtitle;
    private RecyclerView rvRegistrationRequests;

    private final List<DocumentSnapshot> allDocs = new ArrayList<>();
    private final List<DocumentSnapshot> visibleDocs = new ArrayList<>();
    private GenericAdapter<DocumentSnapshot> adapter;
    private User currentUser;
    private String currentTab = TAB_PENDING_TEACHERS;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_registration_requests);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);

        btnBack = findViewById(R.id.btnBack);
        btnTabPendingTeachers = findViewById(R.id.btnTabPendingTeachers);
        btnTabPendingStudents = findViewById(R.id.btnTabPendingStudents);
        btnTabApprovedUsers = findViewById(R.id.btnTabApprovedUsers);
        btnTabRejectedUsers = findViewById(R.id.btnTabRejectedUsers);
        progressRequests = findViewById(R.id.progressRequests);
        tvEmptyRequests = findViewById(R.id.tvEmptyRequests);
        tvRegCollegeSubtitle = findViewById(R.id.tvRegCollegeSubtitle);
        rvRegistrationRequests = findViewById(R.id.rvRegistrationRequests);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        if (currentUser != null && currentUser.getCollegeName() != null && tvRegCollegeSubtitle != null) {
            tvRegCollegeSubtitle.setText(currentUser.getCollegeName() + " • Teacher & Student Approvals");
        }

        rvRegistrationRequests.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GenericAdapter<>(visibleDocs, (doc, holder) -> {
            String fullName = safeStr(doc.getString("fullName"), doc.getString("name"));
            String role = safeStr(doc.getString("requestedRole"), doc.getString("role")).toUpperCase(Locale.ROOT);
            String email = safeStr(doc.getString("email"), "");
            String dept = safeStr(doc.getString("departmentName"), doc.getString("departmentId"));
            String status = safeStr(doc.getString("status"), "PENDING").toUpperCase(Locale.ROOT);
            String extra = "STUDENT".equals(role)
                    ? ("USN: " + safeStr(doc.getString("usn"), "--")
                    + " • " + safeStr(doc.getString("semester"), "Sem " + doc.get("semesterNumber"))
                    + " • Sec " + safeStr(doc.getString("section"), "A"))
                    : ("Emp: " + safeStr(doc.getString("employeeId"), "--")
                    + " • Subject: " + safeStr(doc.getString("subjectName"), "--"));

            holder.setText(R.id.tvTitle, fullName + "  [" + role + " • " + status + "]");
            holder.setText(R.id.tvSubtitle, email + "\n" + dept + " | " + extra + "\nTap to View Details / Approve / Reject");
            holder.itemView.setOnClickListener(v -> showRequestDetailDialog(doc));
        }, R.layout.item_generic);
        rvRegistrationRequests.setAdapter(adapter);

        btnTabPendingTeachers.setOnClickListener(v -> switchTab(TAB_PENDING_TEACHERS));
        btnTabPendingStudents.setOnClickListener(v -> switchTab(TAB_PENDING_STUDENTS));
        btnTabApprovedUsers.setOnClickListener(v -> switchTab(TAB_APPROVED));
        btnTabRejectedUsers.setOnClickListener(v -> switchTab(TAB_REJECTED));

        loadRequests();
    }

    private void switchTab(String tab) {
        currentTab = tab;
        applyFilter();
    }

    private void loadRequests() {
        if (currentUser == null || currentUser.getCollegeId() == null) {
            UIUtils.showToast(this, "Missing admin college context");
            return;
        }
        String adminCollegeId = currentUser.getCollegeId().trim();
        if (progressRequests != null) progressRequests.setVisibility(View.VISIBLE);

        FirebaseHelper.getUserRegistrationRequestsRef()
                .whereEqualTo("collegeId", adminCollegeId)
                .get()
                .addOnSuccessListener(snap -> {
                    if (progressRequests != null) progressRequests.setVisibility(View.GONE);
                    allDocs.clear();
                    if (snap != null) {
                        allDocs.addAll(snap.getDocuments());
                    }
                    allDocs.sort((a, b) -> {
                        Long t1 = a.getLong("createdAt");
                        Long t2 = b.getLong("createdAt");
                        return Long.compare(t2 != null ? t2 : 0L, t1 != null ? t1 : 0L);
                    });
                    updateTabLabels();
                    applyFilter();
                })
                .addOnFailureListener(e -> {
                    if (progressRequests != null) progressRequests.setVisibility(View.GONE);
                    UIUtils.showToast(this, "Failed to load requests: " + e.getMessage());
                });
    }

    private void updateTabLabels() {
        int pt = 0, ps = 0, ap = 0, rj = 0;
        for (DocumentSnapshot d : allDocs) {
            String st = safeStr(d.getString("status"), "PENDING").toUpperCase(Locale.ROOT);
            String rl = safeStr(d.getString("requestedRole"), d.getString("role")).toUpperCase(Locale.ROOT);
            if ("PENDING".equals(st)) {
                if ("TEACHER".equals(rl)) pt++;
                else ps++;
            } else if ("APPROVED".equals(st)) {
                ap++;
            } else if ("REJECTED".equals(st)) {
                rj++;
            }
        }
        btnTabPendingTeachers.setText("Pending Teachers (" + pt + ")");
        btnTabPendingStudents.setText("Pending Students (" + ps + ")");
        btnTabApprovedUsers.setText("Approved (" + ap + ")");
        btnTabRejectedUsers.setText("Rejected (" + rj + ")");
    }

    private void applyFilter() {
        visibleDocs.clear();
        for (DocumentSnapshot d : allDocs) {
            String st = safeStr(d.getString("status"), "PENDING").toUpperCase(Locale.ROOT);
            String rl = safeStr(d.getString("requestedRole"), d.getString("role")).toUpperCase(Locale.ROOT);
            if (TAB_PENDING_TEACHERS.equals(currentTab) && "PENDING".equals(st) && "TEACHER".equals(rl)) {
                visibleDocs.add(d);
            } else if (TAB_PENDING_STUDENTS.equals(currentTab) && "PENDING".equals(st) && "STUDENT".equals(rl)) {
                visibleDocs.add(d);
            } else if (TAB_APPROVED.equals(currentTab) && "APPROVED".equals(st)) {
                visibleDocs.add(d);
            } else if (TAB_REJECTED.equals(currentTab) && "REJECTED".equals(st)) {
                visibleDocs.add(d);
            }
        }
        adapter.notifyDataSetChanged();
        if (tvEmptyRequests != null) {
            tvEmptyRequests.setVisibility(visibleDocs.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void showRequestDetailDialog(DocumentSnapshot doc) {
        String fullName = safeStr(doc.getString("fullName"), doc.getString("name"));
        String email = safeStr(doc.getString("email"), "");
        String phone = safeStr(doc.getString("phone"), "--");
        String role = safeStr(doc.getString("requestedRole"), doc.getString("role")).toUpperCase(Locale.ROOT);
        String colName = safeStr(doc.getString("collegeName"), doc.getString("collegeId"));
        String dept = safeStr(doc.getString("departmentName"), doc.getString("departmentId"));
        String status = safeStr(doc.getString("status"), "PENDING").toUpperCase(Locale.ROOT);
        Long createdAt = doc.getLong("createdAt");
        String dateText = createdAt != null
                ? new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(createdAt))
                : "--";

        StringBuilder msg = new StringBuilder();
        msg.append("Full Name: ").append(fullName).append("\n");
        msg.append("Email: ").append(email).append("\n");
        msg.append("Phone: ").append(phone).append("\n");
        msg.append("Requested Role: ").append(role).append("\n");
        msg.append("College: ").append(colName).append("\n");
        msg.append("Department: ").append(dept).append("\n");
        if ("STUDENT".equals(role)) {
            msg.append("USN / ID: ").append(safeStr(doc.getString("usn"), "--")).append("\n");
            msg.append("Semester: ").append(safeStr(doc.getString("semester"), "--")).append("\n");
            msg.append("Section: ").append(safeStr(doc.getString("section"), "A"))
                    .append(" (Batch: ").append(safeStr(doc.getString("batch"), "ALL")).append(")\n");
        } else {
            msg.append("Employee ID: ").append(safeStr(doc.getString("employeeId"), "--")).append("\n");
            msg.append("Primary Subject: ").append(safeStr(doc.getString("subjectName"), "--")).append("\n");
            msg.append("Designation: ").append(safeStr(doc.getString("designation"), "Faculty")).append("\n");
            msg.append("Qualification: ").append(safeStr(doc.getString("qualification"), "--")).append("\n");
        }
        msg.append("Registration Date: ").append(dateText).append("\n");
        msg.append("Current Status: ").append(status);
        String rej = doc.getString("rejectionReason");
        if (rej != null && !rej.trim().isEmpty()) {
            msg.append("\nRejection Reason: ").append(rej);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Registration Request")
                .setMessage(msg.toString())
                .setNeutralButton("Close", null);

        if ("PENDING".equals(status)) {
            b.setPositiveButton("Approve", (d, w) -> processDecision(doc, "APPROVED", null));
            b.setNegativeButton("Reject", (d, w) -> promptRejectionReason(doc));
        }
        b.show();
    }

    private void promptRejectionReason(DocumentSnapshot doc) {
        EditText etReason = new EditText(this);
        etReason.setHint("Enter rejection reason (required)");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        etReason.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Reject Registration")
                .setView(etReason)
                .setPositiveButton("Confirm Reject", (d, w) -> {
                    String reason = etReason.getText() != null ? etReason.getText().toString().trim() : "";
                    if (reason.isEmpty()) {
                        UIUtils.showToast(this, "Rejection reason is required");
                        return;
                    }
                    processDecision(doc, "REJECTED", reason);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void processDecision(DocumentSnapshot reqDoc, String decision, String reason) {
        if (currentUser == null) return;
        String adminCollege = currentUser.getCollegeId() != null ? currentUser.getCollegeId().trim() : "";
        String reqCollege = reqDoc.getString("collegeId") != null ? reqDoc.getString("collegeId").trim() : "";
        if (!adminCollege.equals(reqCollege)) {
            UIUtils.showAlert(this, "Access Denied", "Cannot approve or reject users from another college.");
            return;
        }

        boolean isApproved = "APPROVED".equals(decision);
        long now = System.currentTimeMillis();
        String userUid = reqDoc.getString("userUid");
        String role = safeStr(reqDoc.getString("requestedRole"), reqDoc.getString("role")).toUpperCase(Locale.ROOT);
        String colName = safeStr(reqDoc.getString("collegeName"), colDefault());
        String email = safeStr(reqDoc.getString("email"), "");
        String fullName = safeStr(reqDoc.getString("fullName"), reqDoc.getString("name"));

        WriteBatch batch = FirebaseHelper.getFirestore().batch();

        Map<String, Object> reqUpd = new HashMap<>();
        reqUpd.put("status", decision);
        reqUpd.put("approvalStatus", isApproved ? "approved" : "rejected");
        reqUpd.put("rejectionReason", isApproved ? "" : reason);
        reqUpd.put("reviewedByUid", currentUser.getUid());
        reqUpd.put("reviewedByName", safeStr(currentUser.getName(), "College Admin"));
        reqUpd.put("approvedByUid", isApproved ? currentUser.getUid() : null);
        reqUpd.put("approvedAt", isApproved ? now : null);
        reqUpd.put("rejectedAt", isApproved ? null : now);
        reqUpd.put("updatedAt", now);
        batch.set(reqDoc.getReference(), reqUpd, SetOptions.merge());

        if (userUid != null && !userUid.isEmpty()) {
            Map<String, Object> usrUpd = new HashMap<>();
            usrUpd.put("active", isApproved);
            usrUpd.put("accountStatus", isApproved ? "APPROVED" : "REJECTED");
            usrUpd.put("approvalStatus", isApproved ? "approved" : "rejected");
            usrUpd.put("rejectionReason", isApproved ? "" : reason);
            usrUpd.put("approvedByUid", isApproved ? currentUser.getUid() : null);
            usrUpd.put("approvedAt", isApproved ? now : null);
            usrUpd.put("updatedAt", now);
            batch.set(FirebaseHelper.getUsersRef().document(userUid), usrUpd, SetOptions.merge());

            Map<String, Object> subProfileUpd = new HashMap<>();
            subProfileUpd.put("active", isApproved);
            subProfileUpd.put("accountStatus", isApproved ? "APPROVED" : "REJECTED");
            subProfileUpd.put("approvalStatus", isApproved ? "approved" : "rejected");
            subProfileUpd.put("updatedAt", now);

            if ("TEACHER".equals(role)) {
                String facId = safeStr(reqDoc.getString("facultyDocId"), "FAC_" + userUid);
                batch.set(FirebaseHelper.getFacultyRef().document(facId), subProfileUpd, SetOptions.merge());
            } else {
                String stuId = safeStr(reqDoc.getString("studentDocId"), "STU_" + userUid);
                batch.set(FirebaseHelper.getStudentsRef().document(stuId), subProfileUpd, SetOptions.merge());
            }
        }

        String notifId = "NOTIF_REG_DEC_" + now;
        Map<String, Object> notif = new HashMap<>();
        notif.put("id", notifId);
        notif.put("collegeId", reqCollege);
        notif.put("title", isApproved ? "Registration Approved — Welcome to " + colName : "Registration Request Rejected");
        notif.put("message", isApproved
                ? "Your " + role + " registration was approved by " + safeStr(currentUser.getName(), "College Admin") + ". You can now sign in."
                : "Your " + role + " registration was rejected. Reason: " + reason);
        notif.put("type", "IMPORTANT");
        notif.put("category", "IMPORTANT");
        notif.put("recipientRole", role);
        notif.put("targetUserUid", userUid);
        notif.put("senderRole", "COLLEGE_ADMIN");
        notif.put("senderName", safeStr(currentUser.getName(), "College Admin"));
        notif.put("timestamp", String.valueOf(now));
        notif.put("createdAt", now);
        batch.set(FirebaseHelper.getNotificationsRef().document(notifId), notif);

        batch.commit().addOnSuccessListener(unused -> {
            UIUtils.showToast(this, (isApproved ? "Approved " : "Rejected ") + fullName + " (" + email + ")");
            loadRequests();
        }).addOnFailureListener(e -> UIUtils.showToast(this, "Decision save failed: " + e.getMessage()));
    }

    private String colDefault() {
        return currentUser != null && currentUser.getCollegeName() != null
                ? currentUser.getCollegeName() : "CampusSchedulerAI";
    }

    private String safeStr(String a, String fallback) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return fallback != null ? fallback.trim() : "";
    }
}
