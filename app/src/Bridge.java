package local.y700.nr;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Looper;
import java.io.*;
import static local.y700.nr.Modes.*;

// Started only by an authorized local ADB user, using the installed APK as CLASSPATH.
public final class Bridge {
    private static void show(Modes m) {
        for(int slot=0;slot<2;slot++) {
            Card c=m.cards[slot];
            System.out.println("slot="+slot+" sub="+c.sub+" data="+c.data+" mask="+c.mask+
                " nr="+c.five()+" rat="+c.rat);
        }
        System.out.println(m.ok?"OK":"CHECK");
    }
    public static void main(String[] args) {
        try {
            if(android.os.Process.myUid()!=2000 || !"TB324ZC".equals(Build.MODEL)) throw new IOException("Unsupported");
            if(args.length==1) {
                int op="status".equals(args[0])?READ:"stop".equals(args[0])?STOP:-1;
                if(op<0) throw new IOException("Unknown operation");
                show(Channel.call(op,-1,-1));return;
            }
            Looper.prepareMainLooper();
            Radio.initTelephony();
            Class<?> a=Class.forName("android.app.ActivityThread");
            Object thread=a.getMethod("systemMain").invoke(null);
            Context ctx=(Context)a.getMethod("getSystemContext").invoke(thread);
            Radio rad=new Radio(ctx);
            if(args.length==2 && "probe".equals(args[0])) {
                show(rad.transact(READ,0,-1));return;
            }
            if(args.length!=0)throw new IOException("Invalid args");
            String apk=System.getenv("CLASSPATH");
            ApplicationInfo owner=ctx.getPackageManager().getApplicationInfo(APP,0);
            if(!owner.sourceDir.equals(apk))throw new IOException("Wrong path");
            LocalServerSocket listener=new LocalServerSocket(SOCKET);
            LinkServer binder=new LinkServer(ctx,owner.uid,apk,rad);
            binder.open();
            System.out.println("Y700 ready");
            try {
                while(true) {
                    try (LocalSocket socket=listener.accept()) {
                        int uid=socket.getPeerCredentials().getUid();
                        if(uid!=2000)continue;
                        if(!new File(apk).isFile())return;
                        socket.setSoTimeout(2000);
                        DataInputStream d=new DataInputStream(socket.getInputStream());
                        if(d.readInt()!=HELLO)continue;
                        int op=d.readInt(),slot=d.readInt(),expected=d.readInt();
                        boolean stop=op==STOP && uid==2000;
                        if(!stop && op!=READ)continue;
                        Modes m=rad.transact(stop?READ:op,slot,expected);
                        m.write(new DataOutputStream(socket.getOutputStream()));
                        if(stop)return;
                    } catch(Exception ignored) {}
                }
            } finally {listener.close();binder.close();}
        } catch(Throwable t) {
            if(args.length==1) System.err.println("OFFLINE");else t.printStackTrace();
            System.exit(1);
        }
    }
}
