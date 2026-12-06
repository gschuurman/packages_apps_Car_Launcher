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

import androidx.lifecycle.ViewModelProvider;

import com.android.car.carlauncher.R;
import com.android.car.carlauncher.homescreen.CardPresenter;
import com.android.car.carlauncher.homescreen.HomeCardInterface;
import com.android.car.carlauncher.homescreen.HomeCardModule;

import java.util.List;

/**
 * Android Auto style notification card in {@link R.id#top_card}, above the media card: the newest
 * notification that is not a system or persistent one. Enabled by listing this class in
 * {@code config_homeCardModuleClasses_vertical}.
 */
public class NotificationCardModule implements HomeCardModule {
    private NotificationCardFragment mView;
    private final CardPresenter mPresenter = new CardPresenter() {
        @Override
        public void setModels(List<HomeCardInterface.Model> models) {
            // The fragment owns its notification listener; there are no models.
        }
    };

    @Override
    public void setViewModelProvider(ViewModelProvider viewModelProvider) {
    }

    @Override
    public int getCardResId() {
        return R.id.top_card;
    }

    @Override
    public CardPresenter getCardPresenter() {
        return mPresenter;
    }

    @Override
    public NotificationCardFragment getCardView() {
        if (mView == null) {
            mView = new NotificationCardFragment();
            mPresenter.setView(mView);
        }
        return mView;
    }
}
