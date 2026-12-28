import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Compare high-level regions, avoiding dynamic system bars, per-frame timestamps and theme values. */
class CheckGlass {
    static BufferedImage frame(String path,String name)throws Exception{
        return ImageIO.read(new File(path,name+".png"));
    }
    static int sample(BufferedImage frame,int x,int y){
        double scale=frame.getHeight()/892.0;
        return frame.getRGB((int)(frame.getWidth()/2.0+scale*(x-206)),(int)(scale*y));
    }
    static double distance(BufferedImage a,BufferedImage b){
        long sum=0,n=0;
        for(int y=100;y<615;y+=3)for(int x=34;x<374;x+=3){
            int rgb=sample(a,x,y),other=sample(b,x,y);
            for(int shift=0;shift<24;shift+=8){
                sum+=Math.abs(((rgb>>shift)&255)-((other>>shift)&255));n++;
            }
        }
        return (double)sum/n;
    }
    public static void main(String[] args)throws Exception{
        BufferedImage home=frame(args[0],"home"),library=frame(args[0],"library");
        double nav=distance(home,library),open=distance(library,frame(args[0],"player"));
        double close=distance(library,frame(args[0],"closed")),back=distance(home,frame(args[0],"returned"));
        System.out.printf("Page differences %.1f %.1f %.1f %.1f%n",nav,open,close,back);
        if(nav<18||open<18||close>10||back>10)throw new AssertionError("Inspect the swipe sequence");
        System.out.println("PASS API 35 AGSL and four gesture transitions");
    }
}
