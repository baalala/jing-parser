package com.mingyue.jing;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

public class MainActivity extends Activity {

    static final String TAG = "jing";

    /* 读剪贴板的结果 */
    static final int CLIP_EMPTY = 0;      // 空的 / 读不到
    static final int CLIP_OTHER = 1;      // 有字，但不是抖音
    static final int CLIP_DONE = 2;       // 已经在解析 / 已经解析过这条
    static final int CLIP_START = 3;      // 刚发起解析

    TextView statusLine, titleLine, metaLine, tipLine, pctText;
    ProgressBar bar;
    LinearLayout btnBox, manualBox;
    View btnVideo, btnMp3, btnRetry, progBox, manualEntry;
    TextView subVideo;
    EditText manualInput;

    final Handler UI = new Handler(Looper.getMainLooper());

    Result current;
    String lastClip = "";
    boolean busy = false;
    int clipTries = 0;
    boolean sawFocus = false;

    final Douyin.Log logger = new Douyin.Log() {
        public void line(String s) {
            Log.i(TAG, s);
        }
    };

    /* 窗口拿到焦点后再读一次剪贴板；读不到就隔一会儿再试 */
    final Runnable clipTask = new Runnable() {
        public void run() {
            if (busy || isFinishing()) return;
            int r = autoClip(false);
            if (r == CLIP_EMPTY && clipTries < 5) {
                clipTries++;
                UI.postDelayed(this, 300L * clipTries);
            } else if (r == CLIP_EMPTY) {
                clipFailed();
            } else {
                clipTries = 0;
            }
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
        String saved = Prefs.dyCookie(this);
        if (saved.length() > 0) Prefs.applyCookie(saved);
        askLegacyPermission();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent it) {
        super.onNewIntent(it);
        setIntent(it);
        handleIntent(it);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 别在这儿读剪贴板：窗口还没焦点，读了也是空
        if (sawFocus) retryClip();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            sawFocus = true;
            retryClip();
        }
    }

    void retryClip() {
        clipTries = 0;
        UI.removeCallbacks(clipTask);
        UI.postDelayed(clipTask, 120);
    }

