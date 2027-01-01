package studio.flow;

/** Main-loop projection only. Never starts, seeks or selects a decoder. */
final class MediaProgress {
    final int length, position;
    final boolean advancing, waiting, canSeek;
    MediaProgress(boolean ready,boolean playing,boolean requested,boolean buffering,int duration,int ms){
        length=duration>1?duration:-1;
        waiting=buffering||requested||playing&&!ready;
        advancing=ready&&playing&&!waiting;
        canSeek=ready&&length>0;
        position=bound(ms,length);
    }
    static int bound(long ms,int length){
        return (int)Math.max(0L,Math.min(ms,length>0?length:Integer.MAX_VALUE));
    }
    boolean drifted(int prior,long elapsed){
        return advancing&&Math.abs(position-(long)prior-elapsed)>1000;
    }
}
