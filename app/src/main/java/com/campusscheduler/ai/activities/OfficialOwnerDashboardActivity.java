package com.campusscheduler.ai.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.FirebaseHelper;
import com.campusscheduler.ai.utils.LocalAuthManager;
import com.campusscheduler.ai.utils.PlatformSyncHelper;
import com.campusscheduler.ai.utils.UIUtils;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

public class OfficialOwnerDashboardActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private DrawerLayout drawerLayout;
    private NavigationView navView;

    private ImageButton btnMenu;
    private ImageButton btnLogout;

    private CardView btnCollegeMgmt;
    private CardView btnPlatformUpdates;
    private CardView btnOwnerAnalytics;
    private CardView btnOwnerAccess;
    private CardView btnSystemGovernance;
    private CardView btnOwnerAdmins, btnOwnerTeachers, btnOwnerStudents, btnOwnerPayments;
    private TextView tvOwnerStatsLine1, tvOwnerStatsLine2, tvOwnerStatsLine3;

    private User currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();

        window.setStatusBarColor(
                Color.rgb(13, 71, 161)
        );

        window.setNavigationBarColor(
                Color.BLACK
        );

        setContentView(
                R.layout.activity_official_owner_dashboard
        );

        currentUser =
                LocalAuthManager.getCurrentLocalUser(this);

        /*
         * ============================================================
         * OWNER SESSION PROTECTION
         * ============================================================
         */

        if (currentUser == null
                || !User.ROLE_OFFICIAL_OWNER.equals(
                currentUser.getRole())) {

            UIUtils.showToast(
                    this,
                    "Official Owner access required."
            );

            Intent intent =
                    new Intent(
                            this,
                            LoginActivity.class
                    );

            intent.setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TASK
            );

            startActivity(intent);
            finish();

            return;
        }

        /*
         * ============================================================
         * FIND VIEWS
         * ============================================================
         */

        drawerLayout =
                findViewById(R.id.drawerLayout);

        navView =
                findViewById(R.id.navView);

        btnMenu =
                findViewById(R.id.btnMenu);

        btnLogout =
                findViewById(R.id.btnLogout);

        btnCollegeMgmt =
                findViewById(R.id.btnCollegeMgmt);

        btnPlatformUpdates =
                findViewById(R.id.btnPlatformUpdates);

        btnOwnerAnalytics =
                findViewById(R.id.btnOwnerAnalytics);

        btnOwnerAccess =
                findViewById(R.id.btnOwnerAccess);

        btnSystemGovernance =
                findViewById(R.id.btnSystemGovernance);

        btnOwnerAdmins = findViewById(R.id.btnOwnerAdmins);
        btnOwnerTeachers = findViewById(R.id.btnOwnerTeachers);
        btnOwnerStudents = findViewById(R.id.btnOwnerStudents);
        btnOwnerPayments = findViewById(R.id.btnOwnerPayments);
        tvOwnerStatsLine1 = findViewById(R.id.tvOwnerStatsLine1);
        tvOwnerStatsLine2 = findViewById(R.id.tvOwnerStatsLine2);
        tvOwnerStatsLine3 = findViewById(R.id.tvOwnerStatsLine3);

        /*
         * ============================================================
         * DRAWER
         * ============================================================
         */

        if (navView != null) {

            navView.setNavigationItemSelectedListener(this);

            setupHeaderView();
        }

        /*
         * ============================================================
         * MENU BUTTON
         * ============================================================
         */

        if (btnMenu != null) {

            btnMenu.setOnClickListener(v -> {

                if (drawerLayout != null) {

                    drawerLayout.openDrawer(
                            GravityCompat.START
                    );
                }
            });
        }

        /*
         * ============================================================
         * LOGOUT BUTTON
         * ============================================================
         */

        if (btnLogout != null) {

            btnLogout.setOnClickListener(
                    v -> performLogout()
            );
        }

        /*
         * ============================================================
         * COLLEGE MANAGEMENT
         * ============================================================
         */

        if (btnCollegeMgmt != null) {

            btnCollegeMgmt.setOnClickListener(v -> {

                startActivity(
                        new Intent(
                                this,
                                CollegeManagementActivity.class
                        )
                );
            });
        }

        /*
         * ============================================================
         * PLATFORM UPDATES
         * ============================================================
         */

        if (btnPlatformUpdates != null) {

            btnPlatformUpdates.setOnClickListener(v -> {

                startActivity(
                        new Intent(
                                this,
                                PlatformUpdatesActivity.class
                        )
                );
            });
        }

        /*
         * ============================================================
         * PLATFORM ANALYTICS
         * ============================================================
         */

        if (btnOwnerAnalytics != null) {

            btnOwnerAnalytics.setOnClickListener(v -> {

                startActivity(
                        new Intent(
                                this,
                                OwnerAnalyticsActivity.class
                        )
                );
            });
        }

        /*
         * ============================================================
         * OFFICIAL OWNER ACCESS
         * ============================================================
         */

        if (btnOwnerAccess != null) {

            btnOwnerAccess.setOnClickListener(v -> {

                startActivity(
                        new Intent(
                                this,
                                OwnerAccessManagementActivity.class
                        )
                );
            });
        }

        /*
         * ============================================================
         * SYSTEM GOVERNANCE
         * ============================================================
         */

        if (btnSystemGovernance != null) {

            btnSystemGovernance.setOnClickListener(v -> {

                startActivity(
                        new Intent(
                                this,
                                SystemGovernanceActivity.class
                        )
                );
            });
        }

        if (btnOwnerAdmins != null) {
            btnOwnerAdmins.setOnClickListener(v -> openUserDirectory(OwnerUserDirectoryActivity.MODE_ADMINS));
        }
        if (btnOwnerTeachers != null) {
            btnOwnerTeachers.setOnClickListener(v -> openUserDirectory(OwnerUserDirectoryActivity.MODE_TEACHERS));
        }
        if (btnOwnerStudents != null) {
            btnOwnerStudents.setOnClickListener(v -> openUserDirectory(OwnerUserDirectoryActivity.MODE_STUDENTS));
        }
        if (btnOwnerPayments != null) {
            btnOwnerPayments.setOnClickListener(v -> startActivity(new Intent(this, OwnerPaymentVerificationActivity.class)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadOwnerOverviewStats();
    }

    private void openUserDirectory(String mode) {
        Intent i = new Intent(this, OwnerUserDirectoryActivity.class);
        i.putExtra(OwnerUserDirectoryActivity.EXTRA_MODE, mode);
        startActivity(i);
    }

    private void loadOwnerOverviewStats() {
        Task<QuerySnapshot> collegesTask = FirebaseHelper.getCollegesRef().get();
        Task<QuerySnapshot> usersTask = FirebaseHelper.getUsersRef().get();
        Task<QuerySnapshot> payTask = FirebaseHelper.getCollegePaymentsRef().get();
        Task<QuerySnapshot> subTask = FirebaseHelper.getSubscriptionRecordsRef().get();

        Tasks.whenAllComplete(collegesTask, usersTask, payTask, subTask).addOnSuccessListener(t -> {
            int totalColleges = 0, activeColleges = 0;
            if (collegesTask.isSuccessful() && collegesTask.getResult() != null) {
                for (DocumentSnapshot d : collegesTask.getResult().getDocuments()) {
                    if (Boolean.TRUE.equals(d.getBoolean("deleted"))) continue;
                    totalColleges++;
                    if (!Boolean.FALSE.equals(d.getBoolean("active"))) activeColleges++;
                }
            }

            int admins = 0, teachers = 0, students = 0, activeUsers = 0, deactivatedUsers = 0;
            if (usersTask.isSuccessful() && usersTask.getResult() != null) {
                for (DocumentSnapshot d : usersTask.getResult().getDocuments()) {
                    String role = PlatformSyncHelper.normalizeRole(d.getString("role"));
                    if ("COLLEGE_ADMIN".equals(role)) admins++;
                    else if ("TEACHER".equals(role)) teachers++;
                    else if ("STUDENT".equals(role)) students++;
                    boolean deleted = Boolean.TRUE.equals(d.getBoolean("deleted"));
                    boolean active = !Boolean.FALSE.equals(d.getBoolean("active")) && !deleted;
                    if (active) activeUsers++; else deactivatedUsers++;
                }
            }

            int pendingPays = 0;
            if (payTask.isSuccessful() && payTask.getResult() != null) {
                for (DocumentSnapshot d : payTask.getResult().getDocuments()) {
                    String st = d.getString("paymentStatus");
                    if ("SUBMITTED_FOR_VERIFICATION".equalsIgnoreCase(st) || "PAYMENT_PENDING".equalsIgnoreCase(st)) {
                        pendingPays++;
                    }
                }
            }

            int activeSubs = 0;
            if (subTask.isSuccessful() && subTask.getResult() != null) {
                for (DocumentSnapshot d : subTask.getResult().getDocuments()) {
                    if ("ACTIVE".equalsIgnoreCase(d.getString("status"))) activeSubs++;
                }
            }

            if (tvOwnerStatsLine1 != null) {
                tvOwnerStatsLine1.setText("Colleges: " + totalColleges + "  •  Active Colleges: " + activeColleges + "  •  Active Subs: " + activeSubs);
            }
            if (tvOwnerStatsLine2 != null) {
                tvOwnerStatsLine2.setText("Admins: " + admins + "  •  Teachers: " + teachers + "  •  Students: " + students);
            }
            if (tvOwnerStatsLine3 != null) {
                tvOwnerStatsLine3.setText("Active Users: " + activeUsers + "  •  Deactivated: " + deactivatedUsers + "  •  Pending Payments: " + pendingPays);
            }
        });
    }

    /*
     * ================================================================
     * OWNER DRAWER HEADER
     * ================================================================
     */

    private void setupHeaderView() {

        if (navView == null) {
            return;
        }

        View headerView =
                navView.getHeaderView(0);

        if (headerView == null) {
            return;
        }

        TextView tvNavOwnerName =
                headerView.findViewById(
                        R.id.tvNavOwnerName
                );

        TextView tvNavOwnerScope =
                headerView.findViewById(
                        R.id.tvNavOwnerScope
                );

        TextView tvNavOwnerSystem =
                headerView.findViewById(
                        R.id.tvNavOwnerSystem
                );

        if (tvNavOwnerName != null) {

            if (currentUser != null
                    && currentUser.getName() != null
                    && !currentUser.getName()
                    .trim()
                    .isEmpty()) {

                tvNavOwnerName.setText(
                        currentUser.getName()
                );

            } else {

                tvNavOwnerName.setText(
                        "Official Platform Owner"
                );
            }
        }

        if (tvNavOwnerScope != null) {

            tvNavOwnerScope.setText(
                    "Global Platform Governance"
            );
        }

        if (tvNavOwnerSystem != null) {

            tvNavOwnerSystem.setText(
                    "CampusSchedulerAI Master Account"
            );
        }
    }

    /*
     * ================================================================
     * NAVIGATION DRAWER
     * ================================================================
     */

    @Override
    public boolean onNavigationItemSelected(
            @NonNull MenuItem item) {

        int itemId =
                item.getItemId();

        if (drawerLayout != null) {

            drawerLayout.closeDrawer(
                    GravityCompat.START
            );
        }

        if (itemId == R.id.nav_owner_dashboard) {

            // Already on dashboard.

        } else if (itemId == R.id.nav_college_mgmt) {

            startActivity(
                    new Intent(
                            this,
                            CollegeManagementActivity.class
                    )
            );

        } else if (itemId == R.id.nav_owner_admins) {
            openUserDirectory(OwnerUserDirectoryActivity.MODE_ADMINS);
        } else if (itemId == R.id.nav_owner_teachers) {
            openUserDirectory(OwnerUserDirectoryActivity.MODE_TEACHERS);
        } else if (itemId == R.id.nav_owner_students) {
            openUserDirectory(OwnerUserDirectoryActivity.MODE_STUDENTS);
        } else if (itemId == R.id.nav_owner_payments) {
            startActivity(new Intent(this, OwnerPaymentVerificationActivity.class));
        } else if (itemId == R.id.nav_owner_profile_requests) {
            startActivity(new Intent(this, ProfileChangeRequestActivity.class));
        } else if (itemId == R.id.nav_owner_feedback) {
            Intent intent = new Intent(this, FeedbackSupportActivity.class);
            intent.putExtra(FeedbackSupportActivity.EXTRA_MANAGE_MODE, true);
            startActivity(intent);
        } else if (itemId == R.id.nav_about) {
            startActivity(new Intent(this, AboutActivity.class));
        } else if (itemId == R.id.nav_platform_updates) {

            startActivity(
                    new Intent(
                            this,
                            PlatformUpdatesActivity.class
                    )
            );

        } else if (itemId == R.id.nav_owner_notifications) {
            startActivity(new Intent(this, StudentNotificationActivity.class));
        } else if (itemId == R.id.nav_owner_analytics) {

            startActivity(
                    new Intent(
                            this,
                            OwnerAnalyticsActivity.class
                    )
            );

        } else if (itemId == R.id.nav_support) {

            startActivity(
                    new Intent(
                            this,
                            HelpCenterActivity.class
                    )
            );

        } else if (itemId == R.id.nav_theme_mode) {
            com.campusscheduler.ai.utils.ThemeHelper.showThemePickerDialog(this, currentUser, this::recreate);
        } else if (itemId == R.id.nav_settings) {

            startActivity(
                    new Intent(
                            this,
                            SettingsActivity.class
                    )
            );

        } else if (itemId == R.id.nav_logout) {

            performLogout();
        }

        return true;
    }

    /*
     * ================================================================
     * LOGOUT
     * ================================================================
     */

    private void performLogout() {

        FirebaseHelper.getAuth().signOut();

        LocalAuthManager.logoutLocalUser(this);

        UIUtils.showToast(
                this,
                "Logged out."
        );

        Intent intent =
                new Intent(
                        this,
                        LoginActivity.class
                );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }

    /*
     * ================================================================
     * BACK BUTTON
     * ================================================================
     */

    @Override
    public void onBackPressed() {

        if (drawerLayout != null
                && drawerLayout.isDrawerOpen(
                GravityCompat.START)) {

            drawerLayout.closeDrawer(
                    GravityCompat.START
            );

            return;
        }

        super.onBackPressed();
    }
}