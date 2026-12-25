package com.campusscheduler.ai.activities;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.FileProvider;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.AttendanceRecord;
import com.campusscheduler.ai.models.MedicalAttendanceClaim;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.campusscheduler.ai.utils.UIUtils;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shared Medical Attendance Claim activity supporting Student submission,
 * Assigned Class Teacher verification, and College Admin monitoring.
 * Synchronizes directly with campusschedulerai-pro /medicalAttendanceClaims & Firebase Storage.
 */
public class MedicalAttendanceClaimActivity extends AppCompatActivity {

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_CLAIM_ID = "claimId";
    public static final String MODE_STUDENT = "STUDENT";
    public static final String MODE_TEACHER = "TEACHER";
    public static final String MODE_ADMIN = "ADMIN";

    private static class PickedAttachment {
        Uri uri;
        String fileName;
        String mimeType;
        long sizeBytes;
    }

    private String mode = MODE_STUDENT;
    private String focusClaimId = "";
    private User currentUser;

    private TextView tvHeaderTitle, tvHeaderSubtitle, tvClaimsHeader, tvEmptyClaims;
    private ProgressBar progressBar;
    private Button btnRefreshClaims;
    private LinearLayout llClaimsContainer;

    // Admin filter widgets
    private CardView cardAdminFilters;
    private Spinner spFilterDept, spFilterSem, spFilterSection, spFilterStatus;
    private EditText etSearchStudent;
    private Button btnManageClassTeachers;

    // Student submission widgets
    private LinearLayout llStudentContainer, llAffectedSubjects, llHospitalDetails, llSelectedAttachments;
    private TextView tvStudentAttStatusTitle, tvStudentAttStatusBody, tvAutoFilledProfile, tvAssignedClassTeacher;
    private EditText etReason, etAbsenceStartDate, etAbsenceEndDate, etReturnDate;
    private EditText etHospitalName, etAdmissionDate, etDischargeDate, etAdditionalExplanation;
    private CheckBox cbHospitalized;
    private Button btnSelectAttachments, btnPreviewAndSubmit;

    private PlatformSyncHelper.MedicalAttendanceSummary studentAttSummary = new PlatformSyncHelper.MedicalAttendanceSummary();
    private PlatformSyncHelper.ClassTeacherResolution resolvedClassTeacher = new PlatformSyncHelper.ClassTeacherResolution();
    private final List<CheckBox> subjectCheckBoxes = new ArrayList<>();
    private final List<PickedAttachment> pickedFiles = new ArrayList<>();
    private final List<MedicalAttendanceClaim> allClaims = new ArrayList<>();

    private String selectedAdminDept = "ALL";
    private String selectedAdminSem = "ALL";
    private String selectedAdminSec = "ALL";
    private String selectedAdminStatus = "ALL";

