package com.campusscheduler.ai.models;

import com.google.firebase.firestore.IgnoreExtraProperties;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@IgnoreExtraProperties
public class MedicalAttendanceClaim implements Serializable {

    public static final String STATUS_SUBMITTED = "SUBMITTED";
    public static final String STATUS_CLARIFICATION_REQUESTED = "CLARIFICATION_REQUESTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    @IgnoreExtraProperties
    public static class Attachment implements Serializable {
        private String fileName;
        private String mimeType;
        private long sizeBytes;
        private String storagePath;
        private String downloadUrl;

        public Attachment() {}

        public Attachment(String fileName, String mimeType, long sizeBytes, String storagePath, String downloadUrl) {
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.storagePath = storagePath;
            this.downloadUrl = downloadUrl;
        }

        public String getFileName() { return fileName; }
        public void setFileName(String fileName) { this.fileName = fileName; }

        public String getMimeType() { return mimeType; }
        public void setMimeType(String mimeType) { this.mimeType = mimeType; }

        public long getSizeBytes() { return sizeBytes; }
        public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

        public String getStoragePath() { return storagePath; }
        public void setStoragePath(String storagePath) { this.storagePath = storagePath; }

        public String getDownloadUrl() { return downloadUrl; }
        public void setDownloadUrl(String downloadUrl) { this.downloadUrl = downloadUrl; }
    }

    @IgnoreExtraProperties
    public static class HistoryEntry implements Serializable {
        private String action;
        private String actorUid;
        private String actorName;
        private String actorRole;
        private String status;
        private String remarks;
        private long timestamp;

        public HistoryEntry() {}

        public HistoryEntry(String action, String actorUid, String actorName, String actorRole,
                            String status, String remarks, long timestamp) {
            this.action = action;
            this.actorUid = actorUid;
            this.actorName = actorName;
            this.actorRole = actorRole;
            this.status = status;
            this.remarks = remarks;
            this.timestamp = timestamp;
        }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }

        public String getActorUid() { return actorUid; }
        public void setActorUid(String actorUid) { this.actorUid = actorUid; }

        public String getActorName() { return actorName; }
        public void setActorName(String actorName) { this.actorName = actorName; }

