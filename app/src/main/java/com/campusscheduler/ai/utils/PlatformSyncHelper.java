package com.campusscheduler.ai.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.widget.ImageView;

import com.campusscheduler.ai.R;
import com.campusscheduler.ai.models.NotificationItem;
import com.campusscheduler.ai.models.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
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

        // Custom emails targeting
        Object customObj = doc.get("customUserEmails");
        if (customObj == null) customObj = doc.get("customEmails");
        if (customObj instanceof List<?>) {
            List<?> rawList = (List<?>) customObj;
            if (!rawList.isEmpty()) {
                for (Object o : rawList) {
                    if (o != null && userEmail.equals(o.toString().trim().toLowerCase(Locale.ROOT))) {
                        return true;
                    }
                }
                if ("CUSTOM".equalsIgnoreCase(doc.getString("audiencePreset"))) {
                    return false;
                }
            }
        }

        // Owners always see broadcasts
        if ("OFFICIAL_OWNER".equals(userRole)) {
            return true;
        }

        // College match check
        String scope = doc.getString("audienceScope");
        boolean collegeMatches = "ALL_COLLEGES".equalsIgnoreCase(scope);
        if (!collegeMatches) {
            Object targetsObj = doc.get("targetCollegeIds");
            if (targetsObj instanceof List<?> && !((List<?>) targetsObj).isEmpty()) {
                for (Object cid : (List<?>) targetsObj) {
                    if (cid != null) {
                        String val = cid.toString().trim();
                        if ("ALL".equalsIgnoreCase(val) || val.equalsIgnoreCase(userCollegeId)) {
                            collegeMatches = true;
                            break;
                        }
                    }
                }
            } else {
                String cId = doc.getString("collegeId");
                String tcId = doc.getString("targetCollegeId");
                if ((cId == null || cId.trim().isEmpty() || "ALL".equalsIgnoreCase(cId.trim()) || cId.trim().equalsIgnoreCase(userCollegeId))
                        && (tcId == null || tcId.trim().isEmpty() || tcId.trim().equalsIgnoreCase(userCollegeId))) {
                    collegeMatches = true;
                }
            }
        }
        if (!collegeMatches) return false;

        // Role match check
        Object rolesObj = doc.get("targetRoles");
        if (rolesObj instanceof List<?> && !((List<?>) rolesObj).isEmpty()) {
            for (Object r : (List<?>) rolesObj) {
                if (r == null) continue;
                String normTarget = normalizeRole(r.toString());
                if ("ALL".equals(normTarget) || "ALL_USERS".equals(normTarget) || normTarget.equals(userRole)) {
                    return true;
                }
            }
            return false;
        }

        String recipientRole = doc.getString("recipientRole");
        if (recipientRole == null || recipientRole.trim().isEmpty()
                || "ALL".equalsIgnoreCase(recipientRole.trim())
                || "ALL_USERS".equalsIgnoreCase(recipientRole.trim())) {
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

    public static void markNotificationRead(User user, NotificationItem item) {
        if (user == null || item == null) return;
        String uid = user.getUid();
        if (uid == null || uid.trim().isEmpty()) return;
        String keyId = item.getAnnouncementId() != null && !item.getAnnouncementId().isEmpty()
                ? item.getAnnouncementId()
                : item.getId();
        if (keyId == null || keyId.trim().isEmpty()) return;

        String docId = uid + "_" + keyId;
        Map<String, Object> data = new HashMap<>();
        data.put("id", docId);
        data.put("userUid", uid);
        data.put("notificationId", keyId);
        data.put("read", true);
        data.put("readAt", System.currentTimeMillis());
        FirebaseHelper.getUserNotificationsRef().document(docId).set(data, SetOptions.merge());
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
}
