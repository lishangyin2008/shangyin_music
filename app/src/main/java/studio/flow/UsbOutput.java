package studio.flow;

import android.media.*;
import android.os.Build;

/** A preferred mixer is a request to Android, not proof of a particular DAC output. */
final class UsbOutput {
    private final Playback host;
    private AudioDeviceInfo requested;
    private final AudioManager manager;
    String status;
    boolean enabled;
    UsbOutput(Playback p){
        host=p;manager=p.getSystemService(AudioManager.class);
        enabled=p.rack.sp.getBoolean("usbDirect",false);reset();
    }
    void enable(boolean on){
        if(host.ready&&!host.switching)host.handoff.cancel();
        enabled=on;host.rack.sp.edit().putBoolean("usbDirect",on).apply();
        reset();if(host.ready&&host.playing)apply(host.player);
        host.refresh();
    }
    void reset(){
        if(requested!=null&&Build.VERSION.SDK_INT>=34)try{V34.clear(manager,host.attrs,requested);}catch(Exception ignored){}
        requested=null;
        if(host.rack.direct){
            host.rack.direct=false;host.rack.bind(host.player);host.rack.volume(host.player,host.duck);
        }
        status=!enabled?"已关闭":Build.VERSION.SDK_INT<34?"需要 Android 14+":"等待 USB DAC";
    }
    void observe(MediaPlayer player){
        player.addOnRoutingChangedListener((AudioRouting.OnRoutingChangedListener)r->{
            if(player==host.player&&host.playing){
                apply(player);
                host.refresh();
            }
        },host.main);
    }
    void apply(MediaPlayer player){
        if(!enabled||Build.VERSION.SDK_INT<34||player==null||!host.ready)return;
        try{
            AudioDeviceInfo d=player.getRoutedDevice();
            if(d!=null&&requested!=null&&requested.getId()==d.getId())return;
            reset();
            if(d!=null&&(d.getType()==AudioDeviceInfo.TYPE_USB_DEVICE||d.getType()==AudioDeviceInfo.TYPE_USB_ACCESSORY||d.getType()==AudioDeviceInfo.TYPE_USB_HEADSET)){
                int rate=0,channels=0;
                for(MediaPlayer.TrackInfo t:player.getTrackInfo()){
                    if(t.getTrackType()!=MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO||t.getFormat()==null)continue;
                    MediaFormat f=t.getFormat();
                    rate=Files.fmt(f,MediaFormat.KEY_SAMPLE_RATE);channels=Files.fmt(f,MediaFormat.KEY_CHANNEL_COUNT);
                    break;
                }
                if(rate<=0||channels<=0)status="格式未知 · 系统混音";
                else if(V34.request(manager,host.attrs,d,rate,channels)){
                    requested=d;host.rack.direct=true;status="已请求 · "+rate+" Hz";
                    host.rack.bind(player);host.rack.volume(player,host.duck);
                }else status="不支持 · 系统混音";
            }
        }catch(RuntimeException ex){reset();status="请求失败 · 系统混音";}
        host.refresh();
    }
    private static final class V34 {
        static void clear(AudioManager m,AudioAttributes a,AudioDeviceInfo d){m.clearPreferredMixerAttributes(a,d);}
        static boolean request(AudioManager m,AudioAttributes a,AudioDeviceInfo d,int hz,int channels){
            for(AudioMixerAttributes attr:m.getSupportedMixerAttributes(d)){
                AudioFormat f=attr.getFormat();
                if(attr.getMixerBehavior()!=AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT||
                    f.getSampleRate()!=hz||f.getChannelCount()!=channels)continue;
                if(m.setPreferredMixerAttributes(a,d,attr)){
                    boolean accepted=false;
                    try{accepted=attr.equals(m.getPreferredMixerAttributes(a,d));if(accepted)return true;}
                    finally{if(!accepted)clear(m,a,d);}
                }
            }
            return false;
        }
    }
}
