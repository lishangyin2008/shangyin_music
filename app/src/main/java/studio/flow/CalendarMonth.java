package studio.flow;

import java.time.LocalDate;
import java.util.Arrays;

/** Read-only view of the existing daily totals, independent of the opt-in track journal. */
final class CalendarMonth {
    interface Days { long read(long epoch); }
    static final int WIDE=236, SHORT=110, LARGE=252, TALL=248;
    static int layout(int w,int h){return w>=LARGE&&h>=TALL?2:w>=WIDE&&h>=SHORT?1:0;}
    final LocalDate today;
    final int offset,days,rows;
    final int[] shades=new int[31],week=new int[7];
    int heard;
    long total,current;
    final String number,unit,summary,key;

    CalendarMonth(LocalDate date,Days source){
        today=date;
        LocalDate first=date.withDayOfMonth(1);
        offset=first.getDayOfWeek().getValue()-1;
        days=date.lengthOfMonth();rows=(offset+days+6)/7;
        long[] trend=new long[7];
        long peak=1;
        for(LocalDate d=first.isBefore(date.minusDays(6))?first:date.minusDays(6);
            !d.isAfter(date);d=d.plusDays(1)){
            long ms=Math.max(0,source.read(d.toEpochDay()));
            if(!d.isBefore(first)){
                shades[d.getDayOfMonth()-1]=Listening.shade(ms);
                if(ms>0)heard++;
                total+=ms;
            }
            int age=(int)(date.toEpochDay()-d.toEpochDay());
            if(age<7){trend[6-age]=ms;peak=Math.max(peak,ms);}
            if(age==0)current=ms;
        }
        for(int i=0;i<7;i++)week[i]=trend[i]==0?0:Math.max(6,(int)Math.round(100.0*trend[i]/peak));
        number=value(total);unit=unit(total);
        summary="已听 "+heard+" 天";
        key=date+"|"+number+unit+summary+value(current)+unit(current)+Arrays.toString(shades)+Arrays.toString(week);
    }
    static String value(long ms){
        if(ms<=0)return "0";
        if(ms<60000)return "<1";
        if(ms<3600000)return Long.toString(ms/60000);
        long tenth=ms/360000;
        return tenth/10+"."+tenth%10;
    }
    static String unit(long ms){return ms>=3600000?"小时":"分钟";}
}
