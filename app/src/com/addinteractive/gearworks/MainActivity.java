package com.addinteractive.gearworks;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;

/** GEARWORKS — a fresh start (Jeff, 2026-12-01). Nexus OS was the
 *  testbed; this is the focused build: one mode at a time, built
 *  around Gizmo's Space. v0.1 is deliberately EMPTY — no UI, no
 *  icons, no terminal. The whole app is the animated background:
 *  the inside of the phone with the glass gone — a steampunk watch
 *  movement fused with modern electronics, gears meshing and
 *  turning under the screen. UI gets built around it later. */
public class MainActivity extends Activity {
    private GearworksView view;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        view = new GearworksView(this);
        setContentView(view);
    }

    @Override public void onBackPressed() {
        if (view != null && view.closeUiIfOpen()) return;
        super.onBackPressed();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
}
