package studio.flow;

import android.media.MediaDataSource;
import java.io.*;
import java.util.Map;

/** MediaPlayer performs random reads on decoder threads, never on the UI thread. */
final class SegmentSource extends MediaDataSource {
    private final NetworkGate.Scope scope;
    private final AudioWindow window;
    SegmentSource(NetworkGate.Scope scope,String url,Map<String,String> headers)throws IOException{
        this.scope=scope;
        window=new AudioWindow(start->scope.io(()->AudioWindow.connect(url,headers,start)));
    }
    @Override public long getSize(){return window.length;}
    @Override public int readAt(long pos,byte[] data,int offset,int count)throws IOException{
        return scope.io(()->window.read(pos,data,offset,count));
    }
    @Override public void close()throws IOException{scope.cancel();window.close();}
}
