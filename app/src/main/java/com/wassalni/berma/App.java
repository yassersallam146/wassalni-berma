package com.wassalni.berma;

public class App extends android.app.Application {
    @Override public void onCreate() { super.onCreate(); Fb.init(this); }
}
