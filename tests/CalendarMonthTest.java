package studio.flow;
import java.time.*;
public final class CalendarMonthTest {
    public static void main(String[] args){
        Listening data=new Listening();
        ZoneId zone=ZoneId.of("Asia/Shanghai");
        LocalDate march=LocalDate.of(2024,3,1);
        CalendarMonth blank=new CalendarMonth(march,d->0);
        assert blank.total==0&&blank.heard==0&&blank.number.equals("0");
        long end=march.atStartOfDay(zone).toInstant().toEpochMilli()+60000;
        data.add(end,90000,zone);
        CalendarMonth before=new CalendarMonth(march.minusDays(1),d->data.days.getOrDefault(d,0L));
        CalendarMonth after=new CalendarMonth(march,d->data.days.getOrDefault(d,0L));
        assert before.days==29&&before.heard==1&&before.total==30000&&before.number.equals("<1");
        assert after.heard==1&&after.total==60000&&after.week[5]==50&&after.week[6]==100;
        assert CalendarMonth.value(3600000).equals("1.0")&&CalendarMonth.value(43560000).equals("12.1");
        assert CalendarMonth.layout(120,110)==0&&CalendarMonth.layout(285,135)==1&&CalendarMonth.layout(285,285)==2;
        assert CalendarMonth.layout(320,96)==0&&CalendarMonth.layout(252,247)==1;
        for(int i=0;i<480;i++){
            LocalDate first=march.plusMonths(i);
            CalendarMonth m=new CalendarMonth(first.withDayOfMonth(first.lengthOfMonth()),d->60000);
            assert m.heard==m.days&&m.rows>=4&&m.rows<=6&&m.offset+m.days<=m.rows*7;
        }
        System.out.println("PASS calendar: empty, 480 months, leap midnight, weekly carry and three sizes");
    }
}
