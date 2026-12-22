package local.y700.nr;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
// Serialize changes even if a tile is tapped while the main screen is open.
final class Client {
    static final Handler main = new Handler(Looper.getMainLooper());
    private static final Executor queue = Executors.newSingleThreadExecutor();
    interface Callback { void reply(Modes m); }
    static void send(int op,int slot,int expected,Callback reply) {
        queue.execute(()->{
            Modes m;
            try {
                m=LinkProvider.callServer(op,slot,expected);
            } catch (Exception e) {
                Log.i("Y700Mode","No connection: "+e.getClass().getSimpleName()+" "+e.getMessage());
                m=new Modes();m.shizukuState=ShizukuLink.state();m.message="服务连接中断，请核对开关状态";
            }
            Modes result=m;
            main.post(()->reply.reply(result));
        });
    }
}
