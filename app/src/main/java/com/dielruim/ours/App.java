package com.dielruim.ours;

import android.app.Application;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    /** Общий пул для сетевых и тяжёлых операций (не на главном потоке). */
    public static final ExecutorService IO = Executors.newFixedThreadPool(3);
}
