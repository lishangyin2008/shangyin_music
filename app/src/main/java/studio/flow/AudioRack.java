package studio.flow;
import android.content.*;
import android.media.*;
import android.media.audiofx.DynamicsProcessing;
import java.util.*;

/** Effects belong to this one audio session, never to device-wide output. */
final class AudioRack {
    final SoundProfile profile=new SoundProfile();
    final SharedPreferences sp;
    private DynamicsProcessing processor;
    boolean direct;
    String info="原声直通";
    AudioRack(Context app){
        sp=app.getSharedPreferences("sound-v1",0);
        SoundProfile p=profile;
        p.eq=sp.getBoolean("eq",false);p.balance=sp.getInt("balance",0);p.preset=sp.getInt("preset",0);
        p.autoLevel=sp.getBoolean("level",false);p.fade=sp.getBoolean("fade",false);
        p.crossfade=Overlap.seconds(sp.getInt("crossfadeSeconds",0));
        p.crossfeed=Math.max(0,Math.min(100,sp.getInt("crossfeed",0)));
        p.bypass=sp.getBoolean("bypass",false);
        p.headroom=sp.getBoolean("headroom",true);
        p.gapless=sp.getBoolean("gap",true);p.skip=sp.getBoolean("skip",false);
        p.vinyl=sp.getBoolean("vinyl",false);p.reduceMotion=sp.getBoolean("reduce",false);
        p.peakHz=sp.getInt("peak",1000);p.peakDb=sp.getInt("db",0);p.q10=sp.getInt("q",10);
        for(int i=0;i<10;i++)p.gains[i]=sp.getInt("g"+i,0);
        String eqName=sp.getString("autoEqName","");
        String eqRaw=sp.getString("autoEqRaw","");
        if(!eqRaw.isEmpty())p.applyAutoEq(AudioDsp.parseAutoEq(eqName,eqRaw));
    }
    private String lastAutoEqRaw="";
    void setAutoEqPreset(String name,String raw){
        lastAutoEqRaw=raw==null?"":raw;
        profile.applyAutoEq(AudioDsp.parseAutoEq(name,lastAutoEqRaw));
        save();
    }
    void save(){
        SoundProfile p=profile;
        SharedPreferences.Editor e=sp.edit().putBoolean("eq",p.eq).putBoolean("gap",p.gapless).putInt("crossfadeSeconds",Overlap.seconds(p.crossfade))
            .putInt("crossfeed",Math.max(0,Math.min(100,p.crossfeed)))
            .putBoolean("bypass",p.bypass).putBoolean("headroom",p.headroom)
            .putBoolean("level",p.autoLevel).putBoolean("fade",p.fade).putBoolean("skip",p.skip)
            .putBoolean("vinyl",p.vinyl).putBoolean("reduce",p.reduceMotion).putInt("balance",p.balance).putInt("preset",p.preset)
            .putInt("peak",p.peakHz).putInt("db",p.peakDb).putInt("q",p.q10)
            .putString("autoEqName",p.autoEqName);
        if(p.peqFilters.isEmpty())e.putString("autoEqRaw","");
        else if(!lastAutoEqRaw.isEmpty())e.putString("autoEqRaw",lastAutoEqRaw);
        for(int i=0;i<10;i++)e.putInt("g"+i,p.gains[i]);
        e.apply();
    }
    void detach(){if(processor!=null)try{processor.release();}catch(Exception ignored){}processor=null;}
    void bind(MediaPlayer mp){
        detach();
        if(direct){info="直通请求 · 已旁路音效";return;}
        if(profile.bypass){info="已旁路 · 原声输出";return;}
        if(!profile.eq&&!profile.autoLevel&&profile.peqFilters.isEmpty()){info="原声直通 · 未经处理";return;}
        if(mp==null){info="播放时启用";return;}
        try{
            final int bands=30;
            boolean useEq=profile.eq||!profile.peqFilters.isEmpty();
            DynamicsProcessing.Config.Builder b=new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,2,useEq,useEq?bands:0,
                profile.autoLevel,profile.autoLevel?1:0,false,0,true);
            float headroom=AudioDsp.safeHeadroomDb(profile);
            if(useEq){
                DynamicsProcessing.Eq eq=new DynamicsProcessing.Eq(true,true,bands);
                for(int i=0;i<bands;i++){
                    float f=(float)(25*Math.pow(2.0,i/3.0));
                    float gain=profile.response(f);
                    eq.setBand(i,new DynamicsProcessing.EqBand(true,Math.min(20000f,f*1.12246f),gain));
                }
                b.setPreEqAllChannelsTo(eq);
                float inputGain=Math.min(headroom,profile.preampDb);
                b.setInputGainAllChannelsTo(inputGain);
            }
            if(profile.autoLevel){
                DynamicsProcessing.Mbc mbc=new DynamicsProcessing.Mbc(true,true,1);
                mbc.setBand(0,new DynamicsProcessing.MbcBand(true,20000,25,250,2,-16,6,-70,1,0,4));
                b.setMbcAllChannelsTo(mbc);
            }
            b.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true,true,0,2,100,10,-1,0));
            processor=new DynamicsProcessing(0,mp.getAudioSessionId(),b.build());
            if(processor.setEnabled(true)!=0)throw new IllegalStateException();
            String label=!profile.autoEqName.isEmpty()?"AutoEq · "+profile.autoEqName:useEq?"EQ + 限幅":"动态均衡 + 限幅";
            info=label+(headroom<-0.1f?String.format(java.util.Locale.ROOT," (%.1f dB)",headroom):"");
        }catch(RuntimeException e){detach();info="设备不支持音效 · 已回退原声";}
    }
    void volume(MediaPlayer p,float gain){
        if (p == null) return;
        try {
            float left = direct ? gain : profile.channel(true) * gain;
            float right = direct ? gain : profile.channel(false) * gain;
            // Balance is a stereo preference. Retain it for restoration without muting one listener.
            if (p instanceof TogetherPlayer) left = right = Math.min(1f, (left + right) * .5f);
            p.setVolume(left, right);
        } catch (IllegalStateException ignored) {}
    }
    static String route(MediaPlayer player){
        try{
            AudioDeviceInfo d=player==null?null:player.getRoutedDevice();
            if(d==null)return "等待音频输出";
            switch(d.getType()){
                case 2:return "机身扬声器";case 3:case 4:return "有线耳机";
                case 7:case 8:case 26:case 27:return "蓝牙 · "+d.getProductName();
                case 11:case 12:case 22:return "USB DAC · "+d.getProductName();
                default:return d.getProductName().toString();
            }
        }catch(RuntimeException ex){return "系统默认输出";}
    }
}
