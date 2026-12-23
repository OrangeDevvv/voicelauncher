package com.vozlauncher;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

abstract class Base extends Activity {
    private String lang;

    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(Lang.wrap(c)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        lang = Lang.get(this);
    }

    @Override protected void onStart() {
        super.onStart();
        if (!lang.equals(Lang.get(this))) recreate();
    }
}
