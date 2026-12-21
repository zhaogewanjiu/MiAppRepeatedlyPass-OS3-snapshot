package io.github.isxlan0.miappxspace;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;

/** Module information and project links; opening this page does not require root. */
public final class MainActivity extends Activity {
    private LinearLayout content;
    private int background, surface, ink, muted, accent, border;
    private TextView activation,frameworkInfo,healthDetail,installLog;
    private LinearLayout appRows;
    private final android.os.Handler statusHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean resumed;
    private int statusRequest;
    private final Runnable statusChanged=()->statusHandler.post(()->{if(resumed)checkStatus();});

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }
    @Override protected void onResume(){super.onResume();resumed=true;ModuleApplication.statusListeners.add(statusChanged);checkStatus();}
    @Override protected void onPause(){resumed=false;ModuleApplication.statusListeners.remove(statusChanged);statusRequest++;statusHandler.removeCallbacksAndMessages(null);super.onPause();}
    private void checkStatus() {
        final int request=++statusRequest;
        // Connection callbacks update the title immediately. Framework metadata
        // is optional and cannot hold the status behind a remote call.
        showStatus(ActivationStatus.evaluate(!ModuleApplication.services.isEmpty()));
        Thread worker=new Thread(()->{
            ActivationStatus status=ActivationStatus.read();
            statusHandler.post(()->{
                if(!resumed||request!=statusRequest)return;
                showStatus(status);
            });
        },"MiApp-status");worker.setDaemon(true);worker.start();
    }
    private void showStatus(ActivationStatus status) {
        activation.setText(status.title);activation.setTextColor(status.problem?Color.rgb(190,65,55):status.healthy?accent:ink);
        frameworkInfo.setText(status.framework);healthDetail.setText(status.detail);
        healthDetail.setVisibility(status.detail.isEmpty()?View.GONE:View.VISIBLE);
    }
    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }
    private GradientDrawable panel(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(16)); shape.setStroke(dp(1), border);
        return shape;
    }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private TextView text(LinearLayout parent, String copy, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(copy); view.setTextSize(size); view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8); parent.addView(view, params); return view;
    }
    private LinearLayout card(String heading) {
        LinearLayout card = column(); card.setPadding(dp(20), dp(20), dp(20), dp(16)); card.setBackground(panel(surface));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.bottomMargin = dp(16);
        content.addView(card, params);
        if (heading != null) text(card, heading, 18, ink, true);
        return card;
    }
    private void link(LinearLayout parent, String title, String url) {
        Button button = new Button(this); button.setText(title); button.setTextSize(14); button.setAllCaps(false);
        button.setTextColor(accent);
        button.setBackgroundTintList(ColorStateList.valueOf(surface));
        button.setMinHeight(dp(48)); button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setOnClickListener(view -> open(url)); parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }
    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException missing) { Toast.makeText(this, "未找到可打开链接的浏览器", Toast.LENGTH_LONG).show(); }
    }
    private void render() {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        background = Color.parseColor(dark ? "#181818" : "#F4F6FA"); surface = Color.parseColor(dark ? "#272727" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#F5F5F5" : "#172132"); muted = Color.parseColor(dark ? "#B8BDC7" : "#5D687A");
        accent = Color.parseColor(dark ? "#88A8FF" : "#345BD6"); border = Color.parseColor(dark ? "#404040" : "#E2E7F0");
        LinearLayout root = column(); root.setBackgroundColor(background);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        content = column(); content.setPadding(dp(24), dp(24), dp(24), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2)); root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        setContentView(root); root.requestApplyInsets();
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        text(content, "MiApp XSpace", 30, ink, true);
        text(content, "多分身模块  ·  " + BuildConfig.VERSION_NAME, 14, muted, false);
        LinearLayout status=card("运行状态");
        activation=text(status,"",18,ink,true);
        frameworkInfo=text(status,"",14,muted,false);
        healthDetail=text(status,"",14,muted,false);
        frameworkInfo.setTextIsSelectable(true);healthDetail.setTextIsSelectable(true);
        showStatus(ActivationStatus.evaluate(!ModuleApplication.services.isEmpty()));
        renderCreator();
        renderInstaller();
        renderAbout();
    }
    /** 把 user 0 的应用直接装进已存在的 998 / 997，全部经由 root 执行。 */
    private void renderCreator() {
        LinearLayout card=card("创建分身空间");
        text(card,"由模块直接创建下一个分身空间，顺序为 998（应用3）、997（应用4）、996（应用5）。创建完成后可在下方加载应用并装入对应空间。",14,muted,false);
        Button create=new Button(this);create.setText("创建下一个分身");create.setAllCaps(false);create.setTextSize(15);
        create.setOnClickListener(view -> {
            create.setEnabled(false); if(installLog!=null)installLog.setText("正在创建分身空间…");
            new Thread(() -> {String output=runRoot("create-next");runOnUiThread(() -> {create.setEnabled(true);if(installLog!=null)installLog.setText(output.isEmpty()?"创建完成":output);});}).start();
        });
        card.addView(create,new LinearLayout.LayoutParams(-1,-2));
    }

    private void renderInstaller() {
        LinearLayout card = card("分身应用安装");
        text(card, "选择主空间里已安装的应用，直接装进 998（应用3）或 997（应用4）。仅支持已创建的分身空间，需要 root 授权。", 14, muted, false);
        LinearLayout buttons = new LinearLayout(this); buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button load = new Button(this); load.setText("加载应用列表"); load.setAllCaps(false);
        load.setOnClickListener(view -> loadApps());
        buttons.addView(load, new LinearLayout.LayoutParams(0, -2, 1f));
        Button slots = new Button(this); slots.setText("刷新分身状态"); slots.setAllCaps(false);
        slots.setOnClickListener(view -> refreshSlots());
        buttons.addView(slots, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(buttons);
        appRows = column(); card.addView(appRows);
        installLog = text(card, "", 13, muted, false);
        installLog.setTextIsSelectable(true);
    }

    private String runRoot(String arguments) {
        try {
            String command = "CLASSPATH=" + getPackageCodePath()
                + " app_process /system/bin io.github.isxlan0.miappxspace.ProfileControl " + arguments;
            Process process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096]; int read;
            while ((read = process.getInputStream().read(chunk)) != -1) buffer.write(chunk, 0, read);
            process.waitFor();
            return buffer.toString("UTF-8").trim();
        } catch (Exception error) {
            return "ERROR: " + error;
        }
    }

    private void loadApps() {
        if (appRows == null) return;
        installLog.setText("正在读取应用列表…");
        appRows.removeAllViews();
        new Thread(() -> {
            String output = runRoot("apps");
            runOnUiThread(() -> {
                appRows.removeAllViews();
                int count = 0;
                for (String line : output.split("\n")) {
                    final String pkg = line.trim();
                    if (pkg.isEmpty() || pkg.indexOf(' ') > 0) continue;
                    String name = pkg;
                    Drawable icon = null;
                    try {
                        ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
                        name = String.valueOf(info.loadLabel(getPackageManager()));
                        icon = info.loadIcon(getPackageManager());
                    } catch (Exception ignored) { }
                    final String label = name;
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(12), dp(10), dp(12), dp(10));
                    row.setBackground(panel(surface));
                    ImageView image = new ImageView(this);
                    int size = dp(42);
                    image.setLayoutParams(new LinearLayout.LayoutParams(size, size));
                    if (icon != null) image.setImageDrawable(icon);
                    row.addView(image);
                    TextView caption = new TextView(this);
                    LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(0, -2, 1f);
                    captionParams.leftMargin = dp(14);
                    caption.setLayoutParams(captionParams);
                    caption.setText(label + "\n" + pkg);
                    caption.setTextSize(15); caption.setTextColor(ink);
                    row.addView(caption);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                    params.bottomMargin = dp(6); row.setLayoutParams(params);
                    row.setOnClickListener(view -> chooseSlot(label, pkg));
                    appRows.addView(row); count++;
                }
                installLog.setText(count > 0 ? ("共 " + count + " 个可安装应用，点击选择目标分身。") : ("没有可用应用，或 root 未授权：\n" + output));
            });
        }).start();
    }

    private void chooseSlot(String label, String pkg) {
        new android.app.AlertDialog.Builder(this)
            .setTitle(label)
            .setItems(new String[]{"装入 998（应用 3）", "装入 997（应用 4）"}, (dialog, which) -> {
                int id = which == 0 ? CloneSlots.SECOND : CloneSlots.THIRD;
                installLog.setText("正在装入 " + pkg + " → " + id + " …");
                new Thread(() -> {
                    String output = runRoot("install-slot " + pkg + " " + id);
                    runOnUiThread(() -> installLog.setText(output.isEmpty() ? "无输出" : output));
                }).start();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void refreshSlots() {
        installLog.setText("正在读取分身状态…");
        new Thread(() -> {
            String output = runRoot("status");
            runOnUiThread(() -> installLog.setText(output.isEmpty() ? "无输出" : output));
        }).start();
    }

    private void renderAbout() {
        LinearLayout project = card("关于模块");
        text(project, AppInfo.DESCRIPTION, 16, ink, false);
        text(project, "版本 " + BuildConfig.VERSION_NAME + "（" + BuildConfig.VERSION_CODE + "）\n作者 Xiao Lan / isxlan0\n模块 ID miapp_xspace\n包名 " + getPackageName(), 14, muted, false);
        text(project, "模块开源地址：\n" + AppInfo.SOURCE, 14, accent, false).setTextIsSelectable(true);
        link(project, "在 GitHub 查看源码", AppInfo.SOURCE);
        link(project, "反馈问题", AppInfo.SOURCE + "/issues");
        LinearLayout credits = card("致谢");
        text(credits, "感谢以下项目提供的接口、运行框架与实现参考。", 14, muted, false);
        for (String[] credit : AppInfo.CREDITS) {
            link(credits, credit[0], credit[2]); text(credits, credit[1], 14, muted, false);
        }
        text(credits, "原始转发库来自适配设备的 HyperOS ROM；小米 / HyperOS 系统组件并非本项目原创，其权利归相应权利人。", 14, muted, false);
        LinearLayout uninstall = card("卸载说明"); text(uninstall, AppInfo.UNINSTALL, 14, ink, false);
        LinearLayout disclaimer = card("免责声明"); text(disclaimer, AppInfo.DISCLAIMER, 14, muted, false);
        text(disclaimer, "本项目原创代码使用 MIT License；依赖项目与系统组件遵循各自许可证。", 14, muted, false);
        link(disclaimer, "查看项目许可证", AppInfo.SOURCE + "/blob/main/LICENSE");
        text(content, "MiApp XSpace · 开源项目", 12, muted, false).setGravity(Gravity.CENTER);
    }
}
