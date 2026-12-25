package com.campusscheduler.ai.models;

import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.PropertyName;

import java.io.Serializable;
import java.util.List;

@IgnoreExtraProperties
public class NotificationItem implements Serializable {
    private String id;
    private String announcementId;
    private String title;
    private String message;
    private String type;
    private String category;
    private String collegeId;
    private String departmentId;
    private String recipientRole;
    private List<String> targetCollegeIds;
    private List<String> targetRoles;
    private List<String> customUserEmails;
    private String senderRole;
    private String senderName;
    private String targetType;
    private String targetId;
    private String targetRoute;
    private String timestamp;
    private long createdAt;

    @Exclude
    private boolean read;

    public NotificationItem() {}

    public NotificationItem(String id, String title, String message, String type, String collegeId, String departmentId, String recipientRole, String timestamp) {
        this.id = id;
        this.title = title;
        this.message = message;
        this.type = type;
        this.category = type;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.recipientRole = recipientRole;
        this.timestamp = timestamp;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getAnnouncementId() { return announcementId; }
    public void setAnnouncementId(String announcementId) { this.announcementId = announcementId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getCategory() { return category != null ? category : type; }
    public void setCategory(String category) { this.category = category; }

    public String getCollegeId() { return collegeId; }
    public void setCollegeId(String collegeId) { this.collegeId = collegeId; }

    public String getDepartmentId() { return departmentId; }
    public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }

    public String getRecipientRole() { return recipientRole; }
    public void setRecipientRole(String recipientRole) { this.recipientRole = recipientRole; }

    public List<String> getTargetCollegeIds() { return targetCollegeIds; }
    public void setTargetCollegeIds(List<String> targetCollegeIds) { this.targetCollegeIds = targetCollegeIds; }

    public List<String> getTargetRoles() { return targetRoles; }
    public void setTargetRoles(List<String> targetRoles) { this.targetRoles = targetRoles; }

    public List<String> getCustomUserEmails() { return customUserEmails; }
    public void setCustomUserEmails(List<String> customUserEmails) { this.customUserEmails = customUserEmails; }

    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }

    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }

    @PropertyName("timestamp")
    public Object getTimestampRaw() { return timestamp; }

    @PropertyName("timestamp")
    public void setTimestamp(Object ts) {
        if (ts instanceof Number) {
            long ms = ((Number) ts).longValue();
            this.timestamp = String.valueOf(ms);
            if (this.createdAt <= 0) this.createdAt = ms;
        } else if (ts != null) {
            this.timestamp = ts.toString();
        }
    }

    @Exclude
    public String getTimestamp() { return timestamp != null ? timestamp : "Just now"; }

    @Exclude
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    @Exclude
    public void setTimestamp(long timestampMs) {
        this.timestamp = String.valueOf(timestampMs);
        this.createdAt = timestampMs;
    }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    @Exclude
    public boolean isRead() { return read; }
    @Exclude
    public void setRead(boolean read) { this.read = read; }

    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }

    public String getTargetId() { return targetId; }
    public void setTargetId(String targetId) { this.targetId = targetId; }

    public String getTargetRoute() { return targetRoute; }
    public void setTargetRoute(String targetRoute) { this.targetRoute = targetRoute; }
}
