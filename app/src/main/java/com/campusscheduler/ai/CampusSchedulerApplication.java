package com.campusscheduler.ai;

import android.app.Application;
import com.campusscheduler.ai.utils.ThemeHelper;

public class CampusSchedulerApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeHelper.applySavedTheme(this);
    }
}
