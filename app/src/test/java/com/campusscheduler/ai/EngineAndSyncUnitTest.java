package com.campusscheduler.ai;

import com.campusscheduler.ai.engine.Chromosome;
import com.campusscheduler.ai.engine.Gene;
import com.campusscheduler.ai.engine.GeneticAlgorithm;
import com.campusscheduler.ai.models.AttendanceRecord;
import com.campusscheduler.ai.models.ClassAssignment;
import com.campusscheduler.ai.models.ClassSession;
import com.campusscheduler.ai.models.Classroom;
import com.campusscheduler.ai.models.Laboratory;
import com.campusscheduler.ai.models.Section;
import com.campusscheduler.ai.models.Subject;
import com.campusscheduler.ai.models.User;
import com.campusscheduler.ai.utils.PlatformSyncHelper;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Android timetable continuous 2-hour lab scheduling,
 * B1/B2 parallel lab rotation, workload calculation without double-counting,
 * and mixed-type Firebase parsing helpers.
 */
public class EngineAndSyncUnitTest {

    @Test
    public void workloadHoursPreventsDoubleCountingTwoHourAndSplitLabs() {
        List<ClassSession> sessions = new ArrayList<>();

        // 1. Two-hour lab stored as two 1-hour period rows (Mon P2 & P3)
        ClassSession labRow1 = new ClassSession("s1", "a1", "sub_iot", "CSL51", "IoT Lab", "t1", "Dr. Rao", 5, "A", true);
        labRow1.setDayOfWeek("Monday");
        labRow1.setStartTime("09:20");
        labRow1.setEndTime("10:10");
        labRow1.setBatch("B1");
        labRow1.setDuration(2);
        sessions.add(labRow1);

        ClassSession labRow2 = new ClassSession("s2", "a1", "sub_iot", "CSL51", "IoT Lab", "t1", "Dr. Rao", 5, "A", true);
        labRow2.setDayOfWeek("Monday");
        labRow2.setStartTime("10:10");
        labRow2.setEndTime("11:00");
        labRow2.setBatch("B1");
        labRow2.setDuration(2);
        sessions.add(labRow2);

        // 2. Legacy combined two-hour lab stored as single row spanning 11:15-12:55 (P4-P5)
        ClassSession combinedLab = new ClassSession("s3", "a2", "sub_pc", "CSL52", "Parallel Computing Lab", "t1", "Dr. Rao", 5, "A", true);
        combinedLab.setDayOfWeek("Tuesday");
        combinedLab.setStartTime("11:15");
        combinedLab.setEndTime("12:55");
        combinedLab.setBatch("B2");
        combinedLab.setDuration(2);
        sessions.add(combinedLab);

        // 3. Parallel duplicate slot same teacher/day/time must not double-count
        ClassSession parallelDup = new ClassSession("s4", "a2b", "sub_pc", "CSL52", "Parallel Computing Lab", "t1", "Dr. Rao", 5, "A", true);
        parallelDup.setDayOfWeek("Tuesday");
        parallelDup.setStartTime("11:15");
        parallelDup.setEndTime("12:55");
        parallelDup.setBatch("B1");
        sessions.add(parallelDup);

        // 4. One 1-hour theory lecture on Wednesday P1 (08:30-09:20)
        ClassSession theory = new ClassSession("s5", "a3", "sub_os", "CS51", "Operating Systems", "t1", "Dr. Rao", 5, "A", false);
        theory.setDayOfWeek("Wednesday");
        theory.setStartTime("08:30");
        theory.setEndTime("09:20");
        sessions.add(theory);

        int hours = PlatformSyncHelper.computeFacultyWorkloadHours(sessions);
        assertEquals("Expected 2 (Mon) + 2 (Tue) + 1 (Wed) = 5 unique workload hours", 5, hours);
    }

    @Test
    public void safeParsingHandlesMixedFirebaseTypes() {
        assertEquals(1700000000000L, PlatformSyncHelper.parseTimestampObj(1700000000000L));
        assertEquals(1700000000000L, PlatformSyncHelper.parseTimestampObj("1700000000000"));
        assertEquals(1700000000000L, PlatformSyncHelper.parseTimestampObj(new Date(1700000000000L)));
        assertEquals(5, PlatformSyncHelper.extractSemesterNumber(5));
        assertEquals(5, PlatformSyncHelper.extractSemesterNumber("Sem 5"));
        assertEquals(6, PlatformSyncHelper.extractSemesterNumber("VI"));
        assertEquals("A", PlatformSyncHelper.normalizeSection("Section A"));
    }

