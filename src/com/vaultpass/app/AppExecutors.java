package com.vaultpass.app;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shared bounded executors replacing ad-hoc Thread creation across VaultPass. */
public final class AppExecutors {
    public static final ExecutorService CPU = Executors.newFixedThreadPool(2);
    public static final ExecutorService DISK = Executors.newSingleThreadExecutor();
    public static final ExecutorService NET = Executors.newSingleThreadExecutor();
    public static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppExecutors() {}
}
