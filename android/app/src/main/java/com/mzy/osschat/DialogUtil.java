package com.mzy.osschat;

import android.app.AlertDialog;
import android.view.Window;

public class DialogUtil {
    public static void round(AlertDialog dialog) {
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(R.drawable.bg_dialog);
            window.setDimAmount(0.65f);
        }
    }
}
