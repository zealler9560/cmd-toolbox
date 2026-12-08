package io.github.zealler9560.cmdtoolbox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 命令工具箱: one-tap export of useful Android diagnostic dumps.
 * v1.3: command output is streamed through the app into MediaStore
 * (Download/CmdToolbox), so the app can verify and share its own files.
 * (v1.0-1.2 wrote via a root shell redirect; scoped storage then hid the
 * files from the app process, so exports looked like they did nothing.)
 */
public class MainActivity extends Activity {

    static final String OUT_DIR = "/sdcard/Download/CmdToolbox";
    static final String REL_PATH = "Download/CmdToolbox";

    static class Cmd {
        String group, name, desc, shell, outFile;
        boolean root, needsPkg;
        Button shareBtn;
        Uri lastUri;
        String lastName;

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

    static class Palette {
        int bg, card, title, sub, accent, onAccent, tonalBg, tonalText, divider;
        int cardRadius, btnRadius;
    }

    private Palette pal;
    private boolean miuix;
    private final List<Cmd> cmds = new ArrayList<Cmd>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView statusView;
    private volatile boolean busy = false;

    private Palette material3() {
        Palette p = new Palette();
        p.bg = Color.parseColor("#FEF7FF");
        p.card = Color.parseColor("#F7F2FA");
        p.title = Color.parseColor("#1D1B20");
        p.sub = Color.parseColor("#49454F");
        p.accent = Color.parseColor("#6750A4");
        p.onAccent = Color.WHITE;
        p.tonalBg = Color.parseColor("#E8DEF8");
        p.tonalText = Color.parseColor("#1D192B");
        p.divider = Color.parseColor("#CAC4D0");
        p.cardRadius = 24;
        p.btnRadius = 20;
        return p;
    }

    private Palette miuixPal() {
        Palette p = new Palette();
        p.bg = Color.parseColor("#F2F2F2");
        p.card = Color.WHITE;
        p.title = Color.parseColor("#1A1A1A");
        p.sub = Color.parseColor("#8A8A8A");
        p.accent = Color.parseColor("#3482FF");
        p.onAccent = Color.WHITE;
        p.tonalBg = Color.parseColor("#F0F0F0");
        p.tonalText = Color.parseColor("#1A1A1A");
        p.divider = Color.parseColor("#E6E6E6");
        p.cardRadius = 16;
        p.btnRadius = 10;
        return p;
    }

    private GradientDrawable roundRect(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private Button makeBtn(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        if (primary) {
            b.setBackground(roundRect(pal.accent, pal.btnRadius));
            b.setTextColor(pal.onAccent);
        } else {
            b.setBackground(roundRect(pal.tonalBg, pal.btnRadius));
            b.setTextColor(pal.tonalText);
        }
        return b;
    }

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
                "只列自己装的应用包名（带 uid，可对照流量记录认应用）",
                "pm list packages -3 -U", "pm-list.txt", false, false));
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
        SharedPreferences sp = getSharedPreferences("settings", MODE_PRIVATE);
        miuix = "miuix".equals(sp.getString("theme", "miuix"));
        pal = miuix ? miuixPal() : material3();
        addCmds();

        getWindow().setStatusBarColor(pal.bg);
        getWindow().getDecorView().setBackgroundColor(pal.bg);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(pal.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(10));

        TextView title = new TextView(this);
        title.setText("命令工具箱");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(pal.title);
        header.addView(title);

