package movestudio;
import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
final class CheckLoop implements ClipLoop.Binding {
    private double start,len=8,play,chosen;
    private boolean on=true;
    private int scene;
    private double meter=4;
    private double beat=-1;
    public double playingBeat(){return beat;}
    public double barSize(){return meter;}
    public int tint(){return 3;}
    public void selectBar(double beat){chosen=beat;}
    public ClipLoop.Target target(){return scene<0?null:new ClipLoop.Target("kit",scene);}
    public Clip clip(){return proxy(Clip.class,"");}
    private <T>T proxy(Class<T> type,String key){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(_,m,a)->{
            String name=m.getName();
            if(name.equals("get"))return switch(key){
                case "isLoopEnabled"->on;
                case "getPlayStart"->play;
                case "getPlayStop"->play+len;
                case "getLoopLength"->len;
                case "getLoopStart"->start;
                default->throw new AssertionError(key);
            };
            if(name.equals("set")){
                switch(key){
                    case "isLoopEnabled"->on=(boolean)a[0];
                    case "getPlayStart"->play=(double)a[0];
                    case "getLoopLength"->len=(double)a[0];
                    case "getLoopStart"->start=(double)a[0];
                    default->throw new AssertionError(key);
                }
                return null;
            }
            if(!m.getReturnType().isInterface())throw new AssertionError(name);
            return proxy(m.getReturnType(),name);
        }));
    }
    static void run(){
        var t=new CheckLoop();t.start=48;t.meter=3;t.len=4.5;
        var loop=new ClipLoop(t);
        for(int i=0;i<100;i++){
            t.beat=51;assert loop.open(i*10);
            assert loop.lamp(0)==120 && loop.lamp(1)==MixSteps.LOOP_HEAD && loop.face().head()==1;
            t.beat=52.5;loop.sync(i*10+1);assert loop.lamp(1)==3;
            t.scene++;assert !loop.sync(i*10+2) && !loop.active();
            t.beat=-1;assert loop.open(i*10+3) && loop.lamp(0)==120 && loop.lamp(1)==3;
            loop.close();
        }
        System.out.println("PASS: Loop page two, partial end in 3/4, 100 target changes and stopped reopens");
        var b=new CheckLoop();ClipLoop l=new ClipLoop(b);
        assert l.open(0) && l.lamp(0)==120 && l.lamp(1)==3 && l.lamp(2)==PadGrid.DIM;
        b.beat=0;l.sync(1);assert l.lamp(0)==MixSteps.LOOP_HEAD && l.face().head()==0;
        b.beat=4;l.sync(2);assert l.lamp(1)==MixSteps.LOOP_HEAD && l.lamp(0)==120 && l.face().info().endsWith("PLAY 2");
        b.beat=8;l.sync(3);assert l.lamp(2)==PadGrid.DIM && l.lamp(1)==3;
        b.beat=-1;l.sync(4);assert l.face().head()==0 && l.lamp(0)==120 && l.lamp(1)==3;
        System.out.println("PASS: Loop playhead follows bar boundaries and restores selection on Stop");
        l.turn(1,false,100);l.turn(-1,true,110);assert b.len==11.75;
        l.turn(1,true,120);assert b.len==12;
        assert l.canArrow(1,false) && !l.canArrow(-1,false) && !l.canArrow(-1,true);
        l.press(1,200);l.release(1,210);assert b.chosen==4 && b.len==12;
        l.press(1,300);l.release(1,320);assert b.play==4 && b.start==4 && b.len==4;
        assert !l.canArrow(1,false) && !l.canArrow(-1,false) && l.canArrow(1,true);
        System.out.println("PASS: Loop arrows reflect range and unused pages");
        l.press(0,800);l.press(1,850);l.release(0,870);l.release(1,890);
        assert b.start==0 && b.play==0 && b.len==8;
        l.arrow(1,true,900);l.press(0,910);l.press(2,950);assert b.start==64 && b.len==12;
        b.scene++;l.turn(1,false,1000);assert !l.active() && b.len==12;
        b.scene=-1;assert !l.open(1100) && l.notice(1101)!=null;
        b.scene=0;b.on=false;b.meter=3;assert l.open(1200) && !b.on;
        l.turn(-1,false,1210);assert b.on && b.len==9;
        l.turn(-99,true,1220);assert b.len==0.25;
        b.len=6;l.sync(1500);assert l.face().drum().equals("2 BARS");
        System.out.println("PASS: loop range, double tap, fine length, bank, meter, host readback and target change");
    }
}
