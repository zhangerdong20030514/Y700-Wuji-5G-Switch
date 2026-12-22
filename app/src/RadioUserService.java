package local.y700.nr;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.*;
import java.io.*;

// Shizuku v13 uses the public Context constructor. Only an authorized ADB-backed service is supported.
public final class RadioUserService extends Binder {
    private final int owner;
    private final String source;
    final Radio radio;
    public RadioUserService(Context context) throws Exception {
        if(android.os.Process.myUid()!=2000 || !"TB324ZC".equals(Build.MODEL))
            throw new SecurityException("Requires Shizuku in ADB mode on TB324ZC");
        ApplicationInfo info=context.getPackageManager().getApplicationInfo(Modes.APP,0);
        owner=info.uid;source=info.sourceDir;
        Radio.initTelephony();
        radio=new Radio(context);
    }
    @Override protected boolean onTransact(int code,Parcel req,Parcel reply,int flags)throws RemoteException {
        // Shizuku's documented user service destroy transaction.
        if(code==16777115 && Binder.getCallingUid()==android.os.Process.myUid()){
            System.exit(0);return true;
        }
        if(code!=IBinder.FIRST_CALL_TRANSACTION)return super.onTransact(code,req,reply,flags);
        return handle(owner,source,radio,req,reply);
    }
    static boolean handle(int owner,String path,Radio radio,Parcel request,Parcel reply){
        if(Binder.getCallingUid()!=owner || !new File(path).isFile())throw new SecurityException();
        request.enforceInterface(LinkProvider.AUTH);
        int op=request.readInt(),slot=request.readInt(),expected=request.readInt();
        request.enforceNoDataAvail();
        if(op<Modes.READ || op>Modes.DISABLE || (slot!=0 && slot!=1))throw new IllegalArgumentException();
        long identity=Binder.clearCallingIdentity();
        try{
            Modes m=radio.transact(op,slot,expected);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            m.write(new DataOutputStream(bytes));
            reply.writeNoException();reply.writeByteArray(bytes.toByteArray());return true;
        } catch(IOException e){throw new IllegalStateException(e);}
        finally{Binder.restoreCallingIdentity(identity);}
    }
}
