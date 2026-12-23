package movestudio;

import java.util.*;

/** Staged group edits. No Bitwig NoteStep references survive across events. */
final class ChordEdit {
    record Timing(double duration,double offset){}
    final Map<Integer,Timing> timing=new HashMap<>();
    final ChordTranspose transpose=new ChordTranspose();
    final ChordNudge nudge=new ChordNudge();
    private int gain;
    private double extra;
    boolean lengthView,touched;
    void reset(){
        transpose.reset();nudge.reset();gain=0;extra=0;lengthView=touched=false;timing.clear();
    }
    boolean changed(){return gain!=0 || Math.abs(extra)>1e-7;}
    int velocity(int value){return StepVelocity.clamp(value+gain);}
    double length(int pitch,double unit){
        var original=timing.get(pitch);
        double start=original==null?1:original.duration/unit;
        return Math.max(Math.min(start,0.1),start+extra);
    }
    void volume(Collection<Integer> values,int delta){
        touched=true;lengthView=false;
        if(!values.isEmpty()){
            int low=1-Collections.min(values),high=127-Collections.max(values);
            gain=Math.max(low,Math.min(high,gain+delta));
        }
    }
    void wheel(Set<Integer> pitches,int delta,double unit,java.util.function.IntToDoubleFunction limit){
        touched=lengthView=true;
        if(pitches.isEmpty())return;
        double move=delta*0.1;
        for(int pitch:pitches){
            double size=length(pitch,unit);
            move=delta>0?Math.min(move,Math.max(0,limit.applyAsDouble(pitch)-size))
                :Math.max(move,Math.min(0,0.1-size));
        }
        extra+=move;
        if(Math.abs(extra)<1e-7)extra=0;
    }
    Readout display(Map<Integer,Integer> notes,double unit,String label){
        if(notes.isEmpty())return Readout.from("EMPTY STEP","TAP NOTES",0);
        if(transpose.text!=null)return Readout.from(label,transpose.text,0.5+transpose.amount/48.0);
        if(nudge.text!=null)return Readout.from(label,nudge.text,0.5+nudge.first(this));
        var range=new IntSummaryStatistics();
        for(var n:notes.entrySet())range.accept(lengthView?(int)Math.round(100*length(n.getKey(),unit)):velocity(n.getValue()));
        String value=""+range.getMin();
        if(range.getMax()!=range.getMin())value+="-"+range.getMax();
        return Readout.from(label,value+(lengthView?"% STEP":" / 127"),range.getAverage()/(lengthView?400:127));
    }
}
