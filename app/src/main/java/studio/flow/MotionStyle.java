package studio.flow;

import java.util.Arrays;

/** Keep per-surface tuning independent of the audio, scroll and input clocks. */
final class MotionStyle {
    static final String[] MODULES={"首页与导航","播放器","弹窗与歌单"};
    static final String[] NAMES={"均衡","轻快","柔和","灵动"};
    static final String[] LABELS={"速度","弹性","玻璃透明度","模糊","形变"};
    private static final int[][] PRESETS={
        {50,50,50,50,50},{88,28,38,26,22},{26,18,55,72,36},{64,84,64,58,82}
    };
    final int[] values=PRESETS[0].clone();
    void preset(int i){System.arraycopy(PRESETS[i],0,values,0,values.length);}
    int selected(){
        for(int i=0;i<PRESETS.length;i++)if(Arrays.equals(values,PRESETS[i]))return i;
        return -1;
    }
    String name(){int i=selected();return i<0?"自定义":NAMES[i];}
    float speed(){return .65f+values[0]*.007f;}
    float damping(){return 1+(50-values[1])*.006f;}
    float blur(){return values[3]/50f;}
    float shape(){return values[4]/50f;}
    int glass(int c){
        int a=c>>>24;
        float delta=(50-values[2])*.008f;
        int opacity=Math.round(a+delta*(delta>0?Math.min(255-a,a*2):a));
        return (opacity<<24)|(c&0xffffff);
    }
    String encode(){
        StringBuilder out=new StringBuilder();
        for(int v:values){if(out.length()>0)out.append(',');out.append(v);}
        return out.toString();
    }
    void decode(String text){
        preset(0);
        String[] fields=text==null?new String[0]:text.split(",");
        if(fields.length!=values.length)return;
        try{
            for(int i=0;i<values.length;i++)values[i]=Math.max(0,Math.min(100,Integer.parseInt(fields[i])));
        }catch(NumberFormatException ignored){preset(0);}
    }
}
