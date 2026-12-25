package com.campusscheduler.ai.activities;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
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
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OwnerPaymentVerificationActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private MaterialButton btnTabPayments, btnTabPlans, btnTabSettings, btnAddPlan, btnShareSubscription, btnUploadQr, btnResetQr, btnSaveSettings;
    private ProgressBar progressBar;
    private LinearLayout panelPayments, panelPlans;
    private ScrollView panelSettings;
    private TextView tvPaymentsSummary;
    private RecyclerView rvPayments, rvPlans;
    private ImageView ivOwnerQrPreview;
    private EditText etUpiId, etUpiPayee, etDefaultAmount, etRazorpayKey, etVerifyEndpoint;

    private User ownerUser;
    private String uploadedQrDataUrl = null;
    private final List<DocumentSnapshot> paymentDocs = new ArrayList<>();
    private final List<DocumentSnapshot> planDocs = new ArrayList<>();
    private final List<DocumentSnapshot> collegeDocs = new ArrayList<>();
    private GenericAdapter<DocumentSnapshot> paymentsAdapter;
    private GenericAdapter<DocumentSnapshot> plansAdapter;

    private final ActivityResultLauncher<String> qrPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    String dataUrl = PlatformSyncHelper.compressImageUriToBase64(this, uri, 720, 82);
                    if (dataUrl != null) {
                        uploadedQrDataUrl = dataUrl;
                        PlatformSyncHelper.bindQrBitmap(ivOwnerQrPreview, dataUrl);
                        Toast.makeText(this, "QR image loaded. Tap Save Payment Configuration to publish.", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_payment_verification);

        ownerUser = LocalAuthManager.getCurrentLocalUser(this);

        btnBack = findViewById(R.id.btnBack);
        btnTabPayments = findViewById(R.id.btnTabPayments);
        btnTabPlans = findViewById(R.id.btnTabPlans);
        btnTabSettings = findViewById(R.id.btnTabSettings);
        progressBar = findViewById(R.id.progressBar);

        panelPayments = findViewById(R.id.panelPayments);
        panelPlans = findViewById(R.id.panelPlans);
        panelSettings = findViewById(R.id.panelSettings);

        tvPaymentsSummary = findViewById(R.id.tvPaymentsSummary);
        rvPayments = findViewById(R.id.rvPayments);
        rvPlans = findViewById(R.id.rvPlans);
        btnAddPlan = findViewById(R.id.btnAddPlan);
        btnShareSubscription = findViewById(R.id.btnShareSubscription);

        ivOwnerQrPreview = findViewById(R.id.ivOwnerQrPreview);
        btnUploadQr = findViewById(R.id.btnUploadQr);
        btnResetQr = findViewById(R.id.btnResetQr);
        etUpiId = findViewById(R.id.etUpiId);
        etUpiPayee = findViewById(R.id.etUpiPayee);
        etDefaultAmount = findViewById(R.id.etDefaultAmount);
        etRazorpayKey = findViewById(R.id.etRazorpayKey);
        etVerifyEndpoint = findViewById(R.id.etVerifyEndpoint);
        btnSaveSettings = findViewById(R.id.btnSaveSettings);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        if (btnTabPayments != null) btnTabPayments.setOnClickListener(v -> switchTab(0));
        if (btnTabPlans != null) btnTabPlans.setOnClickListener(v -> switchTab(1));
        if (btnTabSettings != null) btnTabSettings.setOnClickListener(v -> switchTab(2));
        if (btnAddPlan != null) btnAddPlan.setOnClickListener(v -> showPlanEditorDialog(null));
        if (btnShareSubscription != null) btnShareSubscription.setOnClickListener(v -> showShareOrExpiryDialog(null));
        if (btnUploadQr != null) btnUploadQr.setOnClickListener(v -> qrPickerLauncher.launch("image/*"));
        if (btnResetQr != null) btnResetQr.setOnClickListener(v -> {
            uploadedQrDataUrl = null;
            ivOwnerQrPreview.setImageResource(R.drawable.official_payment_qr);
            Toast.makeText(this, "Reset to Official PhonePe QR.", Toast.LENGTH_SHORT).show();
        });
        if (btnSaveSettings != null) btnSaveSettings.setOnClickListener(v -> savePaymentSettings());

        setupLists();
        loadPayments();
        loadPlans();
        loadSettings();
        loadColleges();
    }

    private void switchTab(int idx) {
        panelPayments.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        panelPlans.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        panelSettings.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
    }

    private void setupLists() {
        rvPayments.setLayoutManager(new LinearLayoutManager(this));
        paymentsAdapter = new GenericAdapter<>(paymentDocs, (doc, holder) -> {
            String collegeName = doc.getString("collegeName");
            String status = doc.getString("paymentStatus");
            String method = doc.getString("paymentMethod");
            Double amt = doc.getDouble("amountInr");
            String utr = doc.getString("transactionRef");
            String adminEmail = doc.getString("adminEmail");
            holder.setText(R.id.tvTitle, (collegeName != null ? collegeName : "College") + "  [" + (status != null ? status : "PENDING") + "]");
            holder.setText(R.id.tvSubtitle, "Plan: " + (doc.getString("planName") != null ? doc.getString("planName") : "Plan") +
                    "  •  ₹" + (amt != null ? amt.longValue() : 0) +
                    "\nMethod: " + (method != null ? method : "UPI") + "  •  UTR/Ref: " + (utr != null ? utr : "N/A") +
                    "\nAdmin: " + (adminEmail != null ? adminEmail : "N/A") +
                    "\n(Tap to review, verify & activate)");
            holder.itemView.setOnClickListener(v -> showReviewPaymentDialog(doc));
        }, R.layout.item_generic);
        rvPayments.setAdapter(paymentsAdapter);

        rvPlans.setLayoutManager(new LinearLayoutManager(this));
        plansAdapter = new GenericAdapter<>(planDocs, (doc, holder) -> {
            String name = doc.getString("name");
            String cycle = doc.getString("billingCycle");
            Double amt = doc.getDouble("amountInr");
            boolean act = !Boolean.FALSE.equals(doc.getBoolean("active"));
            holder.setText(R.id.tvTitle, (name != null ? name : "Plan") + " — ₹" + (amt != null ? amt.longValue() : 0) + " (" + (cycle != null ? cycle : "ANNUAL") + ")");
            holder.setText(R.id.tvSubtitle, (act ? "Active Plan" : "Disabled") + "  •  " +
                    (doc.getString("description") != null ? doc.getString("description") : "Institutional Subscription") +
                    "\n(Tap to Edit or Share with College Admin)");
            holder.itemView.setOnClickListener(v -> {
                String[] opts = {"Share Plan with College Admin(s)", "Edit Plan Details"};
                new AlertDialog.Builder(this)
                        .setTitle(name != null ? name : "Subscription Plan")
                        .setItems(opts, (d, which) -> {
                            if (which == 0) showShareOrExpiryDialog(doc);
                            else showPlanEditorDialog(doc);
                        })
                        .show();
            });
        }, R.layout.item_generic);
        rvPlans.setAdapter(plansAdapter);
    }

    private void loadPayments() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        FirebaseHelper.getCollegePaymentsRef().get().addOnSuccessListener(snap -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            paymentDocs.clear();
            paymentDocs.addAll(snap.getDocuments());
            Collections.sort(paymentDocs, (a, b) -> {
                long tA = a.getLong("createdAt") != null ? a.getLong("createdAt") : 0L;
                long tB = b.getLong("createdAt") != null ? b.getLong("createdAt") : 0L;
                return Long.compare(tB, tA);
            });
            int pendingCount = 0;
            int verifiedCount = 0;
            for (DocumentSnapshot d : paymentDocs) {
                String st = d.getString("paymentStatus");
                if ("SUBMITTED_FOR_VERIFICATION".equalsIgnoreCase(st) || "PAYMENT_PENDING".equalsIgnoreCase(st)) {
                    pendingCount++;
                } else if ("PAYMENT_VERIFIED".equalsIgnoreCase(st)) {
                    verifiedCount++;
                }
            }
            if (tvPaymentsSummary != null) {
                tvPaymentsSummary.setText("Total Submissions: " + paymentDocs.size() +
                        "  •  Pending Review: " + pendingCount +
                        "  •  Verified: " + verifiedCount);
            }
            paymentsAdapter.notifyDataSetChanged();
        }).addOnFailureListener(e -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Error loading payments: " + e.getMessage(), Toast.LENGTH_LONG).show();
        });
    }

    private void loadPlans() {
        FirebaseHelper.getSubscriptionPlansRef().get().addOnSuccessListener(snap -> {
            planDocs.clear();
            planDocs.addAll(snap.getDocuments());
            plansAdapter.notifyDataSetChanged();
        });
    }

    private void loadColleges() {
        FirebaseHelper.getCollegesRef().get().addOnSuccessListener(snap -> {
            collegeDocs.clear();
            for (DocumentSnapshot d : snap.getDocuments()) {
                if (!Boolean.TRUE.equals(d.getBoolean("deleted"))) {
                    collegeDocs.add(d);
                }
            }
        });
    }

    private void loadSettings() {
        FirebaseHelper.getPlatformConfigRef().document("paymentSettings").get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                etUpiId.setText(doc.getString("upiId") != null ? doc.getString("upiId") : PlatformSyncHelper.DEFAULT_UPI_ID);
                etUpiPayee.setText(doc.getString("upiPayeeName") != null ? doc.getString("upiPayeeName") : PlatformSyncHelper.DEFAULT_UPI_PAYEE);
                Double defAmt = doc.getDouble("defaultAmountInr");
                etDefaultAmount.setText(defAmt != null && defAmt > 0 ? String.valueOf(defAmt.longValue()) : "");
                etRazorpayKey.setText(doc.getString("razorpayKeyId") != null ? doc.getString("razorpayKeyId") : "");
                etVerifyEndpoint.setText(doc.getString("razorpayVerifyEndpoint") != null ? doc.getString("razorpayVerifyEndpoint") : "");
                uploadedQrDataUrl = doc.getString("qrImageDataUrl");
                PlatformSyncHelper.bindQrBitmap(ivOwnerQrPreview, uploadedQrDataUrl);
            } else {
                etUpiId.setText(PlatformSyncHelper.DEFAULT_UPI_ID);
                etUpiPayee.setText(PlatformSyncHelper.DEFAULT_UPI_PAYEE);
                ivOwnerQrPreview.setImageResource(R.drawable.official_payment_qr);
            }
        });
    }

    private void showReviewPaymentDialog(DocumentSnapshot doc) {
        String collegeName = doc.getString("collegeName");
        String adminName = doc.getString("adminName");
        String adminEmail = doc.getString("adminEmail");
        String method = doc.getString("paymentMethod");
        String utr = doc.getString("transactionRef");
        String status = doc.getString("paymentStatus");
        Double amt = doc.getDouble("amountInr");
        String proofDataUrl = doc.getString("screenshotDataUrl");

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvInfo = new TextView(this);
        tvInfo.setText("College: " + collegeName + " (" + doc.getString("collegeCode") + ")\n" +
                "Admin: " + adminName + " (" + adminEmail + ")\n" +
                "Plan: " + doc.getString("planName") + " — ₹" + (amt != null ? amt.longValue() : 0) + "\n" +
                "Method: " + method + "\n" +
                "UTR / Ref: " + (utr != null ? utr : "N/A") + "\n" +
                "Current Status: " + status);
        container.addView(tvInfo);

        if (proofDataUrl != null && proofDataUrl.startsWith("data:image")) {
            ImageView ivProof = new ImageView(this);
            ivProof.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 460));
            ivProof.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivProof.setPadding(0, 16, 0, 8);
            PlatformSyncHelper.bindQrBitmap(ivProof, proofDataUrl);
            container.addView(ivProof);
        }

        new AlertDialog.Builder(this)
                .setTitle("Verify College Payment")
                .setView(container)
                .setPositiveButton("Verify & Activate College", (d, w) -> verifyAndActivatePayment(doc))
                .setNeutralButton("Mark Failed", (d, w) -> rejectPayment(doc, "PAYMENT_FAILED", "Payment could not be confirmed."))
                .setNegativeButton("Reject", (d, w) -> promptRejectReason(doc))
                .show();
    }

    private void verifyAndActivatePayment(DocumentSnapshot doc) {
        long now = System.currentTimeMillis();
        String paymentId = doc.getId();
        String regId = doc.getString("registrationId");
        String collegeId = doc.getString("collegeId");
        String collegeName = doc.getString("collegeName");
        String adminUid = doc.getString("adminUid");
        String planId = doc.getString("planId");
        String planName = doc.getString("planName");
        Double amt = doc.getDouble("amountInr");

        String verifierUid = ownerUser != null && ownerUser.getUid() != null ? ownerUser.getUid() : "OFFICIAL_OWNER";
        String verifierEmail = ownerUser != null && ownerUser.getEmail() != null ? ownerUser.getEmail() : "owner@campusscheduler.ai";

        FirebaseFirestore db = FirebaseHelper.getFirestore();
        WriteBatch batch = db.batch();

        Map<String, Object> payUpd = new HashMap<>();
        payUpd.put("paymentStatus", "PAYMENT_VERIFIED");
        payUpd.put("subscriptionStatus", "COLLEGE_ACTIVE");
        payUpd.put("verifiedAt", now);
        payUpd.put("verifiedByUid", verifierUid);
        payUpd.put("verifiedByEmail", verifierEmail);
        batch.set(FirebaseHelper.getCollegePaymentsRef().document(paymentId), payUpd, SetOptions.merge());

        if (regId != null && !regId.isEmpty()) {
            Map<String, Object> regUpd = new HashMap<>();
            regUpd.put("paymentStatus", "PAYMENT_VERIFIED");
            regUpd.put("subscriptionStatus", "COLLEGE_ACTIVE");
            regUpd.put("activatedAt", now);
            batch.set(FirebaseHelper.getCollegeRegistrationsRef().document(regId), regUpd, SetOptions.merge());
        }

        String inferredCycle = (planName != null && planName.toLowerCase().contains("month")) ? "MONTHLY"
                : (planName != null && planName.toLowerCase().contains("semester")) ? "SEMESTER" : "ANNUAL";
        long expiresAt = PlatformSyncHelper.computeExpiryMsForBillingCycle(now, inferredCycle);

        if (collegeId != null && !collegeId.isEmpty()) {
            Map<String, Object> colUpd = new HashMap<>();
            colUpd.put("active", true);
            colUpd.put("subscriptionStatus", "COLLEGE_ACTIVE");
            colUpd.put("planId", planId);
            colUpd.put("planName", planName);
            colUpd.put("subscriptionPlanId", planId);
            colUpd.put("subscriptionPlanName", planName);
            colUpd.put("billingCycle", inferredCycle);
            colUpd.put("subscriptionExpiresAt", expiresAt);
            colUpd.put("activatedAt", now);
            batch.set(FirebaseHelper.getCollegesRef().document(collegeId), colUpd, SetOptions.merge());
        }

        if (adminUid != null && !adminUid.isEmpty()) {
            Map<String, Object> usrUpd = new HashMap<>();
            usrUpd.put("active", true);
            usrUpd.put("deleted", false);
            usrUpd.put("accountStatus", "ACTIVE");
            usrUpd.put("approvalStatus", "approved");
            usrUpd.put("approvedByUid", verifierUid);
            usrUpd.put("approvedAt", now);
            usrUpd.put("subscriptionStatus", "COLLEGE_ACTIVE");
            batch.set(FirebaseHelper.getUsersRef().document(adminUid), usrUpd, SetOptions.merge());
        }

        String subId = "SUB_" + collegeId + "_" + now;
        Map<String, Object> subDoc = new HashMap<>();
        subDoc.put("id", subId);
        subDoc.put("collegeId", collegeId);
        subDoc.put("collegeName", collegeName);
        subDoc.put("paymentId", paymentId);
        subDoc.put("planId", planId);
        subDoc.put("planName", planName);
        subDoc.put("billingCycle", inferredCycle);
        subDoc.put("amountInr", amt != null ? amt : 0);
        subDoc.put("status", "COLLEGE_ACTIVE");
        subDoc.put("activatedAt", now);
        subDoc.put("expiresAt", expiresAt);
        subDoc.put("activatedByUid", verifierUid);
        subDoc.put("activatedByEmail", verifierEmail);
        batch.set(FirebaseHelper.getSubscriptionRecordsRef().document(subId), subDoc);

        String notifId = "NOTIF_ACT_" + now;
        Map<String, Object> notif = new HashMap<>();
        notif.put("id", notifId);
        notif.put("title", "Subscription Activated — Welcome to CampusSchedulerAI");
        notif.put("message", "Payment verified for " + collegeName + ". Your college and admin portal are now active.");
        notif.put("type", "IMPORTANT");
        notif.put("category", "IMPORTANT");
        notif.put("collegeId", collegeId);
        notif.put("recipientRole", "COLLEGE_ADMIN");
        notif.put("senderRole", "OFFICIAL_OWNER");
        notif.put("senderName", "CampusSchedulerAI Verification");
        notif.put("timestamp", String.valueOf(now));
        notif.put("createdAt", now);
        batch.set(FirebaseHelper.getNotificationsRef().document(notifId), notif);

        batch.commit().addOnSuccessListener(unused -> {
            PlatformSyncHelper.writeAuditLog(
                    "VERIFY_COLLEGE_PAYMENT",
                    verifierUid,
                    verifierEmail,
                    "COLLEGE_PAYMENT",
                    paymentId,
                    collegeName,
                    "Verified payment & activated " + collegeName + " (" + planName + ")"
            );
            Toast.makeText(this, collegeName + " verified and activated!", Toast.LENGTH_LONG).show();
            loadPayments();
        }).addOnFailureListener(e -> Toast.makeText(this, "Activation failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void promptRejectReason(DocumentSnapshot doc) {
        EditText etReason = new EditText(this);
        etReason.setHint("Reason for rejection (e.g. UTR mismatch)");
        new AlertDialog.Builder(this)
                .setTitle("Reject College Payment")
                .setView(etReason)
                .setPositiveButton("Confirm Reject", (d, w) -> {
                    String r = etReason.getText().toString().trim();
                    rejectPayment(doc, "REJECTED", r.isEmpty() ? "UTR verification declined by Owner." : r);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void rejectPayment(DocumentSnapshot doc, String targetStatus, String reason) {
        long now = System.currentTimeMillis();
        String paymentId = doc.getId();
        String regId = doc.getString("registrationId");
        String collegeId = doc.getString("collegeId");
        String collegeName = doc.getString("collegeName");
        String adminUid = doc.getString("adminUid");
        Map<String, Object> upd = new HashMap<>();
        upd.put("paymentStatus", targetStatus);
        upd.put("subscriptionStatus", targetStatus);
        upd.put("rejectionReason", reason);
        upd.put("updatedAt", now);

        WriteBatch batch = FirebaseHelper.getFirestore().batch();
        batch.set(FirebaseHelper.getCollegePaymentsRef().document(paymentId), upd, SetOptions.merge());
        if (regId != null && !regId.isEmpty()) {
            batch.set(FirebaseHelper.getCollegeRegistrationsRef().document(regId), upd, SetOptions.merge());
        }
        if (collegeId != null && !collegeId.isEmpty()) {
            Map<String, Object> colUpd = new HashMap<>();
            colUpd.put("active", false);
            colUpd.put("subscriptionStatus", targetStatus);
            batch.set(FirebaseHelper.getCollegesRef().document(collegeId), colUpd, SetOptions.merge());
        }
        if (adminUid != null && !adminUid.isEmpty()) {
            Map<String, Object> usrUpd = new HashMap<>();
            usrUpd.put("active", false);
            usrUpd.put("accountStatus", "REJECTED");
            usrUpd.put("approvalStatus", "rejected");
            usrUpd.put("rejectionReason", reason);
            usrUpd.put("subscriptionStatus", targetStatus);
            batch.set(FirebaseHelper.getUsersRef().document(adminUid), usrUpd, SetOptions.merge());
        }
        if (collegeId != null && !collegeId.isEmpty()) {
            String notifId = "NOTIF_REJ_COL_" + now;
            Map<String, Object> notif = new HashMap<>();
            notif.put("id", notifId);
            notif.put("title", "College Registration Rejected: " + (collegeName != null ? collegeName : collegeId));
            notif.put("message", "Your college registration & payment verification was rejected. Reason: " + reason);
            notif.put("type", "IMPORTANT");
            notif.put("category", "IMPORTANT");
            notif.put("collegeId", collegeId);
            notif.put("recipientRole", "COLLEGE_ADMIN");
            notif.put("targetUserUid", adminUid);
            notif.put("senderRole", "OFFICIAL_OWNER");
            notif.put("senderName", "CampusSchedulerAI Verification");
            notif.put("timestamp", String.valueOf(now));
            notif.put("createdAt", now);
            batch.set(FirebaseHelper.getNotificationsRef().document(notifId), notif);
        }
        batch.commit().addOnSuccessListener(unused -> {
            PlatformSyncHelper.writeAuditLog(
                    "REJECT_COLLEGE_PAYMENT",
                    ownerUser != null ? ownerUser.getUid() : "OWNER",
                    ownerUser != null ? ownerUser.getEmail() : "owner",
                    "COLLEGE_PAYMENT",
                    paymentId,
                    doc.getString("collegeName"),
                    targetStatus + ": " + reason
            );
            Toast.makeText(this, "Updated status to " + targetStatus, Toast.LENGTH_SHORT).show();
            loadPayments();
        });
    }

    private void showPlanEditorDialog(DocumentSnapshot existing) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        EditText etName = new EditText(this);
        etName.setHint("Plan Name (e.g. Institutional Annual Subscription)");
        layout.addView(etName);

        String[] cycleValues = {"ANNUAL", "HALF_YEARLY", "QUARTERLY", "SEMESTER", "MONTHLY"};
        String[] cycleLabels = {
                "Annual Subscription (1 Year)",
                "Half-Yearly (6 Months)",
                "Quarterly (3 Months)",
                "Per Semester (6 Months)",
                "Monthly (1 Month)"
        };
        Spinner spCycle = new Spinner(this);
        ArrayAdapter<String> cycleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, cycleLabels);
        cycleAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCycle.setAdapter(cycleAdapter);
        layout.addView(spCycle);

        EditText etAmount = new EditText(this);
        etAmount.setHint("Amount in INR (e.g. 9999)");
        etAmount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        layout.addView(etAmount);

        EditText etDesc = new EditText(this);
        etDesc.setHint("Plan Description");
        layout.addView(etDesc);

        if (existing != null) {
            etName.setText(existing.getString("name"));
            String exCycle = existing.getString("billingCycle");
            for (int i = 0; i < cycleValues.length; i++) {
                if (cycleValues[i].equalsIgnoreCase(exCycle)) {
                    spCycle.setSelection(i);
                    break;
                }
            }
            Double amt = existing.getDouble("amountInr");
            if (amt != null) etAmount.setText(String.valueOf(amt.longValue()));
            etDesc.setText(existing.getString("description"));
        }

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Create Subscription Plan" : "Edit Subscription Plan")
                .setView(layout)
                .setPositiveButton("Save Plan", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String cycle = cycleValues[spCycle.getSelectedItemPosition()];
                    String amtStr = etAmount.getText().toString().trim();
                    String desc = etDesc.getText().toString().trim();
                    if (name.isEmpty() || amtStr.isEmpty()) {
                        Toast.makeText(this, "Plan name and amount are required.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double amount;
                    try {
                        amount = Double.parseDouble(amtStr);
                    } catch (Exception e) {
                        Toast.makeText(this, "Invalid amount.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long now = System.currentTimeMillis();
                    String id = existing != null ? existing.getId() : "PLAN_" + now;
                    Map<String, Object> plan = new HashMap<>();
                    plan.put("id", id);
                    plan.put("name", name);
                    plan.put("billingCycle", cycle);
                    plan.put("amountInr", amount);
                    plan.put("description", desc);
                    plan.put("active", true);
                    plan.put("updatedAt", now);
                    if (existing == null) plan.put("createdAt", now);

                    FirebaseHelper.getSubscriptionPlansRef().document(id).set(plan, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, "Plan saved (" + cycle + ").", Toast.LENGTH_SHORT).show();
                                loadPlans();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showShareOrExpiryDialog(DocumentSnapshot selectedPlanDoc) {
        if (collegeDocs.isEmpty()) {
            loadColleges();
            Toast.makeText(this, "Loading registered colleges... Tap again in a moment.", Toast.LENGTH_SHORT).show();
            return;
        }
        ScrollView sv = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, pad / 2);
        sv.addView(layout);

        List<String> colNames = new ArrayList<>();
        colNames.add("All Active Colleges");
        for (DocumentSnapshot c : collegeDocs) {
            String nm = c.getString("name");
            String cd = c.getString("code");
            colNames.add((nm != null ? nm : c.getId()) + (cd != null ? " (" + cd + ")" : ""));
        }
        Spinner spCollege = new Spinner(this);
        ArrayAdapter<String> colAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, colNames);
        colAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCollege.setAdapter(colAdapter);
        if (collegeDocs.size() == 1) spCollege.setSelection(1);
        layout.addView(spCollege);

        String[] cycleValues = {"ANNUAL", "HALF_YEARLY", "QUARTERLY", "SEMESTER", "MONTHLY"};
        String[] cycleLabels = {
                "Annual Subscription (365 Days)",
                "Half-Yearly (180 Days)",
                "Quarterly (90 Days)",
                "Per Semester (180 Days)",
                "Monthly (30 Days)"
        };
        Spinner spCycle = new Spinner(this);
        ArrayAdapter<String> cycAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, cycleLabels);
        cycAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCycle.setAdapter(cycAdapter);
        layout.addView(spCycle);

        EditText etPlanName = new EditText(this);
        etPlanName.setHint("Plan Name");
        etPlanName.setText(selectedPlanDoc != null && selectedPlanDoc.getString("name") != null
                ? selectedPlanDoc.getString("name")
                : "Institutional Annual Subscription");
        layout.addView(etPlanName);

        EditText etAmount = new EditText(this);
        etAmount.setHint("Amount (INR)");
        etAmount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        Double exAmt = selectedPlanDoc != null ? selectedPlanDoc.getDouble("amountInr") : null;
        etAmount.setText(exAmt != null ? String.valueOf(exAmt.longValue()) : "9999");
        layout.addView(etAmount);

        EditText etTitle = new EditText(this);
        etTitle.setHint("Notice Title for College Admin");
        etTitle.setText("Annual Subscription Plan & Renewal Status");
        layout.addView(etTitle);

        EditText etMessage = new EditText(this);
        etMessage.setHint("Message for College Admin (e.g., Subscription is ending soon...)");
        etMessage.setMinLines(3);
        etMessage.setText("Your Annual Institutional Subscription details have been shared. Please review validity and renew before expiry (UPI: "
                + PlatformSyncHelper.DEFAULT_UPI_ID + ").");
        layout.addView(etMessage);

        CheckBox cbEndingAlert = new CheckBox(this);
        cbEndingAlert.setText("Mark as 'Subscription Ending Soon' alert");
        cbEndingAlert.setOnCheckedChangeListener((btn, checked) -> {
            if (checked) {
                etTitle.setText("Annual Subscription Ending Soon — Renewal Required");
                etMessage.setText("Notice: Your college Annual Subscription is ending soon. Please renew via CampusSchedulerAI (UPI: "
                        + PlatformSyncHelper.DEFAULT_UPI_ID + ") to avoid service interruption.");
            }
        });
        layout.addView(cbEndingAlert);

        new AlertDialog.Builder(this)
                .setTitle("Share Subscription / Send Ending Notice")
                .setView(sv)
                .setPositiveButton("Share & Notify Admin", (d, w) -> {
                    int cIdx = spCollege.getSelectedItemPosition();
                    String cycle = cycleValues[spCycle.getSelectedItemPosition()];
                    String pName = etPlanName.getText().toString().trim();
                    String title = etTitle.getText().toString().trim();
                    String msg = etMessage.getText().toString().trim();
                    double amt = 0;
                    try {
                        amt = Double.parseDouble(etAmount.getText().toString().trim());
                    } catch (Exception ignored) {}

                    List<DocumentSnapshot> targets = new ArrayList<>();
                    if (cIdx == 0) {
                        targets.addAll(collegeDocs);
                    } else if (cIdx - 1 < collegeDocs.size()) {
                        targets.add(collegeDocs.get(cIdx - 1));
                    }
                    if (targets.isEmpty() || msg.isEmpty()) {
                        Toast.makeText(this, "Target college and message are required.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    long now = System.currentTimeMillis();
                    long expiresAt = PlatformSyncHelper.computeExpiryMsForBillingCycle(now, cycle);
                    String actorUid = ownerUser != null && ownerUser.getUid() != null ? ownerUser.getUid() : "OFFICIAL_OWNER";
                    String actorEmail = ownerUser != null && ownerUser.getEmail() != null ? ownerUser.getEmail() : "owner@campusscheduler.ai";
                    String actorName = ownerUser != null && ownerUser.getName() != null ? ownerUser.getName() : "Official Owner";
                    boolean isEnding = cbEndingAlert.isChecked();

                    WriteBatch batch = FirebaseHelper.getFirestore().batch();
                    for (DocumentSnapshot colDoc : targets) {
                        String cid = colDoc.getId();
                        String cName = colDoc.getString("name") != null ? colDoc.getString("name") : cid;
                        String subId = "SUB_" + cid + "_" + now;

                        Map<String, Object> subRec = new HashMap<>();
                        subRec.put("id", subId);
                        subRec.put("collegeId", cid);
                        subRec.put("collegeName", cName);
                        subRec.put("paymentId", "OWNER_SHARED_" + now);
                        subRec.put("planId", selectedPlanDoc != null ? selectedPlanDoc.getId() : "");
                        subRec.put("planName", pName.isEmpty() ? "Institutional Annual Subscription" : pName);
                        subRec.put("billingCycle", cycle);
                        subRec.put("amountInr", amt);
                        subRec.put("status", "COLLEGE_ACTIVE");
                        subRec.put("activatedAt", now);
                        subRec.put("expiresAt", expiresAt);
                        subRec.put("notes", msg);
                        subRec.put("lastNotifiedAt", now);
                        subRec.put("activatedByUid", actorUid);
                        subRec.put("activatedByEmail", actorEmail);
                        batch.set(FirebaseHelper.getSubscriptionRecordsRef().document(subId), subRec);

                        Map<String, Object> colUpd = new HashMap<>();
                        colUpd.put("active", true);
                        colUpd.put("subscriptionStatus", "COLLEGE_ACTIVE");
                        colUpd.put("subscriptionPlanName", pName.isEmpty() ? "Institutional Annual Subscription" : pName);
                        colUpd.put("billingCycle", cycle);
                        colUpd.put("subscriptionExpiresAt", expiresAt);
                        colUpd.put("subscriptionNoticeTitle", title);
                        colUpd.put("subscriptionNoticeMessage", msg);
                        colUpd.put("subscriptionNoticeType", isEnding ? "SUBSCRIPTION_ENDING" : "SUBSCRIPTION_SHARED");
                        colUpd.put("subscriptionNoticeAt", now);
                        batch.set(FirebaseHelper.getCollegesRef().document(cid), colUpd, SetOptions.merge());

                        String notifId = "NOTIF_SUB_" + cid + "_" + now;
                        Map<String, Object> notif = new HashMap<>();
                        notif.put("id", notifId);
                        notif.put("collegeId", cid);
                        notif.put("targetCollegeIds", Collections.singletonList(cid));
                        notif.put("title", title);
                        notif.put("message", msg);
                        notif.put("type", isEnding ? "URGENT" : "IMPORTANT");
                        notif.put("category", isEnding ? "URGENT" : "IMPORTANT");
                        notif.put("recipientRole", "COLLEGE_ADMIN");
                        notif.put("targetRoles", Collections.singletonList("COLLEGE_ADMIN"));
                        notif.put("targetType", "SUBSCRIPTION");
                        notif.put("targetId", subId);
                        notif.put("targetRoute", "/admin");
                        notif.put("senderRole", "OFFICIAL_OWNER");
                        notif.put("senderName", actorName);
                        notif.put("timestamp", String.valueOf(now));
                        notif.put("createdAt", now);
                        batch.set(FirebaseHelper.getNotificationsRef().document(notifId), notif);
                    }

                    batch.commit().addOnSuccessListener(unused -> {
                        PlatformSyncHelper.writeAuditLog(
                                "SHARE_SUBSCRIPTION_NOTICE",
                                actorUid,
                                actorEmail,
                                "SUBSCRIPTION",
                                "BULK_" + now,
                                pName,
                                title + " -> " + targets.size() + " college(s)"
                        );
                        Toast.makeText(this, "Shared & notified " + targets.size() + " College Admin(s)!", Toast.LENGTH_LONG).show();
                    }).addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void savePaymentSettings() {
        String upiId = etUpiId.getText().toString().trim();
        String payee = etUpiPayee.getText().toString().trim();
        String defAmtStr = etDefaultAmount.getText().toString().trim();
        String rzpKey = etRazorpayKey.getText().toString().trim();
        String verifyUrl = etVerifyEndpoint.getText().toString().trim();

        if (upiId.isEmpty()) {
            etUpiId.setError("UPI ID required");
            return;
        }

        Map<String, Object> settings = new HashMap<>();
        settings.put("id", "paymentSettings");
        settings.put("upiId", upiId);
        settings.put("upiPayeeName", payee.isEmpty() ? PlatformSyncHelper.DEFAULT_UPI_PAYEE : payee);
        settings.put("qrImageUrl", "/assets/official_payment_qr.jpg");
        settings.put("qrImageDataUrl", uploadedQrDataUrl);
        if (!defAmtStr.isEmpty()) {
            try {
                settings.put("defaultAmountInr", Double.parseDouble(defAmtStr));
            } catch (Exception ignored) {}
        } else {
            settings.put("defaultAmountInr", null);
        }
        settings.put("razorpayKeyId", rzpKey);
        settings.put("razorpayVerifyEndpoint", verifyUrl);
        settings.put("cardPaymentsEnabled", !rzpKey.isEmpty() && !verifyUrl.isEmpty());
        settings.put("updatedAt", System.currentTimeMillis());

        FirebaseHelper.getPlatformConfigRef().document("paymentSettings").set(settings, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    PlatformSyncHelper.writeAuditLog(
                            "UPDATE_PAYMENT_SETTINGS",
                            ownerUser != null ? ownerUser.getUid() : "OWNER",
                            ownerUser != null ? ownerUser.getEmail() : "owner",
                            "PLATFORM_CONFIG",
                            "paymentSettings",
                            upiId,
                            "Updated official QR/UPI and payment configuration from Android"
                    );
                    Toast.makeText(this, "Payment settings saved.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }
}
