package com.campusscheduler.ai.activities;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.ProfileChangeRequest;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ProfileChangeRequestActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private TextView tvHeaderTitle, tvListHeader, tvEmptyRequests;
    private Button btnNewChangeRequest;
    private ListView lvChangeRequests;

    private User currentUser;
    private boolean isOwner = false;
    private boolean isAdmin = false;

    private final List<ProfileChangeRequest> requestList = new ArrayList<>();
    private final List<String> requestDisplayList = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_change_request);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);
        String safeCollegeId = LocalAuthManager.getSafeCollegeId(this, getIntent());
        if (currentUser == null) {
            currentUser = new User();
            currentUser.setRole(User.ROLE_TEACHER);
            currentUser.setName("Faculty");
        }
        if (currentUser.getCollegeId() == null || currentUser.getCollegeId().trim().isEmpty()) {
            currentUser.setCollegeId(safeCollegeId);
        }

        String normRole = PlatformSyncHelper.normalizeRole(currentUser.getRole());
        isOwner = "OFFICIAL_OWNER".equals(normRole);
        isAdmin = !isOwner && ("COLLEGE_ADMIN".equals(normRole)
                || (getIntent() != null && getIntent().getBooleanExtra("isAdmin", false)));

        btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvListHeader = findViewById(R.id.tvListHeader);
        tvEmptyRequests = findViewById(R.id.tvEmptyRequests);
        btnNewChangeRequest = findViewById(R.id.btnNewChangeRequest);
        lvChangeRequests = findViewById(R.id.lvChangeRequests);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, requestDisplayList);
        lvChangeRequests.setAdapter(adapter);

        if (isOwner) {
            if (tvHeaderTitle != null) tvHeaderTitle.setText("Owner • College Admin Profile Requests");
            if (btnNewChangeRequest != null) btnNewChangeRequest.setVisibility(View.GONE);
            if (tvListHeader != null) tvListHeader.setText("College Administrator Requests (Student/Teacher requests remain with College Admins):");
            lvChangeRequests.setOnItemClickListener((parent, view, position, id) -> {
                if (position >= 0 && position < requestList.size()) {
                    showReviewDialog(requestList.get(position));
                }
            });
        } else if (isAdmin) {
            if (tvHeaderTitle != null) tvHeaderTitle.setText("Admin • Profile Change Approvals");
            if (btnNewChangeRequest != null) {
                btnNewChangeRequest.setVisibility(View.VISIBLE);
                btnNewChangeRequest.setText("Request My Admin Profile Update (To Owner)");
                btnNewChangeRequest.setOnClickListener(v -> showSubmitRequestDialog());
            }
            if (tvListHeader != null) tvListHeader.setText("Teacher & Student Profile Modification Requests:");
            lvChangeRequests.setOnItemClickListener((parent, view, position, id) -> {
                if (position >= 0 && position < requestList.size()) {
                    showReviewDialog(requestList.get(position));
                }
            });
        } else {
            if (tvHeaderTitle != null) tvHeaderTitle.setText("Request Profile Change");
            if (btnNewChangeRequest != null) {
                btnNewChangeRequest.setVisibility(View.VISIBLE);
                btnNewChangeRequest.setText("+ Request Profile Change");
                btnNewChangeRequest.setOnClickListener(v -> showSubmitRequestDialog());
            }
            if (tvListHeader != null) tvListHeader.setText("Your Submitted Modification Requests:");
        }

        loadChangeRequests();
    }

    private void loadChangeRequests() {
        String collegeId = (currentUser != null && currentUser.getCollegeId() != null && !currentUser.getCollegeId().trim().isEmpty())
                ? currentUser.getCollegeId().trim() : "COLLEGE_1789406176044";

        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> task = isOwner
                ? FirebaseHelper.getProfileChangeRequestsRef().get()
                : FirebaseHelper.getProfileChangeRequestsRef().whereEqualTo("collegeId", collegeId).get();

        task.addOnSuccessListener(querySnaps -> {
            requestList.clear();
            requestDisplayList.clear();

            if (querySnaps != null && !querySnaps.isEmpty()) {
                for (DocumentSnapshot doc : querySnaps) {
                    ProfileChangeRequest req = doc.toObject(ProfileChangeRequest.class);
                    if (req == null) continue;
                    if (req.getId() == null) req.setId(doc.getId());

                    String reqRole = PlatformSyncHelper.normalizeRole(req.getUserRole());
                    String appTarget = req.getApproverTarget() != null ? req.getApproverTarget().toUpperCase(Locale.ROOT) : "";

                    if (isOwner) {
                        // Official Owner ONLY sees College Admin requests
                        if ("COLLEGE_ADMIN".equals(reqRole) || "OFFICIAL_OWNER".equals(appTarget)) {
                            requestList.add(req);
                        }
                    } else if (isAdmin) {
                        // College Admin ONLY sees Teacher/Student requests in their college (never Admin requests)
                        if (!"COLLEGE_ADMIN".equals(reqRole) && !"OFFICIAL_OWNER".equals(appTarget)) {
                            requestList.add(req);
                        }
                    } else {
                        String myUid = currentUser != null ? currentUser.getUid() : "";
                        if (myUid != null && myUid.equalsIgnoreCase(req.getUserUid())) {
                            requestList.add(req);
                        }
                    }
                }
            }

            Collections.sort(requestList, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));

            for (ProfileChangeRequest r : requestList) {
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
                String dateStr = sdf.format(new Date(r.getCreatedAt()));
                String st = r.getStatus() != null ? r.getStatus() : "PENDING";

                if (isOwner || isAdmin) {
                    String item = r.getUserName() + " (" + PlatformSyncHelper.normalizeRole(r.getUserRole()) + ")\n"
                            + (r.getUserEmail() != null && !r.getUserEmail().isEmpty() ? r.getUserEmail() + " • " : "")
                            + (r.getCollegeName() != null ? r.getCollegeName() + "\n" : "\n")
                            + "Field: " + r.getFieldName() + "\n"
                            + "From: \"" + (r.getPreviousValue() != null ? r.getPreviousValue() : "N/A") + "\" -> \"" + r.getRequestedValue() + "\"\n"
                            + (r.getReason() != null && !r.getReason().isEmpty() ? "Explanation: " + r.getReason() + "\n" : "")
                            + "Status: [" + st + "] • " + dateStr
                            + (ProfileChangeRequest.STATUS_PENDING.equalsIgnoreCase(st) ? "\n(Tap to View, Approve or Reject)" : "");
                    requestDisplayList.add(item);
                } else {
                    String badge = "APPROVED".equalsIgnoreCase(st) ? "APPROVED"
                            : ("REJECTED".equalsIgnoreCase(st) ? "REJECTED" : "PENDING APPROVAL");
                    String item = r.getFieldName() + ": \"" + r.getPreviousValue() + "\" -> \"" + r.getRequestedValue() + "\"\n"
                            + "Status: " + badge + " • " + dateStr
                            + (r.getRejectionReason() != null && !r.getRejectionReason().isEmpty() ? "\nReason: " + r.getRejectionReason() : "");
                    requestDisplayList.add(item);
                }
            }

            if (tvEmptyRequests != null) {
                tvEmptyRequests.setVisibility(requestList.isEmpty() ? View.VISIBLE : View.GONE);
            }
            if (adapter != null) adapter.notifyDataSetChanged();
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Failed to load change requests: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void showSubmitRequestDialog() {
        String normRole = PlatformSyncHelper.normalizeRole(currentUser != null ? currentUser.getRole() : "STUDENT");
        boolean isStudent = "STUDENT".equals(normRole);
        String collegeId = (currentUser != null && currentUser.getCollegeId() != null)
                ? currentUser.getCollegeId().trim() : "COLLEGE_1789406176044";

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Request Profile Change");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(44, 20, 44, 16);

        TextView tvQuestion = new TextView(this);
        tvQuestion.setText("What information would you like to update?");
        tvQuestion.setTextSize(14f);
        tvQuestion.setTypeface(null, android.graphics.Typeface.BOLD);
        tvQuestion.setTextColor(0xFF0D47A1);
        layout.addView(tvQuestion);

        Spinner spField = new Spinner(this);
        List<String> labels = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        labels.add("Display Name");
        keys.add("NAME");
        labels.add("Phone Number");
        keys.add("PHONE");
        if (isStudent) {
            labels.add("Progression / Semester");
            keys.add("SEMESTER");
            labels.add("Section");
            keys.add("SECTION");
        }
        spField.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        layout.addView(spField);

        TextView tvCurrentVal = new TextView(this);
        tvCurrentVal.setPadding(0, 14, 0, 8);
        tvCurrentVal.setTextSize(12.5f);
        tvCurrentVal.setTextColor(0xFF475569);
        layout.addView(tvCurrentVal);

        TextView tvInputPrompt = new TextView(this);
        tvInputPrompt.setTextSize(13f);
        tvInputPrompt.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(tvInputPrompt);

        EditText etTextInput = new EditText(this);
        layout.addView(etTextInput);

        Spinner spSemSelect = new Spinner(this);
        List<String> semOpts = new ArrayList<>();
        for (int s = 1; s <= 8; s++) semOpts.add("Semester " + s);
        spSemSelect.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, semOpts));
        spSemSelect.setVisibility(View.GONE);
        layout.addView(spSemSelect);

        Spinner spSecSelect = new Spinner(this);
        List<String> validSecOpts = new ArrayList<>();
        ArrayAdapter<String> secAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, validSecOpts);
        spSecSelect.setAdapter(secAdapter);
        spSecSelect.setVisibility(View.GONE);
        layout.addView(spSecSelect);

        // Fetch valid sections for this student's department + semester + college
        if (isStudent) {
            int mySem = PlatformSyncHelper.extractSemesterNumber(currentUser.getSemester());
            String myDept = currentUser.getDepartmentId() != null ? currentUser.getDepartmentId().trim() : "";
            FirebaseHelper.getSectionsRef().whereEqualTo("collegeId", collegeId).get().addOnSuccessListener(snaps -> {
                validSecOpts.clear();
                for (DocumentSnapshot sd : snaps.getDocuments()) {
                    String sDept = sd.getString("departmentId");
                    int sSem = PlatformSyncHelper.extractSemesterNumber(sd.get("semester"));
                    boolean deptOk = myDept.isEmpty() || sDept == null || sDept.isEmpty() || myDept.equals(sDept);
                    boolean semOk = mySem <= 0 || sSem <= 0 || mySem == sSem;
                    if (deptOk && semOk) {
                        String secName = sd.getString("sectionName");
                        if (secName != null && !secName.trim().isEmpty() && !validSecOpts.contains(secName.trim())) {
                            validSecOpts.add(secName.trim());
                        }
                    }
                }
                if (validSecOpts.isEmpty()) {
                    validSecOpts.add("A");
                    validSecOpts.add("B");
                    validSecOpts.add("C");
                }
                secAdapter.notifyDataSetChanged();
            });
        }

        spField.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                String k = keys.get(pos);
                etTextInput.setVisibility(View.GONE);
                spSemSelect.setVisibility(View.GONE);
                spSecSelect.setVisibility(View.GONE);

                if ("NAME".equals(k)) {
                    tvCurrentVal.setText("Current Display Name: " + (currentUser.getName() != null ? currentUser.getName() : "Not set"));
                    tvInputPrompt.setText("Enter your new name");
                    etTextInput.setVisibility(View.VISIBLE);
                    etTextInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
                    etTextInput.setHint("Enter your new name");
                    etTextInput.setText("");
                } else if ("PHONE".equals(k)) {
                    tvCurrentVal.setText("Current Phone Number: " + (currentUser.getPhone() != null && !currentUser.getPhone().isEmpty() ? currentUser.getPhone() : "Not set"));
                    tvInputPrompt.setText("Enter your new phone number");
                    etTextInput.setVisibility(View.VISIBLE);
                    etTextInput.setInputType(InputType.TYPE_CLASS_PHONE);
                    etTextInput.setHint("Enter 10-digit mobile number");
                    etTextInput.setText("");
                } else if ("SEMESTER".equals(k)) {
                    tvCurrentVal.setText("Current Semester: " + (currentUser.getSemester() != null ? currentUser.getSemester() : "Not set"));
                    tvInputPrompt.setText("Select your requested semester");
                    spSemSelect.setVisibility(View.VISIBLE);
                } else if ("SECTION".equals(k)) {
                    tvCurrentVal.setText("Current Section: " + (currentUser.getSectionId() != null ? currentUser.getSectionId() : "Not set"));
                    tvInputPrompt.setText("Enter or select your requested section");
                    spSecSelect.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        TextView tvReasonLabel = new TextView(this);
        tvReasonLabel.setText("\nAdditional explanation (optional)");
        tvReasonLabel.setTextSize(12.5f);
        layout.addView(tvReasonLabel);

        EditText etReason = new EditText(this);
        etReason.setHint("Additional explanation (optional)");
        layout.addView(etReason);

        builder.setView(layout);
        builder.setPositiveButton("Submit Request", (dialog, which) -> {
            int pos = spField.getSelectedItemPosition();
            String fieldKey = keys.get(pos);
            String fieldLabel = labels.get(pos);
            String prevVal;
            String newVal;

            if ("NAME".equals(fieldKey)) {
                prevVal = currentUser.getName() != null ? currentUser.getName() : "Not set";
                newVal = etTextInput.getText().toString().trim();
            } else if ("PHONE".equals(fieldKey)) {
                prevVal = currentUser.getPhone() != null && !currentUser.getPhone().isEmpty() ? currentUser.getPhone() : "Not set";
                newVal = etTextInput.getText().toString().trim();
                String digits = newVal.replaceAll("[^0-9]", "");
                if (digits.length() < 10 || digits.length() > 15) {
                    Toast.makeText(this, "Please enter a valid 10-15 digit phone number.", Toast.LENGTH_LONG).show();
                    return;
                }
            } else if ("SEMESTER".equals(fieldKey)) {
                prevVal = currentUser.getSemester() != null ? "Semester " + PlatformSyncHelper.extractSemesterNumber(currentUser.getSemester()) : "Not set";
                newVal = spSemSelect.getSelectedItem() != null ? spSemSelect.getSelectedItem().toString() : "";
            } else {
                prevVal = currentUser.getSectionId() != null ? currentUser.getSectionId() : "Not set";
                newVal = spSecSelect.getSelectedItem() != null ? spSecSelect.getSelectedItem().toString() : "";
            }

            if (newVal.isEmpty()) {
                Toast.makeText(this, "Please enter or select your requested value.", Toast.LENGTH_SHORT).show();
                return;
            }

            String approverTarget = "COLLEGE_ADMIN".equals(normRole) ? "OFFICIAL_OWNER" : "COLLEGE_ADMIN";
            String reqId = "PCR_" + System.currentTimeMillis();
            ProfileChangeRequest pcr = new ProfileChangeRequest(
                    reqId,
                    collegeId,
                    currentUser.getUid(),
                    currentUser.getName(),
                    normRole,
                    fieldLabel,
                    prevVal,
                    newVal,
                    etReason.getText().toString().trim()
            );
            pcr.setUserEmail(currentUser.getEmail());
            pcr.setCollegeName(currentUser.getCollegeName() != null ? currentUser.getCollegeName() : collegeId);
            pcr.setApproverTarget(approverTarget);
            pcr.setFieldKey(fieldKey);

            FirebaseHelper.getProfileChangeRequestsRef().document(reqId).set(pcr)
                    .addOnSuccessListener(aVoid -> {
                        dispatchNotification(
                                "OFFICIAL_OWNER".equals(approverTarget) ? "ALL" : collegeId,
                                approverTarget,
                                null,
                                null,
                                "Profile Change Request: " + currentUser.getName(),
                                currentUser.getName() + " (" + normRole + ") requested updating " + fieldLabel + " to \"" + newVal + "\"."
                        );
                        Toast.makeText(this, "Official Owner".equals(approverTarget) || "OFFICIAL_OWNER".equals(approverTarget)
                                ? "Request sent to Official Owner."
                                : "Request sent to your College Administrator.", Toast.LENGTH_LONG).show();
                        loadChangeRequests();
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void showReviewDialog(ProfileChangeRequest request) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Review Profile Request");

        StringBuilder sb = new StringBuilder();
        sb.append("Requester: ").append(request.getUserName()).append(" (").append(request.getUserRole()).append(")\n");
        if (request.getUserEmail() != null) sb.append("Email: ").append(request.getUserEmail()).append("\n");
        if (request.getCollegeName() != null) sb.append("College: ").append(request.getCollegeName()).append("\n");
        sb.append("Requested Field: ").append(request.getFieldName()).append("\n");
        sb.append("Existing Value: ").append(request.getPreviousValue()).append("\n");
        sb.append("Requested Value: ").append(request.getRequestedValue()).append("\n");
        sb.append("Explanation: ").append(request.getReason() != null && !request.getReason().isEmpty() ? request.getReason() : "None").append("\n");
        sb.append("Date: ").append(PlatformSyncHelper.formatTimestamp(request.getCreatedAt())).append("\n");
        sb.append("Status: ").append(request.getStatus());

        builder.setMessage(sb.toString());
        if (ProfileChangeRequest.STATUS_PENDING.equalsIgnoreCase(request.getStatus())) {
            builder.setPositiveButton("Approve & Apply", (d, w) -> applyApprovedChange(request));
            builder.setNegativeButton("Reject", (d, w) -> promptRejectionReason(request));
        }
        builder.setNeutralButton("Close", null);
        builder.show();
    }

    private void applyApprovedChange(ProfileChangeRequest request) {
        String uid = request.getUserUid();
        if (currentUser != null && currentUser.getUid() != null && currentUser.getUid().equals(uid)) {
            Toast.makeText(this, "Security Policy: Users cannot approve their own profile change request.", Toast.LENGTH_LONG).show();
            return;
        }
        String reqRole = PlatformSyncHelper.normalizeRole(request.getUserRole());
        if ("COLLEGE_ADMIN".equals(reqRole) && !isOwner) {
            Toast.makeText(this, "Only the Official Owner can approve College Admin requests.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!"COLLEGE_ADMIN".equals(reqRole) && !isAdmin) {
            Toast.makeText(this, "Only the requester's College Admin can approve this request.", Toast.LENGTH_LONG).show();
            return;
        }
        String newVal = request.getRequestedValue();
        String fKey = request.getFieldKey() != null ? request.getFieldKey().toUpperCase(Locale.ROOT) : "";
        String fName = request.getFieldName() != null ? request.getFieldName().toLowerCase(Locale.ROOT) : "";

        Map<String, Object> userUpdates = new HashMap<>();
        Map<String, Object> entityUpdates = new HashMap<>();
        Map<String, Object> collegeUpdates = new HashMap<>();
        userUpdates.put("updatedAt", System.currentTimeMillis());

        if ("NAME".equals(fKey) || fName.contains("name")) {
            userUpdates.put("name", newVal);
            entityUpdates.put("name", newVal);
            collegeUpdates.put("adminName", newVal);
        } else if ("PHONE".equals(fKey) || fName.contains("phone")) {
            userUpdates.put("phone", newVal);
            entityUpdates.put("phone", newVal);
            collegeUpdates.put("contactPhone", newVal);
        } else if ("SEMESTER".equals(fKey) || fName.contains("semester")) {
            int semInt = PlatformSyncHelper.extractSemesterNumber(newVal);
            if (semInt <= 0) semInt = 1;
            userUpdates.put("semester", String.valueOf(semInt));
            entityUpdates.put("semester", semInt);
        } else if ("SECTION".equals(fKey) || fName.contains("section")) {
            String cleanSec = PlatformSyncHelper.normalizeSection(newVal);
            userUpdates.put("sectionId", cleanSec);
            entityUpdates.put("section", cleanSec);
            entityUpdates.put("sectionName", cleanSec);
        }

        FirebaseHelper.getUsersRef().document(uid).set(userUpdates, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    String cleanEmail = request.getUserEmail() != null ? request.getUserEmail().trim().toLowerCase(Locale.ROOT) : "";

                    if ("STUDENT".equals(reqRole) && !entityUpdates.isEmpty()) {
                        FirebaseHelper.getStudentsRef().whereEqualTo("collegeId", request.getCollegeId()).get().addOnSuccessListener(snaps -> {
                            for (DocumentSnapshot d : snaps.getDocuments()) {
                                boolean uidMatch = uid != null && uid.equals(d.getString("uid"));
                                boolean emMatch = !cleanEmail.isEmpty() && cleanEmail.equalsIgnoreCase(String.valueOf(d.getString("email")));
                                if (uidMatch || emMatch) d.getReference().set(entityUpdates, SetOptions.merge());
                            }
                        });
                    } else if ("TEACHER".equals(reqRole) && !entityUpdates.isEmpty()) {
                        FirebaseHelper.getFacultyRef().whereEqualTo("collegeId", request.getCollegeId()).get().addOnSuccessListener(snaps -> {
                            for (DocumentSnapshot d : snaps.getDocuments()) {
                                boolean uidMatch = uid != null && uid.equals(d.getString("uid"));
                                boolean emMatch = !cleanEmail.isEmpty() && cleanEmail.equalsIgnoreCase(String.valueOf(d.getString("email")));
                                if (uidMatch || emMatch) d.getReference().set(entityUpdates, SetOptions.merge());
                            }
                        });
                    } else if ("COLLEGE_ADMIN".equals(reqRole) && !collegeUpdates.isEmpty() && request.getCollegeId() != null) {
                        FirebaseHelper.getCollegesRef().document(request.getCollegeId()).set(collegeUpdates, SetOptions.merge());
                    }

                    Map<String, Object> reqUpd = new HashMap<>();
                    reqUpd.put("status", ProfileChangeRequest.STATUS_APPROVED);
                    reqUpd.put("reviewedAt", System.currentTimeMillis());
                    reqUpd.put("reviewedByUid", currentUser != null ? currentUser.getUid() : "");
                    reqUpd.put("reviewedByName", currentUser != null ? currentUser.getName() : "Reviewer");

                    FirebaseHelper.getProfileChangeRequestsRef().document(request.getId())
                            .set(reqUpd, SetOptions.merge())
                            .addOnSuccessListener(v -> {
                                dispatchNotification(
                                        request.getCollegeId(),
                                        reqRole,
                                        uid,
                                        cleanEmail,
                                        "Profile Update Approved (" + request.getFieldName() + ")",
                                        "Your requested update to \"" + newVal + "\" has been approved and applied to your profile."
                                );
                                Toast.makeText(this, "Approved and updated Firestore user profile!", Toast.LENGTH_LONG).show();
                                loadChangeRequests();
                            });
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to update profile: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void promptRejectionReason(ProfileChangeRequest request) {
        EditText etReason = new EditText(this);
        etReason.setHint("Reason for declining this request");
        new AlertDialog.Builder(this)
                .setTitle("Reject Profile Change Request")
                .setView(etReason)
                .setPositiveButton("Confirm Reject", (d, w) -> {
                    String reason = etReason.getText().toString().trim();
                    if (reason.isEmpty()) reason = "Declined by reviewer.";
                    Map<String, Object> upd = new HashMap<>();
                    upd.put("status", ProfileChangeRequest.STATUS_REJECTED);
                    upd.put("rejectionReason", reason);
                    upd.put("adminDecisionNotes", reason);
                    upd.put("reviewedAt", System.currentTimeMillis());
                    upd.put("reviewedByUid", currentUser != null ? currentUser.getUid() : "");
                    upd.put("reviewedByName", currentUser != null ? currentUser.getName() : "Reviewer");

                    final String finalReason = reason;
                    FirebaseHelper.getProfileChangeRequestsRef().document(request.getId())
                            .set(upd, SetOptions.merge())
                            .addOnSuccessListener(aVoid -> {
                                dispatchNotification(
                                        request.getCollegeId(),
                                        PlatformSyncHelper.normalizeRole(request.getUserRole()),
                                        request.getUserUid(),
                                        request.getUserEmail(),
                                        "Profile Update Rejected (" + request.getFieldName() + ")",
                                        "Your request to change " + request.getFieldName() + " was rejected. Reason: " + finalReason
                                );
                                Toast.makeText(this, "Request rejected and user notified.", Toast.LENGTH_SHORT).show();
                                loadChangeRequests();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void dispatchNotification(String collegeId, String targetRole, String targetUserUid, String targetEmail, String title, String message) {
        long now = System.currentTimeMillis();
        String nId = "NOTIF_PCR_" + now + "_" + ((int) (Math.random() * 900 + 100));
        Map<String, Object> notif = new HashMap<>();
        notif.put("id", nId);
        notif.put("collegeId", collegeId != null ? collegeId : "ALL");
        notif.put("title", title);
        notif.put("message", message);
        notif.put("type", "IMPORTANT");
        notif.put("category", "IMPORTANT");
        notif.put("recipientRole", targetRole);
        notif.put("targetRoles", Collections.singletonList(targetRole));
        if (targetUserUid != null && !targetUserUid.isEmpty()) notif.put("targetUserUid", targetUserUid);
        if (targetEmail != null && !targetEmail.isEmpty()) notif.put("customUserEmails", Collections.singletonList(targetEmail.trim().toLowerCase(Locale.ROOT)));
        notif.put("senderName", currentUser != null ? currentUser.getName() : "CampusSchedulerAI");
        notif.put("senderRole", currentUser != null ? PlatformSyncHelper.normalizeRole(currentUser.getRole()) : "SYSTEM");
        notif.put("timestamp", String.valueOf(now));
        notif.put("createdAt", now);
        FirebaseHelper.getNotificationsRef().document(nId).set(notif);
    }
}
