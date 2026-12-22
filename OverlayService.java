package com.mouth.app2;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.webkit.WebViewAssetLoader;

public class OverlayService extends Service {
    WebView wv;
    FrameLayout root;
    GradientDrawable bg;
    WindowManager wm;
    WindowManager.LayoutParams lp;
    AudioRecord ar;
    volatile boolean rec;
    float dx, dy;
    int sx, sy, size = 130;
    String cfg = "0.02,2.5,5,120";

    @Override
    public void onCreate() {
        super.onCreate();
        if (getIntent() != null && getIntent().getStringExtra("settings") != null) {
            cfg = getIntent().getStringExtra("settings");
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        String ch = "overlay_ch";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel nc = new NotificationChannel(ch, "Overlay", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(nc);
        }
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= 26) nb = new Notification.Builder(this, ch);
        else nb = new Notification.Builder(this);
        nb.setContentTitle("Vtube gubby").setSmallIcon(android.R.drawable.ic_btn_speak_now);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, nb.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(1, nb.build());
        }

        root = new FrameLayout(this);
        bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(36));
        bg.setStroke(dp(3), 0xFF4F46E5);
        root.setBackground(bg);
        root.setClipToOutline(true);

        wv = new WebView(this);
        wv.setBackgroundColor(Color.TRANSPARENT);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
            @Override
            public void onPageFinished(WebView v, String u) {
                String js = "(function(){try{document.body.classList.add('clean');" +
                    "var p=('" + cfg + "').split(',');" +
                    "if(p.length>=4){" +
                    "document.getElementById('threshold').value=p[0];" +
                    "document.getElementById('blinkMin').value=p[1];" +
                    "document.getElementById('blinkMax').value=p[2];" +
                    "document.getElementById('blinkDur').value=p[3];" +
                    "if(window.updateLabels)updateLabels();" +
                    "}" +
                    "}catch(e){}})();";
                v.evaluateJavascript(js, null);
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                r.grant(r.getResources());
            }
        });

        wv.loadUrl("https://appassets.androidplatform.net/assets/index.html");
        root.addView(wv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));

        int t = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        lp = new WindowManager.LayoutParams(dp(size), dp(size), t,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(60);
        lp.y = dp(160);

        View.OnTouchListener tl = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = e.getRawX();
                    dy = e.getRawY();
                    sx = lp.x;
                    sy = lp.y;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    lp.x = sx + (int)(e.getRawX() - dx);
                    lp.y = sy + (int)(e.getRawY() - dy);
                    wm.updateViewLayout(root, lp);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (e.getX() > root.getWidth() - dp(48) && e.getY() < dp(48)) {
                        stopSelf();
                    } else if (Math.abs(e.getRawX() - dx) < 10 && Math.abs(e.getRawY() - dy) < 10) {
                        size = (size == 130) ? 190 : 130;
                        lp.width = dp(size);
                        lp.height = dp(size);
                        bg.setCornerRadius(dp((int)(size * 0.28f)));
                        root.setBackground(bg);
                        wm.updateViewLayout(root, lp);
                    }
                    return true;
                }
                return false;
            }
        };
        root.setOnTouchListener(tl);
        wv.setOnTouchListener(tl);
        wm.addView(root, lp);

        int mb = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            ar = new AudioRecord(MediaRecorder.AudioSource.MIC, 16000,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(mb, 2048));
            ar.startRecording();
            rec = true;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    short[] buf = new short[1024];
                    while (rec) {
                        int n = ar.read(buf, 0, buf.length);
                        if (n > 0) {
                            double sum = 0;
                            for (int i = 0; i < n; i++) {
                                double x = buf[i] / 32768.0;
                                sum += x * x;
                            }
                            final double rms = Math.sqrt(sum / n);
                            wv.post(new Runnable() {
                                @Override
                                public void run() {
                                    wv.evaluateJavascript(
                                        "if(window.setNativeLevel)window.setNativeLevel(" + rms + ");", null);
                                }
                            });
                        }
                        try { Thread.sleep(40); } catch (Exception ignored) {}
                    }
                }
            }).start();
        } catch (Exception ignored) {}
    }

    int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        rec = false;
        if (ar != null) { try { ar.stop(); ar.release(); } catch (Exception ignored) {} }
        if (root != null) { try { wm.removeView(root); } catch (Exception ignored) {} }
        if (wv != null) { try { wv.destroy(); } catch (Exception ignored) {} }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