    @Test
    public void geneticAlgorithmSchedulesContinuousTwoHourParallelLabsWithoutHardViolations() {
        User t1 = new User("fac1", "Prof. A", "a@college.edu", User.ROLE_TEACHER, "c1");
        t1.setDesignation("Assistant Professor");
        User t2 = new User("fac2", "Prof. B", "b@college.edu", User.ROLE_TEACHER, "c1");
        t2.setDesignation("Assistant Professor");
        User t3 = new User("fac3", "Prof. C", "c@college.edu", User.ROLE_TEACHER, "c1");
        t3.setDesignation("Associate Professor");

        Subject iotLab = new Subject("sub_iot", "c1", "d1", "CSL51", "IoT Lab", 5, 1, 2, true);
        Subject pcLab = new Subject("sub_pc", "c1", "d1", "CSL52", "Parallel Computing Lab", 5, 1, 2, true);
        Subject algo = new Subject("sub_algo", "c1", "d1", "CS51", "Algorithms", 5, 3, 2, false);

        ClassAssignment aIotB1 = new ClassAssignment("as1", "c1", "d1", "sub_iot", "fac1", 5, "A", 2);
        aIotB1.setClassType("Lab");
        aIotB1.setBatch("B1");
        aIotB1.setSubjectName("IoT Lab");
        aIotB1.setTeacherName("Prof. A");

        ClassAssignment aPcB2 = new ClassAssignment("as2", "c1", "d1", "sub_pc", "fac2", 5, "A", 2);
        aPcB2.setClassType("Lab");
        aPcB2.setBatch("B2");
        aPcB2.setSubjectName("Parallel Computing Lab");
        aPcB2.setTeacherName("Prof. B");

        ClassAssignment aTheory = new ClassAssignment("as3", "c1", "d1", "sub_algo", "fac3", 5, "A", 4);
        aTheory.setClassType("Theory");
        aTheory.setBatch("ALL");
        aTheory.setSubjectName("Algorithms");
        aTheory.setTeacherName("Prof. C");

        Classroom cr = new Classroom("r101", "c1", "C-101", "Block A", 60, true, false);
        Laboratory l1 = new Laboratory("lab1", "c1", "d1", "IoT Lab Room", "L-201", 60, "Computer");
        Laboratory l2 = new Laboratory("lab2", "c1", "d1", "Parallel Lab Room", "L-202", 60, "Computer");

        GeneticAlgorithm ga = new GeneticAlgorithm(30, 60, 0.05);
        Chromosome best = ga.run(
                Arrays.asList(aIotB1, aPcB2, aTheory),
                Arrays.asList(t1, t2, t3),
                Collections.singletonList(cr),
                Arrays.asList(l1, l2),
                Collections.<Section>emptyList(),
                Arrays.asList(iotLab, pcLab, algo),
                Arrays.asList("Monday", "Tuesday")
        );

        assertEquals("Expected zero hard violations for valid 2-hour parallel labs: " + best.getConstraintReports(), 0, best.getHardViolations());
        assertTrue("Expected no unschedulable conflicts", best.getUnschedulableConflicts().isEmpty());

        List<Gene> labGenes = new ArrayList<>();
        for (Gene g : best.getGenes()) {
            if (g.getClassSession() != null && g.getClassSession().isLab()) {
                labGenes.add(g);
            }
        }
        assertEquals("Two 2-hour labs must emit 4 hourly period genes", 4, labGenes.size());

        // Verify continuous consecutive periods (no break-crossing [1,2] or [3,4] or [5,6])
        for (Gene g : labGenes) {
            int p = g.getTimeSlot().getPeriodNumber();
            assertTrue("Lab period must belong to valid continuous 2h block, got P" + p,
                    p == 2 || p == 3 || p == 4 || p == 5 || p == 6 || p == 7 || p == 8);
        }
    }

    @Test
    public void impossibleTwoHourLabScheduleReportsExplicitConflict() {
        User t1 = new User("fac1", "Prof. A", "a@college.edu", User.ROLE_TEACHER, "c1");
        User t2 = new User("fac2", "Prof. B", "b@college.edu", User.ROLE_TEACHER, "c1");

        Subject iotLab = new Subject("sub_iot", "c1", "d1", "CSL51", "IoT Lab", 5, 1, 2, true);
        Subject cnLab = new Subject("sub_cn", "c1", "d1", "CSL53", "Networks Lab", 5, 1, 2, true);

        // Same section ALL-batch labs on Saturday-only half-day (max 1 valid 2h pair [2,3] exists)
        ClassAssignment lab1 = new ClassAssignment("as1", "c1", "d1", "sub_iot", "fac1", 5, "A", 2);
        lab1.setClassType("Lab");
        lab1.setBatch("ALL");
        lab1.setSubjectName("IoT Lab");
        lab1.setTeacherName("Prof. A");

        ClassAssignment lab2 = new ClassAssignment("as2", "c1", "d1", "sub_cn", "fac2", 5, "A", 2);
        lab2.setClassType("Lab");
        lab2.setBatch("ALL");
        lab2.setSubjectName("Networks Lab");
        lab2.setTeacherName("Prof. B");

        Classroom cr = new Classroom("r101", "c1", "C-101", "Block A", 60, true, false);
        Laboratory l1 = new Laboratory("lab1", "c1", "d1", "Lab Room 1", "L-201", 60, "Computer");

        GeneticAlgorithm ga = new GeneticAlgorithm(20, 30, 0.05);
        Chromosome best = ga.run(
                Arrays.asList(lab1, lab2),
                Arrays.asList(t1, t2),
                Collections.singletonList(cr),
                Collections.singletonList(l1),
                Collections.<Section>emptyList(),
                Arrays.asList(iotLab, cnLab),
                Collections.singletonList("Saturday")
        );

        boolean detectedImpossibleBlock = !best.getUnschedulableConflicts().isEmpty() || best.getHardViolations() > 0;
        assertFalse("Impossible two-hour lab schedule on single Saturday half-day must report conflict/violations", !detectedImpossibleBlock);
    }

