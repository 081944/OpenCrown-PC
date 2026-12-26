package org.opencrown.mobile;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.libsdl.app.SDLActivity;

// SDL's activity (zlib, from the pinned SDL 3 source) runs SDL_main from libmain.so: tools/mobile_run/main.cpp.
// LauncherActivity starts it with the command line (eboot, --app0 folders, --root) in EXTRA_ARGS.
public class OpenCrownActivity extends SDLActivity {
    static final String EXTRA_ARGS = "org.opencrown.mobile.ARGS";
    private AlertDialog backMenu;

    // SDL main() is running in this process: the launcher must bring this activity back, never start a second game.
    static boolean gameRunning() {
        return mActivityCreated && !mSDLMainFinished;
    }

    // main() returned: the game stopped before it ran (a normal quit ends the process in main.cpp with _Exit).
    // Starting it again needs a new process (RestartActivity).
    static boolean mainFinished() {
        return mSDLMainFinished;
    }

    // SDLMain calls finish() when main() returns, i.e. the game could not start (bad dump, load error). Back to the
    // launcher, which shows why (the last "mobile_run:" line of log.txt), instead of dropping to the home screen.
    @Override
    public void finish() {
        if (mSDLMainFinished && getArguments().length > 0) {
            Intent i = new Intent(this, LauncherActivity.class);
            i.putExtra(LauncherActivity.EXTRA_GAME_FAILED, true);
            startActivity(i);
        }
        super.finish();
    }

    @Override
    protected String[] getLibraries() {
        return new String[] {"SDL3", "main"};
    }

    @Override
    protected String[] getArguments() {
        String[] a = getIntent() != null ? getIntent().getStringArrayExtra(EXTRA_ARGS) : null;
        return a != null ? a : new String[0];
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scheduleHideSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        scheduleHideSystemBars();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                showBackMenu();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        showBackMenu();
    }

    void showBackMenu() {
        if (backMenu != null && backMenu.isShowing()) {
            backMenu.dismiss();
            scheduleHideSystemBars();
            return;
        }
        final String[] items = {
            "继续游戏 (Resume)",
            "设置菜单 (Settings)",
            "应用设置并重启 (Restart)",
            "退出游戏 (Quit)"
        };
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        b.setTitle("OpenCrown Mobile");
        b.setItems(items, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which == 0) {
                    scheduleHideSystemBars();
                } else if (which == 1) {
                    Intent i = new Intent(OpenCrownActivity.this, LauncherActivity.class);
                    i.putExtra(LauncherActivity.EXTRA_OPEN_MENU, true);
                    i.putExtra(LauncherActivity.EXTRA_PAGE, 2);
                    startActivity(i);
                } else if (which == 2) {
                    Intent next = new Intent(OpenCrownActivity.this, LauncherActivity.class);
                    RestartActivity.restartInto(OpenCrownActivity.this, next);
                } else if (which == 3) {
                    finishAffinity();
                    Runtime.getRuntime().exit(0);
                }
            }
        });
        b.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                scheduleHideSystemBars();
            }
        });
        backMenu = b.create();
        backMenu.show();
    }

    // SDLActivity.onCreate shows the bars (setWindowStyle(false)) and the native SDL_WINDOW_FULLSCREEN request only
    // goes through the deprecated setSystemUiVisibility, once, which modern Android (targetSdk 35) does not keep
    // after a focus change. Hide them again ourselves with the same insets API as the launcher, every time we get
    // focus back (start, Home and back, a dialog or the shade closing), and after SDL's queued style commands run.
    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) scheduleHideSystemBars();
    }

    void scheduleHideSystemBars() {
        hideSystemBars();
        final View dv = getWindow().getDecorView();
        Runnable r = new Runnable() { public void run() { hideSystemBars(); } };
        dv.post(r);
        dv.postDelayed(r, 150);
        dv.postDelayed(r, 500);
        dv.postDelayed(r, 1200);
    }

    void hideSystemBars() {
        Window w = getWindow();
        if (w == null) return;
        w.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            w.setAttributes(lp);
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
}