        public String getActorRole() { return actorRole; }
        public void setActorRole(String actorRole) { this.actorRole = actorRole; }

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }

        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }

        public long getTimestamp() { return timestamp; }
        public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    }

    private String id;
    private String collegeId;
    private String collegeName;
    private String studentUid;
    private String studentName;
    private String studentEmail;
    private String usn;
    private String departmentId;
    private String departmentName;
    private int semester;
    private String semesterLabel;
    private String section;

    private String classTeacherUid;
    private String classTeacherFacultyId;
    private String classTeacherName;
    private String classTeacherEmail;

    private double overallAttendancePct;
    private double lowAttendanceThreshold;
    private List<String> affectedSubjects = new ArrayList<>();

    private String reason;
    private boolean hospitalized;
    private String hospitalName;
    private String admissionDate;
    private String dischargeDate;
    private String absenceStartDate;
    private String absenceEndDate;
    private String returnDate;
    private String additionalExplanation;

    private List<Attachment> attachments = new ArrayList<>();
    private String status;
    private String reviewedByUid;
    private String reviewedByName;
    private long reviewedAt;
    private String teacherRemarks;
    private String rejectionReason;
    private List<HistoryEntry> history = new ArrayList<>();
    private long createdAt;
    private long updatedAt;

    public MedicalAttendanceClaim() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCollegeId() { return collegeId; }
    public void setCollegeId(String collegeId) { this.collegeId = collegeId; }

    public String getCollegeName() { return collegeName; }
    public void setCollegeName(String collegeName) { this.collegeName = collegeName; }

    public String getStudentUid() { return studentUid; }
    public void setStudentUid(String studentUid) { this.studentUid = studentUid; }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public String getStudentEmail() { return studentEmail; }
    public void setStudentEmail(String studentEmail) { this.studentEmail = studentEmail; }

    public String getUsn() { return usn; }
    public void setUsn(String usn) { this.usn = usn; }

    public String getDepartmentId() { return departmentId; }
    public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public int getSemester() { return semester; }
    public void setSemester(int semester) { this.semester = semester; }

    public String getSemesterLabel() { return semesterLabel; }
    public void setSemesterLabel(String semesterLabel) { this.semesterLabel = semesterLabel; }

    public String getSection() { return section; }
    public void setSection(String section) { this.section = section; }

    public String getClassTeacherUid() { return classTeacherUid; }
    public void setClassTeacherUid(String classTeacherUid) { this.classTeacherUid = classTeacherUid; }

    public String getClassTeacherFacultyId() { return classTeacherFacultyId; }
    public void setClassTeacherFacultyId(String classTeacherFacultyId) { this.classTeacherFacultyId = classTeacherFacultyId; }

    public String getClassTeacherName() { return classTeacherName; }
    public void setClassTeacherName(String classTeacherName) { this.classTeacherName = classTeacherName; }

    public String getClassTeacherEmail() { return classTeacherEmail; }
    public void setClassTeacherEmail(String classTeacherEmail) { this.classTeacherEmail = classTeacherEmail; }

    public double getOverallAttendancePct() { return overallAttendancePct; }
    public void setOverallAttendancePct(double overallAttendancePct) { this.overallAttendancePct = overallAttendancePct; }

    public double getLowAttendanceThreshold() { return lowAttendanceThreshold; }
    public void setLowAttendanceThreshold(double lowAttendanceThreshold) { this.lowAttendanceThreshold = lowAttendanceThreshold; }

    public List<String> getAffectedSubjects() { return affectedSubjects; }
    public void setAffectedSubjects(List<String> affectedSubjects) {
        this.affectedSubjects = affectedSubjects != null ? affectedSubjects : new ArrayList<>();
    }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public boolean isHospitalized() { return hospitalized; }
    public void setHospitalized(boolean hospitalized) { this.hospitalized = hospitalized; }

    public String getHospitalName() { return hospitalName; }
    public void setHospitalName(String hospitalName) { this.hospitalName = hospitalName; }

    public String getAdmissionDate() { return admissionDate; }
    public void setAdmissionDate(String admissionDate) { this.admissionDate = admissionDate; }

    public String getDischargeDate() { return dischargeDate; }
    public void setDischargeDate(String dischargeDate) { this.dischargeDate = dischargeDate; }

    public String getAbsenceStartDate() { return absenceStartDate; }
    public void setAbsenceStartDate(String absenceStartDate) { this.absenceStartDate = absenceStartDate; }

    public String getAbsenceEndDate() { return absenceEndDate; }
    public void setAbsenceEndDate(String absenceEndDate) { this.absenceEndDate = absenceEndDate; }

    public String getReturnDate() { return returnDate; }
    public void setReturnDate(String returnDate) { this.returnDate = returnDate; }

    public String getAdditionalExplanation() { return additionalExplanation; }
    public void setAdditionalExplanation(String additionalExplanation) { this.additionalExplanation = additionalExplanation; }

    public List<Attachment> getAttachments() { return attachments; }
    public void setAttachments(List<Attachment> attachments) {
        this.attachments = attachments != null ? attachments : new ArrayList<>();
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getReviewedByUid() { return reviewedByUid; }
    public void setReviewedByUid(String reviewedByUid) { this.reviewedByUid = reviewedByUid; }

    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String reviewedByName) { this.reviewedByName = reviewedByName; }

    public long getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(long reviewedAt) { this.reviewedAt = reviewedAt; }

    public String getTeacherRemarks() { return teacherRemarks; }
    public void setTeacherRemarks(String teacherRemarks) { this.teacherRemarks = teacherRemarks; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public List<HistoryEntry> getHistory() { return history; }
    public void setHistory(List<HistoryEntry> history) {
        this.history = history != null ? history : new ArrayList<>();
    }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
}