    void askLegacyPermission() {
        if (Build.VERSION.SDK_INT >= 29) return;
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    void handleIntent(Intent it) {
        String text = null;
        if (it != null && Intent.ACTION_SEND.equals(it.getAction())) {
            text = it.getStringExtra(Intent.EXTRA_TEXT);
        }
        if (!Ui.blank(text) && Douyin.looks(text)) {
            lastClip = text;
            startParse(text);
        }
    }

    /* ---------------- 界面 ---------------- */

    void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.setFillViewport(true);

        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 20);
        col.setPadding(p, Ui.dp(this, 24), p, Ui.dp(this, 30));
        sv.addView(col, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        TextView name = Ui.bold(this, "鲸解析", 32, Ui.INK);
        col.addView(name);
        name.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                cookieDialog();
                return true;
            }
        });

        TextView sub = Ui.text(this, "复制抖音链接，打开就能存", 16, Ui.DIM);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 6);
        col.addView(sub, slp);

        // ---- 状态卡 ----
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
        card.setElevation(Ui.dp(this, 1));
        int cp = Ui.dp(this, 20);
        card.setPadding(cp, cp, cp, cp);

        statusLine = Ui.bold(this, "等你的链接", 22, Ui.INK);
        card.addView(statusLine);

        titleLine = Ui.text(this, "", 19, Ui.TEXT);
        titleLine.setLineSpacing(Ui.dp(this, 3), 1f);
        titleLine.setMaxLines(5);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 8);
        card.addView(titleLine, tlp);

        metaLine = Ui.text(this, "", 15, Ui.DIM);
        metaLine.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(this, 6);
        card.addView(metaLine, mlp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = Ui.dp(this, 18);
        col.addView(card, cardLp);

        // ---- 进度 ----
        progBox = Ui.column(this);
        pctText = Ui.bold(this, "0%", 34, Ui.BLUE);
        pctText.setGravity(Gravity.CENTER);
        ((LinearLayout) progBox).addView(pctText);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        bar = pb;
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 10));
        blp.topMargin = Ui.dp(this, 6);
        blp.leftMargin = Ui.dp(this, 2);
        blp.rightMargin = Ui.dp(this, 2);
        ((LinearLayout) progBox).addView(pb, blp);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 20);
        col.addView(progBox, plp);
        progBox.setVisibility(View.GONE);

        // ---- 两个大按钮 ----
        btnBox = Ui.column(this);
        btnVideo = bigButton("保存视频", "去掉水印，画质最好", Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                saveVideo();
            }
        });
        btnVideo.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                boolean now = !Prefs.compatH264(MainActivity.this);
                Prefs.setCompatH264(MainActivity.this, now);
                Douyin.compatH264 = now;
                Ui.toast(MainActivity.this, now ? "已开兼容模式：只存 H.264" : "已关兼容模式：存画质最好的（可能是 H.265）");
                subVideo.setText(now ? "只存 H.264，音响能放" : "去掉水印，画质最好");
                return true;
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b1.topMargin = Ui.dp(this, 22);
        btnBox.addView(btnVideo, b1);
        subVideo = (TextView) ((LinearLayout) btnVideo).getChildAt(1);
        subVideo.setText(Prefs.compatH264(this) ? "只存 H.264，音响能放" : "去掉水印，画质最好");

        btnMp3 = bigButton("保存声音 MP3", "只要声音，文件很小", Ui.GREEN, new View.OnClickListener() {
            public void onClick(View v) {
                saveMp3();
            }
        });
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2.topMargin = Ui.dp(this, 14);
        btnBox.addView(btnMp3, b2);

        btnRetry = bigButton("再看一遍剪贴板", "先去抖音复制链接", Ui.ORANGE, new View.OnClickListener() {
            public void onClick(View v) {
                current = null;
                clipRetryNow();
            }
        });
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b3.topMargin = Ui.dp(this, 14);
        btnBox.addView(btnRetry, b3);
        btnRetry.setVisibility(View.GONE);

        col.addView(btnBox);

        // ---- 手动粘贴（兜底） ----
        manualEntry = Ui.medium(this, "没读到？手动粘贴链接", 0xFFEDF3FE, Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                openManual();
            }
        });
        LinearLayout.LayoutParams meLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        meLp.topMargin = Ui.dp(this, 16);
        col.addView(manualEntry, meLp);

        manualBox = Ui.column(this);
        manualBox.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
        manualBox.setElevation(Ui.dp(this, 1));
        manualBox.setPadding(cp, cp, cp, cp);
        manualBox.setVisibility(View.GONE);

        TextView mTitle = Ui.bold(this, "把链接粘在这里", 19, Ui.INK);
        manualBox.addView(mTitle);

        TextView mHint = Ui.text(this, "长按输入框选「粘贴」，或者点下面那个按钮", 14, Ui.DIM);
        LinearLayout.LayoutParams mhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mhLp.topMargin = Ui.dp(this, 6);
        manualBox.addView(mHint, mhLp);

        manualInput = new EditText(this);
        manualInput.setHint("例如：https://v.douyin.com/xxxxxxx/");
        manualInput.setHintTextColor(Ui.FAINT);
        manualInput.setTextColor(Ui.TEXT);
        manualInput.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17);
        manualInput.setGravity(Gravity.TOP | Gravity.START);
        manualInput.setMinLines(3);
        manualInput.setMaxLines(6);
        manualInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        manualInput.setBackground(Ui.round(0xFFF5F7FA, Ui.dp(this, 12),
                Ui.dp(this, 1), Ui.LINE));
        int ip = Ui.dp(this, 12);
        manualInput.setPadding(ip, ip, ip, ip);
        LinearLayout.LayoutParams miLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        miLp.topMargin = Ui.dp(this, 12);
        manualBox.addView(manualInput, miLp);

        TextView btnPaste = Ui.medium(this, "从剪贴板粘进来", 0xFFEDF3FE, Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                pasteInto();
            }
        });
        LinearLayout.LayoutParams bpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        bpLp.topMargin = Ui.dp(this, 12);
        manualBox.addView(btnPaste, bpLp);

        TextView btnGo = Ui.button(this, "开始解析", Ui.BLUE, 19f);
        btnGo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                parseManual();
            }
        });
        LinearLayout.LayoutParams bgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 58));
        bgLp.topMargin = Ui.dp(this, 10);
        manualBox.addView(btnGo, bgLp);

        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mbLp.topMargin = Ui.dp(this, 12);
        col.addView(manualBox, mbLp);

        // ---- 说明 ----
        tipLine = Ui.text(this, "", 15, Ui.DIM);
        tipLine.setLineSpacing(Ui.dp(this, 5), 1f);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tipLp.topMargin = Ui.dp(this, 26);
        col.addView(tipLine, tipLp);

        showButtons(false);
        setTip("用法很简单：\n"
                + "1. 在抖音里点【分享】→【复制链接】\n"
                + "2. 回来打开这个软件，它自己就开始解析\n"
                + "3. 存好的文件在「文件管理 → 下载」里");
    }

    View bigButton(String title, String note, int color, View.OnClickListener click) {
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.press(color, Ui.dp(this, 16)));
        int p = Ui.dp(this, 18);
        box.setPadding(p, Ui.dp(this, 15), p, Ui.dp(this, 15));
        box.setClickable(true);
        box.setElevation(Ui.dp(this, 1));
        box.setOnClickListener(click);

        TextView t = Ui.bold(this, title, 23, 0xFFFFFFFF);
        box.addView(t);

        TextView n = Ui.text(this, note, 14, 0xE6FFFFFF);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 4);
        box.addView(n, nlp);
        return box;
    }

    void setTip(String s) {
        tipLine.setText(s);
    }

    void showButtons(boolean v) {
        btnBox.setVisibility(v ? View.VISIBLE : View.GONE);
        btnVideo.setVisibility(View.VISIBLE);
        btnMp3.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.GONE);
    }

    void setBusy(boolean b) {
        busy = b;
        btnVideo.setAlpha(b ? 0.45f : 1f);
        btnMp3.setAlpha(b ? 0.45f : 1f);
        btnVideo.setClickable(!b);
        btnMp3.setClickable(!b);
    }

    void status(String s, int color) {
        statusLine.setText(s);
        statusLine.setTextColor(color);
    }

    void progress(String what, int pct) {
        progBox.setVisibility(View.VISIBLE);
        status(what, Ui.BLUE);
        if (pct < 0) pct = 0;
        if (pct > 100) pct = 100;
        pctText.setText(pct + "%");
        bar.setProgress(pct);
    }

    void hideProgress() {
        progBox.setVisibility(View.GONE);
    }

    /* ---------------- 剪贴板 ---------------- */

    String readClip() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return "";
            ClipData cd = cm.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) return "";
            CharSequence cs = cd.getItemAt(0).coerceToText(this);
            return cs == null ? "" : cs.toString().trim();
        } catch (Throwable t) {
            Log.w(TAG, "读剪贴板失败: " + t);
            return "";
        }
    }

    int autoClip(boolean loud) {
        String text = readClip();

        if (text.length() == 0) return CLIP_EMPTY;

        if (!Douyin.looks(text)) {
            if (loud) {
                status("剪贴板里没抖音链接", Ui.ORANGE);
                titleLine.setText("现在剪贴板里是别的内容：" + shorten(text, 30));
                metaLine.setText("回抖音点【分享】→【复制链接】再来");
                openManual();
            }
            return CLIP_OTHER;
        }

        if (text.equals(lastClip)) {
            if (loud) {
                status("还是刚才那条", Ui.ORANGE);
                titleLine.setText("要换一个视频，就去抖音再复制一次");
                metaLine.setText("");
                openManual();
            }
            return CLIP_DONE;
        }

        lastClip = text;
        manualInput.setText(text);
        startParse(text);
        return CLIP_START;
    }

    String shorten(String s, int n) {
        if (s == null) return "";
        String t = s.replace("\n", " ").replace("\r", " ").trim();
        return t.length() <= n ? t : t.substring(0, n) + "…";
    }

    /** 自动读了好几次还是空，就把手动框亮出来 */
    void clipFailed() {
        status("没能自动读到剪贴板", Ui.ORANGE);
        titleLine.setText("有些手机不让软件读剪贴板，不要紧");
        metaLine.setText("下面可以手动粘贴，效果一样");
        openManual();
        setTip("把抖音的分享文字粘到下面框里，再点「开始解析」。");
    }

    void openManual() {
        manualBox.setVisibility(View.VISIBLE);
        manualEntry.setVisibility(View.GONE);
    }

    void pasteInto() {
        String t = readClip();
        if (t.length() == 0) {
            Ui.toast(this, "剪贴板是空的，先去抖音复制一下");
            return;
        }
        manualInput.setText(t);
        manualInput.setSelection(manualInput.getText().length());
        if (!Douyin.looks(t)) {
            Ui.toast(this, "粘进来了，但这段里好像没有抖音链接");
        } else {
            Ui.toast(this, "粘好了，点下面「开始解析」");
        }
    }

    void parseManual() {
        if (busy) return;
        String text = manualInput.getText().toString().trim();
        if (text.length() == 0) {
            Ui.toast(this, "框里还是空的");
            return;
        }
        if (!Douyin.looks(text)) {
            Ui.toast(this, "这段文字里没有抖音链接");
            return;
        }
        hideKeyboard();
        lastClip = text;
        startParse(text);
    }

    void hideKeyboard() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(manualInput.getWindowToken(), 0);
        } catch (Throwable ignore) {
        }
    }

    void clipRetryNow() {
        findVideoUi();
        int r = autoClip(true);
        if (r == CLIP_EMPTY) {
            status("剪贴板是空的", Ui.ORANGE);
            titleLine.setText("请先在抖音里点【分享】→【复制链接】");
            metaLine.setText("也可以手动粘贴");
            openManual();
        } else if (r == CLIP_OTHER) {
            openManual();
        }
    }

    void findVideoUi() {
        btnBox.setVisibility(View.VISIBLE);
        btnVideo.setVisibility(View.GONE);
        btnMp3.setVisibility(View.GONE);
        btnRetry.setVisibility(View.VISIBLE);
    }

    /* ---------------- 解析 ---------------- */

    void startParse(final String text) {
        if (busy) return;
        setBusy(true);
        current = null;
        hideProgress();
        showButtons(false);
        status("正在解析…", Ui.BLUE);
        titleLine.setText("稍等几秒，正在找无水印的视频");
        metaLine.setText("");
        setTip("解析的时候别切走，几秒钟就好");

        Task.go(new Task.Work<Result>() {
                    public Result run() throws Exception {
                        Prefs.applyCookie(Prefs.dyCookie(MainActivity.this));
                        Douyin.compatH264 = Prefs.compatH264(MainActivity.this);
                        return Douyin.resolve(text, logger);
                    }
                },
                new Task.Done<Result>() {
                    public void ok(Result r) {
                        setBusy(false);
                        onResult(text, r);
                    }
                },
                new Task.Fail() {
                    public void fail(String msg) {
                        setBusy(false);
                        onFail(msg);
                    }
                });
    }

    void onResult(String text, Result r) {
        current = r;
        Item it = r.first();

        if (r.isGallery() || it == null || it.kind != Item.VIDEO) {
            status("这个是图片合集", Ui.ORANGE);
            titleLine.setText("暂时只能存视频和声音，图片合集还不行");
            metaLine.setText("换一个有声音的视频试试");
            showButtons(false);
            setTip("回去抖音，换一个视频，再复制一次链接");
            current = null;
            return;
        }

        status("解析好了", Ui.GREEN);
        String t = Ui.blank(r.title) ? "抖音作品" : r.title;
        titleLine.setText(t);
        String m = Ui.blank(r.author) ? "" : "作者：" + r.author;
        m = m.length() == 0 ? "无水印" : m + "　无水印";
        metaLine.setText(m);
        showButtons(true);
        manualBox.setVisibility(View.GONE);
        manualEntry.setVisibility(View.VISIBLE);
        setTip("想存视频就点上面蓝色那个，\n只要声音就点绿色那个。");
    }

    void onFail(String msg) {
        status("没解析出来", Ui.RED);
        titleLine.setText(readable(msg));
        metaLine.setText("");
        findVideoUi();
        setTip("先确认复制的是不是抖音的分享链接；\n要还是不行，过几分钟再试一次（抖音有时会拦）。");
    }

    String readable(String msg) {
        if (msg == null) return "不知道哪出错了，再试一次";
        if (msg.contains("没认出抖音")) return "这段文字里没有抖音链接，回去重新复制一次";
        if (msg.contains("四条路")) return "抖音那边拦住了，过几分钟再试";
        if (msg.contains("HTTP 4") || msg.contains("HTTP 5")) return "网络不通，检查一下网再试";
        if (msg.contains("timeout") || msg.contains("超时")) return "网络太慢，再试一次";
        return msg;
    }

    /* ---------------- 下载 ---------------- */

    String stem() {
        String text = current == null ? "" : current.input;
        String vid = current == null ? "" : current.vid;
        return Paths.stem(text, vid);
    }

    void saveVideo() {
        if (busy || current == null) return;
        final Item it = current.first();
        if (it == null) return;
        setBusy(true);
        final boolean compat = Prefs.compatH264(this);
        Douyin.compatH264 = compat;
        progress("正在保存视频…", 0);
        setTip(compat
                ? "优先存 H.264 的版本，音响、老设备才放得出来。\n不是的话会自动换个地址再下一次"
                : "正在下载，别退出，网快的话十来秒");

        lastH264 = true;
        Task.go(new Task.Work<String>() {
                    public String run() throws Exception {
                        if (!compat) {
                            return Saver.saveUrl(MainActivity.this, stem(), "mp4", it,
                                    new Net.Progress() {
                                        public void on(final long got, final long total) {
                                            if (total <= 0) return;
                                            final int p = (int) (got * 100 / total);
                                            Task.post(new Runnable() {
                                                public void run() {
                                                    if (!busy) return;
                                                    progress("正在保存视频…", p);
                                                }
                                            });
                                        }
                                    });
                        }
                        final boolean[] got = {false};
                        String path = Saver.saveVideoCompat(MainActivity.this, stem(), it, got,
                                new Net.Progress() {
                                    public void on(final long gotLen, final long total) {
                                        if (total <= 0) return;
                                        final int p = (int) (gotLen * 90 / total);
                                        Task.post(new Runnable() {
                                            public void run() {
                                                if (!busy) return;
                                                progress("正在保存视频…", p);
                                            }
                                        });
                                    }
                                });
                        lastH264 = got[0];
                        return path;
                    }
                },
                new Task.Done<String>() {
                    public void ok(String path) {
                        setBusy(false);
                        done(path, lastH264 ? "视频（H.264，音响能放）" : "视频（还是 H.265）");
                        if (!lastH264) {
                            setTip("这条抖音只给了 H.265 版本，音响可能放不出来。\n想要 H.264，可以长按「保存视频」关掉兼容模式再试，或者换个作品。");
                        }
                    }
                },
                new Task.Fail() {
                    public void fail(String msg) {
                        setBusy(false);
                        failed(msg);
                    }
                });
    }

    boolean lastH264 = true;

    void saveMp3() {
        if (busy || current == null) return;
        final Item it = current.first();
        if (it == null) return;
        setBusy(true);
        progress("正在下载视频…", 0);
        setTip("先下视频，再把里面的声音抽出来，会比存视频慢一点");

        Task.go(new Task.Work<String>() {
                    public String run() throws Exception {
                        String tag = String.valueOf(System.currentTimeMillis());
                        File video = new File(getCacheDir(), "v_" + tag + ".mp4");
                        File mp3 = new File(getCacheDir(), "a_" + tag + ".mp3");
                        try {
                            Saver.downloadTemp(it, video, new Net.Progress() {
                                public void on(final long got, final long total) {
                                    if (total <= 0) return;
                                    final int p = (int) (got * 70 / total);
                                    Task.post(new Runnable() {
                                        public void run() {
                                            if (!busy) return;
                                            progress("正在下载视频…", p);
                                        }
                                    });
                                }
                            });

                            Task.post(new Runnable() {
                                public void run() {
                                    progress("正在转成 MP3…", 72);
                                }
                            });

                            Audio.toMp3(video, mp3, new Audio.P() {
                                public void on(final int pct) {
                                    Task.post(new Runnable() {
                                        public void run() {
                                            if (!busy) return;
                                            progress("正在转成 MP3…", 72 + pct * 25 / 100);
                                        }
                                    });
                                }
                            });

                            return Saver.saveFile(MainActivity.this, stem(), "mp3", mp3);
                        } finally {
                            video.delete();
                            mp3.delete();
                        }
                    }
                },
                new Task.Done<String>() {
                    public void ok(String path) {
                        setBusy(false);
                        done(path, "声音");
                    }
                },
                new Task.Fail() {
                    public void fail(String msg) {
                        setBusy(false);
                        failed(msg);
                    }
                });
    }

    void done(String path, String what) {
        bar.setProgress(100);
        pctText.setText("100%");
        progBox.setVisibility(View.VISIBLE);
        status("存好了", Ui.GREEN);
        titleLine.setText(what + "已经放进手机的「下载」里");
        metaLine.setText(path);
        btnBox.setVisibility(View.VISIBLE);
        btnVideo.setVisibility(View.VISIBLE);
        btnMp3.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.GONE);
        setTip("去手机的「文件管理 → 下载」里就能找到。\n想再存一个，就回抖音复制下一个链接。");
    }

    void failed(String msg) {
        hideProgress();
        status("没存成", Ui.RED);
        titleLine.setText(readable(msg));
        metaLine.setText("");
        btnBox.setVisibility(View.VISIBLE);
        btnVideo.setVisibility(View.VISIBLE);
        btnMp3.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.GONE);
        setTip("检查一下网络，再点一次按钮试试。");
    }

    /* ---------------- 设置（长按标题） ---------------- */

    void cookieDialog() {
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("抖音 cookie（不填也行）");
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setText(Prefs.dyCookie(this));
        e.setMinLines(4);
        b.setView(e);
        b.setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                String v = e.getText().toString().trim();
                Prefs.setDyCookie(MainActivity.this, v);
                Prefs.applyCookie(v);
                Ui.toast(MainActivity.this, "已保存");
            }
        });
        b.setNegativeButton("取消", null);
        b.show();
    }
}
