package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.*;

/** Snapshot values only. Bitwig reuses NoteStep objects as the clip window scrolls. */
record ChordCopy(int absolute,long started,List<Voice> voices) {
    record Voice(int pitch,int velocity,double length,double offset){}
    ChordCopy { voices=List.copyOf(voices); }

    static ChordCopy read(Clip clip,int x,int absolute,long now){
        var notes=new ArrayList<Voice>();
        for(int p=0;p<128;p++){
            var n=clip.getStep(0,x,p);
            if(n!=null && n.state()==NoteStep$State.NoteOn)
                notes.add(new Voice(p,StepVelocity.midi(n.velocity()),n.duration(),n.offset()));
        }
        return notes.isEmpty()?null:new ChordCopy(absolute,now,notes);
    }
    String label(){
        StringJoiner text=new StringJoiner(" ");
        for(var v:voices)text.add(PadGrid.note(v.pitch));
        return text.toString();
    }
    String count(){return voices.size()+(voices.size()==1?" NOTE":" NOTES");}
    int flash(long now){return ((now-started)/250)%2==0?120:0;}

    // Preflight all voices before using setStep, which can replace existing notes.
    String paste(Clip clip,int x,int window,int width,double unit,double left,double right){
        if(window+x==absolute)return "OCCUPIED - RETRY";
        for(int p=0;p<128;p++){
            var cell=clip.getStep(0,x,p);
            if(cell!=null && cell.state()==NoteStep$State.NoteOn)return "OCCUPIED - RETRY";
        }
        for(var v:voices){
            String reason=conflict(clip,x,window,width,unit,left,right,v);
            if(reason!=null)return reason;
        }
        for(var v:voices)clip.setStep(0,x,v.pitch,v.velocity,v.length,v.offset);
        return null;
    }

    // A drum paste checks just its own lane. Chords also require an empty destination column.
    static String conflict(Clip clip,int x,int window,int width,double unit,double left,double right,Voice v){
        double at=x+v.offset,end=at+v.length/unit;
        if(window+at<left/unit-1e-6 || window+end>right/unit+1e-6)return "LOOP EDGE - RETRY";
        if((at<0 && window>0) || (end>width-0.5 && window+width<right/unit))return "WINDOW EDGE - RETRY";
        var cell=clip.getStep(0,x,v.pitch);
        if(cell!=null && cell.state()!=NoteStep$State.Empty)return "HELD NOTE - RETRY";
        for(int j=x-1;j>=0;j--){
            var prev=clip.getStep(0,j,v.pitch);
            if(prev==null || prev.state()!=NoteStep$State.NoteOn)continue;
            if(j+prev.offset()+prev.duration()/unit>at+1e-6)return "OCCUPIED - RETRY";
            break;
        }
        for(int j=x+1;j<width && j-0.5<end;j++){
            var next=clip.getStep(0,j,v.pitch);
            if(next!=null && next.state()==NoteStep$State.NoteOn && j+next.offset()<end-1e-6)
                return "OCCUPIED - RETRY";
        }
        return null;
    }
}
