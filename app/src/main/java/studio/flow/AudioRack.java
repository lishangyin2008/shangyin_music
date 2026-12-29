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
        p.gapless=sp.getBoolean("gap",true);p.skip=sp.getBoolean("skip",false);
        p.vinyl=sp.getBoolean("vinyl",false);p.reduceMotion=sp.getBoolean("reduce",false);
        p.peakHz=sp.getInt("peak",1000);p.peakDb=sp.getInt("db",0);p.q10=sp.getInt("q",10);
        for(int i=0;i<10;i++)p.gains[i]=sp.getInt("g"+i,0);
    }
    void save(){
        SoundProfile p=profile;
        SharedPreferences.Editor e=sp.edit().putBoolean("eq",p.eq).putBoolean("gap",p.gapless).putInt("crossfadeSeconds",Overlap.seconds(p.crossfade))
            .putBoolean("level",p.autoLevel).putBoolean("fade",p.fade).putBoolean("skip",p.skip)
            .putBoolean("vinyl",p.vinyl).putBoolean("reduce",p.reduceMotion).putInt("balance",p.balance).putInt("preset",p.preset)
            .putInt("peak",p.peakHz).putInt("db",p.peakDb).putInt("q",p.q10);
        for(int i=0;i<10;i++)e.putInt("g"+i,p.gains[i]);
        e.apply();
    }
    void detach(){if(processor!=null)try{processor.release();}catch(Exception ignored){}processor=null;}
    void bind(MediaPlayer mp){
        detach();
        if(direct){info="直通请求中 · 已旁路音效";return;}
        if(!profile.eq&&!profile.autoLevel){info="原声直通";return;}
        if(mp==null){info="播放时启用";return;}
        try{
            final int bands=30;
            DynamicsProcessing.Config.Builder b=new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,2,profile.eq,profile.eq?bands:0,
                profile.autoLevel,profile.autoLevel?1:0,false,0,true);
            if(profile.eq){
                DynamicsProcessing.Eq eq=new DynamicsProcessing.Eq(true,true,bands);float max=0;
                for(int i=0;i<bands;i++){
                    float f=(float)(25*Math.pow(2.0,i/3.0));
                    float gain=profile.response(f);max=Math.max(gain,max);
                    eq.setBand(i,new DynamicsProcessing.EqBand(true,Math.min(20000f,f*1.12246f),gain));
                }
                b.setPreEqAllChannelsTo(eq);b.setInputGainAllChannelsTo(-max);
            }
            if(profile.autoLevel){
                DynamicsProcessing.Mbc mbc=new DynamicsProcessing.Mbc(true,true,1);
                mbc.setBand(0,new DynamicsProcessing.MbcBand(true,20000,25,250,2,-16,6,-70,1,0,4));
                b.setMbcAllChannelsTo(mbc);
            }
            b.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true,true,0,2,100,10,-1,0));
            processor=new DynamicsProcessing(0,mp.getAudioSessionId(),b.build());
            if(processor.setEnabled(true)!=0)throw new IllegalStateException();
            info=profile.eq?(profile.autoLevel?"EQ · 动态均衡":"均衡器已启用"):"动态均衡";
        }catch(RuntimeException e){detach();info="设备不支持音效 · 保留原声";}
    }
    void volume(MediaPlayer p,float gain){
        if(p!=null)try{p.setVolume(direct?gain:profile.channel(true)*gain,direct?gain:profile.channel(false)*gain);}catch(IllegalStateException ignored){}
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
