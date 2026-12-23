package movestudio;

import com.bitwig.extension.controller.api.*;

/** Bitwig runs the repeat clock on Move's pad input only. */
final class NoteRepeat {
    static final String[] RATES={"1/4","1/4T","1/8","1/8T","1/16","1/16T","1/32","1/32T","1/64","1/64T"};
    private final Arpeggiator arp;
    private final BooleanValue playing;
    private final PadGrid pads;
    private boolean on,free,full;
    private int index=4;
    private int count,lo=128,hi,peak;
    private final java.util.BitSet previous=new java.util.BitSet(128),current=new java.util.BitSet(128);
    NoteRepeat(NoteInput input,Transport timeline,PadGrid pads){
        this.pads=pads;playing=timeline.isPlaying();playing.markInterested();
        arp=input.arpeggiator();
        arp.isEnabled().set(false);
        arp.octaves().markInterested();
        arp.gateLength().set(0.5);arp.humanize().set(0);
        arp.shuffle().set(false);arp.enableOverlappingNotes().set(false);
        arp.terminateNotesImmediately().set(true);
    }
    static double beats(int i){return (1.0/(1<<(i/2)))*(i%2==0?1:2.0/3);}
    boolean on(){return on;}
    void toggle(){
        if(on){stop();return;}
        pads.silence();count=hi=peak=0;lo=128;previous.clear();
        free=!playing.get();full=pads.fullVelocity();
        arp.mode().set("all");arp.octaves().set(0);arp.rate().set(beats(index));
        arp.isFreeRunning().set(free);arp.usePressureToVelocity().set(!full);
        arp.isEnabled().set(true);on=true;
    }
    void update(){
        if(!on)return;
        if(free==playing.get()){free=!free;arp.isFreeRunning().set(free);}
        if(full!=pads.fullVelocity()){
            full=pads.fullVelocity();arp.usePressureToVelocity().set(!full);
        }
    }
    void turn(int delta){
        if(!on)return;
        index=Math.clamp(index+delta,0,RATES.length-1);
        arp.rate().set(beats(index));
    }
    void stop(){
        if(!on)return;
        on=false;
        try{pads.silence();}
        finally{try{arp.releaseNotes();}finally{arp.isEnabled().set(false);}}
    }
    Readout readout(String bpm){
        return Readout.from(on?"ON  "+bpm+" BPM":"NOTE REPEAT",on?RATES[index]:"OFF",on?index/9.0:0);
    }
    void observe(Object[] notes){
        if(!on)return;
        current.clear();
        for(Object item:notes){PlayingNote n=(PlayingNote)item;
            current.set(n.pitch());
            if(!previous.get(n.pitch())){count++;lo=Math.min(lo,n.velocity());hi=Math.max(hi,n.velocity());}
        }
        peak=Math.max(peak,notes.length);previous.clear();previous.or(current);
    }
    String status(){
        return "O"+arp.octaves().get()+" P"+peak+" V"+(count==0?"-":lo+"-"+hi)+" N"+count+" "+RATES[index]+(free?" F":" S");
    }
}
