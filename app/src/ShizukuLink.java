package local.y700.nr;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.util.Log;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuProvider;

// Do not request permissions from background tiles. Only MainActivity's explicit button may ask.
final class ShizukuLink {
    static final String PACKAGE="moe.shizuku.privileged.api";
    static final int OFF=0, ASK=1, AUTHORIZED=2, UNSUPPORTED=3, FAILED=4;
    private static final Object gate=new Object();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(
        new ComponentName(Modes.APP,Modes.APP+".RadioUserService"))
        .processNameSuffix("radio").version(2).daemon(false).debuggable(false);
    private static volatile IBinder service;
    private static volatile boolean ready;
    private static volatile long lastFailure;
    private static boolean binding;
    static void init(){
        ShizukuProvider.disableAutomaticSuiInitialization();
        Shizuku.addBinderReceivedListenerSticky(()->{
            synchronized(gate){ready=true;lastFailure=0;gate.notifyAll();}
            LinkProvider.wake();
        });
        Shizuku.addBinderDeadListener(()->{
            synchronized(gate){ready=false;service=null;binding=false;lastFailure=0;gate.notifyAll();}
            LinkProvider.wake();
        });
    }
    static boolean alive(IBinder b){return b!=null && b.isBinderAlive();}
    static boolean ready(){return ready;}
    static int state(){
        try{
            if(!ready || !Shizuku.pingBinder())return OFF;
            if(Shizuku.isPreV11() || Shizuku.getVersion()<13 || Shizuku.getUid()!=2000)return UNSUPPORTED;
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)return ASK;
            return lastFailure!=0 && SystemClock.elapsedRealtime()-lastFailure<10000 ? FAILED:AUTHORIZED;
        } catch(RuntimeException e){return OFF;}
    }
    static void retry(){lastFailure=0;}
    private static final ServiceConnection link=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder b){
            synchronized(gate){
                if(ready && alive(b)) {service=b;lastFailure=0;}
                binding=false;gate.notifyAll();
            }
        }
        @Override public void onServiceDisconnected(ComponentName name){
            synchronized(gate){service=null;binding=false;gate.notifyAll();}
        }
    };
    static IBinder acquire()throws InterruptedException {
        if(state()!=AUTHORIZED)return null;
        synchronized(gate){
            if(alive(service))return service;
            if(!binding){
                binding=true;
                main.post(()->{
                    try{
                        if(state()!=AUTHORIZED)throw new IllegalStateException();
                        Shizuku.bindUserService(args,link);
                    } catch (RuntimeException e){
                        Log.w("Y700Mode","Shizuku bind failed: "+e.getClass().getSimpleName());
                        synchronized(gate){binding=false;lastFailure=SystemClock.elapsedRealtime();gate.notifyAll();}
                    }
                });
            }
            long until=SystemClock.elapsedRealtime()+4800;
            while(binding && !alive(service)){
                long left=until-SystemClock.elapsedRealtime();
                if(left<=0)break;
                gate.wait(left);
            }
            if(alive(service))return service;
            binding=false;lastFailure=SystemClock.elapsedRealtime();
            return null;
        }
    }
}
