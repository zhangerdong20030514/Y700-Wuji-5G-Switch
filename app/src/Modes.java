package local.y700.nr;

import android.telephony.TelephonyManager;
import java.io.*;

final class Modes {
    static final String APP = "local.y700.nr";
    static final String SOCKET = APP + ".control.v1";
    static final int HELLO = 0x79370501;
    static final int READ = 0, FLIP = 1, ENABLE = 2, DISABLE = 3, STOP = 4;
    static final long NR = TelephonyManager.NETWORK_TYPE_BITMASK_NR;
    static final long LTE = TelephonyManager.NETWORK_TYPE_BITMASK_LTE;
    static String label(int slot) { return slot == 1 ? "内置卡" : "实体卡"; }
    static String title(int slot) { return slot == 1 ? "内置流量卡" : "实体SIM卡"; }
    static final class Card {
        int sub = -1, rat;
        long mask;
        boolean data;
        String carrier = "";
        boolean ready() { return sub >= 0 && mask > 0; }
        boolean five() { return (mask & NR) != 0; }
        String radio() {
            switch (rat) {
                case 20: return "5G";
                case 13: case 19: return "4G";
                case 1: case 2: case 4: case 7: case 16: return "2G";
                case 3: case 5: case 6: case 8: case 9: case 10: case 12:
                case 14: case 15: case 17: return "3G";
                case 18: return "无线局域网";
                default: return "等待注册";
            }
        }
    }
    Card[] cards = {new Card(), new Card()};
    String message = "";
    boolean connected, ok, viaShizuku;
    int shizukuState;
    void write(DataOutputStream out) throws IOException {
        out.writeInt(HELLO); out.writeBoolean(ok); out.writeUTF(message);
        for (Card c : cards) {
            out.writeInt(c.sub); out.writeLong(c.mask); out.writeInt(c.rat);
            out.writeBoolean(c.data); out.writeUTF(c.carrier);
        }
        out.flush();
    }
    static Modes read(DataInputStream in) throws IOException {
        if (in.readInt()!=HELLO) throw new IOException();
        Modes m = new Modes();
        m.connected=true; m.ok=in.readBoolean(); m.message=in.readUTF();
        for (Card c : m.cards) {
            c.sub=in.readInt(); c.mask=in.readLong(); c.rat=in.readInt();
            c.data=in.readBoolean(); c.carrier=in.readUTF();
        }
        return m;
    }
}
