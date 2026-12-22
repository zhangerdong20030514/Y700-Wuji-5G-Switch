package local.y700.nr;

import android.content.*;
import android.os.SystemClock;
import android.telephony.*;
import java.io.*;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;
import static local.y700.nr.Modes.*;

// Runs under the Android debugging shell only. The app itself has no phone permission.
final class Radio {
    private final TelephonyManager phones;
    private final HashSet<Integer> absentKeys = new HashSet<>();
    private final long[] lastChange = {-5000,-5000};

    static void initTelephony() throws Exception {
        // app_process does not perform the zygote's telephony initialization on this build.
        Class<?> manager = Class.forName("android.os.TelephonyServiceManager");
        Class<?> init = Class.forName("android.telephony.TelephonyFrameworkInitializer");
        if (init.getMethod("getTelephonyServiceManager").invoke(null)==null)
            init.getMethod("setTelephonyServiceManager",manager).invoke(null,manager.getConstructor().newInstance());
    }
    Radio(Context base) throws Exception {
        Context shell = new ContextWrapper(base.createPackageContext("com.android.shell",0)){
            @Override public String getOpPackageName() { return "com.android.shell"; }
            @Override public String getPackageName() { return "com.android.shell"; }
            @Override public Context getApplicationContext() { return this; }
        };
        phones=TelephonyManager.class.getConstructor(Context.class).newInstance(shell);
    }
    private Card card(int slot) {
        Card c = new Card();
        try {
            int sub=SubscriptionManager.getSubscriptionId(slot);
            if (!SubscriptionManager.isValidSubscriptionId(sub)) return c;
            TelephonyManager t=phones.createForSubscriptionId(sub);
            c.sub=sub;
            c.data=sub==SubscriptionManager.getDefaultDataSubscriptionId();
            if (t.getSimState()!=TelephonyManager.SIM_STATE_READY) return c;
            c.mask=t.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
            String carrier=t.getSimOperatorName();
            if (carrier!=null && carrier.length()<=44) c.carrier=carrier;
            c.rat=t.getDataNetworkType();
        } catch (RuntimeException ignored) {}
        return c;
    }
    // Fixed command templates below. No client-supplied text or bitmask is ever executed.
    private static String run(String... argv) throws Exception {
        Process p=new ProcessBuilder(argv).redirectErrorStream(true).start();
        try {
            if(!p.waitFor(3200,TimeUnit.MILLISECONDS)) throw new IOException("timeout");
            StringBuilder b=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                for(String line;(line=reader.readLine())!=null && b.length()<1024;) b.append(line);
            }
            if(p.exitValue()!=0) throw new IOException("shell");
            return b.toString().trim();
        } finally { if(p.isAlive())p.destroyForcibly(); }
    }
    private static String global(String key) throws Exception {
        return run("/system/bin/settings","get","global",key);
    }
    private static long allowed(TelephonyManager t) {
        return t.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
    }
    private static String mirrorKey(int sub) {return "user_nr_enabled"+sub;}
    private boolean mirror(int sub, boolean on, String old) {
        try {
            if ("null".equals(old)) absentKeys.add(sub);
            String key=mirrorKey(sub);
            String next=on ? (absentKeys.contains(sub)?"null":"1") : "0";
            if (!next.equals(old)) {
                if ("null".equals(next)) run("/system/bin/settings","delete","global",key);
                else run("/system/bin/settings","put","global",key,next);
            }
            return next.equals(global(key));
        } catch(Exception ignored) {return false;}
    }
    private static String writeMode(int slot,long mask) throws Exception {
        return run("/system/bin/cmd","phone","set-allowed-network-types-for-users",
            "-s",Integer.toString(slot),Long.toBinaryString(mask));
    }
    private void change(Modes out,int op,int slot,int expected) throws Exception {
        Card c=card(slot);
        if (!c.ready()) {out.message=label(slot)+"尚未就绪";return;}
        if (expected>=0 && expected!=c.sub) {out.message="卡片已变化，请重新选择";return;}
        if ((c.mask & LTE)==0) {out.message="当前卡未允许4G，已取消切换";return;}
        boolean next=op==ENABLE || (op==FLIP && !c.five());
        String done=label(slot)+(next?"已允许5G":"已关闭5G，优先使用4G");
        if (c.five()==next) {out.ok=true;out.message=done;return;}
        if (SystemClock.elapsedRealtime()-lastChange[slot]<900) {out.message="正在切换，请稍等";return;}
        if (!"0".equals(global("airplane_mode_on"))) {out.message="请先关闭飞行模式";return;}
        for(int s=0;s<2;s++){
            int sub=SubscriptionManager.getSubscriptionId(s);
            if (SubscriptionManager.isValidSubscriptionId(sub) &&
                    phones.createForSubscriptionId(sub).getCallStateForSubscription()!=TelephonyManager.CALL_STATE_IDLE) {
                out.message="正在通话，稍后再切换";return;
            }
        }
        String old=global(mirrorKey(c.sub));
        TelephonyManager t=phones.createForSubscriptionId(c.sub);
        if(allowed(t)!=c.mask || SubscriptionManager.getSubscriptionId(slot)!=c.sub) {
            out.message="网络配置已变化，请重试";return;
        }
        long target=next ? c.mask | NR : c.mask & ~NR;
        lastChange[slot]=SystemClock.elapsedRealtime();
        String result=writeMode(slot,target);
        for(int i=0;i<12 && allowed(t)!=target;i++) SystemClock.sleep(90);
        long after=allowed(t);
        if(SubscriptionManager.getSubscriptionId(slot)!=c.sub) {out.message="卡片已变化，请检查网络";return;}
        if (after!=target) {
            out.message=after==c.mask?"系统未接受切换，原设置已保留":"系统返回的网络配置有变化，请检查";
            return;
        }
        if(!result.contains("completed") && result.contains("failed")) {
            writeMode(slot,c.mask);
            out.message=allowed(t)==c.mask?"系统拒绝切换，已恢复原设置":"切换异常，请检查当前状态";
            return;
        }
        out.ok=true;
        out.message=done+(mirror(c.sub,next,old)?"":"，系统页面可能延迟更新");
    }
    synchronized Modes transact(int op,int slot,int expected) {
        Modes m=new Modes();
        m.connected=true;
        try {
            if(op==READ) m.ok=true;
            else if((slot==0||slot==1) && (op==FLIP||op==ENABLE||op==DISABLE))
                change(m,op,slot,expected);
            else m.message="不支持的操作";
        } catch (Exception e) {m.message="切换未确认，请检查当前状态"; }
        m.cards[0]=card(0); m.cards[1]=card(1);
        return m;
    }
}
