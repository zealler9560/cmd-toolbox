package io.github.zealler9560.cmdtoolbox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 命令工具箱: one-tap export of useful Android diagnostic dumps.
 * Each command writes a .txt into /sdcard/Download/CmdToolbox/ which the
 * user can then send to Muse for parsing.
 */
public class MainActivity extends Activity {

    static final String OUT_DIR = "/sdcard/Download/CmdToolbox";

    static class Cmd {
        String group, name, desc, shell, outFile;
        boolean root, needsPkg;
        Button shareBtn;
        String lastPath;

        Cmd(String group, String name, String desc, String shell, String outFile,
            boolean root, boolean needsPkg) {
            this.group = group;
            this.name = name;
            this.desc = desc;
            this.shell = shell;
            this.outFile = outFile;
            this.root = root;
            this.needsPkg = needsPkg;
        }
    }

    private final List<Cmd> cmds = new ArrayList<Cmd>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView statusView;
    private volatile boolean busy = false;

    private void addCmds() {
        String g = "行为审计（查手机被用过什么）";
        cmds.add(new Cmd(g, "使用记录 usagestats",
                "哪个 App 哪个页面几点打开、停多久、解锁/锁屏事件，约 24 小时",
                "dumpsys usagestats", "usagestats.txt", true, false));
        cmds.add(new Cmd(g, "权限调用 appops",
                "哪个 App 用过定位、相机、麦克风、通讯录，带时间",
                "dumpsys appops", "appops.txt", true, false));
        cmds.add(new Cmd(g, "通知记录 notification",
                "来过什么通知、被点开过没有",
                "dumpsys notification", "notification.txt", true, false));
        cmds.add(new Cmd(g, "耗电记录 batterystats",
                "每个 App 的耗电、唤醒次数、运行时长",
                "dumpsys batterystats", "batterystats.txt", true, false));
        cmds.add(new Cmd(g, "流量记录 netstats",
                "每个 App 什么时段用了多少流量",
                "dumpsys netstats detail", "netstats.txt", true, false));
        cmds.add(new Cmd(g, "定位记录 location",
                "哪些 App 请求过定位",
                "dumpsys location", "location.txt", true, false));

        g = "应用盘点";
        cmds.add(new Cmd(g, "第三方应用列表",
                "只列自己装的应用包名",
                "pm list packages -3", "pm-list.txt", false, false));
        cmds.add(new Cmd(g, "单个应用详情",
                "版本、权限、首次安装和最后更新时间（运行时填包名）",
                "dumpsys package {pkg}", "package.txt", true, true));

        g = "系统与日志";
        cmds.add(new Cmd(g, "系统日志 logcat",
                "App 闪退、报错时导这个",
                "logcat -d", "logcat.txt", true, false));
        cmds.add(new Cmd(g, "内核日志 dmesg",
                "驱动、底层问题时用",
                "dmesg", "dmesg.txt", true, false));
        cmds.add(new Cmd(g, "系统属性 getprop",
                "版本、机型等全部系统属性",
                "getprop", "getprop.txt", false, false));

        g = "存储空间";
        cmds.add(new Cmd(g, "空间占用排行",
                "内部存储里哪个文件夹最占地方",
                "du -sh /data/media/0/* 2>/dev/null | sort -h", "du.txt", true, false));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addCmds();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("命令工具箱");
        title.setTextSize(22);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setText("Root 状态：检测中…");
        statusView.setTextSize(14);
        statusView.setPadding(0, dp(8), 0, dp(4));
        root.addView(statusView);

        Button allBtn = new Button(this);
        allBtn.setText("一键全部导出（不含单个应用详情）");
        allBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportAll(); }
        });
        root.addView(allBtn);

        String lastGroup = null;
        for (final Cmd c : cmds) {
            if (!c.group.equals(lastGroup)) {
                lastGroup = c.group;
                TextView h = new TextView(this);
                h.setText(c.group);
                h.setTextSize(17);
                h.setPadding(0, dp(16), 0, dp(4));
                root.addView(h);
            }
            root.addView(buildRow(c));
        }

        TextView foot = new TextView(this);
        foot.setText("导出文件在 Download/CmdToolbox/ 里，发给 Muse 即可解析。首次运行会弹 Root 授权，请给本应用授权。");
        foot.setTextSize(12);
        foot.setPadding(0, dp(16), 0, 0);
        root.addView(foot);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        checkRoot();
    }

    private View buildRow(final Cmd c) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, dp(8));

        TextView name = new TextView(this);
        name.setText(c.name + (c.root ? "（需 Root）" : ""));
        name.setTextSize(16);
        box.addView(name);

        TextView desc = new TextView(this);
        desc.setText(c.desc);
        desc.setTextSize(13);
        box.addView(desc);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        Button run = new Button(this);
        run.setText("导出");
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (c.needsPkg) askPkgAndRun(c); else runCmd(c, null);
            }
        });
        btns.addView(run, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button copy = new Button(this);
        copy.setText("复制命令");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String text = (c.root ? "su -c \"" : "") + c.shell
                        + " > " + OUT_DIR + "/" + c.outFile + (c.root ? "\"" : "");
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("cmd", text));
                Toast.makeText(MainActivity.this, "命令已复制", Toast.LENGTH_SHORT).show();
            }
        });
        btns.addView(copy, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        c.shareBtn = new Button(this);
        c.shareBtn.setText("分享文件");
        c.shareBtn.setEnabled(false);
        c.shareBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareCmd(c); }
        });
        btns.addView(c.shareBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        box.addView(btns);
        return box;
    }

    private void askPkgAndRun(final Cmd c) {
        final EditText input = new EditText(this);
        input.setHint("包名，如 com.tencent.mm");
        input.setText("com.tencent.mm");
        new AlertDialog.Builder(this)
                .setTitle("输入要查的包名")
                .setView(input)
                .setPositiveButton("导出", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String pkg = input.getText().toString().trim();
                        if (pkg.length() > 0) runCmd(c, pkg);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void checkRoot() {
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = exec(new String[]{"su", "-c", "id"}, null) == 0;
                main.post(new Runnable() {
                    @Override public void run() {
                        statusView.setText("Root 状态：" + (ok ? "已获取，可以导出" : "未获取，导出会失败（请在 KernelSU 里给本应用授权）"));
                    }
                });
            }
        }).start();
    }

    /** Run a command; out receives stdout (may be null). Returns exit code or -1. */
    private int exec(String[] argv, StringBuilder out) {
        try {
            Process p = new ProcessBuilder(argv).redirectErrorStream(true).start();
            java.io.InputStream in = p.getInputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (out != null) out.append(new String(buf, 0, n, "UTF-8"));
            }
            return p.waitFor();
        } catch (Exception e) {
            return -1;
        }
    }

    private void runCmd(final Cmd c, final String pkg) {
        if (busy) { Toast.makeText(this, "正在导出中，等一下", Toast.LENGTH_SHORT).show(); return; }
        busy = true;
        statusView.setText("正在导出：" + c.name + " …");
        new Thread(new Runnable() {
            @Override public void run() {
                String shell = c.shell;
                String outName = c.outFile;
                if (pkg != null) {
                    shell = shell.replace("{pkg}", pkg);
                    outName = "package-" + pkg + ".txt";
                }
                final String outPath = OUT_DIR + "/" + outName;
                String full = "mkdir -p " + OUT_DIR + " && " + shell + " > " + outPath;
                String[] argv = c.root
                        ? new String[]{"su", "-c", full}
                        : new String[]{"sh", "-c", full};
                int code = exec(argv, null);
                final File f = new File(outPath);
                final boolean ok = code == 0 && f.exists() && f.length() > 0;
                final String doneName = c.name;
                final String donePath = outPath;
                main.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (ok) {
                            c.lastPath = donePath;
                            c.shareBtn.setEnabled(true);
                            statusView.setText("已导出：" + doneName + " → " + donePath
                                    + "（" + f.length() / 1024 + " KB）");
                            scanFile(donePath);
                        } else {
                            statusView.setText("导出失败：" + doneName + "（检查 Root 授权）");
                        }
                    }
                });
            }
        }).start();
    }

    private void exportAll() {
        if (busy) { Toast.makeText(this, "正在导出中，等一下", Toast.LENGTH_SHORT).show(); return; }
        busy = true;
        new Thread(new Runnable() {
            @Override public void run() {
                int done = 0, total = 0;
                for (Cmd c : cmds) {
                    if (c.needsPkg) continue;
                    total++;
                    final String nm = c.name;
                    main.post(new Runnable() {
                        @Override public void run() { statusView.setText("一键导出中：" + nm + " …"); }
                    });
                    String full = "mkdir -p " + OUT_DIR + " && " + c.shell + " > " + OUT_DIR + "/" + c.outFile;
                    String[] argv = c.root
                            ? new String[]{"su", "-c", full}
                            : new String[]{"sh", "-c", full};
                    int code = exec(argv, null);
                    File f = new File(OUT_DIR + "/" + c.outFile);
                    if (code == 0 && f.exists() && f.length() > 0) {
                        done++;
                        final Cmd cc = c;
                        final String p = OUT_DIR + "/" + c.outFile;
                        main.post(new Runnable() {
                            @Override public void run() {
                                cc.lastPath = p;
                                cc.shareBtn.setEnabled(true);
                            }
                        });
                        scanFile(OUT_DIR + "/" + c.outFile);
                    }
                }
                final int d = done, t = total;
                main.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        statusView.setText("一键导出完成：" + d + "/" + t + " 个文件在 Download/CmdToolbox/");
                    }
                });
            }
        }).start();
    }

    private void scanFile(String path) {
        MediaScannerConnection.scanFile(this, new String[]{path}, new String[]{"text/plain"}, null);
    }

    private void shareCmd(final Cmd c) {
        if (c.lastPath == null) return;
        final File f = new File(c.lastPath);
        MediaScannerConnection.scanFile(this, new String[]{c.lastPath}, new String[]{"text/plain"},
                new MediaScannerConnection.OnScanCompletedListener() {
                    @Override public void onScanCompleted(String path, final Uri uri) {
                        main.post(new Runnable() {
                            @Override public void run() {
                                Intent it = new Intent(Intent.ACTION_SEND);
                                it.setType("text/plain");
                                if (uri != null) {
                                    it.putExtra(Intent.EXTRA_STREAM, uri);
                                    it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                }
                                startActivity(Intent.createChooser(it, "分享 " + f.getName()));
                            }
                        });
                    }
                });
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