    private ActivityResultLauncher<String[]> filePickerLauncher;
    private MedicalAttendanceClaim pendingClarificationClaim = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_medical_attendance_claim);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);
        if (currentUser == null) {
            Toast.makeText(this, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        String safeCollegeId = LocalAuthManager.getSafeCollegeId(this, getIntent());
        if (currentUser.getCollegeId() == null || currentUser.getCollegeId().trim().isEmpty()) {
            currentUser.setCollegeId(safeCollegeId);
        }

        String requestedMode = getIntent().getStringExtra(EXTRA_MODE);
        if (requestedMode != null && !requestedMode.trim().isEmpty()) {
            mode = requestedMode.trim().toUpperCase(Locale.ROOT);
        } else {
            String role = PlatformSyncHelper.normalizeRole(currentUser.getRole());
            if ("TEACHER".equals(role)) mode = MODE_TEACHER;
            else if ("COLLEGE_ADMIN".equals(role) || "OFFICIAL_OWNER".equals(role)) mode = MODE_ADMIN;
            else mode = MODE_STUDENT;
        }
        focusClaimId = getIntent().getStringExtra(EXTRA_CLAIM_ID);
        if (focusClaimId == null) focusClaimId = "";

        initViews();
        initFilePicker();
        configureModeUi();
        loadData();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle);
        tvClaimsHeader = findViewById(R.id.tvClaimsHeader);
        tvEmptyClaims = findViewById(R.id.tvEmptyClaims);
        progressBar = findViewById(R.id.progressBar);
        btnRefreshClaims = findViewById(R.id.btnRefreshClaims);
        llClaimsContainer = findViewById(R.id.llClaimsContainer);

        cardAdminFilters = findViewById(R.id.cardAdminFilters);
        spFilterDept = findViewById(R.id.spFilterDept);
        spFilterSem = findViewById(R.id.spFilterSem);
        spFilterSection = findViewById(R.id.spFilterSection);
        spFilterStatus = findViewById(R.id.spFilterStatus);
        etSearchStudent = findViewById(R.id.etSearchStudent);
        btnManageClassTeachers = findViewById(R.id.btnManageClassTeachers);

        llStudentContainer = findViewById(R.id.llStudentContainer);
        tvStudentAttStatusTitle = findViewById(R.id.tvStudentAttStatusTitle);
        tvStudentAttStatusBody = findViewById(R.id.tvStudentAttStatusBody);
        tvAutoFilledProfile = findViewById(R.id.tvAutoFilledProfile);
        tvAssignedClassTeacher = findViewById(R.id.tvAssignedClassTeacher);
        llAffectedSubjects = findViewById(R.id.llAffectedSubjects);
        etReason = findViewById(R.id.etReason);
        etAbsenceStartDate = findViewById(R.id.etAbsenceStartDate);
        etAbsenceEndDate = findViewById(R.id.etAbsenceEndDate);
        etReturnDate = findViewById(R.id.etReturnDate);
        cbHospitalized = findViewById(R.id.cbHospitalized);
        llHospitalDetails = findViewById(R.id.llHospitalDetails);
        etHospitalName = findViewById(R.id.etHospitalName);
        etAdmissionDate = findViewById(R.id.etAdmissionDate);
        etDischargeDate = findViewById(R.id.etDischargeDate);
        etAdditionalExplanation = findViewById(R.id.etAdditionalExplanation);
        btnSelectAttachments = findViewById(R.id.btnSelectAttachments);
        llSelectedAttachments = findViewById(R.id.llSelectedAttachments);
        btnPreviewAndSubmit = findViewById(R.id.btnPreviewAndSubmit);

        if (btnRefreshClaims != null) btnRefreshClaims.setOnClickListener(v -> loadData());
    }

    private void initFilePicker() {
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenMultipleDocuments(),
                uris -> {
                    if (uris == null || uris.isEmpty()) return;
                    if (pendingClarificationClaim != null) {
                        handleClarificationAttachmentSelection(pendingClarificationClaim, uris);
                        return;
                    }
                    for (Uri uri : uris) {
                        if (pickedFiles.size() >= 5) {
                            Toast.makeText(this, "Maximum 5 attachments allowed per claim.", Toast.LENGTH_SHORT).show();
                            break;
                        }
                        PickedAttachment pa = inspectPickedUri(uri);
                        if (pa != null) {
                            pickedFiles.add(pa);
                        }
                    }
                    renderSelectedFiles();
                }
        );
    }

    private PickedAttachment inspectPickedUri(Uri uri) {
        if (uri == null) return null;
        String name = "medical_report";
        long size = 0L;
        String mime = getContentResolver().getType(uri);
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0) name = cursor.getString(nameIdx);
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx);
            }
        } catch (Exception ignored) {}

        String ext = "";
        int dot = name != null ? name.lastIndexOf('.') : -1;
        if (dot >= 0 && dot < name.length() - 1) ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (mime == null || mime.trim().isEmpty()) {
            if ("pdf".equals(ext)) mime = "application/pdf";
            else if ("png".equals(ext)) mime = "image/png";
            else if ("jpg".equals(ext) || "jpeg".equals(ext)) mime = "image/jpeg";
        }
        String mimeLower = mime != null ? mime.toLowerCase(Locale.ROOT) : "";
        boolean allowed = "image/jpeg".equals(mimeLower) || "image/jpg".equals(mimeLower)
                || "image/png".equals(mimeLower) || "application/pdf".equals(mimeLower)
                || "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "pdf".equals(ext);
        if (!allowed) {
            Toast.makeText(this, "Only JPG, PNG, and PDF files are allowed: " + name, Toast.LENGTH_LONG).show();
            return null;
        }
        if (size > PlatformSyncHelper.MAX_MEDICAL_ATTACHMENT_BYTES) {
            Toast.makeText(this, "File \"" + name + "\" exceeds the 5 MB per-file limit.", Toast.LENGTH_LONG).show();
            return null;
        }
        PickedAttachment pa = new PickedAttachment();
        pa.uri = uri;
        pa.fileName = name;
        pa.mimeType = mimeLower.isEmpty() ? "application/pdf" : mimeLower;
        pa.sizeBytes = size;
        return pa;
    }

    private void configureModeUi() {
        if (MODE_STUDENT.equals(mode)) {
            tvHeaderTitle.setText("Medical Attendance Claim");
            tvHeaderSubtitle.setText("Single submission routed exclusively to your Assigned Class Teacher");
            tvClaimsHeader.setText("My Submitted Medical Claims");
            llStudentContainer.setVisibility(View.VISIBLE);
            cardAdminFilters.setVisibility(View.GONE);
            setupStudentFormWidgets();
        } else if (MODE_TEACHER.equals(mode)) {
            tvHeaderTitle.setText("Medical Claims Verification");
            tvHeaderSubtitle.setText("Class-Teacher Inbox • Approve, Reject or Request Clarification");
            tvClaimsHeader.setText("Claims Assigned to You (Class Teacher Only)");
            llStudentContainer.setVisibility(View.GONE);
            cardAdminFilters.setVisibility(View.GONE);
        } else {
            tvHeaderTitle.setText("Medical Claims Monitor (Admin)");
            tvHeaderSubtitle.setText("Track Class-Teacher routing, remarks & status across cohorts");
            tvClaimsHeader.setText("College Medical Attendance Claims");
            llStudentContainer.setVisibility(View.GONE);
            cardAdminFilters.setVisibility(View.VISIBLE);
            setupAdminFilters();
        }
    }

    private void setupStudentFormWidgets() {
        String deptDisplay = currentUser.getDepartmentName() != null && !currentUser.getDepartmentName().isEmpty()
                ? currentUser.getDepartmentName()
                : (currentUser.getDepartmentId() != null ? currentUser.getDepartmentId() : "N/A");
        int semNum = PlatformSyncHelper.extractSemesterNumber(currentUser.getSemester());
        if (semNum <= 0) semNum = 1;
        String rawSec = PlatformSyncHelper.normalizeSection(currentUser.getSectionId());
        final String sec = rawSec.isEmpty() ? "A" : rawSec;

        tvAutoFilledProfile.setText("Student: " + safeStr(currentUser.getName(), "Student")
                + "  •  USN: " + safeStr(currentUser.getUsn(), "Pending")
                + "\nCollege: " + safeStr(currentUser.getCollegeName(), currentUser.getCollegeId())
                + "\nDepartment: " + deptDisplay + "  •  Semester " + semNum + "  •  Section " + sec);

        setupDateField(etAbsenceStartDate);
        setupDateField(etAbsenceEndDate);
        setupDateField(etReturnDate);
        setupDateField(etAdmissionDate);
        setupDateField(etDischargeDate);

        cbHospitalized.setOnCheckedChangeListener((btn, checked) ->
                llHospitalDetails.setVisibility(checked ? View.VISIBLE : View.GONE));

        btnSelectAttachments.setOnClickListener(v -> {
            pendingClarificationClaim = null;
            filePickerLauncher.launch(new String[]{"image/jpeg", "image/png", "application/pdf"});
        });

        btnPreviewAndSubmit.setOnClickListener(v -> handleStudentPreviewAndSubmit());
    }

    private void setupDateField(EditText et) {
        et.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            DatePickerDialog dlg = new DatePickerDialog(this, (view, y, m, d) -> {
                String iso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                et.setText(iso);
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
            dlg.show();
        });
    }

    private void setupAdminFilters() {
        String[] statuses = {"ALL Statuses", MedicalAttendanceClaim.STATUS_SUBMITTED,
                MedicalAttendanceClaim.STATUS_CLARIFICATION_REQUESTED,
                MedicalAttendanceClaim.STATUS_APPROVED, MedicalAttendanceClaim.STATUS_REJECTED};
        ArrayAdapter<String> stAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, statuses);
        stAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilterStatus.setAdapter(stAdapter);
        spFilterStatus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                selectedAdminStatus = pos == 0 ? "ALL" : statuses[pos];
                renderClaims();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        if (etSearchStudent != null) {
            etSearchStudent.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderClaims(); }
                @Override public void afterTextChanged(android.text.Editable s) {}
            });
        }

        if (btnManageClassTeachers != null) {
            btnManageClassTeachers.setOnClickListener(v -> startActivity(new Intent(this, SectionActivity.class)));
        }
    }

    private void loadData() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        if (MODE_STUDENT.equals(mode)) {
            loadStudentContextAndClaims();
        } else if (MODE_TEACHER.equals(mode)) {
            loadTeacherClaims();
        } else {
            loadAdminClaims();
        }
    }

    private void loadStudentContextAndClaims() {
        String uid = getEffectiveUid();
        String colId = safeStr(currentUser.getCollegeId(), "");
        int sem = Math.max(1, PlatformSyncHelper.extractSemesterNumber(currentUser.getSemester()));
        String rawSec = PlatformSyncHelper.normalizeSection(currentUser.getSectionId());
        final String sec = rawSec.isEmpty() ? "A" : rawSec;

        // 1. Load Student attendance (checking studentId then studentUid)
        FirebaseHelper.getAttendanceRecordsRef().whereEqualTo("studentId", uid).get()
                .addOnSuccessListener(snap -> {
                    List<DocumentSnapshot> docs = snap != null ? snap.getDocuments() : Collections.emptyList();
                    if (docs.isEmpty()) {
                        FirebaseHelper.getAttendanceRecordsRef().whereEqualTo("studentUid", uid).get()
                                .addOnSuccessListener(snap2 -> populateStudentAttendanceUi(snap2 != null ? snap2.getDocuments() : Collections.emptyList(), colId, sem, sec))
                                .addOnFailureListener(e -> populateStudentAttendanceUi(Collections.emptyList(), colId, sem, sec));
                    } else {
                        populateStudentAttendanceUi(docs, colId, sem, sec);
                    }
                })
                .addOnFailureListener(e -> populateStudentAttendanceUi(Collections.emptyList(), colId, sem, sec));

        // 2. Resolve Assigned Class Teacher strictly
        PlatformSyncHelper.resolveAssignedClassTeacher(colId, currentUser.getDepartmentId(), sem, sec, res -> runOnUiThread(() -> {
            resolvedClassTeacher = res;
            if (res != null && res.mapped) {
                tvAssignedClassTeacher.setBackgroundColor(0xFFE8F5E9);
                tvAssignedClassTeacher.setTextColor(0xFF1B5E20);
                tvAssignedClassTeacher.setText("Assigned Class Teacher: " + res.classTeacherName
                        + (res.classTeacherEmail != null && !res.classTeacherEmail.isEmpty() ? " (" + res.classTeacherEmail + ")" : "")
                        + "\nSource: " + res.source + " • Verified Recipient Only (Read-Only)");
                btnPreviewAndSubmit.setEnabled(true);
            } else {
                tvAssignedClassTeacher.setBackgroundColor(0xFFFFEBEE);
                tvAssignedClassTeacher.setTextColor(0xFFC62828);
                tvAssignedClassTeacher.setText("Class Teacher Mapping Missing: " +
                        (res != null && !res.reasonIfMissing.isEmpty() ? res.reasonIfMissing
                                : "No assigned class teacher found for your section."));
                btnPreviewAndSubmit.setEnabled(false);
                PlatformSyncHelper.notifyAdminMissingClassTeacher(
                        colId, currentUser.getName(), currentUser.getUsn(),
                        currentUser.getDepartmentId(), sem, sec
                );
            }
        }));

        // 3. Load student's own claims
        FirebaseHelper.getMedicalAttendanceClaimsRef()
                .whereEqualTo("collegeId", colId)
                .whereEqualTo("studentUid", uid)
                .get()
                .addOnSuccessListener(snap -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    allClaims.clear();
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            MedicalAttendanceClaim c = d.toObject(MedicalAttendanceClaim.class);
                            if (c != null) {
                                if (c.getId() == null) c.setId(d.getId());
                                allClaims.add(c);
                            }
                        }
                    }
                    Collections.sort(allClaims, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    renderClaims();
                })
                .addOnFailureListener(e -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Could not load your claims: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void populateStudentAttendanceUi(List<DocumentSnapshot> attDocs, String colId, int sem, String sec) {
        List<AttendanceRecord> records = new ArrayList<>();
        for (DocumentSnapshot d : attDocs) {
            AttendanceRecord r = d.toObject(AttendanceRecord.class);
            if (r != null) records.add(r);
        }
        studentAttSummary = PlatformSyncHelper.computeStudentAttendanceSummary(
                records, PlatformSyncHelper.MEDICAL_LOW_ATTENDANCE_THRESHOLD);

        if (studentAttSummary.hasAnyLowSubject) {
            tvStudentAttStatusTitle.setText("Low Attendance Detected (< 75%)");
            tvStudentAttStatusTitle.setTextColor(0xFFC62828);
            tvStudentAttStatusBody.setText("Overall Attendance: " + studentAttSummary.overallPct + "% (" +
                    studentAttSummary.attended + "/" + studentAttSummary.totalClasses + " sessions)\n" +
                    "Affected Subject(s) Below 75%: " + TextUtils.join(", ", studentAttSummary.lowSubjects));
        } else {
            tvStudentAttStatusTitle.setText("Attendance Status: " + studentAttSummary.overallPct + "%");
            tvStudentAttStatusTitle.setTextColor(0xFF1B5E20);
            tvStudentAttStatusBody.setText(studentAttSummary.totalClasses > 0
                    ? "All subjects currently meet 75%, or you can submit a medical claim for documented absences."
                    : "No attendance records recorded yet. You may still submit a documented medical absence claim.");
        }

        // Load subjects for checkboxes (attendance subjects + department/semester subjects)
        Set<String> subjects = new LinkedHashSet<>(studentAttSummary.allSubjects);
        FirebaseHelper.getSubjectsRef().whereEqualTo("collegeId", colId).get()
                .addOnSuccessListener(subSnap -> {
                    if (subSnap != null) {
                        String myDept = safeStr(currentUser.getDepartmentId(), "");
                        for (DocumentSnapshot d : subSnap.getDocuments()) {
                            String dDept = PlatformSyncHelper.safeString(d, "departmentId");
                            int dSem = PlatformSyncHelper.extractSemesterNumber(d.get("semester"));
                            boolean deptOk = myDept.isEmpty() || dDept == null || dDept.isEmpty() || myDept.equalsIgnoreCase(dDept);
                            boolean semOk = dSem <= 0 || dSem == sem;
                            if (deptOk && semOk) {
                                String nm = PlatformSyncHelper.safeString(d, "name", "subjectName");
                                if (nm != null && !nm.isEmpty()) subjects.add(nm);
                            }
                        }
                    }
                    renderSubjectCheckboxes(new ArrayList<>(subjects));
                })
                .addOnFailureListener(e -> renderSubjectCheckboxes(new ArrayList<>(subjects)));
    }

    private void renderSubjectCheckboxes(List<String> subjectNames) {
        llAffectedSubjects.removeAllViews();
        subjectCheckBoxes.clear();
        if (subjectNames.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("No subjects listed yet; your claim will still apply to your absence dates.");
            tv.setTextSize(12f);
            tv.setTextColor(0xFF64748B);
            llAffectedSubjects.addView(tv);
            return;
        }
        for (String sub : subjectNames) {
            CheckBox cb = new CheckBox(this);
            boolean isLow = studentAttSummary.lowSubjects.contains(sub);
            cb.setText(isLow ? sub + "  [LOW <75%]" : sub);
            cb.setTag(sub);
            cb.setChecked(isLow);
            cb.setTextSize(13f);
            llAffectedSubjects.addView(cb);
            subjectCheckBoxes.add(cb);
        }
    }

    private void renderSelectedFiles() {
        llSelectedAttachments.removeAllViews();
        for (int i = 0; i < pickedFiles.size(); i++) {
            final int idx = i;
            PickedAttachment pa = pickedFiles.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(8, 6, 8, 6);

            TextView tv = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tv.setLayoutParams(lp);
            tv.setText(pa.fileName + " (" + Math.max(1, pa.sizeBytes / 1024) + " KB)");
            tv.setTextSize(12f);

            Button btnRem = new Button(this);
            btnRem.setText("Remove");
            btnRem.setTextSize(11f);
            btnRem.setOnClickListener(v -> {
                pickedFiles.remove(idx);
                renderSelectedFiles();
            });

            row.addView(tv);
            row.addView(btnRem);
            llSelectedAttachments.addView(row);
        }
    }

    private void handleStudentPreviewAndSubmit() {
        if (resolvedClassTeacher == null || !resolvedClassTeacher.mapped || resolvedClassTeacher.classTeacherUid.isEmpty()) {
            UIUtils.showAlert(this, "Class Teacher Mapping Missing",
                    "Cannot submit claim until your section's Assigned Class Teacher is configured by your College Admin.");
            return;
        }

        String reason = etReason.getText().toString().trim();
        boolean hosp = cbHospitalized.isChecked();
        String hospName = etHospitalName.getText().toString().trim();
        String admDate = etAdmissionDate.getText().toString().trim();
        String disDate = etDischargeDate.getText().toString().trim();
        String startDate = etAbsenceStartDate.getText().toString().trim();
        String endDate = etAbsenceEndDate.getText().toString().trim();
        String retDate = etReturnDate.getText().toString().trim();
        String extra = etAdditionalExplanation.getText().toString().trim();

        List<String> names = new ArrayList<>();
        List<String> mimes = new ArrayList<>();
        List<Long> sizes = new ArrayList<>();
        for (PickedAttachment p : pickedFiles) {
            names.add(p.fileName);
            mimes.add(p.mimeType);
            sizes.add(p.sizeBytes);
        }

        String validationErr = PlatformSyncHelper.validateMedicalClaimFields(
                reason, hosp, hospName, admDate, disDate, startDate, endDate, retDate,
                pickedFiles.size(), 0, names, mimes, sizes
        );
        if (validationErr != null) {
            UIUtils.showAlert(this, "Validation Error", validationErr);
            return;
        }

        List<String> selectedSubs = new ArrayList<>();
        for (CheckBox cb : subjectCheckBoxes) {
            if (cb.isChecked() && cb.getTag() != null) selectedSubs.add(cb.getTag().toString());
        }

        StringBuilder preview = new StringBuilder();
        preview.append("Student: ").append(safeStr(currentUser.getName(), "Student"))
                .append(" (").append(safeStr(currentUser.getUsn(), "Pending")).append(")\n");
        preview.append("Assigned Class Teacher: ").append(resolvedClassTeacher.classTeacherName).append("\n\n");
        if (!selectedSubs.isEmpty()) {
            preview.append("Affected Subjects: ").append(TextUtils.join(", ", selectedSubs)).append("\n");
        }
        preview.append("Absence Period: ").append(startDate).append(" to ").append(endDate).append("\n");
        preview.append("Return Date: ").append(retDate).append("\n");
        preview.append("Hospitalized: ").append(hosp ? ("Yes — " + hospName + " (" + admDate + " to " + disDate + ")") : "No").append("\n");
        preview.append("Reason: ").append(reason).append("\n");
        if (!extra.isEmpty()) preview.append("Notes: ").append(extra).append("\n");
        preview.append("Attachments: ").append(TextUtils.join(", ", names));

        new AlertDialog.Builder(this)
                .setTitle("Preview Medical Claim Before Submission")
                .setMessage(preview.toString())
                .setNegativeButton("Edit", null)
                .setPositiveButton("Confirm & Submit", (d, w) ->
                        executeMedicalClaimSubmission(selectedSubs, reason, hosp, hospName, admDate, disDate, startDate, endDate, retDate, extra))
                .show();
    }

    private void executeMedicalClaimSubmission(
            List<String> affectedSubjects, String reason, boolean hosp, String hospName,
            String admDate, String disDate, String startDate, String endDate, String retDate, String extra
    ) {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        btnPreviewAndSubmit.setEnabled(false);

        long now = System.currentTimeMillis();
        String uid = getEffectiveUid();
        String colId = safeStr(currentUser.getCollegeId(), "");
        int sem = Math.max(1, PlatformSyncHelper.extractSemesterNumber(currentUser.getSemester()));
        String rawSec = PlatformSyncHelper.normalizeSection(currentUser.getSectionId());
        final String sec = rawSec.isEmpty() ? "A" : rawSec;
        String shortUid = uid.length() >= 6 ? uid.substring(0, 6) : uid;
        String claimId = "MED_" + now + "_" + shortUid;

        List<MedicalAttendanceClaim.Attachment> uploaded = new ArrayList<>();
        uploadAttachmentSequential(0, claimId, colId, uid, now, uploaded, new UploadBatchCallback() {
            @Override
            public void onSuccess() {
                MedicalAttendanceClaim claim = new MedicalAttendanceClaim();
                claim.setId(claimId);
                claim.setCollegeId(colId);
                claim.setCollegeName(safeStr(currentUser.getCollegeName(), colId));
                claim.setStudentUid(uid);
                claim.setStudentName(safeStr(currentUser.getName(), "Student"));
                claim.setStudentEmail(safeStr(currentUser.getEmail(), ""));
                claim.setUsn(safeStr(currentUser.getUsn(), ""));
                claim.setDepartmentId(safeStr(currentUser.getDepartmentId(), ""));
                claim.setDepartmentName(safeStr(currentUser.getDepartmentName(), ""));
                claim.setSemester(sem);
                claim.setSemesterLabel("Semester " + sem);
                claim.setSection(sec);
                claim.setClassTeacherUid(resolvedClassTeacher.classTeacherUid);
                claim.setClassTeacherFacultyId(resolvedClassTeacher.classTeacherFacultyId);
                claim.setClassTeacherName(resolvedClassTeacher.classTeacherName);
                claim.setClassTeacherEmail(resolvedClassTeacher.classTeacherEmail);
                claim.setOverallAttendancePct(studentAttSummary.overallPct);
                claim.setLowAttendanceThreshold(PlatformSyncHelper.MEDICAL_LOW_ATTENDANCE_THRESHOLD);
                claim.setAffectedSubjects(affectedSubjects);
                claim.setReason(reason);
                claim.setHospitalized(hosp);
                claim.setHospitalName(hosp ? hospName : "");
                claim.setAdmissionDate(hosp ? admDate : "");
                claim.setDischargeDate(hosp ? disDate : "");
                claim.setAbsenceStartDate(startDate);
                claim.setAbsenceEndDate(endDate);
                claim.setReturnDate(retDate);
                claim.setAdditionalExplanation(extra);
                claim.setAttachments(uploaded);
                claim.setStatus(MedicalAttendanceClaim.STATUS_SUBMITTED);
                claim.setCreatedAt(now);
                claim.setUpdatedAt(now);

                List<MedicalAttendanceClaim.HistoryEntry> hist = new ArrayList<>();
                hist.add(new MedicalAttendanceClaim.HistoryEntry(
                        "SUBMITTED", uid, safeStr(currentUser.getName(), "Student"), "STUDENT",
                        MedicalAttendanceClaim.STATUS_SUBMITTED,
                        "Medical attendance claim submitted for Class Teacher verification.", now
                ));
                claim.setHistory(hist);

                FirebaseHelper.getMedicalAttendanceClaimsRef().document(claimId).set(claim)
                        .addOnSuccessListener(unused -> {
                            PlatformSyncHelper.sendMedicalClaimTargetedNotification(
                                    colId,
                                    resolvedClassTeacher.classTeacherUid,
                                    "TEACHER",
                                    "New Medical Attendance Claim (" + safeStr(currentUser.getName(), "Student") + ")",
                                    safeStr(currentUser.getName(), "Student") + " (Sem " + sem + " Sec " + sec
                                            + ") submitted a medical attendance claim for " + startDate + " to " + endDate + ".",
                                    "IMPORTANT",
                                    claimId,
                                    "/teacher/medical-claims?claimId=" + claimId,
                                    "STUDENT",
                                    safeStr(currentUser.getName(), "Student")
                            );
                            if (progressBar != null) progressBar.setVisibility(View.GONE);
                            btnPreviewAndSubmit.setEnabled(true);
                            etReason.setText("");
                            etHospitalName.setText("");
                            etAdmissionDate.setText("");
                            etDischargeDate.setText("");
                            etAbsenceStartDate.setText("");
                            etAbsenceEndDate.setText("");
                            etReturnDate.setText("");
                            etAdditionalExplanation.setText("");
                            cbHospitalized.setChecked(false);
                            pickedFiles.clear();
                            renderSelectedFiles();
                            new AlertDialog.Builder(MedicalAttendanceClaimActivity.this)
                                    .setTitle("Medical Claim Submitted")
                                    .setMessage("Claim ID: " + claimId
                                            + "\nStatus: SUBMITTED\nRouted exclusively to Class Teacher: "
                                            + resolvedClassTeacher.classTeacherName)
                                    .setPositiveButton("OK", null)
                                    .show();
                            loadStudentContextAndClaims();
                        })
                        .addOnFailureListener(e -> {
                            if (progressBar != null) progressBar.setVisibility(View.GONE);
                            btnPreviewAndSubmit.setEnabled(true);
                            UIUtils.showAlert(MedicalAttendanceClaimActivity.this, "Submission Failed", e.getMessage());
                        });
            }

            @Override
            public void onError(String message) {
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                btnPreviewAndSubmit.setEnabled(true);
                UIUtils.showAlert(MedicalAttendanceClaimActivity.this, "Attachment Upload Failed", message);
            }
        });
    }

    private interface UploadBatchCallback {
        void onSuccess();
        void onError(String message);
    }

    private void uploadAttachmentSequential(
            int index, String claimId, String collegeId, String studentUid, long now,
            List<MedicalAttendanceClaim.Attachment> out, UploadBatchCallback cb
    ) {
        if (index >= pickedFiles.size()) {
            cb.onSuccess();
            return;
        }
        PickedAttachment pa = pickedFiles.get(index);
        String safeName = (pa.fileName != null ? pa.fileName : "report.pdf").replaceAll("[^a-zA-Z0-9._-]", "_");
        String storagePath = "medical_claims/" + collegeId + "/" + studentUid + "/" + claimId + "/" + now + "_" + safeName;
        StorageReference ref = FirebaseHelper.getStorageRef().child(storagePath);

        try {
            byte[] bytes = readBytesFromUri(pa.uri);
            if (bytes == null || bytes.length == 0) {
                cb.onError("Could not read file: " + pa.fileName);
                return;
            }
            if (bytes.length > PlatformSyncHelper.MAX_MEDICAL_ATTACHMENT_BYTES) {
                cb.onError("File exceeds 5 MB limit: " + pa.fileName);
                return;
            }
            StorageMetadata metadata = new StorageMetadata.Builder()
                    .setContentType(pa.mimeType)
                    .build();
            ref.putBytes(bytes, metadata)
                    .addOnSuccessListener(taskSnap -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri -> {
                                out.add(new MedicalAttendanceClaim.Attachment(pa.fileName, pa.mimeType, bytes.length, storagePath, uri.toString()));
                                uploadAttachmentSequential(index + 1, claimId, collegeId, studentUid, now, out, cb);
                            })
                            .addOnFailureListener(e -> {
                                out.add(new MedicalAttendanceClaim.Attachment(pa.fileName, pa.mimeType, bytes.length, storagePath, ""));
                                uploadAttachmentSequential(index + 1, claimId, collegeId, studentUid, now, out, cb);
                            }))
                    .addOnFailureListener(e -> {
                        String msg = e.getMessage() != null ? e.getMessage() : "Upload failed";
                        if (msg.contains("404") || msg.toLowerCase(Locale.ROOT).contains("not exist") || msg.toLowerCase(Locale.ROOT).contains("bucket")) {
                            cb.onError("Firebase Storage is not initialized on campusschedulerai-pro yet. Please enable Storage in Firebase Console.");
                        } else {
                            cb.onError(msg);
                        }
                    });
        } catch (Exception e) {
            cb.onError("Failed to read file " + pa.fileName + ": " + e.getMessage());
        }
    }

    private byte[] readBytesFromUri(Uri uri) throws Exception {
        try (InputStream is = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (is == null) return null;
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) {
                bos.write(buf, 0, len);
            }
            return bos.toByteArray();
        }
    }

    private void loadTeacherClaims() {
        String uid = getEffectiveUid();
        String colId = safeStr(currentUser.getCollegeId(), "");
        FirebaseHelper.getMedicalAttendanceClaimsRef()
                .whereEqualTo("collegeId", colId)
                .whereEqualTo("classTeacherUid", uid)
                .get()
                .addOnSuccessListener(snap -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    allClaims.clear();
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            MedicalAttendanceClaim c = d.toObject(MedicalAttendanceClaim.class);
                            if (c != null) {
                                if (c.getId() == null) c.setId(d.getId());
                                allClaims.add(c);
                            }
                        }
                    }
                    Collections.sort(allClaims, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    renderClaims();
                })
                .addOnFailureListener(e -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to load assigned medical claims: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void loadAdminClaims() {
        String colId = safeStr(currentUser.getCollegeId(), "");
        Query q = "OFFICIAL_OWNER".equals(PlatformSyncHelper.normalizeRole(currentUser.getRole()))
                ? FirebaseHelper.getMedicalAttendanceClaimsRef()
                : FirebaseHelper.getMedicalAttendanceClaimsRef().whereEqualTo("collegeId", colId);
        q.get()
                .addOnSuccessListener(snap -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    allClaims.clear();
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            MedicalAttendanceClaim c = d.toObject(MedicalAttendanceClaim.class);
                            if (c != null) {
                                if (c.getId() == null) c.setId(d.getId());
                                allClaims.add(c);
                            }
                        }
                    }
                    Collections.sort(allClaims, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    populateAdminFilterSpinners();
                    renderClaims();
                })
                .addOnFailureListener(e -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to load college claims: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void populateAdminFilterSpinners() {
        Set<String> depts = new LinkedHashSet<>();
        depts.add("ALL Departments");
        Set<String> sems = new LinkedHashSet<>();
        sems.add("ALL Semesters");
        Set<String> secs = new LinkedHashSet<>();
        secs.add("ALL Sections");

        for (MedicalAttendanceClaim c : allClaims) {
            if (c.getDepartmentId() != null && !c.getDepartmentId().isEmpty()) {
                depts.add(c.getDepartmentName() != null && !c.getDepartmentName().isEmpty() ? c.getDepartmentName() : c.getDepartmentId());
            }
            if (c.getSemester() > 0) sems.add("Semester " + c.getSemester());
            if (c.getSection() != null && !c.getSection().isEmpty()) secs.add("Section " + c.getSection());
        }

        List<String> dList = new ArrayList<>(depts);
        ArrayAdapter<String> dAdp = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, dList);
        dAdp.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilterDept.setAdapter(dAdp);
        spFilterDept.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                selectedAdminDept = pos == 0 ? "ALL" : dList.get(pos);
                renderClaims();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        List<String> semList = new ArrayList<>(sems);
        ArrayAdapter<String> semAdp = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, semList);
        semAdp.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilterSem.setAdapter(semAdp);
        spFilterSem.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                selectedAdminSem = pos == 0 ? "ALL" : semList.get(pos);
                renderClaims();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        List<String> secList = new ArrayList<>(secs);
        ArrayAdapter<String> secAdp = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, secList);
        secAdp.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilterSection.setAdapter(secAdp);
        spFilterSection.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                selectedAdminSec = pos == 0 ? "ALL" : secList.get(pos);
                renderClaims();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
    }

    private void renderClaims() {
        llClaimsContainer.removeAllViews();
        List<MedicalAttendanceClaim> filtered = new ArrayList<>();
        String q = (etSearchStudent != null && etSearchStudent.getText() != null)
                ? etSearchStudent.getText().toString().trim().toLowerCase(Locale.ROOT) : "";

        for (MedicalAttendanceClaim c : allClaims) {
            if (MODE_ADMIN.equals(mode)) {
                if (!"ALL".equals(selectedAdminStatus) && !selectedAdminStatus.equalsIgnoreCase(safeStr(c.getStatus(), ""))) continue;
                if (!"ALL".equals(selectedAdminSem) && !selectedAdminSem.equals("Semester " + c.getSemester())) continue;
                if (!"ALL".equals(selectedAdminSec) && !selectedAdminSec.equals("Section " + safeStr(c.getSection(), ""))) continue;
                if (!"ALL".equals(selectedAdminDept)) {
                    String dn = safeStr(c.getDepartmentName(), c.getDepartmentId());
                    if (!selectedAdminDept.equalsIgnoreCase(dn)) continue;
                }
                if (!q.isEmpty()) {
                    String sn = safeStr(c.getStudentName(), "").toLowerCase(Locale.ROOT);
                    String usn = safeStr(c.getUsn(), "").toLowerCase(Locale.ROOT);
                    if (!sn.contains(q) && !usn.contains(q)) continue;
                }
            }
            filtered.add(c);
        }

        if (filtered.isEmpty()) {
            tvEmptyClaims.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyClaims.setVisibility(View.GONE);

        for (MedicalAttendanceClaim c : filtered) {
            llClaimsContainer.addView(buildClaimCard(c));
        }
    }

    private View buildClaimCard(MedicalAttendanceClaim c) {
        CardView card = new CardView(this);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, 0, 0, 22);
        card.setLayoutParams(cardLp);
        card.setRadius(24f);
        card.setCardElevation(focusClaimId != null && focusClaimId.equals(c.getId()) ? 10f : 3f);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(36, 32, 36, 32);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(safeStr(c.getStudentName(), "Student") + " (" + safeStr(c.getUsn(), "USN") + ") • [" + safeStr(c.getStatus(), "SUBMITTED") + "]");
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(0xFF0F172A);
        inner.addView(tvTitle);

        TextView tvMeta = new TextView(this);
        StringBuilder sb = new StringBuilder();
        sb.append("Claim ID: ").append(c.getId()).append("\n");
        sb.append("Assigned Class Teacher: ").append(safeStr(c.getClassTeacherName(), "Unassigned")).append("\n");
        sb.append("Semester ").append(c.getSemester()).append(" Section ").append(safeStr(c.getSection(), "A"))
                .append("  •  Attendance: ").append(c.getOverallAttendancePct()).append("%\n");
        if (c.getAffectedSubjects() != null && !c.getAffectedSubjects().isEmpty()) {
            sb.append("Affected Subjects: ").append(TextUtils.join(", ", c.getAffectedSubjects())).append("\n");
        }
        sb.append("Absence: ").append(safeStr(c.getAbsenceStartDate(), "")).append(" to ").append(safeStr(c.getAbsenceEndDate(), ""))
                .append("  •  Return: ").append(safeStr(c.getReturnDate(), "")).append("\n");
        if (c.isHospitalized()) {
            sb.append("Hospital: ").append(safeStr(c.getHospitalName(), ""))
                    .append(" (Admitted ").append(safeStr(c.getAdmissionDate(), ""))
                    .append(", Discharged ").append(safeStr(c.getDischargeDate(), "")).append(")\n");
        }
        sb.append("Reason: ").append(safeStr(c.getReason(), ""));
        if (c.getTeacherRemarks() != null && !c.getTeacherRemarks().isEmpty()) {
            sb.append("\nClass Teacher Remarks: ").append(c.getTeacherRemarks());
        }
        if (c.getRejectionReason() != null && !c.getRejectionReason().isEmpty()) {
            sb.append("\nRejection Reason: ").append(c.getRejectionReason());
        }
        if (c.getReviewedAt() > 0) {
            sb.append("\nReviewed By: ").append(safeStr(c.getReviewedByName(), "Class Teacher"))
                    .append(" • ").append(PlatformSyncHelper.formatTimestamp(c.getReviewedAt()));
        }
        tvMeta.setText(sb.toString());
        tvMeta.setTextSize(12.5f);
        tvMeta.setTextColor(0xFF334155);
        tvMeta.setPadding(0, 10, 0, 12);
        inner.addView(tvMeta);

        // Private Attachments Row
        if (c.getAttachments() != null && !c.getAttachments().isEmpty()) {
            for (MedicalAttendanceClaim.Attachment att : c.getAttachments()) {
                Button btnAtt = new Button(this);
                btnAtt.setText("View Report: " + safeStr(att.getFileName(), "attachment"));
                btnAtt.setTextSize(11.5f);
                btnAtt.setBackgroundColor(0xFFE0F2FE);
                btnAtt.setTextColor(0xFF0369A1);
                btnAtt.setOnClickListener(v -> openPrivateAttachment(att));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 4, 0, 6);
                btnAtt.setLayoutParams(lp);
                inner.addView(btnAtt);
            }
        }

        // Student Clarification Reply Button
        if (MODE_STUDENT.equals(mode) && MedicalAttendanceClaim.STATUS_CLARIFICATION_REQUESTED.equalsIgnoreCase(c.getStatus())) {
            Button btnReply = new Button(this);
            btnReply.setText("Respond to Class Teacher Clarification");
            btnReply.setBackgroundColor(0xFFD97706);
            btnReply.setTextColor(0xFFFFFFFF);
            btnReply.setOnClickListener(v -> openClarificationReplyDialog(c));
            inner.addView(btnReply);
        }

        // Assigned Class Teacher Review Actions ONLY
        if (MODE_TEACHER.equals(mode)
                && getEffectiveUid().equals(c.getClassTeacherUid())
                && (MedicalAttendanceClaim.STATUS_SUBMITTED.equalsIgnoreCase(c.getStatus())
                || MedicalAttendanceClaim.STATUS_CLARIFICATION_REQUESTED.equalsIgnoreCase(c.getStatus()))) {
            LinearLayout actionRow = new LinearLayout(this);
            actionRow.setOrientation(LinearLayout.HORIZONTAL);
            actionRow.setPadding(0, 10, 0, 0);

            Button btnApprove = new Button(this);
            btnApprove.setText("Approve");
            btnApprove.setTextSize(11f);
            btnApprove.setBackgroundColor(0xFF15803D);
            btnApprove.setTextColor(0xFFFFFFFF);
            btnApprove.setOnClickListener(v -> openTeacherDecisionDialog(c, MedicalAttendanceClaim.STATUS_APPROVED));

            Button btnClarify = new Button(this);
            btnClarify.setText("Clarify");
            btnClarify.setTextSize(11f);
            btnClarify.setBackgroundColor(0xFFD97706);
            btnClarify.setTextColor(0xFFFFFFFF);
            btnClarify.setOnClickListener(v -> openTeacherDecisionDialog(c, MedicalAttendanceClaim.STATUS_CLARIFICATION_REQUESTED));

            Button btnReject = new Button(this);
            btnReject.setText("Reject");
            btnReject.setTextSize(11f);
            btnReject.setBackgroundColor(0xFFDC2626);
            btnReject.setTextColor(0xFFFFFFFF);
            btnReject.setOnClickListener(v -> openTeacherDecisionDialog(c, MedicalAttendanceClaim.STATUS_REJECTED));

            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            bLp.setMargins(4, 0, 4, 0);
            btnApprove.setLayoutParams(bLp);
            btnClarify.setLayoutParams(bLp);
            btnReject.setLayoutParams(bLp);

            actionRow.addView(btnApprove);
            actionRow.addView(btnClarify);
            actionRow.addView(btnReject);
            inner.addView(actionRow);
        }

        // Review History Button
        if (c.getHistory() != null && !c.getHistory().isEmpty()) {
            Button btnHist = new Button(this);
            btnHist.setText("View Audit Trail (" + c.getHistory().size() + ")");
            btnHist.setTextSize(11f);
            btnHist.setOnClickListener(v -> showHistoryDialog(c));
            inner.addView(btnHist);
        }

        card.addView(inner);
        return card;
    }

    private void showHistoryDialog(MedicalAttendanceClaim c) {
        StringBuilder sb = new StringBuilder();
        for (MedicalAttendanceClaim.HistoryEntry h : c.getHistory()) {
            sb.append("• ").append(safeStr(h.getStatus(), h.getAction()))
                    .append(" — ").append(safeStr(h.getActorName(), h.getActorRole()))
                    .append(" (").append(PlatformSyncHelper.formatTimestamp(h.getTimestamp())).append(")\n")
                    .append("  ").append(safeStr(h.getRemarks(), "")).append("\n\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("Verification History • " + c.getId())
                .setMessage(sb.toString().trim())
                .setPositiveButton("Close", null)
                .show();
    }

    private void openTeacherDecisionDialog(MedicalAttendanceClaim claim, String decision) {
        EditText input = new EditText(this);
        boolean isReject = MedicalAttendanceClaim.STATUS_REJECTED.equals(decision);
        boolean isClarify = MedicalAttendanceClaim.STATUS_CLARIFICATION_REQUESTED.equals(decision);
        input.setHint(isReject ? "Rejection reason (required)" : (isClarify ? "Clarification message (required)" : "Optional verification remarks"));

        new AlertDialog.Builder(this)
                .setTitle(decision.replace("_", " ") + " Claim")
                .setMessage("Note: Approving a medical claim records medical verification ONLY and does not overwrite marked attendance sessions.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm", (d, w) -> {
                    String text = input.getText().toString().trim();
                    if ((isReject || isClarify) && text.isEmpty()) {
                        Toast.makeText(this, "Please enter a clear explanation before confirming.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    long now = System.currentTimeMillis();
                    List<MedicalAttendanceClaim.HistoryEntry> hist = claim.getHistory() != null
                            ? new ArrayList<>(claim.getHistory()) : new ArrayList<>();
                    hist.add(new MedicalAttendanceClaim.HistoryEntry(
                            decision,
                            getEffectiveUid(),
                            safeStr(currentUser.getName(), "Class Teacher"),
                            "CLASS_TEACHER",
                            decision,
                            text.isEmpty() ? "Verified by Assigned Class Teacher" : text,
                            now
                    ));

                    java.util.Map<String, Object> updates = new java.util.HashMap<>();
                    updates.put("status", decision);
                    updates.put("reviewedByUid", getEffectiveUid());
                    updates.put("reviewedByName", safeStr(currentUser.getName(), "Class Teacher"));
                    updates.put("reviewedAt", now);
                    updates.put("updatedAt", now);
                    updates.put("history", hist);
                    if (isReject) {
                        updates.put("rejectionReason", text);
                        updates.put("teacherRemarks", text);
                    } else {
                        updates.put("teacherRemarks", text.isEmpty() ? "Approved by Assigned Class Teacher." : text);
                    }

                    FirebaseHelper.getMedicalAttendanceClaimsRef().document(claim.getId()).update(updates)
                            .addOnSuccessListener(unused -> {
                                String label = MedicalAttendanceClaim.STATUS_APPROVED.equals(decision) ? "Approved"
                                        : (isReject ? "Rejected" : "Clarification Requested");
                                PlatformSyncHelper.sendMedicalClaimTargetedNotification(
                                        claim.getCollegeId(),
                                        claim.getStudentUid(),
                                        "STUDENT",
                                        "Medical Attendance Claim " + label,
                                        "Class Teacher " + safeStr(currentUser.getName(), "") + " marked Claim "
                                                + claim.getId() + " as " + label + (text.isEmpty() ? "." : ": " + text),
                                        isReject || isClarify ? "IMPORTANT" : "GENERAL",
                                        claim.getId(),
                                        "/student/medical-claims?claimId=" + claim.getId(),
                                        "TEACHER",
                                        safeStr(currentUser.getName(), "Class Teacher")
                                );
                                Toast.makeText(this, "Decision saved & student notified.", Toast.LENGTH_SHORT).show();
                                loadTeacherClaims();
                            })
                            .addOnFailureListener(e -> UIUtils.showAlert(this, "Update Failed", e.getMessage()));
                })
                .show();
    }

    private void openClarificationReplyDialog(MedicalAttendanceClaim claim) {
        EditText input = new EditText(this);
        input.setHint("Enter clarification response for your Class Teacher");
        new AlertDialog.Builder(this)
                .setTitle("Clarification Reply • " + claim.getId())
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add Document", (d, w) -> {
                    pendingClarificationClaim = claim;
                    filePickerLauncher.launch(new String[]{"image/jpeg", "image/png", "application/pdf"});
                })
                .setNeutralButton("Send Reply Only", (d, w) -> submitClarificationUpdate(claim, input.getText().toString().trim(), Collections.emptyList()))
                .show();
    }

    private void handleClarificationAttachmentSelection(MedicalAttendanceClaim claim, List<Uri> uris) {
        pendingClarificationClaim = null;
        List<PickedAttachment> extras = new ArrayList<>();
        for (Uri u : uris) {
            PickedAttachment pa = inspectPickedUri(u);
            if (pa != null) extras.add(pa);
        }
        if (extras.isEmpty()) return;
        pickedFiles.clear();
        pickedFiles.addAll(extras);
        EditText input = new EditText(this);
        input.setHint("Clarification response message (required)");
        new AlertDialog.Builder(this)
                .setTitle("Submit Clarification + " + extras.size() + " File(s)")
                .setView(input)
                .setNegativeButton("Cancel", (d, w) -> pickedFiles.clear())
                .setPositiveButton("Send", (d, w) -> {
                    String msg = input.getText().toString().trim();
                    if (msg.isEmpty()) {
                        Toast.makeText(this, "Clarification response text is required.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<MedicalAttendanceClaim.Attachment> newUploaded = new ArrayList<>();
                    uploadAttachmentSequential(0, claim.getId(), claim.getCollegeId(), claim.getStudentUid(),
                            System.currentTimeMillis(), newUploaded, new UploadBatchCallback() {
                                @Override
                                public void onSuccess() {
                                    pickedFiles.clear();
                                    submitClarificationUpdate(claim, msg, newUploaded);
                                }
                                @Override
                                public void onError(String message) {
                                    pickedFiles.clear();
                                    UIUtils.showAlert(MedicalAttendanceClaimActivity.this, "Upload Failed", message);
                                }
                            });
                })
                .show();
    }

    private void submitClarificationUpdate(MedicalAttendanceClaim claim, String replyText, List<MedicalAttendanceClaim.Attachment> extraFiles) {
        if (replyText == null || replyText.trim().isEmpty()) {
            Toast.makeText(this, "Please enter a clarification message.", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        List<MedicalAttendanceClaim.Attachment> combined = claim.getAttachments() != null
                ? new ArrayList<>(claim.getAttachments()) : new ArrayList<>();
        if (extraFiles != null) combined.addAll(extraFiles);
        List<MedicalAttendanceClaim.HistoryEntry> hist = claim.getHistory() != null
                ? new ArrayList<>(claim.getHistory()) : new ArrayList<>();
        hist.add(new MedicalAttendanceClaim.HistoryEntry(
                "CLARIFICATION_REPLIED",
                getEffectiveUid(),
                safeStr(currentUser.getName(), "Student"),
                "STUDENT",
                MedicalAttendanceClaim.STATUS_SUBMITTED,
                replyText.trim(),
                now
        ));

        String updatedExplanation = (claim.getAdditionalExplanation() != null && !claim.getAdditionalExplanation().isEmpty()
                ? claim.getAdditionalExplanation() + "\n[Clarification]: " : "") + replyText.trim();
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("attachments", combined);
        updates.put("history", hist);
        updates.put("status", MedicalAttendanceClaim.STATUS_SUBMITTED);
        updates.put("additionalExplanation", updatedExplanation);
        updates.put("updatedAt", now);

        FirebaseHelper.getMedicalAttendanceClaimsRef().document(claim.getId()).update(updates)
                .addOnSuccessListener(unused -> {
                    PlatformSyncHelper.sendMedicalClaimTargetedNotification(
                            claim.getCollegeId(),
                            claim.getClassTeacherUid(),
                            "TEACHER",
                            "Student Responded to Clarification (" + safeStr(claim.getStudentName(), "Student") + ")",
                            safeStr(claim.getStudentName(), "Student") + " responded to your clarification request on Claim " + claim.getId() + ".",
                            "IMPORTANT",
                            claim.getId(),
                            "/teacher/medical-claims?claimId=" + claim.getId(),
                            "STUDENT",
                            safeStr(currentUser.getName(), "Student")
                    );
                    Toast.makeText(this, "Clarification submitted to Class Teacher.", Toast.LENGTH_SHORT).show();
                    loadStudentContextAndClaims();
                })
                .addOnFailureListener(e -> UIUtils.showAlert(this, "Failed", e.getMessage()));
    }

    private void openPrivateAttachment(MedicalAttendanceClaim.Attachment att) {
        if (att == null) return;
        String path = att.getStoragePath();
        if (path == null || path.trim().isEmpty()) {
            if (att.getDownloadUrl() != null && !att.getDownloadUrl().isEmpty()) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(att.getDownloadUrl())));
            } else {
                Toast.makeText(this, "Attachment storage path missing.", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        Toast.makeText(this, "Loading private attachment...", Toast.LENGTH_SHORT).show();
        FirebaseHelper.getStorageRef().child(path)
                .getBytes(PlatformSyncHelper.MAX_MEDICAL_ATTACHMENT_BYTES + 1024L)
                .addOnSuccessListener(bytes -> displayDownloadedAttachment(att, bytes))
                .addOnFailureListener(e -> UIUtils.showAlert(this, "Access Denied or Missing",
                        "Unable to open private attachment: " + e.getMessage()));
    }

    private void displayDownloadedAttachment(MedicalAttendanceClaim.Attachment att, byte[] bytes) {
        String mime = safeStr(att.getMimeType(), "application/pdf").toLowerCase(Locale.ROOT);
        if (mime.startsWith("image/")) {
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setAdjustViewBounds(true);
                iv.setPadding(16, 16, 16, 16);
                new AlertDialog.Builder(this)
                        .setTitle(safeStr(att.getFileName(), "Medical Report"))
                        .setView(iv)
                        .setPositiveButton("Close", null)
                        .show();
                return;
            }
        }
        try {
            File f = new File(getCacheDir(), "med_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(bytes);
            }
            Uri uri = FileProvider.getUriForFile(this, "com.campusscheduler.ai.fileprovider", f);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open Medical PDF"));
        } catch (Exception e) {
            UIUtils.showAlert(this, "Open PDF Failed", "No PDF viewer installed or file error: " + e.getMessage());
        }
    }

    private String getEffectiveUid() {
        if (currentUser != null && currentUser.getUid() != null && !currentUser.getUid().trim().isEmpty()) {
            return currentUser.getUid().trim();
        }
        if (FirebaseHelper.getAuth().getCurrentUser() != null) {
            return FirebaseHelper.getAuth().getCurrentUser().getUid();
        }
        return "";
    }

    private static String safeStr(String s, String fallback) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : fallback;
    }
}
