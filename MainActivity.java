package com.mouth.app2;
import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.*;
import java.io.InputStream;

public class MainActivity extends Activity {
    WebView wv; String pending=null; boolean startPending=false;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        wv=new WebView(this); setContentView(wv);
        WebSettings s=wv.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(true);
        wv.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r){
                Uri u=r.getUrl();
                if("assets.local".equals(u.getHost())){
                    String p=u.getPath(); if(p==null||p.equals("/")) p="/index.html";
                    try{
                        InputStream is=getAssets().open(p.substring(1));
                        String m="application/octet-stream";
                        if(p.endsWith(".html")) m="text/html";
                        else if(p.endsWith(".jpg")||p.endsWith(".jpeg")) m="image/jpeg";
                        else if(p.endsWith(".png")) m="image/png";
                        return new WebResourceResponse(m,"UTF-8",is);
                    }catch(Exception e){ return null; }
                }
                return null;
            }
        });
        wv.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest r){ r.grant(r.getResources()); }
        });
        wv.addJavascriptInterface(new Object(){
            @JavascriptInterface public void startOverlay(final String cfg){
                runOnUiThread(new Runnable(){ public void run(){ pending=cfg; startPending=true; check(); } });
            }
            @JavascriptInterface public void stopOverlay(){
                runOnUiThread(new Runnable(){ public void run(){ stopService(new Intent(MainActivity.this, OverlayService.class)); } });
            }
        },"Android");
        wv.loadUrl("https://assets.local/index.html");
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},100);
    }
    void check(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},100); return;
        }
        if(!Settings.canDrawOverlays(this)){
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()))); return;
        }
        if(startPending){
            startPending=false;
            Intent i=new Intent(this, OverlayService.class); i.putExtra("settings", pending);
            if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);
        }
    }
    @Override protected void onResume(){ super.onResume(); if(startPending) check(); }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g){ super.onRequestPermissionsResult(rc,p,g); if(startPending) check(); }
}
