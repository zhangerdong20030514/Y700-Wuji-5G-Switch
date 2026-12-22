package android.app;
// Compile-only signatures. Never packaged. The system provides this type in app_process.
public interface IUidObserver extends android.os.IInterface {
    void onUidActive(int uid);
    void onUidGone(int uid,boolean disabled);
    void onUidIdle(int uid,boolean disabled);
    void onUidCachedChanged(int uid,boolean cached);
    void onUidProcAdjChanged(int uid,int adj);
    void onUidStateChanged(int uid,int state,long sequence,int capability);
    abstract class Stub extends android.os.Binder implements IUidObserver {
        public android.os.IBinder asBinder(){return this;}
    }
}
