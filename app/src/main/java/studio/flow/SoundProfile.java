package studio.flow;

/** Controls are expressed in dB, Hz, Q and percent, never in device band indexes. */
final class SoundProfile {
    static final int[] HZ={31,63,125,250,500,1000,2000,4000,8000,16000};
    static final String[] LABEL={"31","63","125","250","500","1k","2k","4k","8k","16k"};
    static final int[][] CURVES={{0,0,0,0,0,0,0,0,0,0},{3,3,2,0,-1,0,1,2,2,1},{-2,-1,0,1,2,3,2,1,0,0},{2,2,1,0,-1,-1,-1,-1,-2,-2}};
    static final String[] NAMES={"原声","律动","人声","暖夜"};
    final int[] gains=new int[10];
    final java.util.ArrayList<AudioDsp.Filter> peqFilters=new java.util.ArrayList<>();
    String autoEqName="";
    float preampDb;
    int crossfade, crossfeed, balance, peakHz=1000, peakDb, q10=10, preset;
    boolean vinyl, eq, autoLevel, fade, gapless=true, skip, reduceMotion;
    boolean bypass, headroom=true;
    void choose(int n){preset=n;eq=n!=0;System.arraycopy(CURVES[n],0,gains,0,10);peakDb=0;peqFilters.clear();autoEqName="";preampDb=0;}
    void applyAutoEq(AudioDsp.AutoEqPreset preset){
        if(preset==null||preset.filters.isEmpty())return;
        peqFilters.clear();peqFilters.addAll(preset.filters);
        autoEqName=preset.name;preampDb=preset.preampDb;
        for(int i=0;i<10;i++)gains[i]=0;
        peakDb=0;this.preset=-1;eq=true;bypass=false;
    }
    void clearAutoEq(){peqFilters.clear();autoEqName="";preampDb=0;}
    float channel(boolean left){return bypass?1f:AudioDsp.channelGain(balance,crossfeed,left);}
    /** Sample the combined 10-band, single-peak, and AutoEq Biquad filters onto device bands. */
    float response(float hz){
        if(bypass)return 0f;
        double x=Math.log(Math.max(1,hz)/31.25)/Math.log(2);
        x=Math.max(0,Math.min(9,x));int lo=(int)x;
        double sum=gains[lo]+(gains[Math.min(9,lo+1)]-gains[lo])*(x-lo);
        if(peakDb!=0){
            AudioDsp.Filter bell=new AudioDsp.Filter(AudioDsp.FilterType.PEAK,peakHz,peakDb,Math.max(0.2f,q10/10f));
            sum+=bell.responseDb(hz,48000.0);
        }
        for(AudioDsp.Filter f:peqFilters)sum+=f.responseDb(hz,48000.0);
        return (float)Math.max(-18,Math.min(18,sum));
    }
}
