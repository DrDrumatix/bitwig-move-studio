package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.*;

/** Staged, chromatic movement of one existing chord. All destinations must be clear. */
final class ChordTranspose {
    int amount,direction;
    long pressed;
    String text;
    void reset(){amount=direction=0;text=null;}
    boolean active(){return direction!=0 || amount!=0;}
    void show(){text=(amount>0?"+":"")+amount+" ST";}
    void press(int sign,long now){
        if(direction!=0)return;
        direction=sign;pressed=now;show();
    }
    int proposed(long now){
        int next=amount+direction*(now-pressed>=DrumSteps.LONG_ARROW?12:1);
        direction=0;
        return next;
    }
    static String check(Clip clip,int x,int width,double unit,ChordEdit edit,int delta){
        if(delta==0)return null;
        for(var entry:edit.timing.entrySet()){
            int from=entry.getKey(),to=from+delta;
            if(to<0 || to>127)return "PITCH LIMIT";
            var target=clip.getStep(0,x,to);
            if(target!=null && target.state()!=NoteStep$State.Empty &&
                    !(target.state()==NoteStep$State.NoteOn && edit.timing.containsKey(to)))return "OCCUPIED";
            double start=x+entry.getValue().offset();
            double end=start+edit.length(from,unit);
            if(end>width-0.5+1e-6)return "WINDOW EDGE";
            for(int j=x-1;j>=0;j--){
                var n=clip.getStep(0,j,to);
                if(n==null || n.state()!=NoteStep$State.NoteOn)continue;
                if(j+n.offset()+n.duration()/unit>start+1e-5)return "OCCUPIED";
                break;
            }
            for(int j=x+1;j<width && j-0.5<end;j++){
                var n=clip.getStep(0,j,to);
                if(n!=null && n.state()==NoteStep$State.NoteOn && j+n.offset()<end-1e-5)return "OCCUPIED";
            }
        }
        return null;
    }
    void apply(Clip clip,int x,Set<Integer> pitches){
        // Vacate shared pitches first, e.g. C E G -> E G# B.
        var order=new TreeSet<>(pitches);
        for(int p:amount>0?order.descendingSet():order)clip.moveStep(0,x,p,0,amount);
    }
}
