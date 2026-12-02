package com.addinteractive.gearworks;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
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

    /** Ask Android to make Gearworks the home app. Launched from the
     *  Activity with startActivityForResult and NO NEW_TASK flag —
     *  the role dialog only appears when requested this way. Falls
     *  back to the Default apps settings page. */
    public void requestHomeRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_HOME)) return; // already home
                    startActivityForResult(
                        rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 9023);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (Exception ignored) { }
        }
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
