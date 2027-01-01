package studio.flow;

/** One playback attempt, owned by the playback looper. No clock, DB or catalogue dependencies. */
final class ListenMeter {
    interface Sink { void add(String uid,long ms,int plays,int ends,int skips,int repeats); }
    private final Sink sink;
    private String uid="";
    private int position,length;
    private long tick=-1,heard;
    private boolean qualified,repeat;
    ListenMeter(Sink sink){this.sink=sink;}

    void reset(){
        uid="";tick=-1;heard=0;qualified=repeat=false;
    }
    // start/rebase after pause, seek, buffering, reconnect or a decoder swap.
    void start(String key,int ms,int duration,long now){
        if(key==null||key.isEmpty()){reset();return;}
        if(!uid.equals(key)){reset();uid=key;}
        length=duration;
        position=ms;tick=ms<0?-1:now;
    }
    void sample(int ms,long now,boolean suspend){
        if(uid.isEmpty()||tick<0)return;
        long elapsed=now-tick,delta=(long)ms-position;
        position=ms;tick=suspend||ms<0?-1:now;
        // Reject unannounced timeline jumps. Explicit seeks suspend before seekTo.
        if(ms<0||elapsed<=0||delta<=0||delta>elapsed+750)return;
        long accepted=Math.min(delta,elapsed);
        heard+=accepted;
        long threshold=length>1?Math.min(30000,(length+1L)/2):30000;
        int play=!qualified&&heard>=threshold?1:0;
        qualified|=play!=0;
        sink.add(uid,accepted,play,0,0,repeat?play:0);
    }
    // Only an explicit early selection after one audible second is a skip.
    void leave(boolean manual){
        if(manual&&!qualified&&heard>=1000)sink.add(uid,0,0,0,1,0);
        reset();
    }
    void end(int ms,long now,boolean single){
        sample(ms,now,true);
        boolean valid=qualified&&length>1&&ms>=length-Math.min(1500,length/10);
        if(valid)sink.add(uid,0,0,1,0,0);
        String prior=uid;
        reset();
        if(single&&valid){uid=prior;repeat=true;}
    }
}
