package local.y700.nr;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.*;
import android.widget.Toast;

abstract class NrTile extends TileService {
    abstract int slot();
    static int icon(int slot) {
        return slot == 0 ? R.drawable.ic_5g_1 : R.drawable.ic_5g_2;
    }
    private boolean listening, changing;
    private Modes.Card last;
    private long previous;
    private void render(Modes m) {
        last=m.connected ? m.cards[slot()] : null;
        Tile t=getQsTile();
        if (t==null) return;
        boolean ready=last!=null && last.ready();
        boolean active=ready && last.five();
        String title=Modes.label(slot())+"5G";
        String sub=!m.connected?"点按激活":!ready?"卡片未就绪":active?"5G自动":"4G优先";
        t.setIcon(Icon.createWithResource(this,icon(slot())));
        t.setLabel(title);
        t.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setSubtitle(sub);
        t.setContentDescription(title+"，"+sub);
        t.setStateDescription(sub);
        t.updateTile();
    }
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(!listening || changing)return;
            Client.send(Modes.READ,slot(),-1,m->{
                if(listening && !changing)render(m);
            });
        }
    };
    @Override public void onStartListening(){super.onStartListening();listening=true;refresh.run();}
    @Override public void onStopListening(){listening=false;super.onStopListening();}
    @Override public void onClick(){
        super.onClick();
        if(isLocked())unlockAndRun(this::change);else change();
    }
    private void change(){
        long now=android.os.SystemClock.elapsedRealtime();
        if(changing || now-previous<850)return;
        previous=now;
        changing=true;
        Client.send(Modes.FLIP,slot(),last==null?-1:last.sub,m->{
            changing=false;
            if(listening)render(m);
            if(!m.connected) {
                Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivityAndCollapse(PendingIntent.getActivity(this,11,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
            } else if(!m.message.isEmpty()) {
                Toast.makeText(getApplicationContext(),m.message,Toast.LENGTH_SHORT).show();
            }
        });
    }
}
