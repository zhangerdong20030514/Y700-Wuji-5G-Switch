package local.y700.nr;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;

final class Channel {
    static Modes call(int op,int slot,int expected) throws IOException {
        try(LocalSocket s=new LocalSocket()) {
            s.connect(new LocalSocketAddress(Modes.SOCKET,LocalSocketAddress.Namespace.ABSTRACT));
            s.setSoTimeout(8500);
            if(s.getPeerCredentials().getUid()!=2000) throw new IOException("wrong service");
            DataOutputStream o=new DataOutputStream(s.getOutputStream());
            o.writeInt(Modes.HELLO); o.writeInt(op); o.writeInt(slot); o.writeInt(expected); o.flush();
            return Modes.read(new DataInputStream(s.getInputStream()));
        }
    }
}
