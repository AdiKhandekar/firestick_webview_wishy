package com.adikhandekar.streamy.gecko;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.mozilla.geckoview.*;

public class Player extends Activity {
    private static GeckoRuntime runtime;
    private GeckoSession session;
    private GeckoView view;
    private TextView status;
    private boolean ready;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setText("Starting Streamy Gecko and loading filters…");
        setContentView(status);
        if (runtime == null) runtime = GeckoRuntime.create(getApplicationContext());
        runtime.getWebExtensionController().ensureBuiltIn("resource://android/assets/blocker/", "filter@streamy.local")
            .accept(ext -> {
                if (isDestroyed()) return;
                view = new GeckoView(this);
                session = new GeckoSession(new GeckoSessionSettings.Builder().useTrackingProtection(true).build());
                session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
                    public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri) {
                        return GeckoResult.fromValue(null);
                    }
                });
                session.open(runtime);
                view.setSession(session);
                setContentView(view);
                view.requestFocus();
                ready=true;
                load();
            }, err -> status.setText("Host filter unavailable. Browsing disabled."));
    }
    protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if(ready) load(); }
    private void load() {
        Uri u=getIntent().getData();
        if (u!=null && "https".equals(u.getScheme()) && u.getHost()!=null) {
            getPreferences(0).edit().putString("site",u.toString()).apply();
        }
        String site=getPreferences(0).getString("site",null);
        if(site==null || getIntent().getBooleanExtra("test",false)) {
            session.loadUri("resource://android/assets/probe.html");
        } else session.loadUri(site);
    }
    public boolean onKeyDown(int code, KeyEvent event){
        if(ready && code==KeyEvent.KEYCODE_MENU){session.loadUri("resource://android/assets/probe.html");return true;}
        return super.onKeyDown(code,event);
    }
    protected void onDestroy(){if(session!=null){view.releaseSession();session.close();}super.onDestroy();}
}
