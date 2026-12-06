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

import android.content.ComponentName;
import android.content.Context;
import android.os.RemoteException;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import androidx.annotation.Nullable;

import java.util.Objects;

/**
 * Follows the notifications of this user and reports the newest one the card may show (see
 * {@link NotificationFilter}). Registered directly with the notification manager like the car
 * notification center (STATUS_BAR_SERVICE), so it needs no listener approval. Callbacks arrive on
 * the main thread.
 */
final class LatestNotificationListener extends NotificationListenerService {
    private static final String TAG = "NotificationCard";

    interface Callback {
        void onLatestChanged(@Nullable StatusBarNotification sbn);
    }

    private final Context mContext;
    private final Callback mCallback;
    private boolean mRegistered;
    @Nullable
    private StatusBarNotification mLatest;

    LatestNotificationListener(Context context, Callback callback) {
        mContext = context;
        mCallback = callback;
    }

    void register() {
        if (mRegistered) return;
        try {
            registerAsSystemService(mContext,
                    new ComponentName(mContext.getPackageName(), getClass().getCanonicalName()),
                    mContext.getUserId());
            mRegistered = true;
        } catch (RemoteException | RuntimeException e) {
            Log.e(TAG, "Unable to register the notification listener", e);
        }
    }

    void unregister() {
        if (!mRegistered) return;
        mRegistered = false;
        try {
            unregisterAsSystemService();
        } catch (RemoteException | RuntimeException e) {
            Log.w(TAG, "Unable to unregister the notification listener", e);
        }
    }

    @Nullable
    StatusBarNotification latest() {
        return mLatest;
    }

    /** Dismisses a notification, as a swipe in the notification center does. */
    void dismiss(String key) {
        try {
            cancelNotification(key);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to dismiss " + key, e);
        }
    }

    @Override
    public void onListenerConnected() {
        update();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        update();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn, RankingMap rankingMap,
            int reason) {
        update();
    }

    @Override
    public void onNotificationRankingUpdate(RankingMap rankingMap) {
        update();
    }

    private void update() {
        if (!mRegistered) return;
        final StatusBarNotification[] active;
        final RankingMap rankings;
        try {
            active = getActiveNotifications();
            rankings = getCurrentRanking();
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to read the active notifications", e);
            return;
        }
        StatusBarNotification newest = null;
        if (active != null) {
            for (StatusBarNotification sbn : active) {
                Ranking ranking = null;
                if (rankings != null) {
                    ranking = new Ranking();
                    if (!rankings.getRanking(sbn.getKey(), ranking)) ranking = null;
                }
                if (!NotificationFilter.isEligible(mContext, sbn, ranking)) continue;
                if (newest == null || sbn.getPostTime() > newest.getPostTime()) newest = sbn;
            }
        }
        if (sameShown(newest, mLatest)) return;
        mLatest = newest;
        mCallback.onLatestChanged(newest);
    }

    private static boolean sameShown(@Nullable StatusBarNotification a,
            @Nullable StatusBarNotification b) {
        if (a == null || b == null) return a == b;
        return Objects.equals(a.getKey(), b.getKey()) && a.getPostTime() == b.getPostTime();
    }
}
