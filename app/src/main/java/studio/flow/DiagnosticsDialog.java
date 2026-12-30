package studio.flow;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;

/** Show the exact snapshot to be copied. No clipboard reads or background exports. */
final class DiagnosticsDialog {
    private DiagnosticsDialog() {}

    static void show(Main main) {
        String snapshot = Diagnostics.PROCESS.summary();
        main.styleGlassDialog(new AlertDialog.Builder(main, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("脱敏诊断")
            .setMessage(snapshot)
            .setNegativeButton("关闭", null)
            .setPositiveButton("复制摘要", (dialog, which) -> copy(main, snapshot))
            .create());
    }

    private static void copy(Main main, String snapshot) {
        try {
            ClipboardManager clipboard = main.getSystemService(ClipboardManager.class);
            if (clipboard == null) {
                main.notice("剪贴板不可用");
                return;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("商隐音乐脱敏诊断", snapshot));
        } catch (RuntimeException unavailable) {
            main.notice("无法复制诊断摘要");
            return;
        }
        main.notice("已复制脱敏诊断");
    }
}
