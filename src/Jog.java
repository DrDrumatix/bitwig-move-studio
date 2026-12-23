package movestudio;
import com.bitwig.extension.controller.api.Transport;

/** Use project timing without changing either quantization or the blue marker. */
final class Jog {
    private final Transport t;
    private int pending;
    private double previous,window;
    Jog(Transport t){
        this.t=t;
        t.playPosition().markInterested();
        t.playStartPosition().markInterested();
        t.defaultLaunchQuantization().markInterested();
        t.timeSignature().numerator().markInterested();
        t.timeSignature().denominator().markInterested();
    }
    static double grid(String setting,int top,int bottom){
        double bar=top>0 && bottom>0?4.0*top/bottom:4;
        return switch(setting){
            case "8" -> bar*8;
            case "4" -> bar*4;
            case "2" -> bar*2;
            case "1" -> bar;
            case "1/2" -> 2;
            case "1/4" -> 1;
            case "1/8" -> .5;
            default -> .25;
        };
    }
    void reset(){pending=0;}
    void refresh(){
        if(pending==0)return;
        double pos=t.playPosition().get();
        if(!t.isPlaying().get() || pos<previous || Math.floor(pos/window)!=Math.floor(previous/window))pending=0;
        previous=pos;
    }
    void turn(int delta){
        if(delta==0)return;
        if(!t.isPlaying().get()){pending=0;t.incPosition(delta,false);return;}
        String setting=t.defaultLaunchQuantization().get();
        double step=grid(setting,t.timeSignature().numerator().get(),t.timeSignature().denominator().get());
        refresh();
        if(step!=window || "none".equals(setting))pending=0;
        window=step;
        pending+=delta;
        previous=t.playPosition().get();
        // Bitwig queues the jump on the next grid boundary. Include that
        // interval in the destination, preserving the current grid phase.
        double origin=t.playStartPosition().get();
        double target=previous+step+pending*("none".equals(setting)?1:step);
        try{
            t.playStartPosition().set(Math.max(0,target));
            t.jumpToPlayStartPosition();
        }finally{
            t.playStartPosition().set(origin);
        }
    }
}
