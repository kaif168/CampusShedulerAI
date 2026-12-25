package com.campusscheduler.ai.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.widget.ImageView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.ClassSession;
import com.campusscheduler.ai.models.NotificationItem;
import com.campusscheduler.ai.models.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Shared cross-platform helper mirroring CampusSchedulerAI Website platformService.ts schemas.
 * Ensures Announcements, UserNotifications, Governance Audit Logs, Subscription Plans, and
 * College Payments work seamlessly between Web & Android against campusschedulerai-pro.
 */
public class PlatformSyncHelper {

    public static final String OFFICIAL_CONTACT_PHONE = "6363351710";
    public static final String DEFAULT_UPI_ID = "6363351710@ybl";
    public static final String DEFAULT_UPI_PAYEE = "CampusSchedulerAI";

    public static long computeExpiryMsForBillingCycle(long activatedAt, String billingCycle) {
        String c = billingCycle != null ? billingCycle.trim().toUpperCase(Locale.ROOT) : "ANNUAL";
        long dayMs = 24L * 60L * 60L * 1000L;
        if (c.contains("MONTH") && !c.contains("6") && !c.contains("HALF")) return activatedAt + 30L * dayMs;
        if (c.contains("QUARTER") || c.contains("3")) return activatedAt + 90L * dayMs;
        if (c.contains("HALF") || c.contains("SEMESTER") || c.contains("6")) return activatedAt + 180L * dayMs;
        return activatedAt + 365L * dayMs;
    }

    public static String normalizeRole(String role) {
        if (role == null) return "";
        String upper = role.trim().toUpperCase(Locale.ROOT);
        if ("ADMIN".equals(upper) || "HOD".equals(upper)) return "COLLEGE_ADMIN";
        if ("FACULTY".equals(upper)) return "TEACHER";
        if ("OWNER".equals(upper)) return "OFFICIAL_OWNER";
        return upper;
    }

