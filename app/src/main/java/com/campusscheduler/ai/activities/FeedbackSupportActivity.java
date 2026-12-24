package com.campusscheduler.ai.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class FeedbackSupportActivity extends AppCompatActivity {

    public static final String EXTRA_MANAGE_MODE = "manageMode"; // false = user submit+track; true = Admin/Owner review board

    private static final String[] CATEGORY_KEYS = {
            "SUGGEST_FEATURE", "SUGGEST_IMPROVEMENT", "REPORT_PROBLEM", "TECH_SUPPORT", "OTHER"
    };
    private static final String[] CATEGORY_LABELS = {
            "Suggest a New Feature",
            "Suggest an Improvement",
            "Report a Problem / Bug",
            "Request Technical Support",
            "Other Feedback"
    };
    private static final String[] PRIORITIES = {"LOW", "MEDIUM", "HIGH"};
    private static final String[] MANAGE_STATUSES = {"SUBMITTED", "UNDER_REVIEW", "IN_PROGRESS", "RESOLVED", "REJECTED"};

    private ImageButton btnBack;
    private TextView tvFeedbackHeader, tvFeedbackSubheader, tvAttachmentStatus, tvFeedbackListHeader, tvEmptyFeedback;
    private MaterialCardView cardSubmitFeedback;
    private Spinner spFeedbackCategory, spFeedbackPriority;
    private EditText etFeedbackSubject, etFeedbackDescription;
    private MaterialButton btnAttachScreenshot, btnSubmitFeedback;
    private RecyclerView rvFeedbackList;

    private User currentUser;
    private boolean manageMode = false;
    private boolean isOwner = false;
    private String attachmentDataUrl = null;
    private final List<DocumentSnapshot> feedbackDocs = new ArrayList<>();
    private GenericAdapter<DocumentSnapshot> adapter;

    private final ActivityResultLauncher<String> imagePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    String data = PlatformSyncHelper.compressImageUriToBase64(this, uri, 900, 75);
                    if (data != null) {
                        attachmentDataUrl = data;
                        if (tvAttachmentStatus != null) tvAttachmentStatus.setText("Screenshot attached ✓");
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_feedback_support);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);
        manageMode = getIntent() != null && getIntent().getBooleanExtra(EXTRA_MANAGE_MODE, false);
        String role = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "STUDENT");
        isOwner = "OFFICIAL_OWNER".equals(role);

        btnBack = findViewById(R.id.btnBack);
        tvFeedbackHeader = findViewById(R.id.tvFeedbackHeader);
        tvFeedbackSubheader = findViewById(R.id.tvFeedbackSubheader);
        cardSubmitFeedback = findViewById(R.id.cardSubmitFeedback);
        spFeedbackCategory = findViewById(R.id.spFeedbackCategory);
        spFeedbackPriority = findViewById(R.id.spFeedbackPriority);
        etFeedbackSubject = findViewById(R.id.etFeedbackSubject);
        etFeedbackDescription = findViewById(R.id.etFeedbackDescription);
        btnAttachScreenshot = findViewById(R.id.btnAttachScreenshot);
        tvAttachmentStatus = findViewById(R.id.tvAttachmentStatus);
        btnSubmitFeedback = findViewById(R.id.btnSubmitFeedback);
        tvFeedbackListHeader = findViewById(R.id.tvFeedbackListHeader);
        tvEmptyFeedback = findViewById(R.id.tvEmptyFeedback);
        rvFeedbackList = findViewById(R.id.rvFeedbackList);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        if (manageMode) {
            if (cardSubmitFeedback != null) cardSubmitFeedback.setVisibility(View.GONE);
            if (tvFeedbackHeader != null) {
                tvFeedbackHeader.setText(isOwner ? "Owner • Admin Support Tickets" : "Admin • College Feedback Management");
            }
            if (tvFeedbackSubheader != null) {
                tvFeedbackSubheader.setText(isOwner
                        ? "Manage technical feedback escalated by College Admins"
                        : "Manage feedback & support tickets submitted by Teachers and Students in your college");
            }
            if (tvFeedbackListHeader != null) {
                tvFeedbackListHeader.setText("Submitted Feedback Tickets (Tap to Review & Update Status):");
            }
        } else {
            ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CATEGORY_LABELS);
            spFeedbackCategory.setAdapter(catAdapter);
            ArrayAdapter<String> priAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, PRIORITIES);
            spFeedbackPriority.setAdapter(priAdapter);
            spFeedbackPriority.setSelection(1);

            if (btnAttachScreenshot != null) btnAttachScreenshot.setOnClickListener(v -> imagePicker.launch("image/*"));
            if (btnSubmitFeedback != null) btnSubmitFeedback.setOnClickListener(v -> submitFeedback());
        }

        rvFeedbackList.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GenericAdapter<>(feedbackDocs, (doc, holder) -> {
            String subj = PlatformSyncHelper.safeString(doc, "subject", "title", "topic");
            String status = PlatformSyncHelper.safeString(doc, "status");
            if (status == null) status = "SUBMITTED";
            String cat = PlatformSyncHelper.safeString(doc, "category", "feedbackCategory");
            String pri = PlatformSyncHelper.safeString(doc, "priority");
            String userName = PlatformSyncHelper.safeString(doc, "userName", "senderName", "name");
            String userRole = PlatformSyncHelper.safeString(doc, "userRole", "role");
            String desc = PlatformSyncHelper.safeString(doc, "description", "message", "details", "body");
            String resp = PlatformSyncHelper.safeString(doc, "adminResponse", "response", "responseText");
            long created = PlatformSyncHelper.safeLong(doc, "createdAt", "timestamp");

            boolean isRead = false;
            Object readObj = doc.get("readByUids");
            if (readObj instanceof List<?> && currentUser != null && currentUser.getUid() != null) {
                isRead = ((List<?>) readObj).contains(currentUser.getUid());
            }
            String readTag = manageMode ? (isRead ? "[Read] " : "[UNREAD] ") : "";

            holder.setText(R.id.tvTitle, readTag + (subj != null ? subj : "Feedback") + "  [" + status.toUpperCase(Locale.ROOT) + "]");
            StringBuilder sub = new StringBuilder();
            sub.append(userName != null ? userName : "User").append(" (").append(userRole != null ? userRole : "").append(")");
            sub.append(" • ").append(cat != null ? cat : "OTHER").append(" • Priority: ").append(pri != null ? pri : "MEDIUM");
            sub.append("\n").append(desc != null ? desc : "");
            if (resp != null && !resp.isEmpty()) {
                sub.append("\nResponse: ").append(resp);
            }
            sub.append("\nSubmitted: ").append(PlatformSyncHelper.formatTimestamp(created));
            holder.setText(R.id.tvSubtitle, sub.toString());

            holder.itemView.setOnClickListener(v -> {
                if (manageMode) showManageTicketDialog(doc);
                else showTicketDetailsDialog(doc);
            });
        }, R.layout.item_generic);
        rvFeedbackList.setAdapter(adapter);

        loadFeedback();
    }

    private void loadFeedback() {
        String collegeId = currentUser != null && currentUser.getCollegeId() != null ? currentUser.getCollegeId() : "COLLEGE_1789406176044";
        com.google.android.gms.tasks.Task<QuerySnapshot> task;
        if (manageMode) {
            task = isOwner
                    ? FirebaseHelper.getFeedbackRequestsRef().whereEqualTo("approverTarget", "OFFICIAL_OWNER").get()
                    : FirebaseHelper.getFeedbackRequestsRef().whereEqualTo("collegeId", collegeId).get();
        } else {
            String uid = currentUser != null && currentUser.getUid() != null ? currentUser.getUid() : "UNKNOWN";
            task = FirebaseHelper.getFeedbackRequestsRef().whereEqualTo("userUid", uid).get();
        }

        task.addOnSuccessListener(snaps -> {
            feedbackDocs.clear();
            if (snaps != null) {
                for (DocumentSnapshot d : snaps.getDocuments()) {
                    if (manageMode && !isOwner) {
                        String uRole = PlatformSyncHelper.normalizeRole(d.getString("userRole"));
                        String target = d.getString("approverTarget");
                        if ("COLLEGE_ADMIN".equals(uRole) || "OFFICIAL_OWNER".equalsIgnoreCase(target)) continue;
                    }
                    feedbackDocs.add(d);
                }
            }
            Collections.sort(feedbackDocs, (a, b) -> {
                long tA = PlatformSyncHelper.safeLong(a, "createdAt", "timestamp");
                long tB = PlatformSyncHelper.safeLong(b, "createdAt", "timestamp");
                return Long.compare(tB, tA);
            });
            adapter.notifyDataSetChanged();
            if (tvEmptyFeedback != null) {
                tvEmptyFeedback.setVisibility(feedbackDocs.isEmpty() ? View.VISIBLE : View.GONE);
            }
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Error loading feedback: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void submitFeedback() {
        String subj = etFeedbackSubject.getText().toString().trim();
        String desc = etFeedbackDescription.getText().toString().trim();
        if (subj.isEmpty() || desc.isEmpty()) {
            Toast.makeText(this, "Subject and description are required.", Toast.LENGTH_SHORT).show();
            return;
        }
        String cat = CATEGORY_KEYS[spFeedbackCategory.getSelectedItemPosition()];
        String pri = PRIORITIES[spFeedbackPriority.getSelectedItemPosition()];
        String normRole = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "STUDENT");
        String approverTarget = "COLLEGE_ADMIN".equals(normRole) ? "OFFICIAL_OWNER" : "COLLEGE_ADMIN";
        String collegeId = currentUser != null && currentUser.getCollegeId() != null ? currentUser.getCollegeId() : "COLLEGE_1789406176044";
        long now = System.currentTimeMillis();
        String fbId = "FB_" + now;

        Map<String, Object> fb = new HashMap<>();
        fb.put("id", fbId);
        fb.put("userUid", currentUser != null ? currentUser.getUid() : "");
        fb.put("userName", currentUser != null ? currentUser.getName() : "User");
        fb.put("userEmail", currentUser != null && currentUser.getEmail() != null ? currentUser.getEmail().trim().toLowerCase(Locale.ROOT) : "");
        fb.put("userRole", normRole);
        fb.put("collegeId", collegeId);
        fb.put("collegeName", currentUser != null && currentUser.getCollegeName() != null ? currentUser.getCollegeName() : collegeId);
        fb.put("approverTarget", approverTarget);
        fb.put("category", cat);
        fb.put("subject", subj);
        fb.put("description", desc);
        fb.put("priority", pri);
        if (attachmentDataUrl != null) fb.put("attachmentDataUrl", attachmentDataUrl);
        fb.put("status", "SUBMITTED");
        fb.put("createdAt", now);
        fb.put("updatedAt", now);

        btnSubmitFeedback.setEnabled(false);
        FirebaseHelper.getFeedbackRequestsRef().document(fbId).set(fb).addOnSuccessListener(unused -> {
            btnSubmitFeedback.setEnabled(true);
            String nId = "NOTIF_FB_" + now;
            Map<String, Object> n = new HashMap<>();
            n.put("id", nId);
            n.put("collegeId", "OFFICIAL_OWNER".equals(approverTarget) ? "ALL" : collegeId);
            n.put("title", "New " + pri + " Feedback: " + subj);
            n.put("message", (currentUser != null ? currentUser.getName() : "User") + " (" + normRole + ") submitted: " + subj);
            n.put("type", "HIGH".equals(pri) ? "IMPORTANT" : "GENERAL");
            n.put("category", "HIGH".equals(pri) ? "IMPORTANT" : "GENERAL");
            n.put("recipientRole", approverTarget);
            n.put("targetRoles", Collections.singletonList(approverTarget));
            n.put("timestamp", String.valueOf(now));
            n.put("createdAt", now);
            FirebaseHelper.getNotificationsRef().document(nId).set(n);

            etFeedbackSubject.setText("");
            etFeedbackDescription.setText("");
            attachmentDataUrl = null;
            if (tvAttachmentStatus != null) tvAttachmentStatus.setText("No attachment");
            Toast.makeText(this, "Feedback submitted cleanly (ID: " + fbId + ")", Toast.LENGTH_LONG).show();
            loadFeedback();
        }).addOnFailureListener(e -> {
            btnSubmitFeedback.setEnabled(true);
            Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        });
    }

    private void showTicketDetailsDialog(DocumentSnapshot doc) {
        String subj = PlatformSyncHelper.safeString(doc, "subject", "title", "topic");
        String desc = PlatformSyncHelper.safeString(doc, "description", "message", "details", "body");
        StringBuilder sb = new StringBuilder();
        sb.append("ID: ").append(doc.getId()).append("\n");
        sb.append("Category: ").append(PlatformSyncHelper.safeString(doc, "category")).append("\n");
        sb.append("Priority: ").append(PlatformSyncHelper.safeString(doc, "priority")).append("\n");
        sb.append("Status: ").append(PlatformSyncHelper.safeString(doc, "status")).append("\n");
        sb.append("Description:\n").append(desc != null ? desc : "").append("\n\n");
        String resp = PlatformSyncHelper.safeString(doc, "adminResponse", "response");
        if (resp != null && !resp.isEmpty()) {
            sb.append("Official Response:\n").append(resp);
        }
        new AlertDialog.Builder(this)
                .setTitle(subj != null ? subj : "Feedback Details")
                .setMessage(sb.toString())
                .setPositiveButton("Close", null)
                .show();
    }

    private void showManageTicketDialog(DocumentSnapshot doc) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(42, 20, 42, 16);

        String subj = PlatformSyncHelper.safeString(doc, "subject", "title", "topic");
        String desc = PlatformSyncHelper.safeString(doc, "description", "message", "details", "body");
        String uName = PlatformSyncHelper.safeString(doc, "userName", "senderName", "name");
        String uRole = PlatformSyncHelper.safeString(doc, "userRole", "role");
        String uEmail = PlatformSyncHelper.safeString(doc, "userEmail", "email");

        TextView tvDetails = new TextView(this);
        tvDetails.setText("From: " + (uName != null ? uName : "User") + " (" + (uRole != null ? uRole : "USER") + ")\n" +
                (uEmail != null ? "Email: " + uEmail + "\n" : "") +
                "Category: " + PlatformSyncHelper.safeString(doc, "category") + " • Priority: " + PlatformSyncHelper.safeString(doc, "priority") + "\n\n" +
                (desc != null ? desc : "No detailed message text provided."));
        layout.addView(tvDetails);

        String imgData = doc.getString("attachmentDataUrl");
        if (imgData != null && imgData.startsWith("data:image")) {
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 380));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(0, 14, 0, 10);
            PlatformSyncHelper.bindQrBitmap(iv, imgData);
            layout.addView(iv);
        }

        TextView tvStatus = new TextView(this);
        tvStatus.setText("\nUpdate Status:");
        tvStatus.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(tvStatus);

        Spinner spStatus = new Spinner(this);
        spStatus.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, MANAGE_STATUSES));
        String curSt = doc.getString("status");
        for (int i = 0; i < MANAGE_STATUSES.length; i++) {
            if (MANAGE_STATUSES[i].equalsIgnoreCase(curSt)) {
                spStatus.setSelection(i);
                break;
            }
        }
        layout.addView(spStatus);

        EditText etResp = new EditText(this);
        etResp.setHint("Add response or rejection reason...");
        String existingResp = PlatformSyncHelper.safeString(doc, "adminResponse", "response");
        if (existingResp != null) etResp.setText(existingResp);
        layout.addView(etResp);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(subj != null ? subj : "Feedback Ticket")
                .setView(layout)
                .setPositiveButton("Update & Notify User", (d, w) -> {
                    String newSt = MANAGE_STATUSES[spStatus.getSelectedItemPosition()];
                    String resp = etResp.getText().toString().trim();
                    if ("REJECTED".equals(newSt) && resp.isEmpty()) {
                        Toast.makeText(this, "Provide explanation when rejecting feedback.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long now = System.currentTimeMillis();
                    Map<String, Object> upd = new HashMap<>();
                    upd.put("status", newSt);
                    upd.put("adminResponse", resp);
                    upd.put("rejectionReason", "REJECTED".equals(newSt) ? resp : "");
                    upd.put("reviewedByUid", currentUser != null ? currentUser.getUid() : "");
                    upd.put("reviewedByName", currentUser != null ? currentUser.getName() : "Admin");
                    if (currentUser != null && currentUser.getUid() != null) {
                        upd.put("readByUids", com.google.firebase.firestore.FieldValue.arrayUnion(currentUser.getUid()));
                    }
                    upd.put("updatedAt", now);

                    FirebaseHelper.getFeedbackRequestsRef().document(doc.getId()).set(upd, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                if (!resp.isEmpty()) {
                                    String rId = "FBR_" + now;
                                    Map<String, Object> rDoc = new HashMap<>();
                                    rDoc.put("id", rId);
                                    rDoc.put("feedbackId", doc.getId());
                                    rDoc.put("collegeId", doc.getString("collegeId"));
                                    rDoc.put("responderUid", currentUser != null ? currentUser.getUid() : "");
                                    rDoc.put("responderName", currentUser != null ? currentUser.getName() : "Admin");
                                    rDoc.put("responderRole", PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : ""));
                                    rDoc.put("status", newSt);
                                    rDoc.put("message", resp);
                                    rDoc.put("createdAt", now);
                                    FirebaseHelper.getFeedbackResponsesRef().document(rId).set(rDoc);
                                }

                                String nId = "NOTIF_FB_RES_" + now;
                                Map<String, Object> notif = new HashMap<>();
                                notif.put("id", nId);
                                notif.put("collegeId", doc.getString("collegeId"));
                                notif.put("title", "Feedback Update: " + (subj != null ? subj : "Support Ticket"));
                                notif.put("message", "Status changed to " + newSt + (resp.isEmpty() ? "" : ". Response: " + resp));
                                notif.put("type", "IMPORTANT");
                                notif.put("category", "IMPORTANT");
                                String targetUid = PlatformSyncHelper.safeString(doc, "userUid", "senderUid", "uid");
                                if (targetUid != null) notif.put("targetUserUid", targetUid);
                                if (uEmail != null && !uEmail.isEmpty()) {
                                    notif.put("customUserEmails", Collections.singletonList(uEmail.toLowerCase(Locale.ROOT)));
                                }
                                notif.put("recipientRole", uRole != null ? uRole : "TEACHER");
                                notif.put("timestamp", String.valueOf(now));
                                notif.put("createdAt", now);
                                FirebaseHelper.getNotificationsRef().document(nId).set(notif);

                                Toast.makeText(this, "Feedback updated to " + newSt, Toast.LENGTH_SHORT).show();
                                loadFeedback();
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .setNeutralButton("Mark Read Only", (d, w) -> {
                    if (currentUser == null || currentUser.getUid() == null) return;
                    Map<String, Object> readUpd = new HashMap<>();
                    readUpd.put("readByUids", com.google.firebase.firestore.FieldValue.arrayUnion(currentUser.getUid()));
                    FirebaseHelper.getFeedbackRequestsRef().document(doc.getId()).set(readUpd, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, "Marked as read (workflow status unchanged).", Toast.LENGTH_SHORT).show();
                                loadFeedback();
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Failed to mark read: " + e.getMessage(), Toast.LENGTH_LONG).show());
                });

        if (!isOwner) {
            builder.setNegativeButton("Escalate to Owner", (d, w) -> showEscalateSummaryDialog(doc, subj, desc));
        } else {
            builder.setNegativeButton("Close", null);
        }
        builder.show();
    }

    private void showEscalateSummaryDialog(DocumentSnapshot originalDoc, String origSubj, String origDesc) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(42, 20, 42, 16);

        EditText etTitle = new EditText(this);
        etTitle.setHint("Escalation summary title");
        etTitle.setText("[Escalated] " + (origSubj != null ? origSubj : "Feedback Summary"));
        box.addView(etTitle);

        EditText etSummary = new EditText(this);
        etSummary.setHint("Sanitized summary (without private contact PII)");
        etSummary.setText(origDesc != null ? origDesc : "");
        box.addView(etSummary);

        new AlertDialog.Builder(this)
                .setTitle("Escalate Summary to Official Owner")
                .setView(box)
                .setPositiveButton("Submit Escalation", (d, w) -> {
                    String sTitle = etTitle.getText().toString().trim();
                    String sDesc = etSummary.getText().toString().trim();
                    if (sTitle.isEmpty() || sDesc.isEmpty()) {
                        Toast.makeText(this, "Title and summary are required.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long now = System.currentTimeMillis();
                    String escId = "FB_ESC_" + now;
                    String collegeId = currentUser != null && currentUser.getCollegeId() != null ? currentUser.getCollegeId() : "";
                    Map<String, Object> esc = new HashMap<>();
                    esc.put("id", escId);
                    esc.put("userUid", currentUser != null ? currentUser.getUid() : "");
                    esc.put("userName", currentUser != null ? currentUser.getName() : "College Admin");
                    esc.put("userEmail", currentUser != null && currentUser.getEmail() != null ? currentUser.getEmail().trim().toLowerCase(Locale.ROOT) : "");
                    esc.put("userRole", "COLLEGE_ADMIN");
                    esc.put("collegeId", collegeId);
                    esc.put("collegeName", currentUser != null ? currentUser.getCollegeName() : collegeId);
                    esc.put("approverTarget", "OFFICIAL_OWNER");
                    esc.put("category", PlatformSyncHelper.safeString(originalDoc, "category"));
                    esc.put("subject", sTitle);
                    esc.put("description", sDesc);
                    esc.put("priority", PlatformSyncHelper.safeString(originalDoc, "priority"));
                    esc.put("status", "SUBMITTED");
                    esc.put("escalatedFromFeedbackId", originalDoc.getId());
                    esc.put("escalatedByUid", currentUser != null ? currentUser.getUid() : "");
                    esc.put("escalatedAt", now);
                    esc.put("createdAt", now);
                    esc.put("updatedAt", now);

                    FirebaseHelper.getFeedbackRequestsRef().document(escId).set(esc)
                            .addOnSuccessListener(unused -> {
                                String nId = "NOTIF_FB_ESC_" + now;
                                Map<String, Object> n = new HashMap<>();
                                n.put("id", nId);
                                n.put("collegeId", "ALL");
                                n.put("title", "Admin Escalated Feedback: " + sTitle);
                                n.put("message", (currentUser != null ? currentUser.getName() : "Admin") + " escalated ticket " + originalDoc.getId());
                                n.put("type", "IMPORTANT");
                                n.put("category", "IMPORTANT");
                                n.put("recipientRole", "OFFICIAL_OWNER");
                                n.put("targetRoles", Collections.singletonList("OFFICIAL_OWNER"));
                                n.put("timestamp", String.valueOf(now));
                                n.put("createdAt", now);
                                FirebaseHelper.getNotificationsRef().document(nId).set(n);
                                Toast.makeText(this, "Escalated summary to Official Owner (" + escId + ")", Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Escalation failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
