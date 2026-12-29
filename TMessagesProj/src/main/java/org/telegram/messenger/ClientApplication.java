package org.telegram.messenger;

import android.app.Application;
import android.content.Context;
import android.os.Handler;

/** Process bootstrap shared by the original and independent launch paths. */
public abstract class ClientApplication extends Application {
    public static volatile Context applicationContext;
    public static volatile Handler applicationHandler;

    @Override public void onCreate() {
        try {
            applicationContext = getApplicationContext();
        } catch (Throwable ignore) {

        }

        super.onCreate();

    }
    protected final void initializeMainQueue() {
        if (applicationContext == null) applicationContext = getApplicationContext();
        applicationHandler = new Handler(applicationContext.getMainLooper());
    }
}
