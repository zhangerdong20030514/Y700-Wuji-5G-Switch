package local.y700.nr;

import android.app.ActivityManager;
import android.content.*;
import android.app.IUidObserver;
import android.os.*;
import java.io.*;

// A short-lived provider call transfers our binder. No app-facing network socket.
final class LinkServer extends Binder {
    private final int uid;
    private final String apk;
    private final Radio radio;
    private final Context context;
    private volatile boolean linked;
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final IUidObserver observer=new IUidObserver.Stub() {
        @Override public void onUidActive(int id){if(id==uid)request();}
        @Override public void onUidGone(int id,boolean disabled){if(id==uid)linked=false;}
        @Override public void onUidIdle(int id,boolean disabled){}
        @Override public void onUidCachedChanged(int id,boolean cached){}
        @Override public void onUidProcAdjChanged(int id,int adj){}
        @Override public void onUidStateChanged(int id,int state,long seq,int cap){
            if(id==uid && state>=0 && state<=12)request();
        }
    };
    private void request(){if(!linked)worker.execute(()->{if(!linked)attach();});}
    LinkServer(Context context,int uid,String apk,Radio radio) {
        this.context=context;this.uid=uid;this.apk=apk;this.radio=radio;
    }
    private Object manager;
    void open()throws Exception {
        manager=ActivityManager.class.getMethod("getService").invoke(null);
        Class.forName("android.app.IActivityManager")
            .getMethod("registerUidObserverForUids",IUidObserver.class,int.class,int.class,String.class,int[].class)
            .invoke(manager,observer,8|2|1,-1,"com.android.shell",new int[]{uid});
        request();
    }
    void close(){
        try {Class.forName("android.app.IActivityManager").getMethod("unregisterUidObserver",IUidObserver.class)
            .invoke(manager,observer);}catch(Exception ignored){}
        worker.shutdownNow();
    }
    private synchronized void attach() {
        long identity=Binder.clearCallingIdentity();
        try {
            if (!new File(apk).isFile() || context.getPackageManager().getApplicationInfo(Modes.APP,0).uid!=uid)return;
            String authority=LinkProvider.AUTH;
            Class<?> am=Class.forName("android.app.IActivityManager");
            Binder token=new Binder();
            Object holder=am.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class)
                .invoke(manager,authority,0,token,"Y700-5G");
            if(holder==null)throw new IOException("Provider not ready");
            try {
                Object provider=holder.getClass().getField("provider").get(holder);
                Bundle data=new Bundle();data.putBinder("radio",this);
                AttributionSource source=new AttributionSource.Builder(2000).setPackageName("com.android.shell").build();
                Bundle reply=(Bundle)Class.forName("android.content.IContentProvider")
                    .getMethod("call",AttributionSource.class,String.class,String.class,String.class,Bundle.class)
                    .invoke(provider,source,authority,"attach",null,data);
                if(reply==null || !reply.getBoolean("ok"))throw new IOException("No reply");
                linked=true;
                ((IInterface)provider).asBinder().linkToDeath(()->linked=false,0);
            } finally {
                am.getMethod("removeContentProviderExternalAsUser",String.class,IBinder.class,int.class)
                    .invoke(manager,authority,token,0);
            }
        } catch(Throwable e){e.printStackTrace();}
        finally{Binder.restoreCallingIdentity(identity);}
    }
    @Override protected boolean onTransact(int code,Parcel request,Parcel reply,int flags)throws RemoteException {
        if(code!=IBinder.FIRST_CALL_TRANSACTION)return super.onTransact(code,request,reply,flags);
        return RadioUserService.handle(uid,apk,radio,request,reply);
    }
}
