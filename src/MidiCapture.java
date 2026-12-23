package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.function.BooleanSupplier;

/** Record mapped Move events in RAM. Only Capture initiates a Launcher edit. */
final class MidiCapture {
    static final int CC=52;
    private enum Stage {IDLE,SEARCH,SELECT,CREATE,VERIFY}
    private Stage stage=Stage.IDLE;
    private final CursorTrack track;
    private final LauncherCursorSlot slot;
    private final Transport transport;
    private final Clip writer;
    private final EmptySlotCopy search;
    private final BooleanSupplier blocked;
    java.util.function.Supplier<String> coverageIssue=()->null;
    private CaptureHistory history=new CaptureHistory(),following;
    private CaptureHistory.Phrase phrase;
    private String owner,targetName;
    private int targetTrack;
    private boolean awaitingSelection;
    private int scene;
    private boolean down;
    private long deadline,after,until;
    private SlotSelection.Face message;
    MidiCapture(ControllerHost host,CursorTrack track,LauncherCursorSlot slot,Transport transport,BooleanSupplier blocked){
        this.track=track;track.trackType().markInterested();this.slot=slot;this.transport=transport;this.blocked=blocked;
        search=new EmptySlotCopy(track,host.getProject(),slot);search.prepareOnly=true;
        writer=host.createLauncherCursorClip(CaptureHistory.CELLS+1,128);
        writer.getTrack().channelId().markInterested();
        writer.clipLauncherSlot().sceneIndex().markInterested();
        writer.exists().markInterested();writer.getLoopLength().markInterested();
        writer.scrollToKey(0);writer.scrollToStep(0);
        writer.addNoteStepObserver(_->{});
        track.isMonitoring().markInterested();track.arm().markInterested();track.canHoldNoteData().markInterested();
        transport.playPosition().markInterested();transport.tempo().value().markInterested();
    }
    private boolean listening(){
        return track.exists().get() && !ClipWindow.mixerOnly(track) && !track.channelId().get().isBlank() && track.canHoldNoteData().get()
            && (track.arm().get() || track.isMonitoring().get());
    }
    private void clock(long now){
        var m=transport.timeSignature();
        double bar=StepGrid.bar(m.numerator().get(),m.denominator().get());
        double bpm=transport.tempo().value().getRaw();
        history.time(track.channelId().get(),now,bpm,bar);
        if(following!=null)following.time(track.channelId().get(),now,bpm,bar);
    }
    void midi(int status,int pitch,int velocity,long now){
        if(status!=144 && status!=128)return;
        clock(now);
        if(!listening() || transport.isArrangerRecordEnabled().get() || SessionEdits.busy(slot))return;
        boolean playing=transport.isPlaying().get();
        double pos=transport.playPosition().get();
        history.midi(status,pitch,velocity,playing,pos);
        if(following!=null)following.midi(status,pitch,velocity,playing,pos);
    }
    private boolean selected(){
        return slot.exists().get() && slot.isSelected().get() && slot.sceneIndex().get()>=0
            && track.channelId().get().equals(slot.track().channelId().get());
    }
    private boolean same(){return selected() && slot.sceneIndex().get()==scene;}
    private boolean aligned(){
        return writer.exists().get() && owner.equals(writer.getTrack().channelId().get())
            && writer.clipLauncherSlot().sceneIndex().get()==scene;
    }
    private void show(String text,String detail,long now){
        message=new SlotSelection.Face("T"+targetTrack+" S"+(scene+1),text,detail,targetName);
        until=OledNotice.expires(now);
    }
    // Never delete or automatically retry an uncertain destination.
    private void abort(long now){
        switch(stage){
            case VERIFY -> end("CHECK NOTES","WRITE UNCONFIRMED",now);
            case CREATE -> end("CHECK SLOT","NO NOTES WRITTEN",now);
            default -> end("CANCELLED","NO NOTES WRITTEN",now);
        }
    }
    private void end(String text,String detail,long now){
        search.cancel();stage=Stage.IDLE;following=null;phrase=null;show(text,detail,now);
    }
    void reset(){stage=Stage.IDLE;following=null;phrase=null;down=false;search.cancel();history.clear();message=null;}
    boolean busy(){return stage!=Stage.IDLE;}
    int light(){return busy()?126:history.any()?120:0;}
    SlotSelection.Face face(long now){return now<until?message:null;}
    void button(boolean pressed,long now){
        if(pressed==down)return;
        down=pressed;
        if(!down || busy())return;
        clock(now);
        scene=Math.max(0,slot.sceneIndex().get());
        targetTrack=track.position().get()+1;targetName=Readout.clean(track.name().get());
        awaitingSelection=false;
        String limit=coverageIssue.get();
        if(limit!=null){show(limit,"CHECK PROJECT SIZE",now);return;}
        if(!listening()){show("ARM MIDI TRACK","PLAY MOVE PADS",now);return;}
        if(blocked.getAsBoolean() || transport.isArrangerRecordEnabled().get() || SessionEdits.busy(slot)){
            show("CAPTURE BUSY","FINISH RECORDING",now);return;
        }
        if(!history.any()){show("NO NOTES","PLAY MOVE PADS",now);return;}
        if(!selected()){show("SELECT SLOT","ON THIS TRACK",now);return;}
        try{phrase=history.snapshot();}catch(IllegalStateException e){show("DENSE NOTES","TRY SHORTER PHRASE",now);return;}
        if(phrase==null){show("NO NOTES","PLAY MOVE PADS",now);return;}
        following=new CaptureHistory();
        owner=track.channelId().get();
        writer.setStepSize(phrase.beats()/CaptureHistory.CELLS);writer.scrollToStep(0);
        if(slot.hasContent().get()){
            search.start(scene,Readout.clean(slot.name().get()),now);stage=Stage.SEARCH;
        }else stage=Stage.SELECT;
        deadline=now+4000;after=now+70;
        show("CAPTURING",phrase.notes().size()+" NOTES",now);
    }
    void update(long now){
        clock(now);
        if(!listening() || transport.isArrangerRecordEnabled().get() || SessionEdits.busy(slot))history.clear();
        if(!busy())return;
        if(!owner.equals(track.channelId().get()) || !listening() || blocked.getAsBoolean() ||
           transport.isArrangerRecordEnabled().get() || SessionEdits.busy(slot) || now>deadline){
            abort(now);return;
        }
        if(stage!=Stage.SEARCH && !awaitingSelection && !same()){abort(now);return;}
        if(now<after)return;
        if(stage==Stage.SEARCH){
            var result=search.advance(same() && slot.hasContent().get(),now);
            if(result==null)return;
            if(search.destination<0){end("NO SLOT","CAPTURE CANCELLED",now);return;}
            scene=search.destination;awaitingSelection=true;stage=Stage.SELECT;after=now+100;return;
        }
        if(stage==Stage.SELECT){
            if(!same())return;
            if(slot.hasContent().get()){end("OCCUPIED","NO EDIT",now);return;}
            awaitingSelection=false;
            slot.createEmptyClip((int)Math.ceil(phrase.beats()));
            stage=Stage.CREATE;after=now+120;deadline=now+2000;return;
        }
        if(!slot.hasContent().get() || !aligned())return;
        if(stage==Stage.CREATE){
            for(var n:phrase.notes()){
                var s=writer.getStep(0,n.x(),n.key());
                if(s!=null && s.state()!=NoteStep$State.Empty){end("OCCUPIED","NO NOTES WRITTEN",now);return;}
            }
            if(phrase.beats()!=Math.ceil(phrase.beats())){
                writer.getLoopLength().set(phrase.beats());writer.getPlayStop().set(phrase.beats());
            }
            stage=Stage.VERIFY;after=now+120;deadline=now+2000;
            for(var n:phrase.notes())writer.setStep(0,n.x(),n.key(),n.velocity(),n.duration(),n.offset());
            return;
        }
        for(var n:phrase.notes()){
            var s=writer.getStep(0,n.x(),n.key());
            if(s==null || s.state()!=NoteStep$State.NoteOn)return;
        }
        int bars=phrase.bars(),count=phrase.notes().size();
        history=following;
        end("CAPTURED",bars+(bars==1?" BAR  ":" BARS  ")+count+(count==1?" NOTE":" NOTES"),now);
    }
    void dismissNotice(){until=0;}
}
