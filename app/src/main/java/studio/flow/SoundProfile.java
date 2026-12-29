package studio.flow;

/** Controls are expressed in dB, Hz, Q and percent, never in device band indexes. */
final class SoundProfile {
    static final int[] HZ={31,63,125,250,500,1000,2000,4000,8000,16000};
    static final String[] LABEL={"31","63","125","250","500","1k","2k","4k","8k","16k"};
    static final int[][] CURVES={{0,0,0,0,0,0,0,0,0,0},{3,3,2,0,-1,0,1,2,2,1},{-2,-1,0,1,2,3,2,1,0,0},{2,2,1,0,-1,-1,-1,-1,-2,-2}};
    static final String[] NAMES={"原声","律动","人声","暖夜"};
    final int[] gains=new int[10];
    int crossfade, balance, peakHz=1000, peakDb, q10=10, preset;
    boolean vinyl,eq, autoLevel, fade, gapless=true, skip, reduceMotion;
    void choose(int n){preset=n;eq=n!=0;System.arraycopy(CURVES[n],0,gains,0,10);peakDb=0;}
    float channel(boolean left){return 1-Math.max(0,(left?balance:-balance))/100f;}
    /** Sample the log-frequency bell onto the device dynamics processor's bands. */
    float response(float hz){
        double x=Math.log(Math.max(1,hz)/31.25)/Math.log(2);
        x=Math.max(0,Math.min(9,x));int lo=(int)x;
        double d=hz/peakHz-peakHz/hz;
        return (float)Math.max(-12,Math.min(12,gains[lo]+(gains[Math.min(9,lo+1)]-gains[lo])*(x-lo)+peakDb/(1+d*d*q10*q10*.01)));
    }
}
