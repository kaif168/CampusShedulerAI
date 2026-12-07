package com.campusscheduler.ai.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.College;
import com.campusscheduler.ai.models.Department;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.UIUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class RegisterActivity extends AppCompatActivity {

    private EditText etName, etEmail, etPassword, etConfirmPassword, etPhone;
    private EditText etTeacherSubject, etTeacherDesignation, etTeacherEmployeeId, etTeacherQualification;
    private EditText etStudentUsn;
    private Spinner spinnerRole, spinnerCollege, spinnerDepartment, spinnerRegSemester, spinnerRegSection, spinnerRegBatch;
    private LinearLayout panelCollegeAdminIntro, panelUserRegistrationForm, panelTeacherFields, panelStudentFields;
    private Button btnRegister, btnProceedCollegeAdminReg;
    private TextView tvLoginLink;

    private final List<College> collegeList = new ArrayList<>();
    private final List<Department> departmentList = new ArrayList<>();
    private final List<String> sectionLabels = new ArrayList<>();
    private ArrayAdapter<String> sectionAdapter;

    private final String[] roleOptions = {"Student", "Teacher", "College Admin"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        etName = findViewById(R.id.etName);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        etPhone = findViewById(R.id.etPhone);

        etTeacherSubject = findViewById(R.id.etTeacherSubject);
        etTeacherDesignation = findViewById(R.id.etTeacherDesignation);
        etTeacherEmployeeId = findViewById(R.id.etTeacherEmployeeId);
        etTeacherQualification = findViewById(R.id.etTeacherQualification);
        etStudentUsn = findViewById(R.id.etStudentUsn);

        spinnerRole = findViewById(R.id.spinnerRole);
        spinnerCollege = findViewById(R.id.spinnerCollege);
        spinnerDepartment = findViewById(R.id.spinnerDepartment);
        spinnerRegSemester = findViewById(R.id.spinnerRegSemester);
        spinnerRegSection = findViewById(R.id.spinnerRegSection);
        spinnerRegBatch = findViewById(R.id.spinnerRegBatch);

        panelCollegeAdminIntro = findViewById(R.id.panelCollegeAdminIntro);
        panelUserRegistrationForm = findViewById(R.id.panelUserRegistrationForm);
        panelTeacherFields = findViewById(R.id.panelTeacherFields);
        panelStudentFields = findViewById(R.id.panelStudentFields);

        btnRegister = findViewById(R.id.btnRegister);
        btnProceedCollegeAdminReg = findViewById(R.id.btnProceedCollegeAdminReg);
        tvLoginLink = findViewById(R.id.tvLoginLink);

        ArrayAdapter<String> roleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, roleOptions);
        roleAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRole.setAdapter(roleAdapter);
        spinnerRole.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                updateRolePanels(pos);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        String[] sems = {"Semester 1", "Semester 2", "Semester 3", "Semester 4", "Semester 5", "Semester 6", "Semester 7", "Semester 8"};
        ArrayAdapter<String> semAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, sems);
        semAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRegSemester.setAdapter(semAdapter);

        sectionLabels.addAll(Arrays.asList("A", "B", "C"));
        sectionAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, sectionLabels);
        sectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRegSection.setAdapter(sectionAdapter);

        String[] batches = {"B1", "B2", "ALL"};
        ArrayAdapter<String> batchAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, batches);
        batchAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRegBatch.setAdapter(batchAdapter);

        spinnerCollege.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < collegeList.size()) {
                    loadDepartmentsAndSections(collegeList.get(position).getId());
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnProceedCollegeAdminReg.setOnClickListener(v ->
                startActivity(new Intent(RegisterActivity.this, CollegeRegistrationActivity.class))
        );
        btnRegister.setOnClickListener(v -> performRegistration());
        tvLoginLink.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        updateRolePanels(0);
        loadRegisteredColleges();
    }

    private void updateRolePanels(int rolePos) {
        if (rolePos == 2) { // College Admin
            panelCollegeAdminIntro.setVisibility(View.VISIBLE);
            panelUserRegistrationForm.setVisibility(View.GONE);
        } else if (rolePos == 1) { // Teacher
            panelCollegeAdminIntro.setVisibility(View.GONE);
            panelUserRegistrationForm.setVisibility(View.VISIBLE);
            panelTeacherFields.setVisibility(View.VISIBLE);
            panelStudentFields.setVisibility(View.GONE);
        } else { // Student
            panelCollegeAdminIntro.setVisibility(View.GONE);
            panelUserRegistrationForm.setVisibility(View.VISIBLE);
            panelTeacherFields.setVisibility(View.GONE);
            panelStudentFields.setVisibility(View.VISIBLE);
        }
    }

    private void loadRegisteredColleges() {
        FirebaseHelper.getCollegesRef().get().addOnSuccessListener(queryDocumentSnapshots -> {
            collegeList.clear();
            List<String> names = new ArrayList<>();

            if (queryDocumentSnapshots != null && !queryDocumentSnapshots.isEmpty()) {
                for (DocumentSnapshot doc : queryDocumentSnapshots) {
                    College c = doc.toObject(College.class);
                    if (c != null && c.getName() != null && c.isActive()) {
                        collegeList.add(c);
                        names.add(c.getName() + " (" + (c.getCode() != null ? c.getCode() : "COLLEGE") + ")");
                    }
                }
                if (collegeList.isEmpty()) {
                    for (DocumentSnapshot doc : queryDocumentSnapshots) {
                        College c = doc.toObject(College.class);
                        if (c != null && c.getName() != null) {
                            collegeList.add(c);
                            names.add(c.getName() + " (" + (c.getCode() != null ? c.getCode() : "COLLEGE") + ")");
                        }
                    }
                }
            }

            if (names.isEmpty()) {
                names.add("No Registered College Available");
            }

            ArrayAdapter<String> collegeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
            collegeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinnerCollege.setAdapter(collegeAdapter);

            if (!collegeList.isEmpty()) {
                loadDepartmentsAndSections(collegeList.get(0).getId());
            }
        }).addOnFailureListener(err -> {
            List<String> names = new ArrayList<>();
            names.add("Unable to load colleges");
            ArrayAdapter<String> collegeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
            spinnerCollege.setAdapter(collegeAdapter);
        });
    }

    private void loadDepartmentsAndSections(String collegeId) {
        if (collegeId == null || collegeId.trim().isEmpty()) return;
        FirebaseHelper.getDepartmentsRef().whereEqualTo("collegeId", collegeId).get()
                .addOnSuccessListener(snap -> {
                    departmentList.clear();
                    List<String> deptNames = new ArrayList<>();
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            Department dept = d.toObject(Department.class);
                            if (dept != null) {
                                if (dept.getId() == null) dept.setId(d.getId());
                                String label = dept.getName() != null ? dept.getName() : d.getString("departmentName");
                                if (label == null || label.trim().isEmpty()) label = d.getId();
                                dept.setName(label);
                                departmentList.add(dept);
                                deptNames.add(label + (dept.getCode() != null ? " (" + dept.getCode() + ")" : ""));
                            }
                        }
                    }
                    if (deptNames.isEmpty()) {
                        deptNames.add("Computer Science & Engineering (CSE)");
                    }
                    ArrayAdapter<String> da = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, deptNames);
                    da.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spinnerDepartment.setAdapter(da);
                });

        FirebaseHelper.getSectionsRef().whereEqualTo("collegeId", collegeId).get()
                .addOnSuccessListener(snap -> {
                    Set<String> set = new LinkedHashSet<>();
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            String sec = d.getString("sectionName");
                            if (sec != null && !sec.trim().isEmpty()) {
                                set.add(sec.trim().toUpperCase(Locale.ROOT));
                            }
                        }
                    }
                    set.add("A");
                    set.add("B");
                    set.add("C");
                    sectionLabels.clear();
                    sectionLabels.addAll(set);
                    sectionAdapter.notifyDataSetChanged();
                });
    }

    private void performRegistration() {
        int rolePos = spinnerRole.getSelectedItemPosition();
        if (rolePos == 2) {
            startActivity(new Intent(this, CollegeRegistrationActivity.class));
            return;
        }
        String role = rolePos == 1 ? User.ROLE_TEACHER : User.ROLE_STUDENT;

        String name = etName.getText() != null ? etName.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";
        String confirmPass = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString().trim() : "";

        if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty()) {
            UIUtils.showToast(this, "Please fill in all required fields");
            return;
        }
        if (password.length() < 6) {
            UIUtils.showToast(this, "Password must be at least 6 characters long");
            return;
        }
        if (!password.equals(confirmPass)) {
            UIUtils.showToast(this, "Password and Confirm Password do not match");
            return;
        }
        if (collegeList.isEmpty()) {
            UIUtils.showToast(this, "No approved college selected");
            return;
        }

        String subject = etTeacherSubject.getText() != null ? etTeacherSubject.getText().toString().trim() : "";
        String desig = etTeacherDesignation.getText() != null ? etTeacherDesignation.getText().toString().trim() : "";
        String empId = etTeacherEmployeeId.getText() != null ? etTeacherEmployeeId.getText().toString().trim() : "";
        String qual = etTeacherQualification.getText() != null ? etTeacherQualification.getText().toString().trim() : "";
        String usn = etStudentUsn.getText() != null ? etStudentUsn.getText().toString().trim().toUpperCase(Locale.ROOT) : "";

        if (User.ROLE_TEACHER.equals(role) && subject.isEmpty()) {
            UIUtils.showToast(this, "Please enter your primary subject or specialization");
            return;
        }
        if (User.ROLE_STUDENT.equals(role) && usn.isEmpty()) {
            UIUtils.showToast(this, "Please enter your USN / Student ID");
            return;
        }

        int colIdx = spinnerCollege.getSelectedItemPosition();
        College selectedCollege = (colIdx >= 0 && colIdx < collegeList.size()) ? collegeList.get(colIdx) : collegeList.get(0);
        String collegeId = selectedCollege.getId();
        String collegeName = selectedCollege.getName();

        int deptIdx = spinnerDepartment.getSelectedItemPosition();
        String deptId = "DEP_CSE";
        String deptName = "Computer Science & Engineering";
        if (deptIdx >= 0 && deptIdx < departmentList.size()) {
            deptId = departmentList.get(deptIdx).getId();
            deptName = departmentList.get(deptIdx).getName();
        }

        int semNum = spinnerRegSemester.getSelectedItemPosition() + 1;
        String secName = spinnerRegSection.getSelectedItem() != null ? spinnerRegSection.getSelectedItem().toString() : "A";
        String batchName = spinnerRegBatch.getSelectedItem() != null ? spinnerRegBatch.getSelectedItem().toString() : "ALL";

        ProgressDialog pd = UIUtils.showLoadingDialog(this, "Submitting pending registration...");
        final String finalDeptId = deptId;
        final String finalDeptName = deptName;

        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    String uid = authResult.getUser() != null ? authResult.getUser().getUid() : null;
                    if (uid == null) {
                        pd.dismiss();
                        UIUtils.showToast(this, "Authentication error creating account.");
                        return;
                    }
                    if (authResult.getUser() != null) {
                        authResult.getUser().sendEmailVerification();
                    }
                    writePendingRegistrationRecords(
                            uid, name, email, phone, role, collegeId, collegeName,
                            finalDeptId, finalDeptName,
                            subject, desig.isEmpty() ? "Assistant Professor" : desig,
                            empId.isEmpty() ? ("EMP_" + uid.substring(0, Math.min(6, uid.length())).toUpperCase(Locale.ROOT)) : empId,
                            qual, usn, semNum, secName, batchName, pd
                    );
                })
                .addOnFailureListener(e -> {
                    pd.dismiss();
                    UIUtils.showAlert(this, "Registration Error",
                            e.getMessage() != null ? e.getMessage() : "Unable to create Firebase account.");
                });
    }

    private void writePendingRegistrationRecords(
            String uid, String name, String email, String phone, String role,
            String collegeId, String collegeName, String deptId, String deptName,
            String subject, String designation, String empId, String qualification,
            String usn, int semNum, String secName, String batchName, ProgressDialog pd) {

        long now = System.currentTimeMillis();
        String reqId = "URR_" + now + "_" + uid.substring(0, Math.min(6, uid.length()));
        String facDocId = "FAC_" + uid;
        String stuDocId = "STU_" + uid;
        boolean isTeacher = User.ROLE_TEACHER.equals(role);

        WriteBatch batch = FirebaseHelper.getFirestore().batch();

        Map<String, Object> userDoc = new HashMap<>();
        userDoc.put("uid", uid);
        userDoc.put("name", name);
        userDoc.put("email", email);
        userDoc.put("phone", phone);
        userDoc.put("role", role);
        userDoc.put("collegeId", collegeId);
        userDoc.put("collegeName", collegeName);
        userDoc.put("departmentId", deptId);
        userDoc.put("departmentName", deptName);
        userDoc.put("active", false);
        userDoc.put("accountStatus", "PENDING");
        userDoc.put("approvalStatus", "pending");
        userDoc.put("createdAt", now);
        if (isTeacher) {
            userDoc.put("facultyId", facDocId);
            userDoc.put("designation", designation);
            userDoc.put("qualification", qualification);
            userDoc.put("specialization", subject);
            userDoc.put("subjects", Arrays.asList(subject));
        } else {
            userDoc.put("usn", usn);
            userDoc.put("semester", "Semester " + semNum);
            userDoc.put("sectionId", secName);
        }
        batch.set(FirebaseHelper.getUsersRef().document(uid), userDoc);

        if (isTeacher) {
            Map<String, Object> facDoc = new HashMap<>();
            facDoc.put("id", facDocId);
            facDoc.put("uid", uid);
            facDoc.put("collegeId", collegeId);
            facDoc.put("collegeName", collegeName);
            facDoc.put("departmentId", deptId);
            facDoc.put("departmentName", deptName);
            facDoc.put("name", name);
            facDoc.put("email", email);
            facDoc.put("phone", phone);
            facDoc.put("employeeId", empId);
            facDoc.put("designation", designation);
            facDoc.put("qualification", qualification);
            facDoc.put("specialization", subject);
            facDoc.put("subjectName", subject);
            facDoc.put("maxWeeklyHours", 18);
            facDoc.put("active", false);
            facDoc.put("accountStatus", "PENDING");
            facDoc.put("approvalStatus", "pending");
            facDoc.put("createdAt", now);
            batch.set(FirebaseHelper.getFacultyRef().document(facDocId), facDoc);
        } else {
            Map<String, Object> stuDoc = new HashMap<>();
            stuDoc.put("id", stuDocId);
            stuDoc.put("uid", uid);
            stuDoc.put("collegeId", collegeId);
            stuDoc.put("collegeName", collegeName);
            stuDoc.put("departmentId", deptId);
            stuDoc.put("departmentName", deptName);
            stuDoc.put("name", name);
            stuDoc.put("email", email);
            stuDoc.put("phone", phone);
            stuDoc.put("usn", usn);
            stuDoc.put("semester", semNum);
            stuDoc.put("section", secName);
            stuDoc.put("sectionId", secName);
            stuDoc.put("batch", batchName);
            stuDoc.put("active", false);
            stuDoc.put("accountStatus", "PENDING");
            stuDoc.put("approvalStatus", "pending");
            stuDoc.put("createdAt", now);
            batch.set(FirebaseHelper.getStudentsRef().document(stuDocId), stuDoc);
        }

        Map<String, Object> reqDoc = new HashMap<>();
        reqDoc.put("id", reqId);
        reqDoc.put("userUid", uid);
        reqDoc.put("fullName", name);
        reqDoc.put("name", name);
        reqDoc.put("email", email);
        reqDoc.put("phone", phone);
        reqDoc.put("requestedRole", role);
        reqDoc.put("role", role);
        reqDoc.put("collegeId", collegeId);
        reqDoc.put("collegeName", collegeName);
        reqDoc.put("departmentId", deptId);
        reqDoc.put("departmentName", deptName);
        reqDoc.put("status", "PENDING");
        reqDoc.put("approvalStatus", "pending");
        reqDoc.put("createdAt", now);
        reqDoc.put("updatedAt", now);
        if (isTeacher) {
            reqDoc.put("employeeId", empId);
            reqDoc.put("subjectName", subject);
            reqDoc.put("designation", designation);
            reqDoc.put("qualification", qualification);
            reqDoc.put("facultyDocId", facDocId);
        } else {
            reqDoc.put("usn", usn);
            reqDoc.put("semester", "Semester " + semNum);
            reqDoc.put("semesterNumber", semNum);
            reqDoc.put("section", secName);
            reqDoc.put("batch", batchName);
            reqDoc.put("studentDocId", stuDocId);
        }
        batch.set(FirebaseHelper.getUserRegistrationRequestsRef().document(reqId), reqDoc);

        String notifId = "NOTIF_REG_REQ_" + now;
        Map<String, Object> notif = new HashMap<>();
        notif.put("id", notifId);
        notif.put("collegeId", collegeId);
        notif.put("title", "New " + (isTeacher ? "Teacher" : "Student") + " Registration Approval Needed");
        notif.put("message", name + " (" + email + ") registered as " + role + " under " + deptName + ".");
        notif.put("type", "IMPORTANT");
        notif.put("category", "IMPORTANT");
        notif.put("recipientRole", "COLLEGE_ADMIN");
        notif.put("senderRole", role);
        notif.put("senderName", name);
        notif.put("timestamp", String.valueOf(now));
        notif.put("createdAt", now);
        batch.set(FirebaseHelper.getNotificationsRef().document(notifId), notif);

        batch.commit().addOnSuccessListener(unused -> {
            FirebaseAuth.getInstance().signOut();
            pd.dismiss();
            new AlertDialog.Builder(this)
                    .setTitle("Registration Submitted")
                    .setCancelable(false)
                    .setMessage("Registration submitted successfully. Your account is waiting for College Admin approval. You can log in after your account has been approved.")
                    .setPositiveButton("Back to Login", (d, w) -> {
                        startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
                        finish();
                    })
                    .show();
        }).addOnFailureListener(e -> {
            FirebaseAuth.getInstance().signOut();
            pd.dismiss();
            UIUtils.showAlert(this, "Save Failed", "Unable to save registration request: " + e.getMessage());
        });
    }
}
