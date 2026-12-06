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

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Parcelable;
import android.os.UserHandle;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.android.car.assist.CarVoiceInteractionSession;
import com.android.car.assist.client.CarAssistUtils;
import com.android.car.carlauncher.R;
import com.android.car.carlauncher.homescreen.HomeCardInterface;

import java.util.Date;
import java.util.List;

/**
 * The notification card: app, time, title and text of the newest notification. Tap opens it,
 * a sideways swipe dismisses it, and a message the assistant can read gets a read-aloud button
 * (the same assistant request as the notification center's play button). The card wraps its
 * content and is hidden while there is nothing to show, so the media card below gets the space.
 */
public final class NotificationCardFragment extends Fragment
        implements HomeCardInterface.View, LatestNotificationListener.Callback {
    private static final String TAG = "NotificationCard";
    /** Share of the card width a swipe must travel to dismiss. */
    private static final float DISMISS_FRACTION = 0.35f;

    @Nullable
    private ViewGroup mContainer;
    private View mCard;
    private ImageView mIcon;
    private TextView mHeader;
    private TextView mTime;
    private TextView mTitle;
    private TextView mText;
    private ImageButton mReadAloud;
    private LatestNotificationListener mListener;
    private CarAssistUtils mAssist;
    @Nullable
    private StatusBarNotification mShown;

    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        mContainer = container;
        return inflater.inflate(R.layout.card_notification, container, false);
    }

    @Override
    public void onViewCreated(View view, @Nullable Bundle savedInstanceState) {
        mCard = view.findViewById(R.id.notification_card);
        mIcon = view.findViewById(R.id.notification_icon);
        mHeader = view.findViewById(R.id.notification_header);
        mTime = view.findViewById(R.id.notification_time);
        mTitle = view.findViewById(R.id.notification_title);
        mText = view.findViewById(R.id.notification_text);
        mReadAloud = view.findViewById(R.id.notification_read_aloud);
        mCard.setOnClickListener(v -> open());
        mCard.setOnTouchListener(new SwipeToDismiss());
        mReadAloud.setOnClickListener(v -> readAloud());
        mAssist = new CarAssistUtils(requireContext());
        mListener = new LatestNotificationListener(requireContext(), this);
        mListener.register();
        // Compact (Android Auto style): only as tall as its content; the media card takes the rest
        if (mContainer != null) {
            final ViewGroup.LayoutParams lp = mContainer.getLayoutParams();
            if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                mContainer.setLayoutParams(lp);
            }
        }
        show(mListener.latest());
    }

    @Override
    public void onResume() {
        super.onResume();
        // CarLauncher makes the container visible again when it (re)initializes the cards
        show(mListener.latest());
    }

    @Override
    public void onDestroyView() {
        mListener.unregister();
        mShown = null;
        super.onDestroyView();
    }

    @Override
    public void hideCard() {
        if (mContainer != null) mContainer.setVisibility(View.GONE);
    }

    @Override
    public Fragment getFragment() {
        return this;
    }

    @Override
    public void onLatestChanged(@Nullable StatusBarNotification sbn) {
        if (getView() != null) show(sbn);
    }

    private void show(@Nullable StatusBarNotification sbn) {
        mShown = sbn;
        if (sbn == null) {
            hideCard();
            return;
        }
        final Context context = requireContext();
        final Notification n = sbn.getNotification();
        final Bundle extras = n.extras;
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(text)) text = extras.getCharSequence(Notification.EXTRA_TEXT);

        // Messages: the newest message, with its sender in a group conversation
        final Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        final List<Notification.MessagingStyle.Message> list =
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages);
        if (!list.isEmpty()) {
            final Notification.MessagingStyle.Message last = list.get(list.size() - 1);
            final CharSequence sender =
                    last.getSenderPerson() != null ? last.getSenderPerson().getName() : null;
            final CharSequence conversation =
                    extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            final boolean group = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)
                    && !TextUtils.isEmpty(sender)
                    && !TextUtils.equals(sender, conversation);
            if (!TextUtils.isEmpty(conversation)) {
                title = conversation;
                text = group ? TextUtils.concat(sender, ": ", last.getText()) : last.getText();
            } else {
                if (!TextUtils.isEmpty(sender)) title = sender;
                text = last.getText();
            }
        }

        final CharSequence appName = appName(context, sbn);
        final String time = DateFormat.getTimeFormat(context).format(new Date(sbn.getPostTime()));
        mHeader.setText(appName);
        mTime.setText(time);
        mTitle.setText(title);
        mTitle.setVisibility(TextUtils.isEmpty(title) ? View.GONE : View.VISIBLE);
        mText.setText(text);
        mText.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
        mIcon.setImageDrawable(icon(context, sbn));
        mReadAloud.setVisibility(CarAssistUtils.isCarCompatibleMessagingNotification(sbn)
                ? View.VISIBLE : View.GONE);
        mCard.setContentDescription(getString(R.string.notification_card_description,
                TextUtils.isEmpty(appName) ? "" : appName));
        mCard.animate().cancel();
        mCard.setTranslationX(0f);
        mCard.setAlpha(1f);
        if (mContainer != null) mContainer.setVisibility(View.VISIBLE);
    }

    @Nullable
    private static CharSequence appName(Context context, StatusBarNotification sbn) {
        final CharSequence substitute = sbn.getNotification().extras.getCharSequence(
                Notification.EXTRA_SUBSTITUTE_APP_NAME);
        if (!TextUtils.isEmpty(substitute)) return substitute;
        final ApplicationInfo ai = appInfo(context, sbn);
        return ai != null ? context.getPackageManager().getApplicationLabel(ai) : null;
    }

    /** The sender's picture or the notification's large icon, else the app icon. */
    @Nullable
    private static Drawable icon(Context context, StatusBarNotification sbn) {
        final Icon large = sbn.getNotification().getLargeIcon();
        if (large != null) {
            final Drawable d = large.loadDrawableAsUser(context, sbn.getUser().getIdentifier());
            if (d != null) return d;
        }
        final ApplicationInfo ai = appInfo(context, sbn);
        return ai != null ? context.getPackageManager().getApplicationIcon(ai) : null;
    }

    @Nullable
    private static ApplicationInfo appInfo(Context context, StatusBarNotification sbn) {
        try {
            return context.getPackageManager().getApplicationInfoAsUser(sbn.getPackageName(),
                    /* flags= */ 0, userId(context, sbn));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static int userId(Context context, StatusBarNotification sbn) {
        return sbn.getUserId() == UserHandle.USER_ALL ? context.getUserId() : sbn.getUserId();
    }

    /** Opens the notification's content (or its app), as a tap in the notification center does. */
    private void open() {
        final StatusBarNotification sbn = mShown;
        if (sbn == null) return;
        final Context context = requireContext();
        final Notification n = sbn.getNotification();
        final PendingIntent content = n.contentIntent;
        try {
            if (content != null) {
                final ActivityOptions options = ActivityOptions.makeBasic();
                options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                content.send(context, 0, null, null, null, null, options.toBundle());
            } else {
                final Intent launch = context.getPackageManager()
                        .getLaunchIntentForPackage(sbn.getPackageName());
                if (launch == null) return;
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivityAsUser(launch, UserHandle.of(userId(context, sbn)));
            }
        } catch (PendingIntent.CanceledException | RuntimeException e) {
            Log.w(TAG, "Unable to open " + sbn.getKey(), e);
            return;
        }
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) mListener.dismiss(sbn.getKey());
    }

    /** Asks the assistant to read the message aloud (falls back to text-to-speech). */
    private void readAloud() {
        final StatusBarNotification sbn = mShown;
        if (sbn == null) return;
        final Context context = requireContext().getApplicationContext();
        mAssist.requestAssistantVoiceAction(sbn,
                CarVoiceInteractionSession.VOICE_ACTION_READ_NOTIFICATION,
                result -> {
                    if (CarAssistUtils.ActionRequestCallback.RESULT_FAILED.equals(result)) {
                        Log.w(TAG, "Read aloud failed for " + sbn.getKey());
                        mCard.post(() -> Toast.makeText(context,
                                R.string.notification_card_read_failed,
                                Toast.LENGTH_SHORT).show());
                    }
                });
    }

    /**
     * Sideways drag moves and fades the card; released past {@link #DISMISS_FRACTION} of its
     * width (or flung) it flies out and the notification is dismissed. Taps still click.
     */
    private final class SwipeToDismiss implements View.OnTouchListener {
        private final int mSlop = ViewConfiguration.get(requireContext()).getScaledTouchSlop();
        private final float mFlingVelocity =
                ViewConfiguration.get(requireContext()).getScaledMinimumFlingVelocity() * 4f;
        private float mDownX;
        private float mDownY;
        private float mLastX;
        private long mLastTime;
        private float mVelocity;
        private boolean mDragging;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mDownX = mLastX = e.getRawX();
                    mDownY = e.getRawY();
                    mLastTime = e.getEventTime();
                    mVelocity = 0f;
                    mDragging = false;
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    final float dx = e.getRawX() - mDownX;
                    final float dy = e.getRawY() - mDownY;
                    final long dt = e.getEventTime() - mLastTime;
                    if (dt > 0) mVelocity = (e.getRawX() - mLastX) * 1000f / dt;
                    mLastX = e.getRawX();
                    mLastTime = e.getEventTime();
                    if (!mDragging && Math.abs(dx) > mSlop && Math.abs(dx) > Math.abs(dy)) {
                        mDragging = true;
                        // No click after a drag
                        final MotionEvent cancel = MotionEvent.obtain(e);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        v.onTouchEvent(cancel);
                        cancel.recycle();
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    if (!mDragging) return false;
                    v.setTranslationX(dx);
                    v.setAlpha(1f - Math.min(1f, Math.abs(dx) / v.getWidth()));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (!mDragging) return false;
                    mDragging = false;
                    final float dx = e.getRawX() - mDownX;
                    final boolean flung = e.getActionMasked() == MotionEvent.ACTION_UP
                            && Math.abs(mVelocity) > mFlingVelocity
                            && Math.signum(mVelocity) == Math.signum(dx);
                    if (Math.abs(dx) > v.getWidth() * DISMISS_FRACTION || flung) {
                        final StatusBarNotification sbn = mShown;
                        v.animate().translationX(Math.signum(dx) * v.getWidth()).alpha(0f)
                                .setDuration(150)
                                .withEndAction(() -> {
                                    if (sbn == null) return;
                                    mListener.dismiss(sbn.getKey());
                                    // Still shown after a moment: the dismiss didn't take
                                    v.postDelayed(() -> {
                                        if (mShown == sbn) {
                                            v.setTranslationX(0f);
                                            v.setAlpha(1f);
                                        }
                                    }, 1000);
                                })
                                .start();
                    } else {
                        v.animate().translationX(0f).alpha(1f).setDuration(150).start();
                    }
                    return true;
                }
                default:
                    return false;
            }
        }
    }
}
