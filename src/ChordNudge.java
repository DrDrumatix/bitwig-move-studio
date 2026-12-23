package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.*;

/** One displacement for all onsets in a held step. Only scalar values survive a callback. */
final class ChordNudge {
    record Move(int pitch,int columns,double offset){}
    final List<Move> moves=new ArrayList<>();
    int direction,hundredths;
    long down;
    boolean fine;
    String text;
    void reset(){direction=hundredths=0;text=null;moves.clear();}
    void press(int sign,boolean shifted,long now){
        if(direction!=0)return;
        direction=sign;fine=shifted;down=now;
    }
    int proposed(long now){
        int delta=direction*(now-down>=DrumSteps.LONG_ARROW?100:fine?1:10);
        direction=0;
        return hundredths+delta;
    }
    static double clean(double v){
        double rounded=Math.rint(v*100)/100;
        return Math.abs(v-rounded)<0.00001?rounded:v;
    }
    double first(ChordEdit edit){
        return edit.timing.values().stream().mapToDouble(t->clean(t.offset())).min().orElse(0)+hundredths/100.0;
    }
    // Rebuild the complete plan on release before the first write, even if the preview passed.
    String plan(Clip clip,ChordEdit edit,int amount,int pos,int window,int width,double unit,double left,double right){
        moves.clear();
        if(amount==0)return null;
        int x=pos-window;
        for(var entry:edit.timing.entrySet()){
            int pitch=entry.getKey();
            double relative=clean(entry.getValue().offset())+amount/100.0;
            int shift=(int)Math.floor(relative+0.5+1e-9);
            double offset=DrumSteps.tickSafe(Math.max(-0.5,relative-shift));
            double start=pos+relative,end=start+edit.length(pitch,unit);
            if(start<left-0.00001 || end>right+0.00001 ||
                pos+shift<Math.ceil(left-1e-6) || pos+shift>=Math.ceil(right-1e-6))return "LOOP EDGE";
            if(x+shift<0 || x+shift>=width)return "WINDOW EDGE";
            int sign=Integer.signum(amount);
            for(int j=x+sign;j>=0 && j<width;j+=sign){
                var other=clip.getStep(0,j,pitch);
                if(other==null || other.state()!=NoteStep$State.NoteOn)continue;
                double at=window+j+other.offset();
                if(sign*(j-x)<=sign*shift ||
                   (sign>0?end>at+0.00001:start<at+other.duration()/unit-0.00001))return "OCCUPIED";
                break;
            }
            moves.add(new Move(pitch,shift,offset));
        }
        return null;
    }
    void apply(Clip clip,int x,ChordEdit edit){
        for(var move:moves){
            if(Math.abs(move.offset-edit.timing.get(move.pitch).offset())>1e-8)
                clip.getStep(0,x,move.pitch).setOffset(move.offset);
            if(move.columns!=0)clip.moveStep(0,x,move.pitch,move.columns,0);
        }
    }
}
