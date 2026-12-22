package local.y700.nr;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;

// ADB delivers a single, purpose-specific Binder when the app asks for it.
public final class LinkProvider extends ContentProvider {
    static final String AUTH=Modes.APP+".link";
    private static final Object lock=new Object();
    private static volatile IBinder server;
    private static long coldDeadline;
    @Override public boolean onCreate(){
        coldDeadline=SystemClock.elapsedRealtime()+1600;
        ShizukuLink.init();
        return true;
    }
    static void wake(){synchronized(lock){lock.notifyAll();}}
    @Override public Bundle call(String method,String arg,Bundle data){
        if(Binder.getCallingUid()!=2000 || !"attach".equals(method) || data==null)
            throw new SecurityException();
        IBinder b=data.getBinder("radio");
        if(b==null)throw new IllegalArgumentException();
        synchronized(lock){server=b;lock.notifyAll();}
        Bundle reply=new Bundle();reply.putBoolean("ok",true);return reply;
    }
    static Modes callServer(int op,int slot,int expected)throws Exception {
        synchronized(lock) {
            while(!ShizukuLink.alive(server) && !ShizukuLink.ready()){
                long left=coldDeadline-SystemClock.elapsedRealtime();if(left<=0)break;
                lock.wait(left);
            }
        }
        IBinder remote=ShizukuLink.acquire();
        boolean local=ShizukuLink.alive(remote);
        if(!local)remote=server;
        if(!ShizukuLink.alive(remote)){
            Modes empty=new Modes();empty.shizukuState=ShizukuLink.state();
            empty.message="请先启动并授权Shizuku";return empty;
        }
        // A toggle is sent exactly once. Do not retry on USB after a lost reply.
        Parcel q=Parcel.obtain(), r=Parcel.obtain();
        try {
            q.writeInterfaceToken(AUTH);q.writeInt(op);q.writeInt(slot);q.writeInt(expected);
            if(!remote.transact(IBinder.FIRST_CALL_TRANSACTION,q,r,0)) throw new IOException("No response");
            r.readException();
            Modes m=Modes.read(new DataInputStream(new ByteArrayInputStream(r.createByteArray())));
            m.viaShizuku=local;m.shizukuState=ShizukuLink.state();return m;
        }finally{q.recycle();r.recycle();}
    }
    @Override public Cursor query(Uri uri,String[] a,String b,String[] c,String d){return null;}
    @Override public String getType(Uri uri){return null;}
    @Override public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
}
