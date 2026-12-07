package com.campusscheduler.ai.activities;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CollegeRegistrationActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private MaterialCardView cardSubmittedConfirmation;
    private TextView tvSubmittedSummary, tvRegSelectedAmount, tvRegUpiId, tvCardGatewayNotice, tvProofStatus;
    private LinearLayout layoutRegistrationForm, panelRegQr, panelRegUpi, panelRegCard, panelProofFields;
    private EditText etRegCollegeName, etRegCollegeCode, etRegCollegeAddress;
    private EditText etRegAdminName, etRegAdminEmail, etRegAdminPhone, etRegAdminPassword, etRegAdminConfirmPassword, etRegUtr;
    private Spinner spinnerRegPlans;
    private RadioGroup rgPaymentMethod;
    private ImageView ivRegOfficialQr;
    private MaterialButton btnBackToLoginAfterReg, btnCopyUpi, btnPayPhonePe, btnPayGPay, btnPayPaytm, btnPayOtherUpi, btnUploadProof, btnSubmitRegistration;
    private ProgressBar progressSubmit;

    private String upiId = PlatformSyncHelper.DEFAULT_UPI_ID;
    private String upiPayee = PlatformSyncHelper.DEFAULT_UPI_PAYEE;
    private Double defaultAmountOverride = null;
    private boolean cardGatewayEnabled = false;
    private String proofDataUrl = null;
    private String selectedPaymentMethod = "QR_SCANNER";
    private String selectedUpiApp = "PhonePe";

    private final List<DocumentSnapshot> activePlanDocs = new ArrayList<>();
    private final List<String> planLabels = new ArrayList<>();
    private ArrayAdapter<String> planAdapter;
    private double computedAmount = 0d;
    private String selectedPlanId = "";
    private String selectedPlanName = "";

    private final ActivityResultLauncher<String> proofPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    String dataUrl = PlatformSyncHelper.compressImageUriToBase64(this, uri, 900, 75);
                    if (dataUrl != null) {
                        proofDataUrl = dataUrl;
                        if (tvProofStatus != null) tvProofStatus.setText("Screenshot attached cleanly ✓");
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_college_registration);

        bindViews();
        setupMethodSwitching();
        loadPaymentConfigAndPlans();

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        if (btnBackToLoginAfterReg != null) btnBackToLoginAfterReg.setOnClickListener(v -> finish());
        if (btnCopyUpi != null) btnCopyUpi.setOnClickListener(v -> copyUpiToClipboard());
        if (btnPayPhonePe != null) btnPayPhonePe.setOnClickListener(v -> launchUpiPayment("com.phonepe.app", "PhonePe"));
        if (btnPayGPay != null) btnPayGPay.setOnClickListener(v -> launchUpiPayment("com.google.android.apps.nbu.paisa.user", "Google Pay"));
        if (btnPayPaytm != null) btnPayPaytm.setOnClickListener(v -> launchUpiPayment("net.one97.paytm", "Paytm"));
        if (btnPayOtherUpi != null) btnPayOtherUpi.setOnClickListener(v -> launchUpiPayment(null, "Other UPI"));
        if (btnUploadProof != null) btnUploadProof.setOnClickListener(v -> proofPicker.launch("image/*"));
        if (btnSubmitRegistration != null) btnSubmitRegistration.setOnClickListener(v -> submitRegistrationAndPayment());
    }

    private void bindViews() {
        btnBack = findViewById(R.id.btnBack);
        cardSubmittedConfirmation = findViewById(R.id.cardSubmittedConfirmation);
        tvSubmittedSummary = findViewById(R.id.tvSubmittedSummary);
        btnBackToLoginAfterReg = findViewById(R.id.btnBackToLoginAfterReg);
        layoutRegistrationForm = findViewById(R.id.layoutRegistrationForm);

        etRegCollegeName = findViewById(R.id.etRegCollegeName);
        etRegCollegeCode = findViewById(R.id.etRegCollegeCode);
        etRegCollegeAddress = findViewById(R.id.etRegCollegeAddress);
        etRegAdminName = findViewById(R.id.etRegAdminName);
        etRegAdminEmail = findViewById(R.id.etRegAdminEmail);
        etRegAdminPhone = findViewById(R.id.etRegAdminPhone);
        etRegAdminPassword = findViewById(R.id.etRegAdminPassword);
        etRegAdminConfirmPassword = findViewById(R.id.etRegAdminConfirmPassword);

        spinnerRegPlans = findViewById(R.id.spinnerRegPlans);
        tvRegSelectedAmount = findViewById(R.id.tvRegSelectedAmount);
        rgPaymentMethod = findViewById(R.id.rgPaymentMethod);
        panelRegQr = findViewById(R.id.panelRegQr);
        panelRegUpi = findViewById(R.id.panelRegUpi);
        panelRegCard = findViewById(R.id.panelRegCard);
        panelProofFields = findViewById(R.id.panelProofFields);

        ivRegOfficialQr = findViewById(R.id.ivRegOfficialQr);
        tvRegUpiId = findViewById(R.id.tvRegUpiId);
        tvCardGatewayNotice = findViewById(R.id.tvCardGatewayNotice);
        btnCopyUpi = findViewById(R.id.btnCopyUpi);
        btnPayPhonePe = findViewById(R.id.btnPayPhonePe);
        btnPayGPay = findViewById(R.id.btnPayGPay);
        btnPayPaytm = findViewById(R.id.btnPayPaytm);
        btnPayOtherUpi = findViewById(R.id.btnPayOtherUpi);

        etRegUtr = findViewById(R.id.etRegUtr);
        btnUploadProof = findViewById(R.id.btnUploadProof);
        tvProofStatus = findViewById(R.id.tvProofStatus);
        progressSubmit = findViewById(R.id.progressSubmit);
        btnSubmitRegistration = findViewById(R.id.btnSubmitRegistration);

        planAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, planLabels);
        planAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRegPlans.setAdapter(planAdapter);
        spinnerRegPlans.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                recalculateSelectedPlanAmount();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupMethodSwitching() {
        rgPaymentMethod.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbMethodQr) {
                selectedPaymentMethod = "QR_SCANNER";
                panelRegQr.setVisibility(View.VISIBLE);
                panelRegUpi.setVisibility(View.GONE);
                panelRegCard.setVisibility(View.GONE);
                panelProofFields.setVisibility(View.VISIBLE);
            } else if (checkedId == R.id.rbMethodUpi) {
                selectedPaymentMethod = "UPI_APP";
                panelRegQr.setVisibility(View.GONE);
                panelRegUpi.setVisibility(View.VISIBLE);
                panelRegCard.setVisibility(View.GONE);
                panelProofFields.setVisibility(View.VISIBLE);
            } else if (checkedId == R.id.rbMethodCard) {
                selectedPaymentMethod = "CARD_GATEWAY";
                panelRegQr.setVisibility(View.GONE);
                panelRegUpi.setVisibility(View.GONE);
                panelRegCard.setVisibility(View.VISIBLE);
                panelProofFields.setVisibility(cardGatewayEnabled ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void loadPaymentConfigAndPlans() {
        FirebaseHelper.getPlatformConfigRef().document("paymentSettings").get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                if (doc.getString("upiId") != null) upiId = doc.getString("upiId");
                if (doc.getString("upiPayeeName") != null) upiPayee = doc.getString("upiPayeeName");
                defaultAmountOverride = doc.getDouble("defaultAmountInr");
                String rzpKey = doc.getString("razorpayKeyId");
                String rzpVerify = doc.getString("razorpayVerifyEndpoint");
                cardGatewayEnabled = Boolean.TRUE.equals(doc.getBoolean("cardPaymentsEnabled"))
                        && rzpKey != null && !rzpKey.trim().isEmpty()
                        && rzpVerify != null && !rzpVerify.trim().isEmpty();
                PlatformSyncHelper.bindQrBitmap(ivRegOfficialQr, doc.getString("qrImageDataUrl"));
            } else {
                ivRegOfficialQr.setImageResource(R.drawable.official_payment_qr);
            }
            if (tvRegUpiId != null) tvRegUpiId.setText("Official UPI ID: " + upiId);
            recalculateSelectedPlanAmount();
        });

        FirebaseHelper.getSubscriptionPlansRef().get().addOnSuccessListener(snap -> {
            activePlanDocs.clear();
            planLabels.clear();
            for (DocumentSnapshot d : snap.getDocuments()) {
                if (Boolean.FALSE.equals(d.getBoolean("active"))) continue;
                Double amt = d.getDouble("amountInr");
                if (amt == null || amt <= 0) continue;
                activePlanDocs.add(d);
                String nm = d.getString("name");
                String cyc = d.getString("billingCycle");
                planLabels.add((nm != null ? nm : "Plan") + " — ₹" + amt.longValue() + " (" + (cyc != null ? cyc : "ANNUAL") + ")");
            }
            if (planLabels.isEmpty()) {
                planLabels.add(defaultAmountOverride != null && defaultAmountOverride > 0
                        ? "Standard Institutional Subscription — ₹" + defaultAmountOverride.longValue()
                        : "No Owner Subscription Plan Configured Yet");
            }
            planAdapter.notifyDataSetChanged();
            recalculateSelectedPlanAmount();
        });
    }

    private void recalculateSelectedPlanAmount() {
        int pos = spinnerRegPlans.getSelectedItemPosition();
        if (pos >= 0 && pos < activePlanDocs.size()) {
            DocumentSnapshot p = activePlanDocs.get(pos);
            selectedPlanId = p.getId();
            selectedPlanName = p.getString("name") != null ? p.getString("name") : "Subscription Plan";
            Double pAmt = p.getDouble("amountInr");
            computedAmount = (defaultAmountOverride != null && defaultAmountOverride > 0)
                    ? defaultAmountOverride
                    : (pAmt != null ? pAmt : 0d);
        } else if (defaultAmountOverride != null && defaultAmountOverride > 0) {
            selectedPlanId = "DEFAULT_OWNER_CONFIG";
            selectedPlanName = "Standard Institutional Plan";
            computedAmount = defaultAmountOverride;
        } else {
            computedAmount = 0d;
            selectedPlanId = "";
            selectedPlanName = "";
        }

        if (computedAmount > 0) {
            tvRegSelectedAmount.setText("Payable Subscription Amount: ₹" + ((long) computedAmount));
        } else {
            tvRegSelectedAmount.setText("Pricing not configured by Official Owner yet. Call " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE + ".");
        }
    }

    private void copyUpiToClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId));
            Toast.makeText(this, "Copied UPI ID: " + upiId, Toast.LENGTH_SHORT).show();
        }
    }

    private void launchUpiPayment(String packageName, String appLabel) {
        selectedUpiApp = appLabel;
        if (computedAmount <= 0) {
            Toast.makeText(this, "Subscription pricing is not configured yet.", Toast.LENGTH_LONG).show();
            return;
        }
        Uri uri = new Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", upiId)
                .appendQueryParameter("pn", upiPayee)
                .appendQueryParameter("tn", "CampusSchedulerAI Subscription")
                .appendQueryParameter("am", String.format(Locale.US, "%.2f", computedAmount))
                .appendQueryParameter("cu", "INR")
                .build();
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        if (packageName != null) intent.setPackage(packageName);

        try {
            startActivity(intent);
        } catch (Exception e) {
            // Fallback to system UPI chooser if specific package not installed
            try {
                Intent fallback = Intent.createChooser(new Intent(Intent.ACTION_VIEW, uri), "Pay using UPI");
                startActivity(fallback);
            } catch (Exception ex) {
                Toast.makeText(this, "No UPI app installed. Please scan the Official QR or pay directly to " + upiId, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void submitRegistrationAndPayment() {
        String cName = etRegCollegeName.getText().toString().trim();
        String cCode = etRegCollegeCode.getText().toString().trim().toUpperCase(Locale.ROOT);
        String cAddr = etRegCollegeAddress.getText().toString().trim();
        String aName = etRegAdminName.getText().toString().trim();
        String aEmail = etRegAdminEmail.getText().toString().trim().toLowerCase(Locale.ROOT);
        String aPhone = etRegAdminPhone.getText().toString().trim();
        String aPass = etRegAdminPassword.getText().toString().trim();
        String aConfirmPass = etRegAdminConfirmPassword != null && etRegAdminConfirmPassword.getText() != null
                ? etRegAdminConfirmPassword.getText().toString().trim() : aPass;
        String utr = etRegUtr.getText().toString().trim();

        if (cName.isEmpty() || cCode.isEmpty() || cAddr.isEmpty() || aName.isEmpty() || aEmail.isEmpty() || aPhone.isEmpty()) {
            Toast.makeText(this, "Please fill all required College & Admin fields.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (aPass.length() < 6) {
            etRegAdminPassword.setError("Minimum 6 characters required");
            return;
        }
        if (!aPass.equals(aConfirmPass)) {
            if (etRegAdminConfirmPassword != null) {
                etRegAdminConfirmPassword.setError("Passwords do not match");
            } else {
                Toast.makeText(this, "Admin password and confirm password do not match.", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (computedAmount <= 0) {
            Toast.makeText(this, "Subscription pricing must be configured by the Official Owner first.", Toast.LENGTH_LONG).show();
            return;
        }
        if ("CARD_GATEWAY".equals(selectedPaymentMethod) && !cardGatewayEnabled) {
            Toast.makeText(this, "Card gateway is not configured. Select QR Scanner or UPI.", Toast.LENGTH_LONG).show();
            return;
        }
        if (utr.length() < 8) {
            etRegUtr.setError("Enter valid UTR / Transaction Reference ID (min 8 chars)");
            return;
        }

        btnSubmitRegistration.setEnabled(false);
        progressSubmit.setVisibility(View.VISIBLE);

        // 1. Check for duplicate college by code or normalized name
        FirebaseHelper.getCollegesRef().get().addOnSuccessListener(snap -> {
            String normTarget = cName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            for (DocumentSnapshot d : snap.getDocuments()) {
                if (Boolean.TRUE.equals(d.getBoolean("deleted"))) continue;
                String exCode = d.getString("code");
                String exName = d.getString("name");
                String normEx = exName != null ? exName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : "";
                if (cCode.equalsIgnoreCase(exCode) || (!normTarget.isEmpty() && normTarget.equals(normEx))) {
                    btnSubmitRegistration.setEnabled(true);
                    progressSubmit.setVisibility(View.GONE);
                    new AlertDialog.Builder(this)
                            .setTitle("College Already Registered")
                            .setMessage("A college with code '" + cCode + "' or name '" + cName + "' already exists. Contact " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE + " for assistance.")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
            }

            // 2. Create Admin Firebase Auth user cleanly & write pending records
            FirebaseAuth auth = FirebaseHelper.getAuth();
            auth.createUserWithEmailAndPassword(aEmail, aPass).addOnSuccessListener(authResult -> {
                String adminUid = authResult.getUser() != null ? authResult.getUser().getUid() : "ADMIN_" + System.currentTimeMillis();

                long now = System.currentTimeMillis();
                String collegeId = "COLLEGE_" + now;
                String regId = "REG_" + now;
                String payId = "PAY_" + now;

                FirebaseFirestore db = FirebaseHelper.getFirestore();
                WriteBatch batch = db.batch();

                Map<String, Object> collegeDoc = new HashMap<>();
                collegeDoc.put("id", collegeId);
                collegeDoc.put("name", cName);
                collegeDoc.put("code", cCode);
                collegeDoc.put("address", cAddr);
                collegeDoc.put("contactEmail", aEmail);
                collegeDoc.put("contactPhone", aPhone);
                collegeDoc.put("active", false);
                collegeDoc.put("subscriptionStatus", "SUBMITTED_FOR_VERIFICATION");
                collegeDoc.put("planId", selectedPlanId);
                collegeDoc.put("planName", selectedPlanName);
                collegeDoc.put("adminUid", adminUid);
                collegeDoc.put("adminName", aName);
                collegeDoc.put("adminEmail", aEmail);
                collegeDoc.put("createdAt", now);
                batch.set(FirebaseHelper.getCollegesRef().document(collegeId), collegeDoc);

                Map<String, Object> adminDoc = new HashMap<>();
                adminDoc.put("uid", adminUid);
                adminDoc.put("name", aName);
                adminDoc.put("email", aEmail);
                adminDoc.put("phone", aPhone);
                adminDoc.put("role", "COLLEGE_ADMIN");
                adminDoc.put("collegeId", collegeId);
                adminDoc.put("collegeName", cName);
                adminDoc.put("collegeCode", cCode);
                adminDoc.put("collegeAddress", cAddr);
                adminDoc.put("active", false);
                adminDoc.put("deleted", false);
                adminDoc.put("accountStatus", "PENDING_VERIFICATION");
                adminDoc.put("approvalStatus", "pending");
                adminDoc.put("subscriptionStatus", "SUBMITTED_FOR_VERIFICATION");
                adminDoc.put("createdAt", now);
                batch.set(FirebaseHelper.getUsersRef().document(adminUid), adminDoc);

                Map<String, Object> regDoc = new HashMap<>();
                regDoc.put("id", regId);
                regDoc.put("collegeId", collegeId);
                regDoc.put("collegeName", cName);
                regDoc.put("collegeCode", cCode);
                regDoc.put("address", cAddr);
                regDoc.put("adminUid", adminUid);
                regDoc.put("adminName", aName);
                regDoc.put("adminEmail", aEmail);
                regDoc.put("adminPhone", aPhone);
                regDoc.put("planId", selectedPlanId);
                regDoc.put("planName", selectedPlanName);
                regDoc.put("amountInr", computedAmount);
                regDoc.put("paymentStatus", "SUBMITTED_FOR_VERIFICATION");
                regDoc.put("subscriptionStatus", "PAYMENT_PENDING");
                regDoc.put("createdAt", now);
                batch.set(FirebaseHelper.getCollegeRegistrationsRef().document(regId), regDoc);

                Map<String, Object> payDoc = new HashMap<>();
                payDoc.put("id", payId);
                payDoc.put("registrationId", regId);
                payDoc.put("collegeId", collegeId);
                payDoc.put("collegeName", cName);
                payDoc.put("collegeCode", cCode);
                payDoc.put("adminUid", adminUid);
                payDoc.put("adminName", aName);
                payDoc.put("adminEmail", aEmail);
                payDoc.put("adminPhone", aPhone);
                payDoc.put("planId", selectedPlanId);
                payDoc.put("planName", selectedPlanName);
                payDoc.put("amountInr", computedAmount);
                payDoc.put("paymentMethod", selectedPaymentMethod);
                payDoc.put("upiId", upiId);
                payDoc.put("upiApp", "UPI_APP".equals(selectedPaymentMethod) ? selectedUpiApp : null);
                payDoc.put("transactionRef", utr);
                payDoc.put("screenshotDataUrl", proofDataUrl);
                payDoc.put("paymentStatus", "SUBMITTED_FOR_VERIFICATION");
                payDoc.put("subscriptionStatus", "PAYMENT_PENDING");
                payDoc.put("createdAt", now);
                batch.set(FirebaseHelper.getCollegePaymentsRef().document(payId), payDoc);

                String notifId = "NOTIF_REG_" + now;
                Map<String, Object> ownerNotif = new HashMap<>();
                ownerNotif.put("id", notifId);
                ownerNotif.put("title", "New College Subscription Payment: " + cName);
                ownerNotif.put("message", cName + " (" + cCode + ") submitted UTR " + utr + " for ₹" + ((long) computedAmount) + " via " + selectedPaymentMethod + ".");
                ownerNotif.put("type", "IMPORTANT");
                ownerNotif.put("category", "IMPORTANT");
                ownerNotif.put("collegeId", "ALL");
                ownerNotif.put("recipientRole", "OFFICIAL_OWNER");
                ownerNotif.put("senderName", aName);
                ownerNotif.put("timestamp", String.valueOf(now));
                ownerNotif.put("createdAt", now);
                batch.set(FirebaseHelper.getNotificationsRef().document(notifId), ownerNotif);

                batch.commit().addOnSuccessListener(unused -> {
                    // Sign out after committing pending registration so unactivated admin cannot bypass verification
                    auth.signOut();
                    btnSubmitRegistration.setEnabled(true);
                    progressSubmit.setVisibility(View.GONE);
                    layoutRegistrationForm.setVisibility(View.GONE);
                    cardSubmittedConfirmation.setVisibility(View.VISIBLE);
                    tvSubmittedSummary.setText(
                            "College: " + cName + " (" + cCode + ")\n" +
                                    "Admin Email: " + aEmail + "\n" +
                                    "Plan: " + selectedPlanName + " (₹" + ((long) computedAmount) + ")\n" +
                                    "Method: " + selectedPaymentMethod + "\n" +
                                    "UTR Reference: " + utr + "\n" +
                                    "Registration ID: " + regId + "\n" +
                                    "Payment ID: " + payId + "\n\n" +
                                    "Status: SUBMITTED_FOR_VERIFICATION\n\n" +
                                    "Once verified by the Official Owner, your college and admin login will be activated automatically. Support: " + PlatformSyncHelper.OFFICIAL_CONTACT_PHONE
                    );
                }).addOnFailureListener(e -> {
                    auth.signOut();
                    btnSubmitRegistration.setEnabled(true);
                    progressSubmit.setVisibility(View.GONE);
                    Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });

            }).addOnFailureListener(err -> {
                btnSubmitRegistration.setEnabled(true);
                progressSubmit.setVisibility(View.GONE);
                Toast.makeText(this, "Admin account error: " + err.getMessage(), Toast.LENGTH_LONG).show();
            });
        }).addOnFailureListener(err -> {
            btnSubmitRegistration.setEnabled(true);
            progressSubmit.setVisibility(View.GONE);
            Toast.makeText(this, "Connection error: " + err.getMessage(), Toast.LENGTH_LONG).show();
        });
    }
}