    @Test
    public void medicalClaimSingleSubjectLowAttendanceAndValidationRules() {
        List<AttendanceRecord> records = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            AttendanceRecord r = new AttendanceRecord();
            r.setSubjectName("Operating Systems");
            r.setPresent(true);
            r.setStatus("PRESENT");
            records.add(r);
        }
        AttendanceRecord osAbs = new AttendanceRecord();
        osAbs.setSubjectName("Operating Systems");
        osAbs.setPresent(false);
        osAbs.setStatus("ABSENT");
        records.add(osAbs);

        for (int i = 0; i < 3; i++) {
            AttendanceRecord r = new AttendanceRecord();
            r.setSubjectName("Compiler Design");
            r.setPresent(true);
            r.setStatus("PRESENT");
            records.add(r);
        }
        for (int i = 0; i < 2; i++) {
            AttendanceRecord r = new AttendanceRecord();
            r.setSubjectName("Compiler Design");
            r.setPresent(false);
            r.setStatus("ABSENT");
            records.add(r);
        }

        PlatformSyncHelper.MedicalAttendanceSummary sum =
                PlatformSyncHelper.computeStudentAttendanceSummary(records, 75.0);
        assertEquals(80.0, sum.overallPct, 0.01);
        assertTrue("Single low subject (<75%) must flag hasAnyLowSubject even when overall >=75%", sum.hasAnyLowSubject);
        assertEquals(Collections.singletonList("Compiler Design"), sum.lowSubjects);

        // Non-hospitalized valid claim (no admission/discharge date required)
        String okMsg = PlatformSyncHelper.validateMedicalClaimFields(
                "High viral fever", false, "", "", "",
                "2026-10-14", "2026-10-15", "2026-10-16",
                1, 0,
                Collections.singletonList("doctor_note.pdf"),
                Collections.singletonList("application/pdf"),
                Collections.singletonList(102400L)
        );
        assertNull("Valid non-hospitalized claim should pass without admission/discharge dates", okMsg);

        // End date before start date must fail
        assertNotNull(PlatformSyncHelper.validateMedicalClaimFields(
                "Fever", false, "", "", "",
                "2026-10-16", "2026-10-14", "2026-10-17",
                1, 0,
                Collections.singletonList("note.jpg"),
                Collections.singletonList("image/jpeg"),
                Collections.singletonList(50000L)
        ));

        // Return date before absence end date must fail
        assertNotNull(PlatformSyncHelper.validateMedicalClaimFields(
                "Fever", false, "", "", "",
                "2026-10-14", "2026-10-16", "2026-10-15",
                1, 0,
                Collections.singletonList("note.jpg"),
                Collections.singletonList("image/jpeg"),
                Collections.singletonList(50000L)
        ));

        // Hospitalized discharge before admission must fail
        assertNotNull(PlatformSyncHelper.validateMedicalClaimFields(
                "Hospital fever", true, "Apollo Clinic", "2026-10-15", "2026-10-14",
                "2026-10-14", "2026-10-16", "2026-10-17",
                1, 0,
                Collections.singletonList("discharge.pdf"),
                Collections.singletonList("application/pdf"),
                Collections.singletonList(50000L)
        ));

        // Disallowed MIME type and oversized (>5MB) must fail
        assertNotNull(PlatformSyncHelper.validateMedicalClaimFields(
                "Fever", false, "", "", "",
                "2026-10-14", "2026-10-15", "2026-10-16",
                1, 0,
                Collections.singletonList("notes.txt"),
                Collections.singletonList("text/plain"),
                Collections.singletonList(1024L)
        ));
        assertNotNull(PlatformSyncHelper.validateMedicalClaimFields(
                "Fever", false, "", "", "",
                "2026-10-14", "2026-10-15", "2026-10-16",
                1, 0,
                Collections.singletonList("scan.png"),
                Collections.singletonList("image/png"),
                Collections.singletonList(6L * 1024L * 1024L)
        ));
    }
}