    public static String formatTimestamp(long millis) {
        if (millis <= 0) return "Just now";
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(millis));
    }

    public static long parseTimestampObj(Object raw) {
        if (raw == null) return 0L;
        if (raw instanceof Number) return ((Number) raw).longValue();
        if (raw instanceof Timestamp) return ((Timestamp) raw).toDate().getTime();
        if (raw instanceof Date) return ((Date) raw).getTime();
        String s = raw.toString().trim();
        if (s.matches("\\d+")) {
            try {
                return Long.parseLong(s);
            } catch (Exception ignored) {}
        }
        return 0L;
    }

    public static long safeLong(DocumentSnapshot doc, String... keys) {
        if (doc == null || keys == null) return 0L;
        for (String key : keys) {
            if (key == null) continue;
            Object val = doc.get(key);
            long parsed = parseTimestampObj(val);
            if (parsed > 0) return parsed;
        }
        return 0L;
    }

    public static String safeString(DocumentSnapshot doc, String... keys) {
        if (doc == null || keys == null) return null;
        for (String key : keys) {
            if (key == null) continue;
            Object val = doc.get(key);
            if (val != null) {
                String s = val.toString().trim();
                if (!s.isEmpty()) return s;
            }
        }
        return null;
    }

    public static List<String> safeStringList(DocumentSnapshot doc, String... keys) {
        List<String> out = new ArrayList<>();
        if (doc == null || keys == null) return out;
        for (String key : keys) {
            Object val = doc.get(key);
            if (val instanceof List<?>) {
                for (Object item : (List<?>) val) {
                    if (item != null) {
                        String s = item.toString().trim();
                        if (!s.isEmpty()) out.add(s);
                    }
                }
                if (!out.isEmpty()) return out;
            } else if (val instanceof String) {
                for (String part : ((String) val).split(",")) {
                    String s = part.trim();
                    if (!s.isEmpty()) out.add(s);
                }
                if (!out.isEmpty()) return out;
            }
        }
        return out;
    }

    public static NotificationItem buildSafeNotificationItem(DocumentSnapshot doc) {
        if (doc == null) return null;
        NotificationItem item = new NotificationItem();
        String docId = safeString(doc, "id");
        item.setId(docId != null ? docId : doc.getId());
        item.setAnnouncementId(safeString(doc, "announcementId"));
        String title = safeString(doc, "title", "subject", "updateType");
        item.setTitle(title != null ? title : "Campus Notification");
        String msg = safeString(doc, "message", "releaseNotes", "description", "body");
        item.setMessage(msg != null ? msg : "");
        String type = safeString(doc, "type", "updateType", "updateTypeCode", "category");
        item.setType(type != null ? type : "GENERAL");
        String cat = safeString(doc, "category", "updateTypeCode", "type");
        item.setCategory(cat != null ? cat : "GENERAL");
        item.setCollegeId(safeString(doc, "collegeId", "targetCollegeId"));
        item.setDepartmentId(safeString(doc, "departmentId"));
        item.setRecipientRole(safeString(doc, "recipientRole"));
        item.setSenderRole(safeString(doc, "senderRole", "publishedByRole"));
        item.setSenderName(safeString(doc, "senderName", "publishedByName", "publishedByEmail"));
        item.setTargetType(safeString(doc, "targetType"));
        item.setTargetId(safeString(doc, "targetId"));
        item.setTargetRoute(safeString(doc, "targetRoute"));
        List<String> targetColleges = safeStringList(doc, "targetCollegeIds");
        if (!targetColleges.isEmpty()) item.setTargetCollegeIds(targetColleges);
        List<String> targetRoles = safeStringList(doc, "targetRoles");
        if (!targetRoles.isEmpty()) item.setTargetRoles(targetRoles);
        List<String> emails = safeStringList(doc, "customUserEmails", "customEmails");
        if (!emails.isEmpty()) item.setCustomUserEmails(emails);
        long ts = safeLong(doc, "createdAt", "timestamp");
        item.setTimestamp(ts > 0 ? ts : System.currentTimeMillis());
        return item;
    }

    public static long parseTimestampMs(NotificationItem item) {
        if (item == null) return 0L;
        if (item.getCreatedAt() > 0) return item.getCreatedAt();
        String ts = item.getTimestamp();
        if (ts != null && ts.trim().matches("\\d+")) {
            try {
                return Long.parseLong(ts.trim());
            } catch (Exception ignored) {}
        }
        return 0L;
    }

    public static boolean doesNotificationMatchUser(DocumentSnapshot doc, User user) {
        if (doc == null || user == null) return false;
        String userRole = normalizeRole(user.getRole());
        String userCollegeId = user.getCollegeId() != null ? user.getCollegeId().trim() : "";
        String userEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase(Locale.ROOT) : "";

        // Private single-user targeted alert (profile approvals, feedback status updates)
        String targetUid = safeString(doc, "targetUserUid");
        if (targetUid != null && !targetUid.isEmpty()) {
            return user.getUid() != null && targetUid.equals(user.getUid().trim());
        }

        // Owners only see global announcements, platformUpdates, or items targeted at OFFICIAL_OWNER
        if ("OFFICIAL_OWNER".equals(userRole)) {
            List<String> tRoles = safeStringList(doc, "targetRoles");
            String recRole = safeString(doc, "recipientRole");
            String scope = safeString(doc, "audienceScope", "targetAudience");
            String cid = safeString(doc, "collegeId");
            String annId = safeString(doc, "announcementId");
            boolean explicitOwner = "OFFICIAL_OWNER".equals(normalizeRole(recRole))
                    || "ALL".equalsIgnoreCase(recRole);
            for (String r : tRoles) {
                String nr = normalizeRole(r);
                if ("OFFICIAL_OWNER".equals(nr) || "ALL".equals(nr) || "ALL_USERS".equals(nr)) {
                    explicitOwner = true;
                    break;
                }
            }
            boolean globalBroadcast = "ALL_COLLEGES".equalsIgnoreCase(scope)
                    || "ALL_COLLEGES".equalsIgnoreCase(cid)
                    || "GLOBAL".equalsIgnoreCase(cid)
                    || (annId != null && !annId.isEmpty())
                    || (doc.getReference().getParent().getId().equals("announcements")
                        || doc.getReference().getParent().getId().equals("platformUpdates"));
            return explicitOwner || globalBroadcast;
        }

        // Custom emails targeting
        List<String> rawEmails = safeStringList(doc, "customUserEmails", "customEmails");
        if (!rawEmails.isEmpty()) {
            for (String em : rawEmails) {
                if (userEmail.equals(em.trim().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
            return false;
        }

        // College match check
        String scope = safeString(doc, "audienceScope", "targetAudience");
        boolean collegeMatches = "ALL_COLLEGES".equalsIgnoreCase(scope);
        if (!collegeMatches) {
            List<String> targetColleges = safeStringList(doc, "targetCollegeIds");
            if (!targetColleges.isEmpty()) {
                for (String val : targetColleges) {
                    if ("ALL".equalsIgnoreCase(val) || "ALL_COLLEGES".equalsIgnoreCase(val)
                            || val.equalsIgnoreCase(userCollegeId)) {
                        collegeMatches = true;
                        break;
                    }
                }
            } else {
                String cId = safeString(doc, "collegeId");
                String tcId = safeString(doc, "targetCollegeId");
                if ((cId == null || cId.isEmpty() || "ALL".equalsIgnoreCase(cId) || "ALL_COLLEGES".equalsIgnoreCase(cId)
                        || "GLOBAL".equalsIgnoreCase(cId) || cId.equalsIgnoreCase(userCollegeId))
                        && (tcId == null || tcId.isEmpty() || tcId.equalsIgnoreCase(userCollegeId))) {
                    collegeMatches = true;
                }
            }
        }
        if (!collegeMatches) return false;

        // Role match check
        List<String> rolesList = safeStringList(doc, "targetRoles");
        if (!rolesList.isEmpty()) {
            for (String r : rolesList) {
                String normTarget = normalizeRole(r);
                if ("ALL".equals(normTarget) || "ALL_USERS".equals(normTarget) || normTarget.equals(userRole)) {
                    return true;
                }
            }
            return false;
        }

        String recipientRole = safeString(doc, "recipientRole");
        if (recipientRole == null || recipientRole.isEmpty()
                || "ALL".equalsIgnoreCase(recipientRole)
                || "ALL_USERS".equalsIgnoreCase(recipientRole)) {
            return true;
        }
        return normalizeRole(recipientRole).equals(userRole);
    }

    public static void writeAuditLog(String action, String actorUid, String actorEmail,
                                     String targetType, String targetId, String targetLabel, String details) {
        long now = System.currentTimeMillis();
        String logId = "AUDIT_" + now + "_" + ((int) (Math.random() * 900 + 100));
        Map<String, Object> log = new HashMap<>();
        log.put("id", logId);
        log.put("action", action);
        log.put("actorUid", actorUid != null ? actorUid : "OWNER");
        log.put("actorEmail", actorEmail != null ? actorEmail : "owner@campusscheduler.ai");
        log.put("targetType", targetType);
        log.put("targetId", targetId);
        log.put("targetLabel", targetLabel);
        log.put("details", details);
        log.put("createdAt", now);
        FirebaseHelper.getOwnerAuditLogsRef().document(logId).set(log);
    }

    public interface PublishCallback {
        void onResult(boolean success, int targetCollegeCount, String message);
    }

    public static void publishOwnerAnnouncement(
            String title,
            String message,
            String category,
            String audienceScope,
            String specificCollegeId,
            String specificCollegeName,
            String audiencePreset,
            List<String> targetRoles,
            List<String> customEmails,
            User owner,
            PublishCallback callback) {

        long now = System.currentTimeMillis();
        String annId = "ANN_" + now;
        String publisherUid = owner != null && owner.getUid() != null ? owner.getUid() : "OFFICIAL_OWNER";
        String publisherEmail = owner != null && owner.getEmail() != null ? owner.getEmail() : "owner@campusscheduler.ai";
        String publisherName = owner != null && owner.getName() != null ? owner.getName() : "Official Owner";

        FirebaseFirestore db = FirebaseHelper.getFirestore();

        db.collection("colleges").get().addOnSuccessListener(collegeSnap -> {
            List<String> collegeIds = new ArrayList<>();
            if ("SPECIFIC_COLLEGE".equalsIgnoreCase(audienceScope) && specificCollegeId != null && !specificCollegeId.trim().isEmpty()) {
                collegeIds.add(specificCollegeId.trim());
            } else {
                for (DocumentSnapshot d : collegeSnap.getDocuments()) {
                    String cid = d.getString("id");
                    if (cid == null || cid.trim().isEmpty()) cid = d.getId();
                    Boolean deleted = d.getBoolean("deleted");
                    if (Boolean.TRUE.equals(deleted)) continue;
                    collegeIds.add(cid);
                }
            }

            List<String> cleanRoles = new ArrayList<>();
            if (targetRoles != null && !targetRoles.isEmpty()) {
                cleanRoles.addAll(targetRoles);
            } else {
                cleanRoles.addAll(Arrays.asList("COLLEGE_ADMIN", "TEACHER", "STUDENT"));
            }

            String primaryRole = cleanRoles.size() == 1 ? cleanRoles.get(0) : "ALL";
            List<String> cleanCustom = customEmails != null ? customEmails : new ArrayList<>();

            WriteBatch batch = db.batch();

            // 1. Canonical announcement doc
            Map<String, Object> annDoc = new HashMap<>();
            annDoc.put("id", annId);
            annDoc.put("title", title);
            annDoc.put("message", message);
            annDoc.put("category", category);
            annDoc.put("audienceScope", audienceScope);
            if ("SPECIFIC_COLLEGE".equalsIgnoreCase(audienceScope)) {
                annDoc.put("targetCollegeId", specificCollegeId);
                annDoc.put("targetCollegeName", specificCollegeName);
            }
            annDoc.put("targetRoles", cleanRoles);
            annDoc.put("audiencePreset", audiencePreset);
            annDoc.put("customEmails", cleanCustom);
            annDoc.put("publishedByUid", publisherUid);
            annDoc.put("publishedByEmail", publisherEmail);
            annDoc.put("publishedByName", publisherName);
            annDoc.put("createdAt", now);
            annDoc.put("active", true);
            batch.set(FirebaseHelper.getAnnouncementsRef().document(annId), annDoc);

            // 2. Mirror to platformUpdates
            Map<String, Object> updateDoc = new HashMap<>();
            updateDoc.put("id", annId);
            updateDoc.put("announcementId", annId);
            updateDoc.put("title", title);
            updateDoc.put("message", message);
            updateDoc.put("type", category);
            updateDoc.put("category", category);
            updateDoc.put("audienceScope", audienceScope);
            updateDoc.put("targetAudience", audienceScope);
            updateDoc.put("audiencePreset", audiencePreset);
            updateDoc.put("targetRoles", cleanRoles);
            updateDoc.put("customUserEmails", cleanCustom);
            if ("SPECIFIC_COLLEGE".equalsIgnoreCase(audienceScope)) {
                updateDoc.put("targetCollegeId", specificCollegeId);
                updateDoc.put("targetCollegeName", specificCollegeName);
            }
            updateDoc.put("publishedByUid", publisherUid);
            updateDoc.put("publishedByName", publisherName);
            updateDoc.put("createdAt", now);
            batch.set(FirebaseHelper.getPlatformUpdatesRef().document(annId), updateDoc);

            // 3. Global fallback notification + per-college notification fan-out
            Set<String> uniqueColleges = new HashSet<>(collegeIds);
            if (!"SPECIFIC_COLLEGE".equalsIgnoreCase(audienceScope)) {
                Map<String, Object> globalNotif = new HashMap<>();
                String gId = "NOTIF_" + annId + "_GLOBAL";
                globalNotif.put("id", gId);
                globalNotif.put("announcementId", annId);
                globalNotif.put("title", title);
                globalNotif.put("message", message);
                globalNotif.put("type", category);
                globalNotif.put("category", category);
                globalNotif.put("collegeId", "ALL");
                globalNotif.put("targetCollegeIds", new ArrayList<>(uniqueColleges));
                globalNotif.put("recipientRole", primaryRole);
                globalNotif.put("targetRoles", cleanRoles);
                globalNotif.put("audiencePreset", audiencePreset);
                globalNotif.put("customUserEmails", cleanCustom);
                globalNotif.put("senderRole", "OFFICIAL_OWNER");
                globalNotif.put("senderName", publisherName);
                globalNotif.put("timestamp", String.valueOf(now));
                globalNotif.put("createdAt", now);
                batch.set(FirebaseHelper.getNotificationsRef().document(gId), globalNotif);
            }

            for (String cid : uniqueColleges) {
                String nId = "NOTIF_" + annId + "_" + cid;
                Map<String, Object> cNotif = new HashMap<>();
                cNotif.put("id", nId);
                cNotif.put("announcementId", annId);
                cNotif.put("title", title);
                cNotif.put("message", message);
                cNotif.put("type", category);
                cNotif.put("category", category);
                cNotif.put("collegeId", cid);
                cNotif.put("targetCollegeIds", Collections.singletonList(cid));
                cNotif.put("recipientRole", primaryRole);
                cNotif.put("targetRoles", cleanRoles);
                cNotif.put("audiencePreset", audiencePreset);
                cNotif.put("customUserEmails", cleanCustom);
                cNotif.put("senderRole", "OFFICIAL_OWNER");
                cNotif.put("senderName", publisherName);
                cNotif.put("timestamp", String.valueOf(now));
                cNotif.put("createdAt", now);
                batch.set(FirebaseHelper.getNotificationsRef().document(nId), cNotif);

                String upCat = category != null ? category.toUpperCase(Locale.ROOT) : "";
                String lowTitle = title != null ? title.toLowerCase(Locale.ROOT) : "";
                boolean isSubNotice = upCat.contains("SUBSCRIPTION") || lowTitle.contains("subscription") || lowTitle.contains("renewal");
                if (isSubNotice && cleanRoles.contains("COLLEGE_ADMIN")) {
                    Map<String, Object> colNotice = new HashMap<>();
                    colNotice.put("subscriptionNoticeTitle", title);
                    colNotice.put("subscriptionNoticeMessage", message);
                    colNotice.put("subscriptionNoticeType", upCat.isEmpty() ? "SUBSCRIPTION_EXPIRING" : upCat);
                    colNotice.put("subscriptionNoticeAt", now);
                    batch.set(FirebaseHelper.getCollegesRef().document(cid), colNotice, SetOptions.merge());
                }
            }

            batch.commit().addOnSuccessListener(unused -> {
                writeAuditLog(
                        "PUBLISH_ANNOUNCEMENT",
                        publisherUid,
                        publisherEmail,
                        "ANNOUNCEMENT",
                        annId,
                        title,
                        "Published " + category + " to " + audiencePreset + " (" + uniqueColleges.size() + " college targets)"
                );
                if (callback != null) {
                    callback.onResult(true, uniqueColleges.size(), "Broadcast delivered to " + uniqueColleges.size() + " college(s).");
                }
            }).addOnFailureListener(e -> {
                if (callback != null) {
                    callback.onResult(false, 0, e.getMessage());
                }
            });
        }).addOnFailureListener(e -> {
            if (callback != null) {
                callback.onResult(false, 0, e.getMessage());
            }
        });
    }

    public interface MarkReadCallback {
        void onComplete(boolean success, String errorMessage);
    }

    public static void markNotificationRead(User user, NotificationItem item) {
        markNotificationRead(user, item, null);
    }

    public static void markNotificationRead(User user, NotificationItem item, MarkReadCallback callback) {
        if (user == null || item == null) {
            if (callback != null) callback.onComplete(false, "Missing user session or notification item.");
            return;
        }
        String uid = user.getUid();
        if (uid == null || uid.trim().isEmpty()) {
            if (callback != null) callback.onComplete(false, "Authenticated user UID is missing.");
            return;
        }
        String keyId = item.getAnnouncementId() != null && !item.getAnnouncementId().trim().isEmpty()
                ? item.getAnnouncementId().trim()
                : (item.getId() != null ? item.getId().trim() : "");
        if (keyId.isEmpty()) {
            if (callback != null) callback.onComplete(false, "Notification ID is missing.");
            return;
        }
        if (keyId.length() > 120) keyId = keyId.substring(0, 120);

        String docId = (uid + "_" + keyId).replaceAll("[^a-zA-Z0-9_-]", "_");
        if (docId.length() > 120) docId = docId.substring(0, 120);

        Map<String, Object> data = new HashMap<>();
        data.put("id", docId);
        data.put("userUid", uid);
        data.put("notificationId", keyId);
        data.put("read", true);
        data.put("readAt", System.currentTimeMillis());

        final String primaryKey = keyId;
        FirebaseHelper.getUserNotificationsRef().document(docId).set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    // Also mirror canonical doc id if announcementId != item.getId()
                    if (item.getId() != null && !item.getId().trim().isEmpty() && !primaryKey.equals(item.getId().trim())) {
                        String altKey = item.getId().trim();
                        if (altKey.length() > 120) altKey = altKey.substring(0, 120);
                        String altDocId = (uid + "_" + altKey).replaceAll("[^a-zA-Z0-9_-]", "_");
                        if (altDocId.length() > 120) altDocId = altDocId.substring(0, 120);
                        Map<String, Object> altData = new HashMap<>(data);
                        altData.put("id", altDocId);
                        altData.put("notificationId", altKey);
                        FirebaseHelper.getUserNotificationsRef().document(altDocId).set(altData, SetOptions.merge());
                    }
                    if (callback != null) callback.onComplete(true, null);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) {
                        callback.onComplete(false, e.getMessage() != null ? e.getMessage() : "Firestore write failed");
                    }
                });
    }

    public static int deducePeriodNumber(String startTime) {
        if (startTime == null || startTime.trim().isEmpty()) return 0;
        String s = startTime.trim();
        if (s.contains("8:20")) return 1;
        if (s.contains("9:20")) return 2;
        if (s.contains("10:10")) return 3;
        if (s.contains("11:00")) return 4;
        if (s.contains("11:55")) return 5;
        if (s.contains("1:40") || s.contains("13:40")) return 6;
        if (s.contains("2:30") || s.contains("14:30")) return 7;
        if (s.contains("3:20") || s.contains("15:20")) return 8;
        int mins = UIUtils.parseTimeToMinutes(s);
        if (mins >= 490 && mins < 550) return 1;
        if (mins >= 550 && mins < 610) return 2;
        if (mins >= 610 && mins < 660) return 3;
        if (mins >= 660 && mins < 715) return 4;
        if (mins >= 715 && mins < 775) return 5;
        if (mins >= 810 && mins < 870) return 6;
        if (mins >= 870 && mins < 920) return 7;
        if (mins >= 920) return 8;
        return 0;
    }

    public static List<Integer> expandSessionPeriodNumbers(ClassSession cs) {
        List<Integer> list = new ArrayList<>();
        if (cs == null) return list;
        int startP = deducePeriodNumber(cs.getStartTime());
        if (startP <= 0) return list;
        int startMin = UIUtils.parseTimeToMinutes(cs.getStartTime());
        int endMin = UIUtils.parseTimeToMinutes(cs.getEndTime());
        int spanMin = endMin > startMin ? (endMin - startMin) : 0;
        list.add(startP);
        // Only expand a single row across 2 hours if actual clock span covers >= 75 mins
        if (spanMin >= 75 && startP < 8 && startP != 1 && startP != 5) {
            list.add(startP + 1);
        }
        return list;
    }

    /**
     * Computes weekly faculty teaching hours without double-counting split 2-hour lab docs
     * or parallel B1/B2 slots taught simultaneously.
     */
    public static int computeFacultyWorkloadHours(List<ClassSession> sessions) {
        if (sessions == null || sessions.isEmpty()) return 0;
        Set<String> occupiedSlots = new HashSet<>();
        for (ClassSession s : sessions) {
            if (s == null) continue;
            String day = s.getDayOfWeek() != null ? s.getDayOfWeek().trim().toLowerCase(Locale.ROOT) : "monday";
            List<Integer> periods = expandSessionPeriodNumbers(s);
            if (periods.isEmpty()) {
                String start = s.getStartTime() != null ? s.getStartTime().trim() : "";
                String sub = s.getSubjectName() != null ? s.getSubjectName().trim() : "";
                occupiedSlots.add(day + "__" + start + "__" + sub);
            } else {
                for (int p : periods) {
                    occupiedSlots.add(day + "__P" + p);
                }
            }
        }
        return occupiedSlots.size();
    }

    public static boolean bindQrBitmap(ImageView iv, String dataUrl) {
        if (iv == null) return false;
        if (dataUrl != null && dataUrl.startsWith("data:image")) {
            try {
                int comma = dataUrl.indexOf(',');
                if (comma > 0) {
                    String b64 = dataUrl.substring(comma + 1);
                    byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp != null) {
                        iv.setImageBitmap(bmp);
                        return true;
                    }
                }
            } catch (Exception ignored) {}
        }
        iv.setImageResource(R.drawable.official_payment_qr);
        return false;
    }

    public static String compressImageUriToBase64(Context ctx, Uri uri, int maxDim, int quality) {
        if (ctx == null || uri == null) return null;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            Bitmap orig = BitmapFactory.decodeStream(is);
            if (orig == null) return null;
            int w = orig.getWidth();
            int h = orig.getHeight();
            float scale = Math.min(1f, (float) maxDim / Math.max(w, h));
            int tw = Math.max(1, Math.round(w * scale));
            int th = Math.max(1, Math.round(h * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(orig, tw, th, true);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
            if (scaled != orig) scaled.recycle();
            orig.recycle();
            return "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    // =====================================================================
    // TIME-BASED GREETINGS (5AM-11:59AM | 12PM-4:59PM | 5PM-8:59PM | 9PM-4:59AM)
    // =====================================================================

    public static String getTimeGreetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 5 && h < 12) return "Good Morning";
        if (h >= 12 && h < 17) return "Good Afternoon";
        if (h >= 17 && h < 21) return "Good Evening";
        return "Good Night";
    }

    public static int extractSemesterNumber(Object rawSem) {
        if (rawSem == null) return 0;
        if (rawSem instanceof Number) return ((Number) rawSem).intValue();
        String s = rawSem.toString().trim();
        if (s.isEmpty()) return 0;
        String digits = s.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            try {
                return Integer.parseInt(digits);
            } catch (Exception ignored) {}
        }
        String up = s.toUpperCase(Locale.ROOT);
        if (up.contains("VIII")) return 8;
        if (up.contains("VII")) return 7;
        if (up.contains("VI")) return 6;
        if (up.contains("IV")) return 4;
        if (up.contains("V")) return 5;
        if (up.contains("III")) return 3;
        if (up.contains("II")) return 2;
        if (up.contains("I")) return 1;
        return 0;
    }

    public static String normalizeSection(String sec) {
        if (sec == null) return "";
        String s = sec.trim();
        if (s.toLowerCase(Locale.ROOT).startsWith("section")) s = s.substring(7).trim();
        else if (s.toLowerCase(Locale.ROOT).startsWith("sec")) s = s.substring(3).trim();
        return s.replaceAll("[^a-zA-Z0-9]", "").toUpperCase(Locale.ROOT);
    }

    // =====================================================================
    // UID-VERIFIED TEACHER SUBJECT ALLOCATION & STUDENT ELIGIBILITY
    // =====================================================================

    public static class TeacherAllocation {
        public String key;
        public String collegeId;
        public String departmentId;
        public String departmentName;
        public String subjectId;
        public String subjectCode;
        public String subjectName;
        public int semester;
        public String section;
        public String batch;
        public String academicYear;
        public String facultyId;
        public String teacherUid;
        public String teacherName;
        public String roomNumber;
        public boolean isLab;
        public int slotsCount;

        public String getDisplayLabel() {
            StringBuilder sb = new StringBuilder();
            sb.append(subjectName != null ? subjectName : "Subject");
            if (subjectCode != null && !subjectCode.isEmpty()) sb.append(" (").append(subjectCode).append(")");
            sb.append(" — Sem ").append(semester > 0 ? semester : "-").append(" Sec ").append(section != null ? section : "A");
            if (batch != null && !batch.isEmpty() && !"ALL".equalsIgnoreCase(batch)) {
                sb.append(" [").append(batch).append("]");
            }
            return sb.toString();
        }
    }

    public interface AllocationCallback {
        void onLoaded(List<TeacherAllocation> allocations, Set<String> allowedTeacherIds);
    }

    public static void loadTeacherAllocations(String collegeId, User user, AllocationCallback cb) {
        if (user == null || collegeId == null) {
            if (cb != null) cb.onLoaded(new ArrayList<>(), new HashSet<>());
            return;
        }
        Task<QuerySnapshot> facTask = FirebaseHelper.getFacultyRef().whereEqualTo("collegeId", collegeId).get();
        Task<QuerySnapshot> caTask = FirebaseHelper.getClassAssignmentsRef().whereEqualTo("collegeId", collegeId).get();
        Task<QuerySnapshot> csTask = FirebaseHelper.getClassSessionsRef().whereEqualTo("collegeId", collegeId).get();
        Task<QuerySnapshot> ttTask = FirebaseHelper.getTimetablesRef().whereEqualTo("collegeId", collegeId).get();
        Task<QuerySnapshot> subTask = FirebaseHelper.getSubjectsRef().whereEqualTo("collegeId", collegeId).get();

        Tasks.whenAllComplete(facTask, caTask, csTask, ttTask, subTask).addOnSuccessListener(t -> {
            Set<String> allowedIds = new HashSet<>();
            if (user.getUid() != null && !user.getUid().trim().isEmpty()) allowedIds.add(user.getUid().trim());
            String userEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase(Locale.ROOT) : "";

            if (facTask.isSuccessful() && facTask.getResult() != null) {
                for (DocumentSnapshot fd : facTask.getResult().getDocuments()) {
                    String fUid = fd.getString("uid");
                    String fEm = fd.getString("email");
                    boolean uidMatch = user.getUid() != null && user.getUid().trim().equals(fUid != null ? fUid.trim() : "");
                    boolean emMatch = !userEmail.isEmpty() && fEm != null && userEmail.equals(fEm.trim().toLowerCase(Locale.ROOT));
                    if (uidMatch || emMatch) {
                        allowedIds.add(fd.getId().trim());
                        if (fd.getString("id") != null) allowedIds.add(fd.getString("id").trim());
                        if (fUid != null && !fUid.trim().isEmpty()) allowedIds.add(fUid.trim());
                    }
                }
            }

            Map<String, DocumentSnapshot> subById = new HashMap<>();
            Map<String, DocumentSnapshot> subByName = new HashMap<>();
            if (subTask.isSuccessful() && subTask.getResult() != null) {
                for (DocumentSnapshot sd : subTask.getResult().getDocuments()) {
                    subById.put(sd.getId(), sd);
                    String idField = sd.getString("id");
                    if (idField != null) subById.put(idField, sd);
                    String nm = sd.getString("name");
                    if (nm == null) nm = sd.getString("subjectName");
                    if (nm != null) subByName.put(nm.trim().toLowerCase(Locale.ROOT), sd);
                }
            }

            Map<String, TeacherAllocation> map = new LinkedHashMap<>();

            // 1. ClassAssignments
            if (caTask.isSuccessful() && caTask.getResult() != null) {
                for (DocumentSnapshot d : caTask.getResult().getDocuments()) {
                    if (!matchesTeacherDoc(d.getString("teacherUid"), d.getString("facultyId"), d.getString("teacherName"), d.getString("facultyName"), user, allowedIds)) continue;
                    String sId = d.getString("subjectId");
                    String sName = d.getString("subjectName");
                    DocumentSnapshot subMeta = (sId != null ? subById.get(sId) : null);
                    if (subMeta == null && sName != null) subMeta = subByName.get(sName.trim().toLowerCase(Locale.ROOT));

                    int sem = extractSemesterNumber(d.get("semester"));
                    if (sem <= 0 && subMeta != null) sem = extractSemesterNumber(subMeta.get("semester"));
                    String sec = normalizeSection(d.getString("sectionName") != null ? d.getString("sectionName") : (d.getString("section") != null ? d.getString("section") : d.getString("sectionId")));
                    if (sec.isEmpty()) sec = "A";
                    String batch = d.getString("batch") != null ? d.getString("batch").trim().toUpperCase(Locale.ROOT) : "ALL";
                    upsertAllocation(map, subMeta, sId, sName, d.getString("subjectCode"), d.getString("departmentId"), d.getString("departmentName"), sem, sec, batch, d.getString("academicYear"), d.getString("facultyId"), user, d.getString("roomName"), String.valueOf(d.getString("classType")).toLowerCase(Locale.ROOT).contains("lab"), 0);
                }
            }

            // 2. ClassSessions
            boolean hasSessions = false;
            if (csTask.isSuccessful() && csTask.getResult() != null) {
                for (DocumentSnapshot d : csTask.getResult().getDocuments()) {
                    if (!matchesTeacherDoc(d.getString("teacherUid"), d.getString("facultyId"), d.getString("teacherName"), d.getString("facultyName"), user, allowedIds)) continue;
                    hasSessions = true;
                    String sId = d.getString("subjectId");
                    String sName = d.getString("subjectName");
                    DocumentSnapshot subMeta = (sId != null ? subById.get(sId) : null);
                    if (subMeta == null && sName != null) subMeta = subByName.get(sName.trim().toLowerCase(Locale.ROOT));

                    int sem = extractSemesterNumber(d.get("semester"));
                    if (sem <= 0 && subMeta != null) sem = extractSemesterNumber(subMeta.get("semester"));
                    String sec = normalizeSection(d.getString("sectionName") != null ? d.getString("sectionName") : (d.getString("section") != null ? d.getString("section") : d.getString("sectionId")));
                    if (sec.isEmpty()) sec = "A";
                    String batch = d.getString("batch") != null ? d.getString("batch").trim().toUpperCase(Locale.ROOT) : "ALL";
                    boolean lab = Boolean.TRUE.equals(d.getBoolean("isLab")) || String.valueOf(d.getString("classType")).toLowerCase(Locale.ROOT).contains("lab");
                    upsertAllocation(map, subMeta, sId, sName, d.getString("subjectCode"), d.getString("departmentId"), null, sem, sec, batch, "2026-27", d.getString("facultyId"), user, d.getString("roomNumber"), lab, 1);
                }
            }

            // 3. Timetables fallback if no materialized sessions
            if (!hasSessions && ttTask.isSuccessful() && ttTask.getResult() != null) {
                for (DocumentSnapshot tt : ttTask.getResult().getDocuments()) {
                    int ttSem = extractSemesterNumber(tt.get("semester"));
                    String ttSec = normalizeSection(tt.getString("section"));
                    String ttDept = tt.getString("departmentId");
                    String ttDeptName = tt.getString("departmentName");
                    String ttAcYear = tt.getString("academicYear");
                    Object slotsObj = tt.get("slots");
                    if (!(slotsObj instanceof List<?>)) continue;
                    for (Object o : (List<?>) slotsObj) {
                        if (!(o instanceof Map<?, ?>)) continue;
                        Map<?, ?> sl = (Map<?, ?>) o;
                        String tUid = sl.get("teacherUid") != null ? String.valueOf(sl.get("teacherUid")) : null;
                        String fId = sl.get("facultyId") != null ? String.valueOf(sl.get("facultyId")) : null;
                        String tNm = sl.get("teacherName") != null ? String.valueOf(sl.get("teacherName")) : null;
                        String fNm = sl.get("facultyName") != null ? String.valueOf(sl.get("facultyName")) : null;
                        if (!matchesTeacherDoc(tUid, fId, tNm, fNm, user, allowedIds)) continue;
                        String sId = sl.get("subjectId") != null ? String.valueOf(sl.get("subjectId")) : null;
                        String sName = sl.get("subjectName") != null ? String.valueOf(sl.get("subjectName")) : null;
                        String sCode = sl.get("subjectCode") != null ? String.valueOf(sl.get("subjectCode")) : null;
                        DocumentSnapshot subMeta = (sId != null ? subById.get(sId) : null);
                        if (subMeta == null && sName != null) subMeta = subByName.get(sName.trim().toLowerCase(Locale.ROOT));
                        String sec = normalizeSection(sl.get("sectionName") != null ? String.valueOf(sl.get("sectionName")) : ttSec);
                        if (sec.isEmpty()) sec = "A";
                        String batch = sl.get("batch") != null ? String.valueOf(sl.get("batch")).trim().toUpperCase(Locale.ROOT) : "ALL";
                        boolean lab = Boolean.TRUE.equals(sl.get("isLab"));
                        upsertAllocation(map, subMeta, sId, sName, sCode, ttDept, ttDeptName, ttSem, sec, batch, ttAcYear, fId, user, sl.get("roomNumber") != null ? String.valueOf(sl.get("roomNumber")) : null, lab, 1);
                    }
                }
            }

            List<TeacherAllocation> res = new ArrayList<>(map.values());
            Collections.sort(res, (a, b) -> {
                int cmp = Integer.compare(a.semester, b.semester);
                if (cmp != 0) return cmp;
                String an = a.subjectName != null ? a.subjectName : "";
                String bn = b.subjectName != null ? b.subjectName : "";
                return an.compareToIgnoreCase(bn);
            });
            if (cb != null) cb.onLoaded(res, allowedIds);
        }).addOnFailureListener(e -> {
            if (cb != null) cb.onLoaded(new ArrayList<>(), new HashSet<>());
        });
    }

    private static boolean matchesTeacherDoc(String tUid, String fId, String tName, String fName, User user, Set<String> allowedIds) {
        if (tUid != null && allowedIds.contains(tUid.trim())) return true;
        if (fId != null && allowedIds.contains(fId.trim())) return true;
        if ((tUid == null || tUid.trim().isEmpty()) && (fId == null || fId.trim().isEmpty()) && user.getName() != null) {
            String uClean = user.getName().replaceAll("(?i)dr\\.|prof\\.", "").trim().toLowerCase(Locale.ROOT);
            String rName = (fName != null ? fName : (tName != null ? tName : "")).replaceAll("(?i)dr\\.|prof\\.", "").trim().toLowerCase(Locale.ROOT);
            return !uClean.isEmpty() && uClean.equals(rName);
        }
        return false;
    }

    private static void upsertAllocation(
            Map<String, TeacherAllocation> map,
            DocumentSnapshot subMeta,
            String sId,
            String sName,
            String sCode,
            String deptId,
            String deptName,
            int sem,
            String sec,
            String batch,
            String acYear,
            String fId,
            User user,
            String room,
            boolean isLab,
            int addSlot) {
        String resolvedName = sName != null && !sName.isEmpty() ? sName : (subMeta != null ? subMeta.getString("name") : "Subject");
        String resolvedId = sId != null && !sId.isEmpty() ? sId : (subMeta != null ? subMeta.getId() : "");
        String resolvedCode = sCode != null && !sCode.isEmpty() ? sCode : (subMeta != null ? subMeta.getString("code") : "");
        String key = (resolvedId.isEmpty() ? resolvedName.toLowerCase(Locale.ROOT) : resolvedId.toLowerCase(Locale.ROOT)) + "_" + sem + "_" + sec + "_" + batch;
        TeacherAllocation ex = map.get(key);
        if (ex != null) {
            ex.slotsCount += addSlot;
            if ((ex.subjectCode == null || ex.subjectCode.isEmpty()) && resolvedCode != null) ex.subjectCode = resolvedCode;
            return;
        }
        TeacherAllocation al = new TeacherAllocation();
        al.key = key;
        al.collegeId = user.getCollegeId();
        al.departmentId = deptId != null && !deptId.isEmpty() ? deptId : (subMeta != null ? subMeta.getString("departmentId") : user.getDepartmentId());
        al.departmentName = deptName != null && !deptName.isEmpty() ? deptName : (subMeta != null ? subMeta.getString("departmentName") : user.getDepartmentName());
        al.subjectId = resolvedId;
        al.subjectCode = resolvedCode != null ? resolvedCode : "";
        al.subjectName = resolvedName;
        al.semester = sem;
        al.section = sec;
        al.batch = batch;
        al.academicYear = acYear != null && !acYear.isEmpty() ? acYear : "2026-27";
        al.facultyId = fId != null && !fId.isEmpty() ? fId : user.getUid();
        al.teacherUid = user.getUid();
        al.teacherName = user.getName();
        al.roomNumber = room != null ? room : "";
        al.isLab = isLab || (subMeta != null && Boolean.TRUE.equals(subMeta.getBoolean("isLab")));
        al.slotsCount = addSlot;
        map.put(key, al);
    }

    public static class StudentContext {
        public String collegeId;
        public String departmentId;
        public int semester;
        public String section;
        public String batch;
        public String usn;
        public Set<String> eligibleSubjectIds = new HashSet<>();
        public Set<String> eligibleSubjectNames = new HashSet<>();
    }

    public interface StudentContextCallback {
        void onResolved(StudentContext ctx);
    }

    public static void resolveStudentContext(User user, StudentContextCallback cb) {
        StudentContext ctx = new StudentContext();
        if (user == null) {
            if (cb != null) cb.onResolved(ctx);
            return;
        }
        ctx.collegeId = user.getCollegeId() != null ? user.getCollegeId().trim() : "";
        ctx.departmentId = user.getDepartmentId() != null ? user.getDepartmentId().trim() : "";
        ctx.semester = extractSemesterNumber(user.getSemester());
        ctx.section = normalizeSection(user.getSectionId());
        ctx.usn = user.getUsn() != null ? user.getUsn().trim() : "";

        Task<QuerySnapshot> stuTask = FirebaseHelper.getStudentsRef().whereEqualTo("collegeId", ctx.collegeId).get();
        Task<QuerySnapshot> subTask = FirebaseHelper.getSubjectsRef().whereEqualTo("collegeId", ctx.collegeId).get();
        Tasks.whenAllComplete(stuTask, subTask).addOnSuccessListener(t -> {
            String uEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase(Locale.ROOT) : "";
            String uUsn = user.getUsn() != null ? user.getUsn().trim().toUpperCase(Locale.ROOT) : "";
            if (stuTask.isSuccessful() && stuTask.getResult() != null) {
                for (DocumentSnapshot sd : stuTask.getResult().getDocuments()) {
                    boolean uidMatch = user.getUid() != null && user.getUid().equals(sd.getString("uid"));
                    boolean emMatch = !uEmail.isEmpty() && uEmail.equalsIgnoreCase(String.valueOf(sd.getString("email")));
                    boolean usnMatch = !uUsn.isEmpty() && uUsn.equalsIgnoreCase(String.valueOf(sd.getString("usn")));
                    if (uidMatch || emMatch || usnMatch) {
                        if (sd.getString("departmentId") != null) ctx.departmentId = sd.getString("departmentId");
                        int sSem = extractSemesterNumber(sd.get("semester"));
                        if (sSem > 0) ctx.semester = sSem;
                        String sSec = sd.getString("sectionName") != null ? sd.getString("sectionName") : sd.getString("section");
                        if (sSec != null && !sSec.trim().isEmpty()) ctx.section = normalizeSection(sSec);
                        if (sd.getString("batch") != null) ctx.batch = sd.getString("batch").trim().toUpperCase(Locale.ROOT);
                        break;
                    }
                }
            }
            if (subTask.isSuccessful() && subTask.getResult() != null) {
                for (DocumentSnapshot sub : subTask.getResult().getDocuments()) {
                    int subSem = extractSemesterNumber(sub.get("semester"));
                    String subDept = sub.getString("departmentId");
                    boolean semOk = subSem <= 0 || ctx.semester <= 0 || subSem == ctx.semester;
                    boolean deptOk = ctx.departmentId.isEmpty() || subDept == null || subDept.isEmpty() || ctx.departmentId.equals(subDept);
                    if (semOk && deptOk) {
                        ctx.eligibleSubjectIds.add(sub.getId());
                        if (sub.getString("id") != null) ctx.eligibleSubjectIds.add(sub.getString("id"));
                        String nm = sub.getString("name") != null ? sub.getString("name") : sub.getString("subjectName");
                        if (nm != null) ctx.eligibleSubjectNames.add(nm.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
            if (cb != null) cb.onResolved(ctx);
        }).addOnFailureListener(e -> {
            if (cb != null) cb.onResolved(ctx);
        });
    }

    public static boolean isStudentEligibleForAssessment(DocumentSnapshot doc, StudentContext ctx) {
        if (doc == null || ctx == null) return false;
        String itemCol = doc.getString("collegeId");
        if (itemCol != null && !ctx.collegeId.isEmpty() && !itemCol.trim().equals(ctx.collegeId)) {
            return false;
        }
        String itemDept = doc.getString("departmentId");
        if (itemDept != null && !itemDept.trim().isEmpty() && !ctx.departmentId.isEmpty() && !itemDept.trim().equals(ctx.departmentId)) {
            return false;
        }
        Object rawSem = doc.get("semester");
        if (rawSem == null) rawSem = doc.get("semesterName");
        if (rawSem == null) rawSem = doc.get("semesterId");
        int itemSem = extractSemesterNumber(rawSem);
        if (itemSem > 0 && ctx.semester > 0 && itemSem != ctx.semester) {
            return false;
        }

        String aud = doc.getString("targetAudience");
        String targetVal = doc.getString("targetValue");
        String rawSec = doc.getString("section");
        if (rawSec == null || rawSec.trim().isEmpty()) rawSec = doc.getString("sectionName");
        if (rawSec == null || rawSec.trim().isEmpty()) rawSec = doc.getString("sectionId");
        if ((rawSec == null || rawSec.trim().isEmpty()) && "SECTION".equalsIgnoreCase(aud)) {
            rawSec = targetVal;
        }
        if (rawSec != null && !rawSec.trim().isEmpty() && !"ALL".equalsIgnoreCase(rawSec.trim())) {
            String normItemSec = normalizeSection(rawSec);
            if (!normItemSec.isEmpty() && !ctx.section.isEmpty() && !normItemSec.equals(ctx.section)) {
                return false;
            }
        }
        if ("STUDENT".equalsIgnoreCase(aud) && targetVal != null && !targetVal.trim().isEmpty()) {
            return ctx.usn != null && targetVal.trim().equalsIgnoreCase(ctx.usn);
        }
        String batch = doc.getString("batch");
        if (batch != null && !"ALL".equalsIgnoreCase(batch.trim()) && ctx.batch != null && !ctx.batch.isEmpty() && !"ALL".equalsIgnoreCase(ctx.batch)) {
            if (!batch.trim().equalsIgnoreCase(ctx.batch)) return false;
        }

        boolean hasExplicit = itemSem > 0 && rawSec != null && !rawSec.trim().isEmpty();
        if (!hasExplicit && (!ctx.eligibleSubjectIds.isEmpty() || !ctx.eligibleSubjectNames.isEmpty())) {
            String sId = doc.getString("subjectId");
            String sNm = doc.getString("subjectName");
            boolean idMatch = sId != null && ctx.eligibleSubjectIds.contains(sId.trim());
            boolean nameMatch = sNm != null && ctx.eligibleSubjectNames.contains(sNm.trim().toLowerCase(Locale.ROOT));
            return idMatch || nameMatch;
        }
        return true;
    }

    // =========================================================================
    // STUDENT MEDICAL ATTENDANCE CLAIM HELPERS (Shared with Website)
    // =========================================================================

    public static final double MEDICAL_LOW_ATTENDANCE_THRESHOLD = 75.0;
    public static final long MAX_MEDICAL_ATTACHMENT_BYTES = 5L * 1024L * 1024L;

    public static class MedicalAttendanceSummary {
        public double overallPct;
        public int totalClasses;
        public int attended;
        public int absent;
        public boolean hasAnyLowSubject;
        public List<String> lowSubjects = new ArrayList<>();
        public List<String> allSubjects = new ArrayList<>();
    }

    public static MedicalAttendanceSummary computeStudentAttendanceSummary(
            List<com.campusscheduler.ai.models.AttendanceRecord> records,
            double threshold
    ) {
        MedicalAttendanceSummary summary = new MedicalAttendanceSummary();
        if (records == null || records.isEmpty()) {
            summary.overallPct = 100.0;
            return summary;
        }
        Map<String, int[]> map = new LinkedHashMap<>();
        int totalAttended = 0;
        for (com.campusscheduler.ai.models.AttendanceRecord r : records) {
            if (r == null) continue;
            String sub = r.getSubjectName() != null && !r.getSubjectName().trim().isEmpty()
                    ? r.getSubjectName().trim() : "General Coursework";
            int[] stats = map.get(sub);
            if (stats == null) {
                stats = new int[]{0, 0};
                map.put(sub, stats);
            }
            stats[1]++;
            boolean isPres = r.isPresent() || "PRESENT".equalsIgnoreCase(r.getStatus());
            if (isPres) {
                stats[0]++;
                totalAttended++;
            }
        }
        summary.totalClasses = records.size();
        summary.attended = totalAttended;
        summary.absent = Math.max(0, summary.totalClasses - summary.attended);
        summary.overallPct = summary.totalClasses > 0 ? Math.round((summary.attended * 1000.0) / summary.totalClasses) / 10.0 : 100.0;

        for (Map.Entry<String, int[]> entry : map.entrySet()) {
            String subName = entry.getKey();
            int att = entry.getValue()[0];
            int tot = entry.getValue()[1];
            double pct = tot > 0 ? Math.round((att * 1000.0) / tot) / 10.0 : 100.0;
            summary.allSubjects.add(subName);
            if (tot > 0 && pct < threshold) {
                summary.lowSubjects.add(subName);
            }
        }
        summary.hasAnyLowSubject = !summary.lowSubjects.isEmpty() || (summary.totalClasses > 0 && summary.overallPct < threshold);
        return summary;
    }

    public static String validateMedicalClaimFields(
            String reason,
            boolean hospitalized,
            String hospitalName,
            String admissionDate,
            String dischargeDate,
            String absenceStartDate,
            String absenceEndDate,
            String returnDate,
            int newAttachmentCount,
            int existingAttachmentCount,
            List<String> fileNames,
            List<String> mimeTypes,
            List<Long> fileSizes
    ) {
        if (reason == null || reason.trim().isEmpty()) {
            return "Please enter the reason for absence / illness description.";
        }
        if (absenceStartDate == null || absenceStartDate.trim().isEmpty()
                || absenceEndDate == null || absenceEndDate.trim().isEmpty()) {
            return "College absence start date and end date are required.";
        }
        if (absenceEndDate.trim().compareTo(absenceStartDate.trim()) < 0) {
            return "College absence end date cannot be earlier than the absence start date.";
        }
        if (returnDate == null || returnDate.trim().isEmpty()) {
            return "Please enter the date you returned or expect to return to college.";
        }
        if (returnDate.trim().compareTo(absenceEndDate.trim()) < 0) {
            return "College return date cannot be earlier than the absence end date.";
        }
        if (hospitalized) {
            if (hospitalName == null || hospitalName.trim().isEmpty()) {
                return "Hospital or clinic name is required when hospitalized is checked.";
            }
            if (admissionDate == null || admissionDate.trim().isEmpty()
                    || dischargeDate == null || dischargeDate.trim().isEmpty()) {
                return "Hospital admission date and discharge date are required for hospitalized cases.";
            }
            if (dischargeDate.trim().compareTo(admissionDate.trim()) < 0) {
                return "Hospital discharge date cannot be earlier than admission date.";
            }
        }
        int totalFiles = newAttachmentCount + existingAttachmentCount;
        if (totalFiles == 0) {
            return "Please attach at least one medical report (JPG, PNG, or PDF).";
        }
        if (totalFiles > 5) {
            return "You can attach up to 5 medical report files per claim.";
        }
        for (int i = 0; i < newAttachmentCount; i++) {
            String fName = fileNames != null && i < fileNames.size() && fileNames.get(i) != null ? fileNames.get(i) : "report";
            String mime = mimeTypes != null && i < mimeTypes.size() && mimeTypes.get(i) != null ? mimeTypes.get(i).toLowerCase(Locale.ROOT) : "";
            long sz = fileSizes != null && i < fileSizes.size() ? fileSizes.get(i) : 0L;
            String ext = "";
            int dot = fName.lastIndexOf('.');
            if (dot >= 0 && dot < fName.length() - 1) ext = fName.substring(dot + 1).toLowerCase(Locale.ROOT);
            boolean mimeOk = "image/jpeg".equals(mime) || "image/jpg".equals(mime) || "image/png".equals(mime)
                    || "application/pdf".equals(mime)
                    || "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "pdf".equals(ext);
            if (!mimeOk) {
                return "Unsupported file \"" + fName + "\". Only JPG, PNG, and PDF files are allowed.";
            }
            if (sz > MAX_MEDICAL_ATTACHMENT_BYTES) {
                return "File \"" + fName + "\" exceeds the 5 MB per-file limit.";
            }
        }
        return null;
    }

    public static class ClassTeacherResolution {
        public boolean mapped;
        public String classTeacherUid = "";
        public String classTeacherFacultyId = "";
        public String classTeacherName = "";
        public String classTeacherEmail = "";
        public String source = "NONE";
        public String reasonIfMissing = "";
    }

    public interface ClassTeacherCallback {
        void onResolved(ClassTeacherResolution res);
    }

    private static String cleanTeacherNameForMatch(String raw) {
        if (raw == null) return "";
        return raw.replaceFirst("(?i)^(dr\\.|prof\\.|mr\\.|mrs\\.|ms\\.)\\s*", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    public static void resolveAssignedClassTeacher(
            String collegeId,
            String departmentId,
            int semester,
            String section,
            ClassTeacherCallback callback
    ) {
        ClassTeacherResolution missing = new ClassTeacherResolution();
        String colId = collegeId != null ? collegeId.trim() : "";
        String deptId = departmentId != null ? departmentId.trim() : "";
        String normSec = normalizeSection(section);

        if (colId.isEmpty() || semester <= 0 || normSec.isEmpty()) {
            missing.reasonIfMissing = "Student cohort information (college, semester, or section) is incomplete.";
            if (callback != null) callback.onResolved(missing);
            return;
        }

        Task<QuerySnapshot> secTask = FirebaseHelper.getSectionsRef().whereEqualTo("collegeId", colId).get();
        Task<QuerySnapshot> ttTask = FirebaseHelper.getTimetablesRef().whereEqualTo("collegeId", colId).get();
        Task<QuerySnapshot> facTask = FirebaseHelper.getFacultyRef().whereEqualTo("collegeId", colId).get();
        Task<QuerySnapshot> usrTask = FirebaseHelper.getUsersRef().whereEqualTo("collegeId", colId).get();

        Tasks.whenAllComplete(secTask, ttTask, facTask, usrTask).addOnCompleteListener(all -> {
            List<DocumentSnapshot> secDocs = (secTask.isSuccessful() && secTask.getResult() != null) ? secTask.getResult().getDocuments() : Collections.emptyList();
            List<DocumentSnapshot> ttDocs = (ttTask.isSuccessful() && ttTask.getResult() != null) ? ttTask.getResult().getDocuments() : Collections.emptyList();
            List<DocumentSnapshot> facDocs = (facTask.isSuccessful() && facTask.getResult() != null) ? facTask.getResult().getDocuments() : Collections.emptyList();
            List<DocumentSnapshot> usrDocs = (usrTask.isSuccessful() && usrTask.getResult() != null) ? usrTask.getResult().getDocuments() : Collections.emptyList();

            List<DocumentSnapshot> teacherUsers = new ArrayList<>();
            for (DocumentSnapshot u : usrDocs) {
                String r = normalizeRole(safeString(u, "role"));
                boolean active = !Boolean.FALSE.equals(u.getBoolean("active")) && !Boolean.TRUE.equals(u.getBoolean("deleted"));
                if ("TEACHER".equals(r) && active) {
                    teacherUsers.add(u);
                }
            }

            // Priority 1: Explicit mapping on Section
            for (DocumentSnapshot s : secDocs) {
                Object rawSem = s.get("semester");
                if (rawSem == null) rawSem = s.get("semesterNumber");
                if (rawSem == null) rawSem = s.get("semesterId");
                int sSem = extractSemesterNumber(rawSem);
                String sSec = normalizeSection(safeString(s, "sectionName", "section"));
                String sDept = safeString(s, "departmentId");
                boolean deptOk = deptId.isEmpty() || sDept == null || sDept.isEmpty() || deptId.equalsIgnoreCase(sDept);
                if (sSem == semester && sSec.equals(normSec) && deptOk) {
                    String ctUid = safeString(s, "classTeacherUid", "classTeacherId");
                    String ctName = safeString(s, "classTeacherName");
                    if (ctUid != null || ctName != null) {
                        ClassTeacherResolution res = matchTeacherIdentity(ctUid, ctName, "SECTION", teacherUsers, facDocs);
                        if (res.mapped) {
                            if (callback != null) callback.onResolved(res);
                            return;
                        }
                    }
                }
            }

            // Priority 2: Published Timetable fallback (sorted newest first)
            List<DocumentSnapshot> matchedTts = new ArrayList<>();
            for (DocumentSnapshot tt : ttDocs) {
                int tSem = extractSemesterNumber(tt.get("semester"));
                String tSec = normalizeSection(safeString(tt, "section"));
                String tDept = safeString(tt, "departmentId");
                boolean deptOk = deptId.isEmpty() || tDept == null || tDept.isEmpty() || deptId.equalsIgnoreCase(tDept);
                if (tSem == semester && tSec.equals(normSec) && deptOk) {
                    matchedTts.add(tt);
                }
            }
            Collections.sort(matchedTts, (a, b) -> Long.compare(
                    Math.max(safeLong(b, "publishedAt"), safeLong(b, "createdAt")),
                    Math.max(safeLong(a, "publishedAt"), safeLong(a, "createdAt"))
            ));
            for (DocumentSnapshot tt : matchedTts) {
                String ctId = safeString(tt, "classTeacherId");
                String ctName = safeString(tt, "classTeacherName");
                if (ctId != null || ctName != null) {
                    ClassTeacherResolution res = matchTeacherIdentity(ctId, ctName, "TIMETABLE", teacherUsers, facDocs);
                    if (res.mapped) {
                        if (callback != null) callback.onResolved(res);
                        return;
                    }
                }
            }

            missing.reasonIfMissing = "No active class teacher with a linked Firebase account is assigned for Semester "
                    + semester + " Section " + normSec + ". Your College Administrator has been notified to configure the Class Teacher mapping.";
            if (callback != null) callback.onResolved(missing);
        });
    }

    private static ClassTeacherResolution matchTeacherIdentity(
            String rawUidOrId,
            String rawName,
            String source,
            List<DocumentSnapshot> teacherUsers,
            List<DocumentSnapshot> facDocs
    ) {
        ClassTeacherResolution res = new ClassTeacherResolution();
        String idVal = rawUidOrId != null ? rawUidOrId.trim() : "";
        String cleanName = cleanTeacherNameForMatch(rawName);

        if (!idVal.isEmpty()) {
            for (DocumentSnapshot u : teacherUsers) {
                String uid = u.getId();
                String facId = safeString(u, "facultyId");
                if (idVal.equals(uid) || idVal.equals(safeString(u, "uid")) || (facId != null && idVal.equals(facId))) {
                    res.mapped = true;
                    res.classTeacherUid = uid;
                    res.classTeacherFacultyId = facId != null ? facId : idVal;
                    res.classTeacherName = safeString(u, "name") != null ? safeString(u, "name") : (rawName != null ? rawName : "Assigned Class Teacher");
                    res.classTeacherEmail = safeString(u, "email") != null ? safeString(u, "email") : "";
                    res.source = source;
                    return res;
                }
            }
            for (DocumentSnapshot f : facDocs) {
                String fid = f.getId();
                String fuid = safeString(f, "uid");
                if (idVal.equals(fid) || (fuid != null && idVal.equals(fuid))) {
                    String fName = cleanTeacherNameForMatch(safeString(f, "name"));
                    String fEmail = safeString(f, "email");
                    for (DocumentSnapshot u : teacherUsers) {
                        boolean uidMatch = fuid != null && !fuid.isEmpty() && fuid.equals(u.getId());
                        boolean emailMatch = fEmail != null && !fEmail.isEmpty() && fEmail.equalsIgnoreCase(safeString(u, "email"));
                        boolean nameMatch = !fName.isEmpty() && fName.equals(cleanTeacherNameForMatch(safeString(u, "name")));
                        if (uidMatch || emailMatch || nameMatch) {
                            res.mapped = true;
                            res.classTeacherUid = u.getId();
                            res.classTeacherFacultyId = fid;
                            res.classTeacherName = safeString(u, "name") != null ? safeString(u, "name") : (safeString(f, "name") != null ? safeString(f, "name") : "Assigned Class Teacher");
                            res.classTeacherEmail = safeString(u, "email") != null ? safeString(u, "email") : (fEmail != null ? fEmail : "");
                            res.source = source;
                            return res;
                        }
                    }
                }
            }
        }

        if (!cleanName.isEmpty()) {
            for (DocumentSnapshot u : teacherUsers) {
                if (cleanName.equals(cleanTeacherNameForMatch(safeString(u, "name")))) {
                    res.mapped = true;
                    res.classTeacherUid = u.getId();
                    res.classTeacherFacultyId = safeString(u, "facultyId") != null ? safeString(u, "facultyId") : "";
                    res.classTeacherName = safeString(u, "name") != null ? safeString(u, "name") : rawName;
                    res.classTeacherEmail = safeString(u, "email") != null ? safeString(u, "email") : "";
                    res.source = source;
                    return res;
                }
            }
        }
        return res;
    }

    public static void notifyAdminMissingClassTeacher(
            String collegeId,
            String studentName,
            String usn,
            String departmentId,
            int semester,
            String section
    ) {
        if (collegeId == null || collegeId.trim().isEmpty()) return;
        long now = System.currentTimeMillis();
        String dayStamp = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(now));
        String safeSec = normalizeSection(section);
        if (safeSec.isEmpty()) safeSec = "A";
        String notifId = ("NOTIF_CT_MISS_" + collegeId.trim() + "_S" + semester + "_" + safeSec + "_" + dayStamp);
        if (notifId.length() > 120) notifId = notifId.substring(0, 120);

        Map<String, Object> doc = new HashMap<>();
        doc.put("id", notifId);
        doc.put("collegeId", collegeId.trim());
        doc.put("targetCollegeIds", Collections.singletonList(collegeId.trim()));
        doc.put("departmentId", departmentId != null ? departmentId.trim() : "");
        doc.put("title", "Class Teacher Mapping Missing (Sem " + semester + " Sec " + safeSec + ")");
        doc.put("message", (studentName != null ? studentName : "Student")
                + (usn != null && !usn.isEmpty() ? " (" + usn + ")" : "")
                + " attempted to submit a Medical Attendance Claim for Semester " + semester + " Section " + safeSec
                + ", but no Class Teacher is assigned with an active UID. Open Section Management to assign a Class Teacher.");
        doc.put("type", "IMPORTANT");
        doc.put("category", "IMPORTANT");
        doc.put("recipientRole", "COLLEGE_ADMIN");
        doc.put("targetRoles", Collections.singletonList("COLLEGE_ADMIN"));
        doc.put("targetType", "CLASS_TEACHER_MAPPING");
        doc.put("targetRoute", "/admin/academic-structure");
        doc.put("senderRole", "SYSTEM");
        doc.put("senderName", "Medical Claim Router");
        doc.put("createdAt", now);
        doc.put("timestamp", String.valueOf(now));
        FirebaseHelper.getNotificationsRef().document(notifId).set(doc, SetOptions.merge());
    }

    public static void sendMedicalClaimTargetedNotification(
            String collegeId,
            String targetUserUid,
            String recipientRole,
            String title,
            String message,
            String category,
            String claimId,
            String targetRoute,
            String senderRole,
            String senderName
    ) {
        if (targetUserUid == null || targetUserUid.trim().isEmpty()) return;
        long now = System.currentTimeMillis();
        String notifId = "NOTIF_MED_" + now + "_" + Math.abs(targetUserUid.hashCode() % 10000);
        Map<String, Object> doc = new HashMap<>();
        doc.put("id", notifId);
        doc.put("collegeId", collegeId != null ? collegeId.trim() : "");
        doc.put("targetCollegeIds", Collections.singletonList(collegeId != null ? collegeId.trim() : ""));
        doc.put("targetUserUid", targetUserUid.trim());
        doc.put("recipientRole", recipientRole);
        doc.put("targetRoles", Collections.singletonList(recipientRole));
        doc.put("title", title);
        doc.put("message", message);
        doc.put("type", category);
        doc.put("category", category);
        doc.put("targetType", "MEDICAL_CLAIM");
        doc.put("targetId", claimId);
        doc.put("targetRoute", targetRoute);
        doc.put("senderRole", senderRole);
        doc.put("senderName", senderName);
        doc.put("createdAt", now);
        doc.put("timestamp", String.valueOf(now));
        FirebaseHelper.getNotificationsRef().document(notifId).set(doc);
    }
}
