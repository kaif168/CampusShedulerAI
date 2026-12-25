package com.campusscheduler.ai.activities;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.adapters.StudentAttendanceAdapter;
import com.campusscheduler.ai.models.AttendanceRecord;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.UIUtils;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StudentAttendanceActivity extends AppCompatActivity {

    private ImageButton btnAttendanceBack;
    private Button btnOpenMedicalClaim;
    private TextView tvOverallPercent, tvOverallSessions, tvMedicalClaimHint;
    private RecyclerView rvSubjectAttendance, rvAttendanceHistory;
    private List<StudentAttendanceAdapter.AttendanceItem> attendanceList = new ArrayList<>();
    private final List<AttendanceRecord> historyList = new ArrayList<>();
    private StudentAttendanceAdapter adapter;
    private com.campusscheduler.ai.adapters.GenericAdapter<AttendanceRecord> historyAdapter;
    private User currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_attendance);

        currentUser = LocalAuthManager.getCurrentLocalUser(this);

        btnAttendanceBack = findViewById(R.id.btnAttendanceBack);
        btnOpenMedicalClaim = findViewById(R.id.btnOpenMedicalClaim);
        tvOverallPercent = findViewById(R.id.tvOverallPercent);
        tvOverallSessions = findViewById(R.id.tvOverallSessions);
        tvMedicalClaimHint = findViewById(R.id.tvMedicalClaimHint);
        rvSubjectAttendance = findViewById(R.id.rvSubjectAttendance);
        rvAttendanceHistory = findViewById(R.id.rvAttendanceHistory);

        if (btnOpenMedicalClaim != null) {
            btnOpenMedicalClaim.setOnClickListener(v -> {
                android.content.Intent intent = new android.content.Intent(this, MedicalAttendanceClaimActivity.class);
                intent.putExtra(MedicalAttendanceClaimActivity.EXTRA_MODE, MedicalAttendanceClaimActivity.MODE_STUDENT);
                startActivity(intent);
            });
        }

        if (btnAttendanceBack != null) {
            btnAttendanceBack.setOnClickListener(v -> finish());
        }

        if (rvSubjectAttendance != null) {
            rvSubjectAttendance.setLayoutManager(new LinearLayoutManager(this));
            adapter = new StudentAttendanceAdapter(attendanceList, this::showBreakdownDialog);
            rvSubjectAttendance.setAdapter(adapter);
        }

        if (rvAttendanceHistory != null) {
            rvAttendanceHistory.setLayoutManager(new LinearLayoutManager(this));
            historyAdapter = new com.campusscheduler.ai.adapters.GenericAdapter<>(historyList, (rec, holder) -> {
                String st = rec.isPresent() || "PRESENT".equalsIgnoreCase(rec.getStatus()) ? "PRESENT" : "ABSENT";
                holder.setText(R.id.tvTitle, (rec.getSubjectName() != null ? rec.getSubjectName() : "Class") + " — [" + st + "]");
                holder.setText(R.id.tvSubtitle, "Date: " + (rec.getDate() != null ? rec.getDate() : "Recorded"));
            }, R.layout.item_generic);
            rvAttendanceHistory.setAdapter(historyAdapter);
        }

        loadStudentAttendanceFromFirestore();
    }

    private void loadStudentAttendanceFromFirestore() {
        String uid = currentUser != null ? currentUser.getUid() : null;
        if (uid == null || uid.isEmpty()) {
            uid = getIntent().getStringExtra("studentUid");
        }
        if (uid == null && FirebaseHelper.getAuth().getCurrentUser() != null) {
            uid = FirebaseHelper.getAuth().getCurrentUser().getUid();
        }

        if (uid == null) {
            showEmptyAttendanceState();
            return;
        }

        final String studentUid = uid;
        FirebaseHelper.getAttendanceRecordsRef().whereEqualTo("studentId", studentUid).get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    attendanceList.clear();
                    if (queryDocumentSnapshots == null || queryDocumentSnapshots.isEmpty()) {
                        FirebaseHelper.getAttendanceRecordsRef().whereEqualTo("studentUid", studentUid).get()
                                .addOnSuccessListener(secondarySnaps -> {
                                    if (secondarySnaps != null && !secondarySnaps.isEmpty()) {
                                        processAttendanceSnapshots(secondarySnaps.getDocuments());
                                    } else {
                                        showEmptyAttendanceState();
                                    }
                                });
                        return;
                    }
                    processAttendanceSnapshots(queryDocumentSnapshots.getDocuments());
                })
                .addOnFailureListener(e -> showEmptyAttendanceState());
    }

    private void processAttendanceSnapshots(List<DocumentSnapshot> docs) {
        attendanceList.clear();
        historyList.clear();
        Map<String, int[]> subjectMap = new HashMap<>(); // subject -> [attended, total]

        for (DocumentSnapshot doc : docs) {
            AttendanceRecord rec = doc.toObject(AttendanceRecord.class);
            if (rec != null) {
                historyList.add(rec);
                String sub = rec.getSubjectName() != null ? rec.getSubjectName() : "General Coursework";
                if (!subjectMap.containsKey(sub)) {
                    subjectMap.put(sub, new int[]{0, 0});
                }
                int[] stats = subjectMap.get(sub);
                stats[1]++; // total
                if (rec.isPresent()) stats[0]++; // attended
            }
        }

        java.util.Collections.sort(historyList, (a, b) -> {
            String d1 = a.getDate() != null ? a.getDate() : "";
            String d2 = b.getDate() != null ? b.getDate() : "";
            return d2.compareTo(d1);
        });

        int grandAttended = 0;
        int grandTotal = 0;

        for (Map.Entry<String, int[]> entry : subjectMap.entrySet()) {
            String subName = entry.getKey();
            int attended = entry.getValue()[0];
            int total = entry.getValue()[1];
            double pct = total > 0 ? (attended * 100.0) / total : 100.0;
            grandAttended += attended;
            grandTotal += total;

            attendanceList.add(new StudentAttendanceAdapter.AttendanceItem(subName, pct, attended, total));
        }

        double overallPct = grandTotal > 0 ? (grandAttended * 100.0) / grandTotal : 100.0;
        int grandAbsent = Math.max(0, grandTotal - grandAttended);
        List<String> lowSubs = new ArrayList<>();
        for (StudentAttendanceAdapter.AttendanceItem item : attendanceList) {
            if (item.total > 0 && item.percentage < 75.0) {
                lowSubs.add(item.subjectName);
            }
        }
        boolean anyLow = overallPct < 75.0 || !lowSubs.isEmpty();
        String standing = !anyLow ? "Regular" : "Shortage Alert (<75%)";

        if (tvOverallPercent != null) {
            tvOverallPercent.setText(String.format("%.2f%% (%s)", overallPct, standing));
            if (anyLow) {
                tvOverallPercent.setTextColor(0xFFC62828); // Red alert for shortage (overall or any single subject)
            } else {
                tvOverallPercent.setTextColor(0xFF2E7D32); // Green good standing
            }
        }

        if (tvMedicalClaimHint != null) {
            if (!lowSubs.isEmpty()) {
                tvMedicalClaimHint.setText("Low attendance (<75%) in: " + android.text.TextUtils.join(", ", lowSubs)
                        + ". Submit a single medical claim directly to your Assigned Class Teacher.");
            } else if (overallPct < 75.0) {
                tvMedicalClaimHint.setText("Overall attendance is below 75%. Submit a medical claim directly to your Assigned Class Teacher.");
            } else {
                tvMedicalClaimHint.setText("Have documented medical absences? Submit a single claim directly to your Assigned Class Teacher.");
            }
        }

        if (tvOverallSessions != null) {
            String summary = "Total: " + grandTotal + " | Attended: " + grandAttended + " | Absent: " + grandAbsent;
            if (overallPct < 75.0) {
                int required = calculateRequiredSessionsToReach75(grandAttended, grandTotal);
                summary += " | SHORTAGE: Attend next " + required + " consecutive classes.";
            }
            tvOverallSessions.setText(summary);
        }

        if (adapter != null) adapter.notifyDataSetChanged();
        if (historyAdapter != null) historyAdapter.notifyDataSetChanged();
    }

    private int calculateRequiredSessionsToReach75(int attended, int total) {
        // (attended + x) / (total + x) >= 0.75
        // 4*(attended + x) >= 3*(total + x)
        // 4*attended + 4*x >= 3*total + 3*x -> x >= 3*total - 4*attended
        int req = 3 * total - 4 * attended;
        return Math.max(req, 1);
    }

    private void showEmptyAttendanceState() {
        if (tvOverallPercent != null) {
            tvOverallPercent.setText("N/A");
            tvOverallPercent.setTextColor(0xFF757575);
        }
        if (tvOverallSessions != null) {
            tvOverallSessions.setText("No attendance records available");
        }
        attendanceList.clear();
        historyList.clear();
        if (adapter != null) adapter.notifyDataSetChanged();
        if (historyAdapter != null) historyAdapter.notifyDataSetChanged();
    }

    private void showBreakdownDialog(StudentAttendanceAdapter.AttendanceItem item) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_attendance_breakdown);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        TextView tvTitle = dialog.findViewById(R.id.tvBreakdownSubjectTitle);
        TextView tvPct = dialog.findViewById(R.id.tvBreakdownPercent);
        TextView tvFrac = dialog.findViewById(R.id.tvBreakdownFraction);
        Button btnClose = dialog.findViewById(R.id.btnCloseBreakdown);

        if (tvTitle != null) tvTitle.setText(item.subjectName);
        if (tvPct != null) tvPct.setText(String.format("%.1f%%", item.percentage));
        if (tvFrac != null) {
            int missed = item.total - item.attended;
            tvFrac.setText(item.attended + " of " + item.total + " attended\n" + missed + " missed");
        }

        if (btnClose != null) {
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }

        dialog.show();
    }
}
