package com.addinteractive.gearworks;

import android.app.Activity;
import android.app.role.RoleManager;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

/** GEARWORKS — a fresh start (Jeff, 2026-12-01). Nexus OS was the
 *  testbed; this is the focused build: one mode at a time, built
 *  around Gizmo's Space. v0.1 is deliberately EMPTY — no UI, no
 *  icons, no terminal. The whole app is the animated background:
 *  the inside of the phone with the glass gone — a steampunk watch
 *  movement fused with modern electronics, gears meshing and
 *  turning under the screen. UI gets built around it later. */
public class MainActivity extends Activity {
    private GearworksView view;

    // ---- real home-screen widgets (v0.26): one widget lives in the
    // Control Hub's WIDGET panel, hosted the way real launchers do it
    private static final int HOST_ID = 7119;
    private static final int REQ_PICK = 9101, REQ_CONFIG = 9102;
    // ---- terminal keyboard overlay (v0.27): a transparent EditText
    // sits on the terminal's input strip; the canvas draws the text
    private EditText termEdit;
    private boolean termShown = false;

    private AppWidgetManager widgetManager;
    private AppWidgetHost widgetHost;
    private FrameLayout widgetBox;
    private int widgetId = -1;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        view = new GearworksView(this);
        FrameLayout root = new FrameLayout(this);
        root.addView(view, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        widgetBox = new FrameLayout(this);
        widgetBox.setVisibility(View.INVISIBLE);
        root.addView(widgetBox, new FrameLayout.LayoutParams(10, 10));
        setContentView(root);
        termEdit = new EditText(this);
        termEdit.setBackgroundColor(0x00000000);
        termEdit.setTextColor(0x00000000);
        termEdit.setCursorVisible(false);
        termEdit.setSingleLine(true);
        termEdit.setTextSize(10);
        termEdit.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        termEdit.setVisibility(View.INVISIBLE);
        root.addView(termEdit, new FrameLayout.LayoutParams(10, 10));
        termEdit.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (view != null) view.termSetInput(s.toString());
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
        // Jeff v0.28: the keyboard opens ONLY when the user taps into
        // the input strip — expanding the terminal never steals focus
        termEdit.setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(termEdit, InputMethodManager.SHOW_IMPLICIT);
        });
        // measure the keyboard so the view can float the terminal above it
        getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            getWindow().getDecorView().getWindowVisibleDisplayFrame(r);
            int kb = getWindow().getDecorView().getHeight() - r.bottom;
            if (view != null) view.setKeyboardH(kb > 120 ? kb : 0);
        });
        // Jeff v0.29: Enter submits AND closes the keyboard, so the
        // terminal output is fully visible; tapping the strip reopens it
        termEdit.setOnEditorActionListener((v, actionId, ev) -> {
            submitTermAndCloseKeyboard();
            return true;
        });
        termEdit.setOnKeyListener((v, keyCode, ev) -> {
            if (keyCode == android.view.KeyEvent.KEYCODE_ENTER
                    && ev.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                submitTermAndCloseKeyboard();
                return true;
            }
            return false;
        });
        widgetManager = AppWidgetManager.getInstance(this);
        widgetHost = new AppWidgetHost(this, HOST_ID);
        int saved = getSharedPreferences("gearworks", MODE_PRIVATE).getInt("widget_id", -1);
        if (saved > 0 && widgetManager.getAppWidgetInfo(saved) != null) createWidget(saved);
    }

    @Override protected void onStart() {
        super.onStart();
        if (widgetHost != null) widgetHost.startListening();
    }

    @Override protected void onStop() {
        super.onStop();
        if (widgetHost != null) widgetHost.stopListening();
    }

    /** GearworksView calls this every frame the hub is drawn so the
     *  real widget tracks its canvas panel exactly. */
    public void layoutWidgetPanel(float x, float y, float w, float h, boolean show) {
        if (widgetBox == null) return;
        boolean want = show && widgetId > 0;
        if ((widgetBox.getVisibility() == View.VISIBLE) != want)
            widgetBox.setVisibility(want ? View.VISIBLE : View.INVISIBLE);
        if (!want) return;
        widgetBox.setX(x); widgetBox.setY(y);
        ViewGroup.LayoutParams lp = widgetBox.getLayoutParams();
        if (lp.width != (int) w || lp.height != (int) h) {
            lp.width = (int) w; lp.height = (int) h;
            widgetBox.setLayoutParams(lp);
        }
    }

    public boolean hasWidget() { return widgetId > 0; }

    private void submitTermAndCloseKeyboard() {
        if (view != null) view.termSubmit();
        termEdit.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(termEdit.getWindowToken(), 0);
        termEdit.clearFocus();
    }

    /** GearworksView calls this while the terminal is expanded so the
     *  keyboard sits exactly on the terminal's input strip. */
    public void layoutTermEdit(float x, float y, float w, float h, boolean show) {
        if (termEdit == null) return;
        if (show != termShown) {
            termShown = show;
            termEdit.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            if (!show) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(termEdit.getWindowToken(), 0);
                termEdit.clearFocus();
                termEdit.setText("");
            }
        }
        if (!show) return;
        termEdit.setX(x); termEdit.setY(y);
        ViewGroup.LayoutParams lp = termEdit.getLayoutParams();
        if (lp.width != (int) w || lp.height != (int) h) {
            lp.width = (int) w; lp.height = (int) h;
            termEdit.setLayoutParams(lp);
        }
    }

    public void pickWidget() {
        try {
            int id = widgetHost.allocateAppWidgetId();
            Intent pick = new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK);
            pick.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            startActivityForResult(pick, REQ_PICK);
        } catch (Exception ignored) { }
    }

    public void removeWidget() {
        if (widgetId > 0) {
            try { widgetHost.deleteAppWidgetId(widgetId); } catch (Exception ignored) { }
            widgetId = -1;
            widgetBox.removeAllViews();
            widgetBox.setVisibility(View.INVISIBLE);
            getSharedPreferences("gearworks", MODE_PRIVATE).edit().remove("widget_id").apply();
            if (view != null) view.setWidgetPresent(false);
        }
    }

    private void createWidget(int id) {
        try {
            AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(id);
            if (info == null) return;
            AppWidgetHostView hv = widgetHost.createView(this, id, info);
            hv.setAppWidget(id, info);
            widgetBox.removeAllViews();
            widgetBox.addView(hv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            widgetId = id;
            getSharedPreferences("gearworks", MODE_PRIVATE).edit().putInt("widget_id", id).apply();
            if (view != null) view.setWidgetPresent(true);
        } catch (Exception ignored) { }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK || req == REQ_CONFIG) {
            int id = data != null
                ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
            if (res == RESULT_OK && id > 0) {
                if (req == REQ_PICK) {
                    AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(id);
                    if (info != null && info.configure != null) {
                        Intent cfg = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE);
                        cfg.setComponent(info.configure);
                        cfg.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                        try { startActivityForResult(cfg, REQ_CONFIG); return; }
                        catch (Exception ignored) { }
                    }
                }
                createWidget(id);
            } else if (id > 0) {
                try { widgetHost.deleteAppWidgetId(id); } catch (Exception ignored) { }
            }
        }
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
