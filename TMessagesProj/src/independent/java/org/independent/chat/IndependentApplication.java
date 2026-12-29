package org.independent.chat;

import org.telegram.messenger.ClientApplication;

/** No Telegram accounts, push services, JNI, or MTProto initialization. */
public final class IndependentApplication extends ClientApplication {
    @Override public void onCreate() {
        super.onCreate();
        initializeMainQueue();
    }
}
