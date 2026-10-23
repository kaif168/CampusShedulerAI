package com.campusscheduler.ai.utils;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.campusscheduler.ai.models.Timetable;
import com.campusscheduler.ai.models.TimetableSlot;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * TimetableExcelExporter
 *
 * Generates official ISO/IEC 29500-1 OpenXML (.xlsx) workbooks for:
 * 1. Semester & Section Timetables (Multi-sheet: Timetable Grid + Detailed Session List).
 * 2. Batch-Specific Timetables (Filtered for B1 or B2 + core theory).
 * 3. Teacher-Specific My Timetable (Multi-sheet: Weekly Grid + Assigned Sessions List).
 *
 * Uses native java.util.zip and standard SpreadsheetML to generate clean, lightweight,
 * fully compliant .xlsx files without heavy third-party dependencies.
 */
public class TimetableExcelExporter {

    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};

    /**
     * Exports section/semester timetable as an .xlsx file with "ALL" batches.
     */
    public static void exportAndShareXlsx(Activity activity, Timetable timetable) {
        exportAndShareXlsx(activity, timetable, "ALL");
    }

    /**
     * Exports section/semester timetable as an .xlsx file, optionally filtered by batch.
     *
     * @param batchFilter "ALL", "B1", or "B2"
     */
    public static void exportAndShareXlsx(Activity activity, Timetable timetable, String batchFilter) {
        if (activity == null || timetable == null) return;

        try {
            File xlsxDir = new File(activity.getCacheDir(), "timetables");
            if (!xlsxDir.exists()) xlsxDir.mkdirs();

            String sem = timetable.getSemester() > 0 ? "Sem" + timetable.getSemester() : "Sem";
            String sec = timetable.getSection() != null ? "Sec" + timetable.getSection() : "A";
            String batchTag = (batchFilter != null && !batchFilter.equalsIgnoreCase("ALL")) ? "_" + batchFilter : "";
            File xlsxFile = new File(xlsxDir, "Official_Timetable_" + sem + "_" + sec + batchTag + ".xlsx");

            generateTimetableWorkbook(xlsxFile, timetable, batchFilter);

            Uri fileUri = FileProvider.getUriForFile(
                    activity,
                    "com.campusscheduler.ai.fileprovider",
                    xlsxFile
            );

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Official Timetable (" + sem + " " + sec + batchTag + ") - Excel Spreadsheet");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            activity.startActivity(Intent.createChooser(shareIntent, "Share or Save Timetable (Excel)"));

        } catch (Exception e) {
            Toast.makeText(activity, "Failed to generate Excel: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Exports authenticated teacher's personal academic schedule as an .xlsx file.
     */
    public static void exportAndShareTeacherXlsx(Activity activity, String teacherName, String facultyId,
                                                String designation, String collegeName, String deptName,
                                                List<TimetableSlot> slots) {
        if (activity == null) return;

        try {
            File xlsxDir = new File(activity.getCacheDir(), "timetables");
            if (!xlsxDir.exists()) xlsxDir.mkdirs();

            String cleanName = teacherName != null ? teacherName.replaceAll("[^a-zA-Z0-9]", "_") : "Faculty";
            File xlsxFile = new File(xlsxDir, "Faculty_Schedule_" + cleanName + ".xlsx");

            generateTeacherWorkbook(xlsxFile, teacherName, facultyId, designation, collegeName, deptName, slots);

            Uri fileUri = FileProvider.getUriForFile(
                    activity,
                    "com.campusscheduler.ai.fileprovider",
                    xlsxFile
            );

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Faculty Academic Schedule - " + teacherName + " (Excel)");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            activity.startActivity(Intent.createChooser(shareIntent, "Share or Save Faculty Schedule (Excel)"));

        } catch (Exception e) {
            Toast.makeText(activity, "Failed to generate Faculty Excel: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // =========================================================================
    // WORKBOOK GENERATORS
    // =========================================================================

    private static void generateTimetableWorkbook(File outFile, Timetable tt, String batchFilter) throws IOException {
        String collegeName = tt.getCollegeName() != null ? tt.getCollegeName().trim() : "HKBK COLLEGE OF ENGINEERING";
        if (collegeName.startsWith("COLLEGE_") || collegeName.contains("_")) {
            collegeName = "HKBK COLLEGE OF ENGINEERING";
        }
        String deptName = tt.getDepartmentName() != null ? tt.getDepartmentName().trim() : "DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING";
        if (deptName.startsWith("DEP_") || deptName.contains("_") || deptName.startsWith("DEPT_")) {
            deptName = "DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING";
        }
        String academicYear = tt.getAcademicYear() != null ? tt.getAcademicYear().trim() : "2026-27";
        String wefDate = TimetablePdfExporter.formatWefDate(tt.getEffectiveStartDate());
        String classTeacher = tt.getClassTeacherName() != null ? tt.getClassTeacherName().trim() : "Faculty Coordinator";
        String sem = tt.getSemester() > 0 ? tt.getSemester() + "th Semester" : "Semester";
        String sec = tt.getSection() != null ? "Section " + tt.getSection() : "Section A";
        String batchStr = (batchFilter != null && !batchFilter.equalsIgnoreCase("ALL")) ? " (Batch " + batchFilter + ")" : "";

        // Filter slots if batch filter applied
        List<TimetableSlot> allSlots = tt.getSlots() != null ? tt.getSlots() : new ArrayList<>();
        List<TimetableSlot> filteredSlots = new ArrayList<>();
        for (TimetableSlot s : allSlots) {
            if (s == null) continue;
            if (batchFilter == null || batchFilter.equalsIgnoreCase("ALL")) {
                filteredSlots.add(s);
            } else {
                String b = s.getBatch();
                if (b == null || b.trim().isEmpty() || b.equalsIgnoreCase("ALL") || b.equalsIgnoreCase(batchFilter)) {
                    filteredSlots.add(s);
                }
            }
        }

        // Map slots by day and period: Map<Day, Map<Period, List<TimetableSlot>>>
        Map<String, Map<Integer, List<TimetableSlot>>> dayMap = new LinkedHashMap<>();
        for (String d : DAYS) {
            dayMap.put(d, new HashMap<>());
            for (int p = 1; p <= 8; p++) {
                dayMap.get(d).put(p, new ArrayList<>());
            }
        }

        for (TimetableSlot s : filteredSlots) {
            String d = s.getDay() != null ? s.getDay().trim() : s.getDayOfWeek();
            if (d == null) d = "Monday";

            for (String stdDay : DAYS) {
                if (stdDay.equalsIgnoreCase(d) || d.toUpperCase(Locale.ROOT).startsWith(stdDay.substring(0, 3).toUpperCase(Locale.ROOT))) {
                    int p = s.getPeriodIndex();
                    if (p <= 0) p = TimetablePdfExporter.deducePeriodNumber(s.getStartTime());
                    if (p >= 1 && p <= 8) {
                        dayMap.get(stdDay).get(p).add(s);
                    }
                    break;
                }
            }
        }

        // Generate Sheet 1: Grid XML
        StringBuilder sheet1Xml = new StringBuilder();
        sheet1Xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sheet1Xml.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sheet1Xml.append("  <cols>\n");
        sheet1Xml.append("    <col min=\"1\" max=\"1\" width=\"16\" customWidth=\"1\"/>\n");
        sheet1Xml.append("    <col min=\"2\" max=\"11\" width=\"22\" customWidth=\"1\"/>\n");
        sheet1Xml.append("  </cols>\n");
        sheet1Xml.append("  <sheetData>\n");

        // Row 1: College Header
        sheet1Xml.append("    <row r=\"1\" ht=\"25\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A1\" s=\"1\" t=\"inlineStr\"><is><t>").append(escapeXml(collegeName.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 2: Department Header
        sheet1Xml.append("    <row r=\"2\" ht=\"20\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A2\" s=\"2\" t=\"inlineStr\"><is><t>").append(escapeXml(deptName.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 3: Timetable Title
        sheet1Xml.append("    <row r=\"3\" ht=\"18\" customHeight=\"1\">\n");
        String titleStr = "CLASS TIMETABLE - " + sem.toUpperCase(Locale.ROOT) + " " + sec.toUpperCase(Locale.ROOT) + batchStr.toUpperCase(Locale.ROOT) + " (" + academicYear + ")";
        sheet1Xml.append("      <c r=\"A3\" s=\"2\" t=\"inlineStr\"><is><t>").append(escapeXml(titleStr)).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 4: Subtitle Details
        sheet1Xml.append("    <row r=\"4\" ht=\"18\" customHeight=\"1\">\n");
        String metaStr = "Class Teacher: " + classTeacher + "  •  Academic Year: " + academicYear + "  •  W.E.F.: " + wefDate;
        sheet1Xml.append("      <c r=\"A4\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(metaStr)).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 5: Blank spacer
        sheet1Xml.append("    <row r=\"5\" ht=\"8\" customHeight=\"1\"/>\n");

        // Row 6: Table Header
        sheet1Xml.append("    <row r=\"6\" ht=\"28\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A6\" s=\"3\" t=\"inlineStr\"><is><t>DAY</t></is></c>\n");
        sheet1Xml.append("      <c r=\"B6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 1&#10;(08:20 - 09:00 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"C6\" s=\"3\" t=\"inlineStr\"><is><t>TEA BREAK&#10;(09:00 - 09:20 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"D6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 2&#10;(09:20 - 10:10 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"E6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 3&#10;(10:10 - 11:00 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"F6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 4&#10;(11:00 - 11:55 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"G6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 5&#10;(11:55 - 12:50 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"H6\" s=\"3\" t=\"inlineStr\"><is><t>LUNCH BREAK&#10;(12:50 - 01:40 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"I6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 6&#10;(01:40 - 02:30 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"J6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 7&#10;(02:30 - 03:20 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"K6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 8&#10;(03:20 - 04:10 PM)</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Rows 7 - 12: Days
        int rowIdx = 7;
        for (String day : DAYS) {
            sheet1Xml.append("    <row r=\"").append(rowIdx).append("\" ht=\"42\" customHeight=\"1\">\n");
            sheet1Xml.append("      <c r=\"A").append(rowIdx).append("\" s=\"3\" t=\"inlineStr\"><is><t>").append(escapeXml(day.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");

            Map<Integer, List<TimetableSlot>> pMap = dayMap.get(day);

            // Period 1 (Col B)
            appendGridCell(sheet1Xml, "B" + rowIdx, pMap.get(1));

            // Tea Break (Col C)
            sheet1Xml.append("      <c r=\"C").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>TEA BREAK&#10;20 min</t></is></c>\n");

            // Periods 2, 3, 4, 5 (Cols D, E, F, G)
            appendGridCell(sheet1Xml, "D" + rowIdx, pMap.get(2));
            appendGridCell(sheet1Xml, "E" + rowIdx, pMap.get(3));
            appendGridCell(sheet1Xml, "F" + rowIdx, pMap.get(4));
            appendGridCell(sheet1Xml, "G" + rowIdx, pMap.get(5));

            // Lunch Break (Col H)
            sheet1Xml.append("      <c r=\"H").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>LUNCH BREAK&#10;50 min</t></is></c>\n");

            // Periods 6, 7, 8 (Cols I, J, K)
            if ("Saturday".equalsIgnoreCase(day)) {
                sheet1Xml.append("      <c r=\"I").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
                sheet1Xml.append("      <c r=\"J").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
                sheet1Xml.append("      <c r=\"K").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
            } else {
                appendGridCell(sheet1Xml, "I" + rowIdx, pMap.get(6));
                appendGridCell(sheet1Xml, "J" + rowIdx, pMap.get(7));
                appendGridCell(sheet1Xml, "K" + rowIdx, pMap.get(8));
            }

            sheet1Xml.append("    </row>\n");
            rowIdx++;
        }

        // Blank spacer
        sheet1Xml.append("    <row r=\"").append(rowIdx++).append("\" ht=\"14\" customHeight=\"1\"/>\n");

        // Signatures Row
        int sigRow = rowIdx;
        sheet1Xml.append("    <row r=\"").append(sigRow).append("\" ht=\"24\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"B").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>TIMETABLE COORDINATOR</t></is></c>\n");
        sheet1Xml.append("      <c r=\"F").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>HEAD OF DEPARTMENT (HOD)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"J").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>PRINCIPAL</t></is></c>\n");
        sheet1Xml.append("    </row>\n");
        sigRow++;

        // Signature names row
        sheet1Xml.append("    <row r=\"").append(sigRow).append("\" ht=\"20\" customHeight=\"1\">\n");
        String coordName = tt.getCoordinatorName() != null ? tt.getCoordinatorName() : "Dr. Sivarajan";
        String hodName = tt.getHodName() != null ? tt.getHodName() : "Dr. Vilasini M";
        String princName = tt.getPrincipalName() != null ? tt.getPrincipalName() : "Dr. Pushpa Mohan";
        sheet1Xml.append("      <c r=\"B").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(coordName)).append("</t></is></c>\n");
        sheet1Xml.append("      <c r=\"F").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(hodName)).append("</t></is></c>\n");
        sheet1Xml.append("      <c r=\"J").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(princName)).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        sheet1Xml.append("  </sheetData>\n");
        sheet1Xml.append("  <mergeCells count=\"4\">\n");
        sheet1Xml.append("    <mergeCell ref=\"A1:K1\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A2:K2\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A3:K3\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A4:K4\"/>\n");
        sheet1Xml.append("  </mergeCells>\n");
        sheet1Xml.append("</worksheet>\n");

        // Generate Sheet 2: Detailed List XML
        StringBuilder sheet2Xml = new StringBuilder();
        sheet2Xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sheet2Xml.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sheet2Xml.append("  <cols>\n");
        sheet2Xml.append("    <col min=\"1\" max=\"1\" width=\"8\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"2\" max=\"2\" width=\"14\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"3\" max=\"3\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"4\" max=\"5\" width=\"16\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"6\" max=\"6\" width=\"12\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"7\" max=\"7\" width=\"14\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"8\" max=\"8\" width=\"28\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"9\" max=\"9\" width=\"12\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"10\" max=\"10\" width=\"24\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"11\" max=\"11\" width=\"12\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"12\" max=\"12\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"13\" max=\"13\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"14\" max=\"14\" width=\"18\" customWidth=\"1\"/>\n");
        sheet2Xml.append("  </cols>\n");
        sheet2Xml.append("  <sheetData>\n");

        // Header Row
        sheet2Xml.append("    <row r=\"1\" ht=\"25\" customHeight=\"1\">\n");
        sheet2Xml.append("      <c r=\"A1\" s=\"3\" t=\"inlineStr\"><is><t>Sl.</t></is></c>\n");
        sheet2Xml.append("      <c r=\"B1\" s=\"3\" t=\"inlineStr\"><is><t>Day</t></is></c>\n");
        sheet2Xml.append("      <c r=\"C1\" s=\"3\" t=\"inlineStr\"><is><t>Period</t></is></c>\n");
        sheet2Xml.append("      <c r=\"D1\" s=\"3\" t=\"inlineStr\"><is><t>Start Time</t></is></c>\n");
        sheet2Xml.append("      <c r=\"E1\" s=\"3\" t=\"inlineStr\"><is><t>End Time</t></is></c>\n");
        sheet2Xml.append("      <c r=\"F1\" s=\"3\" t=\"inlineStr\"><is><t>Duration</t></is></c>\n");
        sheet2Xml.append("      <c r=\"G1\" s=\"3\" t=\"inlineStr\"><is><t>Subject Code</t></is></c>\n");
        sheet2Xml.append("      <c r=\"H1\" s=\"3\" t=\"inlineStr\"><is><t>Subject Name</t></is></c>\n");
        sheet2Xml.append("      <c r=\"I1\" s=\"3\" t=\"inlineStr\"><is><t>Type</t></is></c>\n");
        sheet2Xml.append("      <c r=\"J1\" s=\"3\" t=\"inlineStr\"><is><t>Faculty Name</t></is></c>\n");
        sheet2Xml.append("      <c r=\"K1\" s=\"3\" t=\"inlineStr\"><is><t>Semester</t></is></c>\n");
        sheet2Xml.append("      <c r=\"L1\" s=\"3\" t=\"inlineStr\"><is><t>Section</t></is></c>\n");
        sheet2Xml.append("      <c r=\"M1\" s=\"3\" t=\"inlineStr\"><is><t>Batch</t></is></c>\n");
        sheet2Xml.append("      <c r=\"N1\" s=\"3\" t=\"inlineStr\"><is><t>Room / Laboratory</t></is></c>\n");
        sheet2Xml.append("    </row>\n");

        // Sort filtered slots chronologically
        List<TimetableSlot> sortedList = new ArrayList<>(filteredSlots);
        Collections.sort(sortedList, (a, b) -> {
            int dA = UIUtils.getDayOrder(a.getDay());
            int dB = UIUtils.getDayOrder(b.getDay());
            if (dA != dB) return Integer.compare(dA, dB);
            int pA = a.getPeriodIndex() > 0 ? a.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(a.getStartTime());
            int pB = b.getPeriodIndex() > 0 ? b.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(b.getStartTime());
            return Integer.compare(pA, pB);
        });

        int rowNum = 2;
        int slNo = 1;
        for (TimetableSlot s : sortedList) {
            String day = s.getDay() != null ? s.getDay() : "Monday";
            int period = s.getPeriodIndex() > 0 ? s.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(s.getStartTime());
            String start = s.getStartTime() != null ? s.getStartTime() : "08:20 AM";
            String end = s.getEndTime() != null ? s.getEndTime() : "09:00 AM";
            int dur = s.getDuration() > 0 ? s.getDuration() : 1;
            String subCode = s.getSubjectCode() != null ? s.getSubjectCode() : "";
            String subName = s.getSubjectName() != null ? s.getSubjectName() : "Class Session";
            boolean isLab = s.isLab() || "Lab".equalsIgnoreCase(s.getClassType());
            String type = isLab ? "Lab" : "Theory";
            String teacher = s.getTeacherName() != null ? s.getTeacherName() : (s.getFacultyName() != null ? s.getFacultyName() : "Faculty");
            String semVal = tt.getSemester() > 0 ? String.valueOf(tt.getSemester()) : "7";
            String secVal = tt.getSection() != null ? tt.getSection() : "A";
            String batch = s.getBatch() != null && !s.getBatch().trim().isEmpty() ? s.getBatch() : "ALL";
            String room = s.getRoomName() != null ? s.getRoomName() : (s.getRoomNumber() != null ? s.getRoomNumber() : "Room 101");

            sheet2Xml.append("    <row r=\"").append(rowNum).append("\">\n");
            sheet2Xml.append("      <c r=\"A").append(rowNum).append("\" s=\"5\"><v>").append(slNo++).append("</v></c>\n");
            sheet2Xml.append("      <c r=\"B").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(day)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"C").append(rowNum).append("\" s=\"5\"><v>").append(period).append("</v></c>\n");
            sheet2Xml.append("      <c r=\"D").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(start)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"E").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(end)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"F").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(dur).append(" hr(s)").append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"G").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(subCode)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"H").append(rowNum).append("\" s=\"4\" t=\"inlineStr\"><is><t>").append(escapeXml(subName)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"I").append(rowNum).append("\" s=\"").append(isLab ? "6" : "5").append("\" t=\"inlineStr\"><is><t>").append(type).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"J").append(rowNum).append("\" s=\"4\" t=\"inlineStr\"><is><t>").append(escapeXml(teacher)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"K").append(rowNum).append("\" s=\"5\"><v>").append(escapeXml(semVal)).append("</v></c>\n");
            sheet2Xml.append("      <c r=\"L").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(secVal)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"M").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(batch)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"N").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(room)).append("</t></is></c>\n");
            sheet2Xml.append("    </row>\n");
            rowNum++;
        }

        sheet2Xml.append("  </sheetData>\n");
        sheet2Xml.append("</worksheet>\n");

        writeZipPackage(outFile, "Timetable Grid", sheet1Xml.toString(), "Session Details", sheet2Xml.toString());
    }

    private static void generateTeacherWorkbook(File outFile, String teacherName, String facultyId,
                                               String designation, String collegeName, String deptName,
                                               List<TimetableSlot> slots) throws IOException {
        String colName = collegeName != null && !collegeName.trim().isEmpty() ? collegeName.trim() : "HKBK COLLEGE OF ENGINEERING";
        if (colName.startsWith("COLLEGE_") || colName.contains("_")) {
            colName = "HKBK COLLEGE OF ENGINEERING";
        }
        String dName = deptName != null && !deptName.trim().isEmpty() ? deptName.trim() : "DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING";
        if (dName.startsWith("DEP_") || dName.contains("_") || dName.startsWith("DEPT_")) {
            dName = "DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING";
        }
        String desig = designation != null && !designation.trim().isEmpty() ? designation.trim() : "Faculty Member";
        String fId = facultyId != null && !facultyId.trim().isEmpty() ? facultyId.trim() : "N/A";
        String tName = teacherName != null ? teacherName.trim() : "Faculty";

        List<TimetableSlot> slotList = slots != null ? slots : new ArrayList<>();

        // Map teacher slots by Day and Period
        Map<String, Map<Integer, TimetableSlot>> dayMap = new LinkedHashMap<>();
        for (String d : DAYS) {
            dayMap.put(d, new HashMap<>());
        }

        for (TimetableSlot s : slotList) {
            if (s == null) continue;
            String d = s.getDay() != null ? s.getDay().trim() : s.getDayOfWeek();
            if (d == null) d = "Monday";

            for (String stdDay : DAYS) {
                if (stdDay.equalsIgnoreCase(d) || d.toUpperCase(Locale.ROOT).startsWith(stdDay.substring(0, 3).toUpperCase(Locale.ROOT))) {
                    int p = s.getPeriodIndex();
                    if (p <= 0) p = TimetablePdfExporter.deducePeriodNumber(s.getStartTime());
                    if (p >= 1 && p <= 8) {
                        dayMap.get(stdDay).put(p, s);
                    }
                    break;
                }
            }
        }

        // Sheet 1: Teacher Weekly Grid XML
        StringBuilder sheet1Xml = new StringBuilder();
        sheet1Xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sheet1Xml.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sheet1Xml.append("  <cols>\n");
        sheet1Xml.append("    <col min=\"1\" max=\"1\" width=\"16\" customWidth=\"1\"/>\n");
        sheet1Xml.append("    <col min=\"2\" max=\"11\" width=\"22\" customWidth=\"1\"/>\n");
        sheet1Xml.append("  </cols>\n");
        sheet1Xml.append("  <sheetData>\n");

        // Row 1: College Header
        sheet1Xml.append("    <row r=\"1\" ht=\"25\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A1\" s=\"1\" t=\"inlineStr\"><is><t>").append(escapeXml(colName.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 2: Department Header
        sheet1Xml.append("    <row r=\"2\" ht=\"20\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A2\" s=\"2\" t=\"inlineStr\"><is><t>").append(escapeXml(dName.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 3: Title
        sheet1Xml.append("    <row r=\"3\" ht=\"18\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A3\" s=\"2\" t=\"inlineStr\"><is><t>FACULTY ACADEMIC SCHEDULE: ").append(escapeXml(tName.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 4: Subtitle Details
        sheet1Xml.append("    <row r=\"4\" ht=\"18\" customHeight=\"1\">\n");
        String meta = "Designation: " + desig + "  •  Faculty ID: " + fId + "  •  Academic Year: 2026-27  •  W.E.F.: 01-08-2026";
        sheet1Xml.append("      <c r=\"A4\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(meta)).append("</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        // Row 5: Blank spacer
        sheet1Xml.append("    <row r=\"5\" ht=\"8\" customHeight=\"1\"/>\n");

        // Row 6: Header Row
        sheet1Xml.append("    <row r=\"6\" ht=\"28\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"A6\" s=\"3\" t=\"inlineStr\"><is><t>DAY</t></is></c>\n");
        sheet1Xml.append("      <c r=\"B6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 1&#10;(08:20 - 09:00 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"C6\" s=\"3\" t=\"inlineStr\"><is><t>TEA BREAK&#10;(09:00 - 09:20 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"D6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 2&#10;(09:20 - 10:10 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"E6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 3&#10;(10:10 - 11:00 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"F6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 4&#10;(11:00 - 11:55 AM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"G6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 5&#10;(11:55 - 12:50 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"H6\" s=\"3\" t=\"inlineStr\"><is><t>LUNCH BREAK&#10;(12:50 - 01:40 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"I6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 6&#10;(01:40 - 02:30 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"J6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 7&#10;(02:30 - 03:20 PM)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"K6\" s=\"3\" t=\"inlineStr\"><is><t>PERIOD 8&#10;(03:20 - 04:10 PM)</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        int rowIdx = 7;
        for (String day : DAYS) {
            sheet1Xml.append("    <row r=\"").append(rowIdx).append("\" ht=\"42\" customHeight=\"1\">\n");
            sheet1Xml.append("      <c r=\"A").append(rowIdx).append("\" s=\"3\" t=\"inlineStr\"><is><t>").append(escapeXml(day.toUpperCase(Locale.ROOT))).append("</t></is></c>\n");

            Map<Integer, TimetableSlot> pMap = dayMap.get(day);

            appendTeacherGridCell(sheet1Xml, "B" + rowIdx, pMap.get(1));
            sheet1Xml.append("      <c r=\"C").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>TEA BREAK&#10;20 min</t></is></c>\n");
            appendTeacherGridCell(sheet1Xml, "D" + rowIdx, pMap.get(2));
            appendTeacherGridCell(sheet1Xml, "E" + rowIdx, pMap.get(3));
            appendTeacherGridCell(sheet1Xml, "F" + rowIdx, pMap.get(4));
            appendTeacherGridCell(sheet1Xml, "G" + rowIdx, pMap.get(5));
            sheet1Xml.append("      <c r=\"H").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>LUNCH BREAK&#10;50 min</t></is></c>\n");

            if ("Saturday".equalsIgnoreCase(day)) {
                sheet1Xml.append("      <c r=\"I").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
                sheet1Xml.append("      <c r=\"J").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
                sheet1Xml.append("      <c r=\"K").append(rowIdx).append("\" s=\"7\" t=\"inlineStr\"><is><t>SATURDAY WORKING SCHEDULE&#10;2nd Sat: Mon  •  4th Sat: Tue</t></is></c>\n");
            } else {
                appendTeacherGridCell(sheet1Xml, "I" + rowIdx, pMap.get(6));
                appendTeacherGridCell(sheet1Xml, "J" + rowIdx, pMap.get(7));
                appendTeacherGridCell(sheet1Xml, "K" + rowIdx, pMap.get(8));
            }

            sheet1Xml.append("    </row>\n");
            rowIdx++;
        }

        // Blank spacer
        sheet1Xml.append("    <row r=\"").append(rowIdx++).append("\" ht=\"14\" customHeight=\"1\"/>\n");

        // Signatures Row
        int sigRow = rowIdx;
        sheet1Xml.append("    <row r=\"").append(sigRow).append("\" ht=\"24\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"B").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>FACULTY MEMBER</t></is></c>\n");
        sheet1Xml.append("      <c r=\"E").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>TIMETABLE COORDINATOR</t></is></c>\n");
        sheet1Xml.append("      <c r=\"H").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>HEAD OF DEPARTMENT (HOD)</t></is></c>\n");
        sheet1Xml.append("      <c r=\"K").append(sigRow).append("\" s=\"2\" t=\"inlineStr\"><is><t>PRINCIPAL</t></is></c>\n");
        sheet1Xml.append("    </row>\n");
        sigRow++;

        sheet1Xml.append("    <row r=\"").append(sigRow).append("\" ht=\"20\" customHeight=\"1\">\n");
        sheet1Xml.append("      <c r=\"B").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(tName)).append("</t></is></c>\n");
        sheet1Xml.append("      <c r=\"E").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>Dr. Sivarajan</t></is></c>\n");
        sheet1Xml.append("      <c r=\"H").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>Dr. Vilasini M</t></is></c>\n");
        sheet1Xml.append("      <c r=\"K").append(sigRow).append("\" s=\"5\" t=\"inlineStr\"><is><t>Dr. Pushpa Mohan</t></is></c>\n");
        sheet1Xml.append("    </row>\n");

        sheet1Xml.append("  </sheetData>\n");
        sheet1Xml.append("  <mergeCells count=\"4\">\n");
        sheet1Xml.append("    <mergeCell ref=\"A1:K1\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A2:K2\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A3:K3\"/>\n");
        sheet1Xml.append("    <mergeCell ref=\"A4:K4\"/>\n");
        sheet1Xml.append("  </mergeCells>\n");
        sheet1Xml.append("</worksheet>\n");

        // Sheet 2: Teacher Session Details XML
        StringBuilder sheet2Xml = new StringBuilder();
        sheet2Xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sheet2Xml.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sheet2Xml.append("  <cols>\n");
        sheet2Xml.append("    <col min=\"1\" max=\"1\" width=\"8\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"2\" max=\"2\" width=\"14\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"3\" max=\"3\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"4\" max=\"5\" width=\"16\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"6\" max=\"6\" width=\"12\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"7\" max=\"7\" width=\"14\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"8\" max=\"8\" width=\"28\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"9\" max=\"9\" width=\"12\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"10\" max=\"10\" width=\"14\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"11\" max=\"11\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"12\" max=\"12\" width=\"10\" customWidth=\"1\"/>\n");
        sheet2Xml.append("    <col min=\"13\" max=\"13\" width=\"18\" customWidth=\"1\"/>\n");
        sheet2Xml.append("  </cols>\n");
        sheet2Xml.append("  <sheetData>\n");

        // Header Row
        sheet2Xml.append("    <row r=\"1\" ht=\"25\" customHeight=\"1\">\n");
        sheet2Xml.append("      <c r=\"A1\" s=\"3\" t=\"inlineStr\"><is><t>Sl.</t></is></c>\n");
        sheet2Xml.append("      <c r=\"B1\" s=\"3\" t=\"inlineStr\"><is><t>Day</t></is></c>\n");
        sheet2Xml.append("      <c r=\"C1\" s=\"3\" t=\"inlineStr\"><is><t>Period</t></is></c>\n");
        sheet2Xml.append("      <c r=\"D1\" s=\"3\" t=\"inlineStr\"><is><t>Start Time</t></is></c>\n");
        sheet2Xml.append("      <c r=\"E1\" s=\"3\" t=\"inlineStr\"><is><t>End Time</t></is></c>\n");
        sheet2Xml.append("      <c r=\"F1\" s=\"3\" t=\"inlineStr\"><is><t>Duration</t></is></c>\n");
        sheet2Xml.append("      <c r=\"G1\" s=\"3\" t=\"inlineStr\"><is><t>Subject Code</t></is></c>\n");
        sheet2Xml.append("      <c r=\"H1\" s=\"3\" t=\"inlineStr\"><is><t>Subject Name</t></is></c>\n");
        sheet2Xml.append("      <c r=\"I1\" s=\"3\" t=\"inlineStr\"><is><t>Type</t></is></c>\n");
        sheet2Xml.append("      <c r=\"J1\" s=\"3\" t=\"inlineStr\"><is><t>Semester</t></is></c>\n");
        sheet2Xml.append("      <c r=\"K1\" s=\"3\" t=\"inlineStr\"><is><t>Section</t></is></c>\n");
        sheet2Xml.append("      <c r=\"L1\" s=\"3\" t=\"inlineStr\"><is><t>Batch</t></is></c>\n");
        sheet2Xml.append("      <c r=\"M1\" s=\"3\" t=\"inlineStr\"><is><t>Room / Laboratory</t></is></c>\n");
        sheet2Xml.append("    </row>\n");

        List<TimetableSlot> sortedList = new ArrayList<>(slotList);
        Collections.sort(sortedList, (a, b) -> {
            int dA = UIUtils.getDayOrder(a.getDay());
            int dB = UIUtils.getDayOrder(b.getDay());
            if (dA != dB) return Integer.compare(dA, dB);
            int pA = a.getPeriodIndex() > 0 ? a.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(a.getStartTime());
            int pB = b.getPeriodIndex() > 0 ? b.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(b.getStartTime());
            return Integer.compare(pA, pB);
        });

        int rowNum = 2;
        int slNo = 1;
        for (TimetableSlot s : sortedList) {
            String day = s.getDay() != null ? s.getDay() : "Monday";
            int period = s.getPeriodIndex() > 0 ? s.getPeriodIndex() : TimetablePdfExporter.deducePeriodNumber(s.getStartTime());
            String start = s.getStartTime() != null ? s.getStartTime() : "08:20 AM";
            String end = s.getEndTime() != null ? s.getEndTime() : "09:00 AM";
            int dur = s.getDuration() > 0 ? s.getDuration() : 1;
            String subCode = s.getSubjectCode() != null ? s.getSubjectCode() : "";
            String subName = s.getSubjectName() != null ? s.getSubjectName() : "Class Session";
            boolean isLab = s.isLab() || "Lab".equalsIgnoreCase(s.getClassType());
            String type = isLab ? "Lab" : "Theory";
            String secVal = s.getSectionName() != null ? s.getSectionName() : (s.getSectionId() != null ? s.getSectionId() : "A");
            String batch = s.getBatch() != null && !s.getBatch().trim().isEmpty() ? s.getBatch() : "ALL";
            String room = s.getRoomName() != null ? s.getRoomName() : (s.getRoomNumber() != null ? s.getRoomNumber() : "Room 101");

            sheet2Xml.append("    <row r=\"").append(rowNum).append("\">\n");
            sheet2Xml.append("      <c r=\"A").append(rowNum).append("\" s=\"5\"><v>").append(slNo++).append("</v></c>\n");
            sheet2Xml.append("      <c r=\"B").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(day)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"C").append(rowNum).append("\" s=\"5\"><v>").append(period).append("</v></c>\n");
            sheet2Xml.append("      <c r=\"D").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(start)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"E").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(end)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"F").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(dur).append(" hr(s)").append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"G").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(subCode)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"H").append(rowNum).append("\" s=\"4\" t=\"inlineStr\"><is><t>").append(escapeXml(subName)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"I").append(rowNum).append("\" s=\"").append(isLab ? "6" : "5").append("\" t=\"inlineStr\"><is><t>").append(type).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"J").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>7th Sem</t></is></c>\n");
            sheet2Xml.append("      <c r=\"K").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(secVal)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"L").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(batch)).append("</t></is></c>\n");
            sheet2Xml.append("      <c r=\"M").append(rowNum).append("\" s=\"5\" t=\"inlineStr\"><is><t>").append(escapeXml(room)).append("</t></is></c>\n");
            sheet2Xml.append("    </row>\n");
            rowNum++;
        }

        sheet2Xml.append("  </sheetData>\n");
        sheet2Xml.append("</worksheet>\n");

        writeZipPackage(outFile, "Faculty Schedule Grid", sheet1Xml.toString(), "Assigned Sessions", sheet2Xml.toString());
    }

    private static void appendGridCell(StringBuilder xml, String cellRef, List<TimetableSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            xml.append("      <c r=\"").append(cellRef).append("\" s=\"5\" t=\"inlineStr\"><is><t>-</t></is></c>\n");
            return;
        }

        if (slots.size() == 1) {
            TimetableSlot s = slots.get(0);
            boolean isLab = s.isLab() || "Lab".equalsIgnoreCase(s.getClassType());
            String sub = s.getSubjectName() != null ? s.getSubjectName() : "Class";
            String teacher = s.getTeacherName() != null ? s.getTeacherName() : (s.getFacultyName() != null ? s.getFacultyName() : "Faculty");
            String room = s.getRoomName() != null ? s.getRoomName() : (s.getRoomNumber() != null ? s.getRoomNumber() : "101");
            String batchTag = (s.getBatch() != null && !s.getBatch().trim().isEmpty() && !s.getBatch().equalsIgnoreCase("ALL"))
                    ? " • " + s.getBatch() : "";
            String badge = isLab ? "[LAB • " + room + batchTag + "]" : "[ROOM " + room + "]";

            String text = sub + "&#10;" + teacher + "&#10;" + badge;
            xml.append("      <c r=\"").append(cellRef).append("\" s=\"").append(isLab ? "6" : "5").append("\" t=\"inlineStr\"><is><t>")
                    .append(escapeXml(text)).append("</t></is></c>\n");
        } else {
            // Multiple parallel batches (e.g. B1 and B2 in parallel)
            StringBuilder combined = new StringBuilder();
            boolean hasLab = false;
            for (int i = 0; i < slots.size(); i++) {
                TimetableSlot s = slots.get(i);
                if (s.isLab() || "Lab".equalsIgnoreCase(s.getClassType())) hasLab = true;
                String sub = s.getSubjectName() != null ? s.getSubjectName() : "Lab";
                String room = s.getRoomName() != null ? s.getRoomName() : "Lab";
                String batch = s.getBatch() != null ? s.getBatch() : "B" + (i + 1);
                if (combined.length() > 0) combined.append("&#10;----------------&#10;");
                combined.append(batch).append(": ").append(sub).append(" [").append(room).append("]");
            }
            xml.append("      <c r=\"").append(cellRef).append("\" s=\"").append(hasLab ? "6" : "5").append("\" t=\"inlineStr\"><is><t>")
                    .append(escapeXml(combined.toString())).append("</t></is></c>\n");
        }
    }

    private static void appendTeacherGridCell(StringBuilder xml, String cellRef, TimetableSlot s) {
        if (s == null) {
            xml.append("      <c r=\"").append(cellRef).append("\" s=\"5\" t=\"inlineStr\"><is><t>-</t></is></c>\n");
            return;
        }

        boolean isLab = s.isLab() || "Lab".equalsIgnoreCase(s.getClassType());
        String sub = s.getSubjectName() != null ? s.getSubjectName() : "Class";
        String sec = s.getSectionName() != null ? s.getSectionName() : (s.getSectionId() != null ? s.getSectionId() : "A");
        String batchTag = (s.getBatch() != null && !s.getBatch().trim().isEmpty() && !s.getBatch().equalsIgnoreCase("ALL"))
                ? " (" + s.getBatch() + ")" : "";
        String room = s.getRoomName() != null ? s.getRoomName() : (s.getRoomNumber() != null ? s.getRoomNumber() : "101");
        String badge = isLab ? "[LAB • " + room + "]" : "[ROOM " + room + "]";

        String text = sub + "&#10;Sec " + sec + batchTag + "&#10;" + badge;
        xml.append("      <c r=\"").append(cellRef).append("\" s=\"").append(isLab ? "6" : "5").append("\" t=\"inlineStr\"><is><t>")
                .append(escapeXml(text)).append("</t></is></c>\n");
    }

    // =========================================================================
    // ZIP PACKAGE PACKAGING
    // =========================================================================

    private static void writeZipPackage(File outFile, String sheet1Name, String sheet1Xml,
                                        String sheet2Name, String sheet2Xml) throws IOException {
        FileOutputStream fos = new FileOutputStream(outFile);
        ZipOutputStream zos = new ZipOutputStream(fos);

        // 1. [Content_Types].xml
        zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
        zos.write(getContentTypesXml().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 2. _rels/.rels
        zos.putNextEntry(new ZipEntry("_rels/.rels"));
        zos.write(getRootRelsXml().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 3. xl/_rels/workbook.xml.rels
        zos.putNextEntry(new ZipEntry("xl/_rels/workbook.xml.rels"));
        zos.write(getWorkbookRelsXml().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 4. xl/workbook.xml
        zos.putNextEntry(new ZipEntry("xl/workbook.xml"));
        zos.write(getWorkbookXml(sheet1Name, sheet2Name).getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 5. xl/styles.xml
        zos.putNextEntry(new ZipEntry("xl/styles.xml"));
        zos.write(getStylesXml().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 6. xl/worksheets/sheet1.xml
        zos.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
        zos.write(sheet1Xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // 7. xl/worksheets/sheet2.xml
        zos.putNextEntry(new ZipEntry("xl/worksheets/sheet2.xml"));
        zos.write(sheet2Xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        zos.finish();
        zos.close();
        fos.close();
    }

    private static String getContentTypesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">\n" +
                "  <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>\n" +
                "  <Default Extension=\"xml\" ContentType=\"application/xml\"/>\n" +
                "  <Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>\n" +
                "  <Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>\n" +
                "  <Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>\n" +
                "  <Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>\n" +
                "</Types>";
    }

    private static String getRootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n" +
                "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>\n" +
                "</Relationships>";
    }

    private static String getWorkbookRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n" +
                "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>\n" +
                "  <Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>\n" +
                "  <Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>\n" +
                "</Relationships>";
    }

    private static String getWorkbookXml(String sheet1Name, String sheet2Name) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">\n" +
                "  <sheets>\n" +
                "    <sheet name=\"" + escapeXml(sheet1Name) + "\" sheetId=\"1\" r:id=\"rId1\"/>\n" +
                "    <sheet name=\"" + escapeXml(sheet2Name) + "\" sheetId=\"2\" r:id=\"rId2\"/>\n" +
                "  </sheets>\n" +
                "</workbook>";
    }

    private static String getStylesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n" +
                "  <fonts count=\"4\">\n" +
                "    <font><sz val=\"10\"/><name val=\"Calibri\"/></font>\n" +
                "    <font><b/><sz val=\"10\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>\n" +
                "    <font><b/><sz val=\"11\"/><color rgb=\"FF0D47A1\"/><name val=\"Calibri\"/></font>\n" +
                "    <font><b/><sz val=\"14\"/><color rgb=\"FF0D47A1\"/><name val=\"Calibri\"/></font>\n" +
                "  </fonts>\n" +
                "  <fills count=\"5\">\n" +
                "    <fill><patternFill patternType=\"none\"/></fill>\n" +
                "    <fill><patternFill patternType=\"gray125\"/></fill>\n" +
                "    <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0D47A1\"/><bgColor indexed=\"64\"/></patternFill></fill>\n" +
                "    <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE0F7FA\"/><bgColor indexed=\"64\"/></patternFill></fill>\n" +
                "    <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF5F5F5\"/><bgColor indexed=\"64\"/></patternFill></fill>\n" +
                "  </fills>\n" +
                "  <borders count=\"2\">\n" +
                "    <border><left/><right/><top/><bottom/><diagonal/></border>\n" +
                "    <border>\n" +
                "      <left style=\"thin\"><color rgb=\"FFB0BEC5\"/></left>\n" +
                "      <right style=\"thin\"><color rgb=\"FFB0BEC5\"/></right>\n" +
                "      <top style=\"thin\"><color rgb=\"FFB0BEC5\"/></top>\n" +
                "      <bottom style=\"thin\"><color rgb=\"FFB0BEC5\"/></bottom>\n" +
                "    </border>\n" +
                "  </borders>\n" +
                "  <cellStyleXfs count=\"1\">\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/>\n" +
                "  </cellStyleXfs>\n" +
                "  <cellXfs count=\"8\">\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>\n" +
                "    <xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"4\" borderId=\"1\" xfId=\"0\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>\n" +
                "  </cellXfs>\n" +
                "</styleSheet>";
    }

    private static String escapeXml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
