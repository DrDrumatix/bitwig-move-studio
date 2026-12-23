package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Arrays;

/** Native transport commands and LEDs. No local toggles of the displayed state. */
final class TransportControls {
    static final int PLAY=85, RECORD=86, LOOP=58, UNDO=56;
    private static final int[] BUTTONS={PLAY,RECORD,LOOP,UNDO};
    private final int[] last={-1,-1,-1,-1};
    private final boolean[] down=new boolean[4];
    private final Transport transport;
    private final Jog jog;
    private long noticeUntil;
    private String feedback;
    java.util.function.BooleanSupplier relaunch=()->false;
    java.util.function.BooleanSupplier clipRecording=()->false;
    java.util.function.LongConsumer beforeRestart=_ -> {};
    private final Application app;
    private final MidiOut port;
    private final LivePort live;
    private long undoBlink;
    private boolean undoHeld,redo;
    java.util.function.Supplier<String> coverageIssue=()->null;
    String blockedReason(String fallback){
        String reason=coverageIssue.get();
        return reason==null?fallback:reason;
    }
    boolean recordingForEdit(){return transport.isArrangerRecordEnabled().get() || clipRecording.getAsBoolean();}
    boolean clipButton,loopEditor;
    TransportControls(Transport transport,Application app,MidiOut port,LivePort live){
        this.transport=transport;this.app=app;this.port=port;this.live=live;
        jog=new Jog(transport);
        transport.isPlaying().markInterested();
        transport.isArrangerRecordEnabled().markInterested();
        transport.isArrangerLoopEnabled().markInterested();
        app.canUndo().markInterested();app.canRedo().markInterested();
    }
    static int button(int cc){
        for(int i=0;i<BUTTONS.length;i++)if(BUTTONS[i]==cc)return i;
        return -1;
    }
    static int beats(int v){return v==64?0:VolumeFollow.delta(v);}
    static int lamp(int cc,boolean on){
        return !on?0:switch(cc){case PLAY->126;case RECORD->127;case LOOP,UNDO->120;default->0;};
    }
    boolean handle(int cc,int value,boolean shift,long now){
        if(cc==Mapping.WHEEL && shift){
            int movement=beats(value);
            jog.turn(movement);
            return true;
        }
        int i=button(cc);
        if(i<0)return false;
        boolean press=value>0;
        if(down[i]==press)return true;
        down[i]=press;
        if(cc==UNDO && !press && undoHeld){undoHeld=false;undoBlink=now+350;}
        if(press)switch(cc){
            case PLAY -> {
                if(!shift)transport.togglePlay();
                else {
                    if(transport.isArrangerRecordEnabled().get() || clipRecording.getAsBoolean()){
                        feedback=blockedReason("REC ON");
                    }else{
                        beforeRestart.accept(now);
                        jog.reset();
                        if(!transport.isPlaying().get()){
                            transport.play();
                            feedback="PLAY";
                        }else if(relaunch.getAsBoolean()){
                            feedback="RESTART";
                        }else{
                            transport.jumpToPlayStartPosition();
                            feedback="RESTART";
                        }
                    }
                    noticeUntil=OledNotice.expires(now);
                }
            }
            case RECORD -> transport.isArrangerRecordEnabled().toggle();
            case LOOP -> transport.isArrangerLoopEnabled().toggle();
            case UNDO -> {if(shift?app.canRedo().get():app.canUndo().get()){redo=shift;feedback=redo?"REDO":"UNDO";if(redo)app.redo();else app.undo();undoHeld=true;noticeUntil=OledNotice.expires(now);}}
        }
        return true;
    }
    private void set(int index,boolean on){
        int cc=BUTTONS[index],v=lamp(cc,on);
        if(last[index]==v)return;
        if(cc==PLAY)live.playLight(v);
        else port.sendMidi(0xb0,cc,v);
        last[index]=v;
    }
    String notice(long now){return now<noticeUntil?feedback:null;}
    boolean showUndo(long now){return now<noticeUntil && ("UNDO".equals(feedback) || "REDO".equals(feedback));}
    boolean undoLit(long now){return app.canUndo().get() && !undoHeld && now>=undoBlink;}
    void update(long now,boolean clipReady,boolean shift){
        jog.refresh();
        if(!live.ready()){
            Arrays.fill(last,-1);Arrays.fill(down,false);undoBlink=0;undoHeld=false;
            return;
        }
        set(0,transport.isPlaying().get());
        set(1,clipReady || transport.isArrangerRecordEnabled().get());
        set(2,clipButton && !shift?loopEditor:transport.isArrangerLoopEnabled().get());
        set(3,shift?app.canRedo().get() && !undoHeld && now>=undoBlink:undoLit(now));
    }
    void clear(){
        if(live.ready())for(int i=0;i<BUTTONS.length;i++)set(i,false);
    }
    void dismissNotice(){noticeUntil=0;}
}
