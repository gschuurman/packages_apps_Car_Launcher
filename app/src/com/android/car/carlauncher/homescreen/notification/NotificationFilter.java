/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.car.carlauncher.homescreen.notification;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.StatusBarNotification;

import androidx.annotation.Nullable;

import java.util.Set;

/**
 * Which notifications the home screen card shows. System and persistent notifications stay in the
 * notification center only:
 * <ul>
 *   <li>persistent: ongoing, not clearable, foreground service, media, group summaries;
 *   <li>silent: importance below default;
 *   <li>system: system categories (service, status, progress, navigation, car, ...), the platform
 *       itself, and other platform-signed or privileged system apps unless the notification is a
 *       personal one (message, call, email, event, reminder, social).
 * </ul>
 */
final class NotificationFilter {
    private static final Set<String> SYSTEM_PACKAGES = Set.of(
            "android", "com.android.systemui", "com.android.car.carlauncher");

    private static final Set<String> SYSTEM_CATEGORIES = Set.of(
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_STATUS,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_ERROR,
            Notification.CATEGORY_RECOMMENDATION,
            Notification.CATEGORY_CAR_EMERGENCY,
            Notification.CATEGORY_CAR_WARNING,
            Notification.CATEGORY_CAR_INFORMATION);

    private static final Set<String> PERSONAL_CATEGORIES = Set.of(
            Notification.CATEGORY_MESSAGE,
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_MISSED_CALL,
            Notification.CATEGORY_EMAIL,
            Notification.CATEGORY_EVENT,
            Notification.CATEGORY_REMINDER,
            Notification.CATEGORY_SOCIAL);

    private NotificationFilter() {
    }

    /** True if the card may show this notification. */
    static boolean isEligible(Context context, StatusBarNotification sbn, @Nullable Ranking ranking) {
        final Notification n = sbn.getNotification();
        if (sbn.isOngoing() || !sbn.isClearable()) return false;
        if ((n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) return false;
        if (n.isGroupSummary() || n.isMediaNotification()) return false;
        if (SYSTEM_PACKAGES.contains(sbn.getPackageName())) return false;
        if (n.category != null && SYSTEM_CATEGORIES.contains(n.category)) return false;
        if (ranking != null && ranking.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) {
            return false;
        }
        if (isPersonal(n)) return true;
        return !isSystemApp(context, sbn);
    }

    private static boolean isPersonal(Notification n) {
        return (n.category != null && PERSONAL_CATEGORIES.contains(n.category))
                || Notification.MessagingStyle.class.equals(n.getNotificationStyle());
    }

    /** Platform-signed, or a privileged system app (same test as the notification center). */
    private static boolean isSystemApp(Context context, StatusBarNotification sbn) {
        final int userId = sbn.getUserId() == UserHandle.USER_ALL
                ? context.getUserId() : sbn.getUserId();
        try {
            final ApplicationInfo ai = context.getPackageManager().getApplicationInfoAsUser(
                    sbn.getPackageName(), /* flags= */ 0, userId);
            return ai.isSignedWithPlatformKey() || (ai.isSystemApp() && ai.isPrivilegedApp());
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        }
    }
}
