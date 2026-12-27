package studio.flow;

import java.time.*;
import java.util.*;

final class Listening {
    final Map<Long,Long> days=new HashMap<>();
    long revision;
    long day(LocalDate d){return days.getOrDefault(d.toEpochDay(),0L);}
    long range(LocalDate begin,LocalDate end){
        long total=0;
        for(long i=begin.toEpochDay();i<=end.toEpochDay();i++)total+=days.getOrDefault(i,0L);
        return total;
    }
    void add(long end,long elapsed,ZoneId zone){
        for(long t=end-elapsed;t<end;){
            LocalDate date=Instant.ofEpochMilli(t).atZone(zone).toLocalDate();
            long until=Math.min(end,date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            if(until<=t)break;
            days.merge(date.toEpochDay(),until-t,Long::sum);t=until;revision++;
        }
    }
    static String time(long ms){
        long m=ms/60000;
        return m==0?ms/1000+" 秒":m>=60?m/60+" 时 "+m%60+" 分":m+" 分钟";
    }
    static int shade(long ms){return ms==0?0:ms<900000?1:ms<1800000?2:ms<3600000?3:ms<7200000?4:5;}
}
