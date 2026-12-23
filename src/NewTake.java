package movestudio;
import com.bitwig.extension.controller.api.*;
import java.util.function.BooleanSupplier;

/** One-shot Note Record routing bound to a confirmed Launcher selection. */
final class NewTake {
    private enum State { IDLE, SEARCH, SELECT, READY, STARTING, RECORDING, FINISHING }
    private State state=State.IDLE;
    private final CursorTrack track;
    private final LauncherCursorSlot slot;
    private final EmptySlotCopy search;
    private final Transport transport;
    private final BooleanSupplier blocked;
    private String id;
    private int scene;
    private long deadline,until;
    private boolean held;
    private SlotSelection.Face message;

    NewTake(CursorTrack track,LauncherCursorSlot slot,Project project,Transport transport,BooleanSupplier blocked){
        this.track=track;track.trackType().markInterested();this.slot=slot;this.transport=transport;this.blocked=blocked;
        search=new EmptySlotCopy(track,project,slot);search.prepareOnly=true;
        track.position().markInterested();track.arm().markInterested();
        track.isLauncherActive().markInterested();track.isStopped().markInterested();
        transport.isArrangerRecordEnabled().markInterested();transport.isPlaying().markInterested();
    }
    private boolean selected(){
        return !ClipWindow.mixerOnly(track) && slot.exists().get() && slot.isSelected().get() && slot.sceneIndex().get()>=0
            && !track.channelId().get().isBlank() && track.channelId().get().equals(slot.track().channelId().get());
    }
    boolean available(){
        return state==State.IDLE && !blocked.getAsBoolean() && selected() && slot.hasContent().get()
            && !SessionEdits.busy(slot) && !transport.isArrangerRecordEnabled().get();
    }
    private boolean same(){
        return selected() && id.equals(track.channelId().get()) && scene==slot.sceneIndex().get();
    }
    private void show(String text,String hint,long now){
        message=new SlotSelection.Face("T"+(track.position().get()+1)+" S"+(scene+1),text,
            Readout.clean(track.name().get()),hint);
        until=OledNotice.expires(now);
    }
    SlotSelection.Face face(long now){return now<until?message:null;}
    void reset(){state=State.IDLE;search.cancel();message=null;held=false;}
    boolean canBack(){return state==State.SEARCH || state==State.SELECT || state==State.READY;}
    void back(){
        if(canBack())reset();
        message=null;
    }
    void prepare(long now){
        if(!available())return;
        scene=slot.sceneIndex().get();id=track.channelId().get();
        search.start(scene,Readout.clean(slot.name().get()),now);
        state=State.SEARCH;message=null;
    }
    boolean recording(){return state==State.STARTING || state==State.RECORDING || state==State.FINISHING;}
    void update(long now){
        if(state==State.IDLE)return;
        if(!id.equals(track.channelId().get()) || transport.isArrangerRecordEnabled().get()){reset();return;}
        if(state==State.SEARCH){
            var result=search.advance(same() && slot.hasContent().get() && !SessionEdits.busy(slot),now);
            if(result==null)return;
            if(search.destination<0){reset();show("CANCELLED","CHECK SELECTION",now);return;}
            scene=search.destination;state=State.SELECT;deadline=now+1500;return;
        }
        if(state==State.SELECT){
            if(now>deadline){reset();show("NO SLOT","CHECK LAUNCHER",now);return;}
            if(!same())return;
            if(slot.hasContent().get() || SessionEdits.busy(slot)){reset();return;}
            if(transport.isPlaying().get() && track.isLauncherActive().get() && !track.isStopped().get())track.stop();
            state=State.READY;show("NEW CLIP",track.arm().get()?"NOTE MODE + RECORD":"ARM TRACK FIRST",now);return;
        }
        if(!same()){reset();return;}
        switch(state){
            case READY -> {if(slot.hasContent().get() || SessionEdits.busy(slot))reset();}
            case STARTING -> {
                if(slot.isRecording().get()){state=State.RECORDING;show("RECORDING","RECORD TO FINISH",now);}
                else if(!slot.isRecordingQueued().get() && now>deadline){reset();show("CHECK CLIP","NO RECORDING",now);}
            }
            case RECORDING,FINISHING -> {
                if(!SessionEdits.busy(slot)){reset();show("TAKE ENDED","CHECK LAUNCHER",now);}
                else if(state==State.FINISHING && now>deadline)state=State.RECORDING;
            }
            default -> {}
        }
    }
    boolean routed(){return state!=State.IDLE;}
    boolean record(int value,long now){
        if(value==0){held=false;return false;}
        if(held)return true;
        if(state==State.IDLE)return false;
        held=true;
        if(state==State.SEARCH || state==State.SELECT)return true;
        if(!same() || blocked.getAsBoolean() || transport.isArrangerRecordEnabled().get())return true;
        if(state==State.READY){
            if(slot.hasContent().get() || SessionEdits.busy(slot))return true;
            if(!track.arm().get()){show("ARM TRACK FIRST","THEN PRESS RECORD",now);return true;}
            slot.record();state=State.STARTING;deadline=now+2000;show("RECORD REQUEST","LAUNCHER",now);
        }else if(state==State.RECORDING && slot.isRecording().get()){
            slot.launch();slot.launchRelease();state=State.FINISHING;deadline=now+4000;
            show("END TAKE","PLAY CLIP",now);
        }
        return true;
    }
    void dismissNotice(){until=0;}
}