        statusView = new TextView(this);
        statusView.setText("Root 状态：检测中…");
        statusView.setTextSize(13);
        statusView.setTextColor(pal.sub);
        statusView.setPadding(0, dp(6), 0, dp(10));
        header.addView(statusView);

        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView themeLabel = new TextView(this);
        themeLabel.setText("主题：");
        themeLabel.setTextSize(14);
        themeLabel.setTextColor(pal.title);
        themeRow.addView(themeLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button m3Btn = makeBtn("谷歌 Material 3", !miuix);
        m3Btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTheme(false); }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(38), 1);
        lp1.setMargins(dp(6), 0, 0, 0);
        themeRow.addView(m3Btn, lp1);

        Button miBtn = makeBtn("小米 Miuix", miuix);
        miBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTheme(true); }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(38), 1);
        lp2.setMargins(dp(8), 0, 0, 0);
        themeRow.addView(miBtn, lp2);
        header.addView(themeRow);

        Button allBtn = makeBtn("一键全部导出（不含单个应用详情）", true);
        allBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportAll(); }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        alp.setMargins(0, dp(10), 0, 0);
        header.addView(allBtn, alp);

        page.addView(header);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(2), dp(12), dp(12));

        Map<String, List<Cmd>> groups = new LinkedHashMap<String, List<Cmd>>();
        for (Cmd c : cmds) {
            List<Cmd> l = groups.get(c.group);
            if (l == null) { l = new ArrayList<Cmd>(); groups.put(c.group, l); }
            l.add(c);
        }
        for (Map.Entry<String, List<Cmd>> e : groups.entrySet()) {
            list.addView(buildCard(e.getKey(), e.getValue()));
        }

        TextView foot = new TextView(this);
        foot.setText("导出文件在 Download/CmdToolbox/ 里，发给 Muse 即可解析。首次运行会弹 Root 授权，请给本应用授权。");
        foot.setTextSize(12);
        foot.setTextColor(pal.sub);
        foot.setPadding(dp(4), dp(4), dp(4), dp(8));
        list.addView(foot);

        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        page.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(page);
        checkRoot();
    }

    private void switchTheme(boolean toMiuix) {
        if (toMiuix == miuix) return;
        SharedPreferences sp = getSharedPreferences("settings", MODE_PRIVATE);
        sp.edit().putString("theme", toMiuix ? "miuix" : "m3").apply();
        recreate();
    }

    private View buildCard(String group, List<Cmd> items) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(pal.card, pal.cardRadius));
        card.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(clp);

        TextView h = new TextView(this);
        h.setText(group);
        h.setTextSize(15);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setTextColor(pal.title);
        h.setPadding(0, 0, 0, dp(2));
        card.addView(h);

        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(pal.divider);
                card.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
            card.addView(buildRow(items.get(i)));
        }
        return card;
    }

    private View buildRow(final Cmd c) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(10));

        TextView name = new TextView(this);
        name.setText(c.name + (c.root ? "（需 Root）" : ""));
        name.setTextSize(16);
        name.setTextColor(pal.title);
        box.addView(name);

        TextView desc = new TextView(this);
        desc.setText(c.desc);
        desc.setTextSize(13);
        desc.setTextColor(pal.sub);
        desc.setPadding(0, dp(2), 0, dp(8));
        box.addView(desc);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        Button run = makeBtn("导出", true);
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (c.needsPkg) askPkgAndRun(c); else runCmd(c, null);
            }
        });
        btns.addView(run, new LinearLayout.LayoutParams(0, dp(40), 1));

        Button copy = makeBtn("复制命令", false);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String text = (c.root ? "su -c \"" : "") + c.shell
                        + " > " + OUT_DIR + "/" + c.outFile + (c.root ? "\"" : "");
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("cmd", text));
                Toast.makeText(MainActivity.this, "命令已复制", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(40), 1);
        clp.setMargins(dp(8), 0, 0, 0);
        btns.addView(copy, clp);

        c.shareBtn = makeBtn("分享文件", false);
        c.shareBtn.setEnabled(false);
        c.shareBtn.setAlpha(0.45f);
        c.shareBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareCmd(c); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(40), 1);
        slp.setMargins(dp(8), 0, 0, 0);
        btns.addView(c.shareBtn, slp);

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
                final boolean ok = execCode(new String[]{"su", "-c", "id"}) == 0;
                main.post(new Runnable() {
                    @Override public void run() {
                        statusView.setText("Root 状态：" + (ok ? "已获取，可以导出" : "未获取，导出会失败（请在 KernelSU 里给本应用授权）"));
                    }
                });
            }
        }).start();
    }

    /** Run argv, discard output, return exit code (-1 on error). */
    private int execCode(String[] argv) {
        try {
            Process p = new ProcessBuilder(argv).redirectErrorStream(true).start();
            InputStream in = p.getInputStream();
            byte[] buf = new byte[4096];
            while (in.read(buf) != -1) { /* drain */ }
            return p.waitFor();
        } catch (Exception e) {
            return -1;
        }
    }

    static class Result {
        boolean ok;
        long bytes;
        Uri uri;
        String displayName;
        int exitCode;
        String error;
    }

    /**
     * Run the command and stream its stdout into a MediaStore Downloads
     * entry owned by this app, so the result is visible and shareable.
     */
    private Result doExport(Cmd c, String pkg) {
        Result r = new Result();
        String shell = c.shell;
        String outName = c.outFile;
        if (pkg != null) {
            shell = shell.replace("{pkg}", pkg);
            outName = "package-" + pkg + ".txt";
        }
        r.displayName = outName;
        String[] argv = c.root
                ? new String[]{"su", "-c", shell}
                : new String[]{"sh", "-c", shell};
        ContentResolver cr = getContentResolver();
        Uri uri = null;
        try {
            // remove our own previous export of the same name
            try {
                cr.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        MediaStore.Downloads.RELATIVE_PATH + "=? AND "
                                + MediaStore.Downloads.DISPLAY_NAME + "=?",
                        new String[]{REL_PATH + "/", outName});
            } catch (Exception ignored) { }

            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, outName);
            cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, REL_PATH);
            cv.put(MediaStore.Downloads.IS_PENDING, 1);
            uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) { r.error = "MediaStore insert 返回空"; return r; }
            r.uri = uri;

            Process p = new ProcessBuilder(argv).redirectErrorStream(false).start();
            // drain stderr so a chatty command cannot block on a full pipe
            final InputStream err = p.getErrorStream();
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        byte[] b = new byte[4096];
                        while (err.read(b) != -1) { /* discard */ }
                    } catch (Exception ignored) { }
                }
            }).start();
            OutputStream os = cr.openOutputStream(uri);
            InputStream in = p.getInputStream();
            byte[] buf = new byte[16384];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                os.write(buf, 0, n);
                total += n;
            }
            os.flush();
            os.close();
            r.exitCode = p.waitFor();
            r.bytes = total;

            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            r.ok = r.exitCode == 0 && total > 0;
            if (!r.ok && r.exitCode == 0 && total == 0) r.error = "命令无输出";
            if (r.exitCode != 0) r.error = "退出码 " + r.exitCode;
        } catch (Exception e) {
            r.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (uri != null) {
                try { cr.delete(uri, null, null); } catch (Exception ignored) { }
            }
        }
        return r;
    }

    private void markShared(final Cmd c, final Result r) {
        c.lastUri = r.uri;
        c.lastName = r.displayName;
        if (c.shareBtn != null && r.uri != null) {
            c.shareBtn.setEnabled(true);
            c.shareBtn.setAlpha(1f);
        }
    }

    private void runCmd(final Cmd c, final String pkg) {
        if (busy) { Toast.makeText(this, "正在导出中，等一下", Toast.LENGTH_SHORT).show(); return; }
        busy = true;
        statusView.setText("正在导出：" + c.name + " …");
        new Thread(new Runnable() {
            @Override public void run() {
                final Result r = doExport(c, pkg);
                main.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (r.ok) {
                            markShared(c, r);
                            statusView.setText("已导出：" + c.name + " → Download/CmdToolbox/"
                                    + r.displayName + "（" + r.bytes / 1024 + " KB）");
                        } else {
                            statusView.setText("导出失败：" + c.name + "（" + r.error + "）");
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
                for (final Cmd c : cmds) {
                    if (c.needsPkg) continue;
                    total++;
                    main.post(new Runnable() {
                        @Override public void run() { statusView.setText("一键导出中：" + c.name + " …"); }
                    });
                    final Result r = doExport(c, null);
                    if (r.ok) {
                        done++;
                        main.post(new Runnable() {
                            @Override public void run() { markShared(c, r); }
                        });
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

    private void shareCmd(final Cmd c) {
        if (c.lastUri == null) return;
        Intent it = new Intent(Intent.ACTION_SEND);
        it.setType("text/plain");
        it.putExtra(Intent.EXTRA_STREAM, c.lastUri);
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(it, "分享 " + (c.lastName == null ? "导出文件" : c.lastName)));
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
