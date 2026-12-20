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
    private TextView pointer;
    private int x, y;
    private long lastScroll;
    private void scrollPage(int pixels, boolean repeat) {
        long now=android.os.SystemClock.uptimeMillis();
        if (repeat && now-lastScroll<140) return;
        lastScroll=now;
        // Move the document inside Gecko; keep the Android rendering surface stationary.
        session.getPanZoomController().scrollBy(ScreenLength.zero(),
            ScreenLength.fromPixels(pixels), PanZoomController.SCROLL_BEHAVIOR_AUTO);
    }
    private void move(int dx,int dy){
        int width=view.getWidth(),height=view.getHeight();
        if(width==0 || height==0) return;
        if(pointer.getVisibility()!=View.VISIBLE){x=width/2;y=height/2;}
        int next=y+dy;
        if(next<0 || next>=height) scrollPage(dy*4, Math.abs(dy)>15);
        x=Math.max(0,Math.min(width-1,x+dx));
        y=Math.max(0,Math.min(height-1,next));
        pointer.setX(x-pointer.getWidth()/2f);
        pointer.setY(y-pointer.getHeight()/2f);
        pointer.setVisibility(View.VISIBLE);
    }
    private void tap(){
        move(0,0);
        long now=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(now,now,action,x,y,0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            view.dispatchTouchEvent(e);
            e.recycle();
        }
    }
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
                FrameLayout stage=new FrameLayout(this);
                stage.addView(view);
                pointer=new TextView(this);
                pointer.setText("⊕");
                pointer.setTextSize(25);
                pointer.setGravity(Gravity.CENTER);
                pointer.setTextColor(0xff00ffed);
                pointer.setShadowLayer(4,1,1,0xff000000);
                pointer.setVisibility(View.INVISIBLE);
                stage.addView(pointer,64,64);
                setContentView(stage);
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
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key=event.getKeyCode();
        if(ready && (key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || key==KeyEvent.KEYCODE_MEDIA_REWIND)){
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                int distance=Math.max(100,view.getHeight()/3);
                scrollPage(key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD?distance:-distance,event.getRepeatCount()>0);
            }
            return true;
        }
        if(ready && key>=KeyEvent.KEYCODE_DPAD_UP && key<=KeyEvent.KEYCODE_DPAD_CENTER){
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                int step=event.getRepeatCount()>4?38:15;
                switch(key){
                    case KeyEvent.KEYCODE_DPAD_UP: move(0,-step); break;
                    case KeyEvent.KEYCODE_DPAD_DOWN: move(0,step); break;
                    case KeyEvent.KEYCODE_DPAD_LEFT: move(-step,0); break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: move(step,0); break;
                    case KeyEvent.KEYCODE_DPAD_CENTER: if(event.getRepeatCount()==0) tap(); break;
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    public boolean onKeyDown(int code, KeyEvent event){
        if(ready && code==KeyEvent.KEYCODE_MENU){session.loadUri("resource://android/assets/probe.html");return true;}
        return super.onKeyDown(code,event);
    }
    protected void onDestroy(){if(session!=null){view.releaseSession();session.close();}super.onDestroy();}
}
