package studio.flow;

import java.awt.image.BufferedImage;

final class PlayerReturnTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args){
        for(int hz:new int[]{60,90,120,144}){
            float dt=1f/hz;
            check(Spring.frameSeconds(0,9999999,hz)==dt,"display first frame");
            check(Spring.frameSeconds(10,10,hz)==0,"same frame");
            check(Spring.frameSeconds(10,999999999,hz)==.064f,"bounded recovery");
            Spring clock=Spring.fromResponse(0,.56f,1,.001f);
            clock.settlePlayer(true);
            for(int i=1;i<=7;i++){
                clock.step(Spring.frameSeconds(1+(i-1)*42000000L,1+i*42000000L,hz));
                check(clock.settled()==(i==7),"missed vsync clock");
            }
            Studio u=new Studio(new Library());
            u.tab=Navigation.SHELF;u.navigation.arrive(u);
            check(u.navigation.arrival.value==15,"enter shelf");
            u.navigation.step(u,.055f);
            u.tab=0;u.navigation.arrive(u);
            check(u.navigation.arrival.value<0&&u.navigation.arrival.value>-15,"reverse without stale distance");
            u.sound.reduceMotion=true;
            check(!u.navigation.step(u,dt)&&u.navigation.arrival.value==0,"reduce");

            for(int preset=0;preset<4;preset++){
                MotionStyle style=new MotionStyle();style.preset(preset);
                PlayerScene.Landing landing=new PlayerScene.Landing();
                Spring p=Spring.fromResponse(0,.56f,1,.001f);
                p.settlePlayer(true);
                for(int frame=0;frame<hz;frame++){
                    p.step(dt,style);
                    check(!landing.advance(p.value,true,false,dt,style,false),"opening has no recoil");
                }
                p.settlePlayer(false);
                float low=0,high=0,previous=1;
                int finish=-1,tail=0;
                for(int frame=0;frame<hz;frame++){
                    p.settlePlayer(false);
                    p.step(dt,style);
                    boolean active=landing.advance(p.value,false,false,dt,style,false);
                    check(p.value>=0&&p.value<=previous,"closing progress");
                    previous=p.value;
                    if(p.settled()&&finish<0)finish=frame;
                    if(active){check(finish>=0,"only after closing");tail++;}
                    low=Math.min(low,landing.value);high=Math.max(high,landing.value);
                }
                check(low<-.018f&&low>-.065f&&high>0&&high<.012f,"bounded compression and lift");
                check(tail*dt*style.speed()<=.151f&&landing.value==0,"finite tail");
                landing.advance(1,true,false,dt,style,false);
                check(!landing.advance(0,false,true,dt,style,false),"follow drag to zero");
                check(landing.advance(0,false,false,dt,style,false),"fully dragged release");
                check(!landing.advance(.02f,true,false,dt,style,false)&&landing.value==0,"reopen during recoil");
                landing.advance(1,true,false,dt,style,false);
                check(!landing.advance(0,false,false,dt,style,true)&&landing.value==0,"reduced motion");
                for(int i=1;i<100;i++){
                    p.snap(i*.01f);p.velocity=(i%2==0?4:-4);p.settlePlayer(i%2==0);
                    for(int j=0;j<6;j++){
                        p.step(dt,style);
                        check(p.value>=0&&p.value<=1,"clamped on reversal");
                        float at=p.value;p.settlePlayer(p.target==0);check(at==p.value,"continuous reverse");
                    }
                }
            }
        }
        Preview.covers=new BufferedImage(256,256,1);
        Studio u=new Studio(new Library());
        u.player=true;
        for(float p:new float[]{.12f,.46f,.8f,.93f}){
            u.playerOpen=p;Preview.screen(u,350,650,1);
            check(u.hits.isEmpty(),"in-flight controls cannot toggle playback");
        }
        u.playerOpen=1;Preview.screen(u,350,650,1);
        check(u.hits.stream().anyMatch(t->t.key.equals("toggle")),"settled controls");
        u.player=false;u.playerOpen=0;u.scene.landing.value=-.04f;Preview.screen(u,350,650,1);
        check(u.at(56,u.mini+30).equals("full")&&u.at(u.w-86,u.mini+30).equals("toggle"),"dock targets remain anchored");
        System.out.println("PASS player return, 4 profiles x 4 refresh rates, reversals, drag, touch isolation and reduced motion");
    }
}
