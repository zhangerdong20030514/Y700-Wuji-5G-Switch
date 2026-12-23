package local.y700.nr;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import rikka.shizuku.Shizuku;
import static android.view.ViewGroup.LayoutParams.*;
import static android.widget.LinearLayout.*;
import static local.y700.nr.Modes.*;

public final class MainActivity extends Activity {
    private boolean dark, visible, busy, reading;
    private int bg, paper, ink, muted, accent, pale, track, onAccent;
    private LinearLayout body, offline;
    private TextView status, localTitle, localHint, localMain, localOther;
    private int localStep;
    private static final int PERMISSION=545;
    private final Shizuku.OnBinderReceivedListener received=()->refresh();
    private final Shizuku.OnBinderDeadListener lost=()->refresh();
    private final Shizuku.OnRequestPermissionResultListener approval=(code,result)->{
        if(code!=PERMISSION || isDestroyed())return;
        if(result==PackageManager.PERMISSION_GRANTED){
            toast("已授权，正在连接Shizuku");ShizukuLink.retry();
        } else toast("未获得授权，可在Shizuku的应用管理中修改");
        schedule(120);
    };
    private final Panel[] panels=new Panel[2];
    private Modes state;
    private final Runnable poll=this::refresh;
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private int color(String day,String night){return Color.parseColor(dark?night:day);}
    private GradientDrawable box(int color,int radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private Drawable press(int color,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x3386939b),box(color,radius),box(Color.WHITE,radius));
    }
    private LinearLayout row(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?VERTICAL:HORIZONTAL);
        l.setGravity(vertical?Gravity.START:Gravity.CENTER_VERTICAL);return l;
    }
    private void add(LinearLayout parent,View child,int w,int h,int gapX,int gapY,float weight) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h,weight);
        p.setMargins(dp(gapX),dp(gapY),0,0);parent.addView(child,p);
    }
    private void stack(LinearLayout parent,View v,int gap) {add(parent,v,MATCH_PARENT,WRAP_CONTENT,0,gap,0);}
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setLineSpacing(dp(3),1f);return t;
    }
    private void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    private TextView button(String title,View.OnClickListener click) {
        TextView t=text(title,15,accent,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(46));
        t.setBackground(press(pale,15));pad(t,8,9);t.setOnClickListener(click);t.setFocusable(true);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName("android.widget.Button");
            }
        });
        return t;
    }
    private LinearLayout surface(int space) {
        LinearLayout l=row(true);l.setBackground(box(paper,24));pad(l,space,space);return l;
    }
    private TextView pill(String value){
        TextView v=text(value,12,accent,true);pad(v,10,5);v.setBackground(box(pale,22));return v;
    }
    private int icon(int slot){return slot==1?R.drawable.ic_chip:R.drawable.ic_sim;}
    private final class Panel {
        final LinearLayout root=surface(20);
        final int slot;
        final TextView tag, operator, net, left, right;
        Panel(int s) {
            slot=s;
            LinearLayout head=row(false);stack(root,head,0);
            ImageView im=new ImageView(MainActivity.this);
            im.setImageResource(icon(s));im.setColorFilter(accent);im.setBackground(box(pale,13));pad(im,9,9);
            add(head,im,dp(40),dp(40),0,0,0);
            add(head,text(title(s),19,ink,true),0,WRAP_CONTENT,10,0,1);
            tag=pill("上网卡");tag.setVisibility(View.INVISIBLE);
            add(head,tag,WRAP_CONTENT,WRAP_CONTENT,3,0,0);
            LinearLayout info=row(false);stack(root,info,21);
            operator=text("读取中…",15,muted,false);add(info,operator,0,WRAP_CONTENT,0,0,1);
            net=text("",15,ink,true);add(info,net,WRAP_CONTENT,WRAP_CONTENT,4,0,0);
            LinearLayout seg=row(false);seg.setBackground(box(track,17));pad(seg,4,4);stack(root,seg,15);
            left=button("4G优先",v->request(slot,false));right=button("5G自动",v->request(slot,true));
            add(seg,left,0,WRAP_CONTENT,0,0,1);add(seg,right,0,WRAP_CONTENT,0,0,1);
            left.setContentDescription(title(s)+"，关闭5G，优先使用4G");right.setContentDescription(title(s)+"，允许5G");
            paint(left,false,false);paint(right,false,false);
        }
        void paint(TextView b,boolean selected,boolean available){
            b.setSelected(selected);
            b.setTextColor(selected?onAccent:muted);b.setEnabled(available&&!busy);
            b.setAlpha(available? (busy?.72f:1f):.65f);
            b.setBackground(press(selected?accent:Color.TRANSPARENT,14));
        }
        void update(Modes m){
            Card c=m.cards[slot];
            tag.setVisibility(c.data?View.VISIBLE:View.GONE);
            boolean ready=m.connected&&c.ready();
            operator.setText(!m.connected?"等待激活":!ready?"卡片未就绪":c.carrier.isEmpty()?"SIM卡"+(slot+1):c.carrier);
            net.setText(ready?(c.rat==0?c.radio():"当前"+c.radio()):"");
            paint(left,ready&&!c.five(),ready);
            paint(right,ready&&c.five(),ready);
        }
    }
    private void layout() {
        dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=color("#F2F5F6","#101719"); paper=color("#FFFFFF","#1B2427"); ink=color("#132F34","#F2F7F8");
        accent=color("#006C65","#80E3D2"); pale=color("#DEF4EE","#203F3E");muted=color("#50676E","#AABDC1");
        track=color("#EDF2F3","#111A1D");onAccent=color("#FFFFFF","#063A37");
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(bg);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(in.left,in.top,in.right,in.bottom);return i;
        });
        FrameLayout outer=new FrameLayout(this);scroll.addView(outer,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        body=row(true);
        boolean wide=getResources().getConfiguration().screenWidthDp>=656 &&
            getResources().getConfiguration().fontScale<1.22f;
        body.setPadding(dp(wide?23:16),dp(wide?28:18),dp(wide?23:16),dp(28));
        outer.addView(body,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        outer.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int w=Math.min(r-l,dp(wide?850:560));
            if (w>0 && body.getLayoutParams().width!=w) {
                ViewGroup.LayoutParams p=body.getLayoutParams();p.width=w;body.setLayoutParams(p);
            }
        });
        LinearLayout head=row(false);stack(body,head,0);
        add(head,text("5G开关",31,ink,true),0,WRAP_CONTENT,0,0,1);
        status=pill("正在连接");add(head,status,WRAP_CONTENT,WRAP_CONTENT,0,0,0);
        stack(body,text("单独切换每张卡，默认上网卡保持不变。",15,muted,false),9);
        LinearLayout cards=row(!wide);stack(body,cards,21);
        panels[1]=new Panel(1);panels[0]=new Panel(0);
        if(wide) {
            add(cards,panels[1].root,0,WRAP_CONTENT,0,0,1);
            add(cards,panels[0].root,0,WRAP_CONTENT,16,0,1);
        } else {stack(cards,panels[1].root,0);stack(cards,panels[0].root,14);}
        TextView info=text("5G自动会在有覆盖时接入5G。关闭5G后仍可回落到更低制式。",14,muted,false);
        pad(info,4,0);stack(body,info,14);
        offline=surface(18);stack(body,offline,18);
        localTitle=text("通过Shizuku连接",18,ink,true);stack(offline,localTitle,0);
        localHint=text("正在检查平板端服务…",15,muted,false);stack(offline,localHint,8);
        LinearLayout options=row(false);stack(offline,options,12);
        localMain=button("打开Shizuku",v->localAction());
        localOther=button("开发者选项",v->{if(localStep==ShizukuLink.OFF)openDeveloper();else openShizuku();});
        add(options,localMain,0,WRAP_CONTENT,0,0,1);add(options,localOther,0,WRAP_CONTENT,12,0,1);
        LinearLayout qs=surface(20);stack(body,qs,16);
        stack(qs,text("下拉快捷开关",19,ink,true),0);
        stack(qs,text("亮起表示允许5G。轻点切换，长按回到这里。找不到按钮时，可在控制中心的编辑页添加。",15,muted,false),9);
        LinearLayout actions=row(false);stack(qs,actions,15);
        add(actions,button("＋ 内置卡5G",v->addTile(1)),0,WRAP_CONTENT,0,0,1);
        add(actions,button("＋ 实体卡5G",v->addTile(0)),0,WRAP_CONTENT,12,0,1);
        TextView help=button("首次配对与重启说明",v->help());
        help.setBackground(press(Color.TRANSPARENT,14));stack(body,help,12);
        setContentView(scroll);
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("在平板上启动")
            .setMessage("首次配对\n1. 连上可信的Wi-Fi。在Shizuku中点「配对」并允许通知。\n2. 进入开发者选项 → 无线调试 → 使用配对码配对设备。将配对码填入Shizuku通知。\n3. 回到Shizuku，在无线调试一栏点「启动」。回来点「授权5G开关」，确认允许。\n\n重启后\nShizuku 13.6可在受信任的Wi-Fi下尝试自启。若未运行，打开无线调试后在Shizuku中点「启动」。配对失效时再重新配对。\n\n电脑备用方式\n用USB连接电脑，双击「启动5G开关.cmd」。看到已连接后即可拔线。")
            .setNeutralButton("打开Shizuku",(d,w)->openShizuku())
            .setPositiveButton("知道了",null).show();
    }
    private void openDeveloper(){
        try {startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        catch(RuntimeException e){toast("请在系统设置中搜索「无线调试」");}
    }
    private void openShizuku(){
        Intent start=getPackageManager().getLaunchIntentForPackage(ShizukuLink.PACKAGE);
        if(start!=null){
            try {startActivity(start);return;}catch(RuntimeException ignored){}
        }
        toast("请先安装或启用官方Shizuku");
    }
    private void localAction(){
        int now=ShizukuLink.state();
        if(now!=localStep){refresh();return;}
        if(now==ShizukuLink.ASK){
            try{
                if(Shizuku.shouldShowRequestPermissionRationale()){
                    toast("请在Shizuku应用管理中允许「5G开关」");openShizuku();return;
                }
                Shizuku.requestPermission(PERMISSION);
            }catch(RuntimeException e){toast("请确认Shizuku已启动");refresh();}
        }else if(now==ShizukuLink.FAILED || now==ShizukuLink.AUTHORIZED){
            ShizukuLink.retry();refresh();
        }else if(now==ShizukuLink.UNSUPPORTED)help();
        else openShizuku();
    }
    private void updateLocal(Modes m){
        localStep=m.shizukuState;
        offline.setVisibility(m.viaShizuku?View.GONE:View.VISIBLE);
        if(m.viaShizuku)return;
        localOther.setText(localStep==ShizukuLink.OFF?"开发者选项":"打开Shizuku");
        if(localStep==ShizukuLink.ASK){
            localTitle.setText("Shizuku已启动 · 待授权");
            localHint.setText("允许5G开关使用Shizuku后，快捷按钮会自动连接平板端服务。");
            localMain.setText("授权5G开关");
        }else if(localStep==ShizukuLink.UNSUPPORTED){
            localTitle.setText("请选择无线调试启动");
            localHint.setText("当前版本支持Shizuku 13及以上的ADB模式。");
            localMain.setText("查看说明");localOther.setText("打开Shizuku");
        }else if(localStep==ShizukuLink.FAILED || localStep==ShizukuLink.AUTHORIZED){
            localTitle.setText("Shizuku已授权 · 等待连接");
            localHint.setText("请点重新连接。如果仍未连接，尝试在Shizuku内重启服务。");
            localMain.setText("重新连接");
        }else{
            localTitle.setText(m.connected?"重启后免电脑 · Shizuku":"在平板上启动Shizuku");
            localHint.setText("首次使用先在Shizuku里配对，再点「启动」并回这里授权。已配对时，开启无线调试后直接启动即可。");
            localMain.setText("打开Shizuku");
        }
    }
    private void addTile(int slot){
        try {
            ComponentName name=new ComponentName(this,slot==1?InternalTile.class:SimTile.class);
            getSystemService(StatusBarManager.class).requestAddTileService(name,label(slot)+"5G",
                Icon.createWithResource(this,NrTile.icon(slot)),getMainExecutor(),code->{
                String t=code==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED?"已在控制中心，可在编辑页调整位置":
                    code==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED?"已添加":"可从控制中心编辑页手动添加";
                toast(t);
            });
        } catch(Exception e) {toast("请在控制中心编辑页添加"+label(slot)+"5G");}
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_SHORT).show();}
    private void display(Modes m){
        state=m;
        status.setText(!m.connected?"待连接":busy?"切换中…":m.viaShizuku?"已连接 · Shizuku":"已连接 · USB激活");
        status.setTextColor(m.connected?accent:muted);
        status.setBackground(box(m.connected?pale:paper,22));
        updateLocal(m);
        for(Panel p:panels)p.update(m);
    }
    private void schedule(long t){
        Client.main.removeCallbacks(poll);
        if(visible)Client.main.postDelayed(poll,t);
    }
    private void refresh(){
        if(!visible||reading||busy)return;
        reading=true;
        Client.send(READ,0,-1,m->{
            reading=false;
            if(isDestroyed()||busy)return;
            display(m);
            schedule(m.connected?2400:3800);
        });
    }
    private void request(int slot,boolean enable){
        if(state==null||busy||!state.cards[slot].ready()||state.cards[slot].five()==enable)return;
        busy=true;display(state);
        Client.send(enable?ENABLE:DISABLE,slot,state.cards[slot].sub,m->{
            busy=false;
            if(isDestroyed())return;
            display(m);toast(m.message);schedule(950);
        });
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);layout();
        Shizuku.addRequestPermissionResultListener(approval);
        Shizuku.addBinderReceivedListener(received);
        Shizuku.addBinderDeadListener(lost);
    }
    @Override protected void onDestroy(){
        Shizuku.removeRequestPermissionResultListener(approval);
        Shizuku.removeBinderReceivedListener(received);
        Shizuku.removeBinderDeadListener(lost);
        Client.main.removeCallbacks(poll);super.onDestroy();
    }
    @Override protected void onResume(){super.onResume();visible=true;refresh();}
    @Override protected void onPause(){visible=false;Client.main.removeCallbacks(poll);super.onPause();}
}
