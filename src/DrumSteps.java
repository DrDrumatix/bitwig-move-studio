package movestudio;

import static movestudio.StepGrid.*;

import com.bitwig.extension.controller.api.*;
import java.util.ArrayList;

/** One channel-1 drum lane in the focused Launcher slot. Bitwig owns notes and playback. */
final class DrumSteps implements MixSteps.Lane,ClipLoop.Binding {
    private static final int WIDTH=64;
    final MelodicSteps melody=new MelodicSteps();
    private boolean split,emptyAtPress;
    private String layout="";
    private int rootPad=-1;
    private java.util.Map<Integer,Integer> notes(int i){
        var found=new java.util.TreeMap<Integer,Integer>();
        if(ready)for(int p=0;p<128;p++){
            var n=clip.getStep(0,x(i),p);
            if(n!=null && n.state()==NoteStep$State.NoteOn)found.put(p,StepVelocity.midi(n.velocity()));
        }
        return found;
    }
    private boolean writable(int i){
        return split && enabled && grid.split() && focused() && scene==focus.sceneIndex().get()
            && !busy() && pending==null && i>=0 && i<valid && settings.stepBeats()==stepSize
            && (focus.hasContent().get()?ready && aligned():!ready);
    }
    // Bitwig truncates some decimal durations just below a displayed tick.
    // Re-anchor a near-grid length before biasing it so repeated edits never drift.
    static double chordDuration(double length,double unit,double max){
        double beats=length*unit;
        double tick=Math.rint(beats*400)/400;
        if(Math.abs(beats-tick)<0.000002 && tick>0)
            beats=tick+(tick*16==Math.rint(tick*16)?0:0.0000005);
        return Math.min(beats,max*unit);
    }
    private double chordLimit(int pitch){
        int i=melody.step;
        double start=page+i;
        if(emptyAtPress)return beats()/stepSize-i;
        var timing=melody.edit.timing.get(pitch);
        if(timing!=null)start+=timing.offset();
        double end=clipEnd/stepSize;
        if(end>window+WIDTH)end=window+WIDTH-0.5;
        for(int j=x(i)+1;j<WIDTH && window+j-0.5<end;j++){
            var next=clip.getStep(0,j,pitch);
            if(next!=null && next.state()==NoteStep$State.NoteOn){
                end=Math.min(end,window+j+next.offset());break;
            }
        }
        return end-start;
    }
    private boolean stableChord(){
        for(var e:melody.edit.timing.entrySet()){
            var n=clip.getStep(0,x(melody.step),e.getKey());
            if(n==null || n.state()!=NoteStep$State.NoteOn ||
                !e.getValue().equals(new ChordEdit.Timing(n.duration(),n.offset())))return false;
        }
        return true;
    }
    private String planTranspose(int amount){
        var edit=melody.edit;
        if(edit.timing.isEmpty())return "EMPTY STEP";
        if(!writable(melody.step) || !ready || !stableChord())return "CHECK MIDI SLOT";
        if(!edit.timing.keySet().equals(melody.pitches().keySet()))return "FINISH NOTES FIRST";
        if(edit.nudge.direction!=0 || edit.nudge.hundredths!=0)return "FINISH NUDGE";
        return ChordTranspose.check(clip,x(melody.step),WIDTH,stepSize,edit,amount);
    }
    void transpose(int sign,boolean down,long now){
        if(melody.step<0)return;
        var edit=melody.edit;
        if(down){
            edit.touched=true;edit.lengthView=false;edit.nudge.text=null;
            edit.transpose.press(sign,now);
        }else if(sign==edit.transpose.direction)finishTranspose(now);
    }
    private void finishTranspose(long now){
        var t=melody.edit.transpose;
        if(t.direction==0)return;
        int candidate=t.proposed(now);
        String error=planTranspose(candidate);
        if(error!=null){t.text=error;return;}
        t.amount=candidate;t.show();
    }
    private String planChord(int amount){return planChord(amount,melody.edit.nudge);}
    private String planChord(int amount,ChordNudge planner){
        var edit=melody.edit;
        if(!writable(melody.step) || !ready || !stableChord())return "CHECK MIDI SLOT";
        if(edit.timing.isEmpty())return "EMPTY STEP";
        if(!edit.timing.keySet().equals(melody.pitches().keySet()))return "FINISH NOTES FIRST";
        return planner.plan(clip,edit,amount,page+melody.step,window,WIDTH,stepSize,
            clipStart/stepSize,clipEnd/stepSize);
    }
    private void chordPosition(){
        var edit=melody.edit;
        double rel=edit.nudge.first(edit);
        int column=(int)Math.floor(rel+0.5+1e-9);
        double beat=(page+melody.step+column+tickSafe(rel-column))*stepSize;
        edit.nudge.text=positions.formatBeatTime(Math.max(0,beat),true,meter.numerator().get(),
            meter.denominator().get(),meter.ticks().get());
    }
    void chordArrow(int sign,boolean down,boolean fine,long now){
        if(melody.step<0)return;
        var edit=melody.edit;
        if(edit.transpose.active()){edit.transpose.text="RELEASE STEP";return;}
        edit.transpose.text=null;
        var n=edit.nudge;
        if(down){
            if(n.direction!=0)return;
            edit.touched=true;edit.lengthView=false;
            n.press(sign,fine,now);chordPosition();
        }else if(sign==n.direction && sign!=0)finishChordArrow(now);
    }
    private void finishChordArrow(long now){
        var n=melody.edit.nudge;
        if(n.direction==0)return;
        int proposed=n.proposed(now);
        String error=planChord(proposed);
        if(error!=null){n.text=error;return;}
        n.hundredths=proposed;
        chordPosition();
    }
    void chordControl(boolean wheel,int delta){
        if(!writable(melody.step))return;
        var n=melody.edit.nudge;
        n.text=null;melody.edit.transpose.text=null;
        if(wheel)melody.edit.wheel(melody.pitches().keySet(),delta,stepSize,
            pitch->chordLimit(pitch)-n.hundredths/100.0);
        else melody.edit.volume(melody.pitches().values(),delta);
    }
    Readout chordDisplay(long time){
        return melody.showing(time)?melody.edit.display(melody.pitches(),stepSize,melody.label()):null;
    }
    String chordTitle(){return (melody.edit.transpose.text!=null?"TRANSPOSE   STEP ":melody.edit.nudge.text!=null?"NUDGE       STEP ":melody.edit.lengthView?"LENGTH      STEP ":"VELOCITY    STEP ")+(melody.step+1);}
    void melodicStep(int i,boolean down,long now){
        if(down){
            if(melody.step>=0)return;
            if(!writable(i)){notice("CHECK MIDI SLOT",now);return;}
            emptyAtPress=!focus.hasContent().get();
            melody.begin(i,notes(i),now);noticeUntil=0;
            for(int pitch:melody.pitches().keySet()){
                var n=clip.getStep(0,x(i),pitch);
                melody.edit.timing.put(pitch,new ChordEdit.Timing(n.duration(),n.offset()));
            }
            return;
        }
        if(i!=melody.step)return;
        try{
            if(!writable(i) || emptyAtPress==focus.hasContent().get()){notice("CHECK MIDI SLOT",now);return;}
            var old=notes(i);
            if(!melody.matches(old) || !stableChord()){notice("STEP CHANGED",now);return;}
            finishChordArrow(now);finishTranspose(now);
            var desired=melody.result(now);
            var edit=melody.edit;
            if(edit.transpose.amount!=0){
                String reason=planTranspose(edit.transpose.amount);
                if(reason!=null){notice(reason,now);return;}
            }else if(edit.nudge.hundredths!=0){
                String reason=planChord(edit.nudge.hundredths);
                if(reason!=null){notice(reason,now);return;}
            }else if(desired.equals(old) && !edit.changed())return;
            var lengths=new java.util.HashMap<Integer,Double>();
            if(edit.changed())for(int pitch:desired.keySet()){
                double length=edit.length(pitch,stepSize);
                var original=edit.timing.get(pitch);
                if(original==null || Math.abs(length*stepSize-original.duration())>1e-7){
                    double max=chordLimit(pitch)-edit.nudge.hundredths/100.0;
                    if(max<=0 || original!=null && length>max+1e-6 && length*stepSize>original.duration()){
                        notice("STEP CHANGED",now);return;
                    }
                    lengths.put(pitch,chordDuration(length,stepSize,max));
                }
            }
            var additions=new ArrayList<Hit>();
            for(var entry:desired.entrySet()){
                int pitch=entry.getKey();
                if(old.containsKey(pitch))continue;
                if(ready){
                    var cell=clip.getStep(0,x(i),pitch);
                    if(cell!=null && cell.state()!=NoteStep$State.Empty){notice("HELD NOTE",now);return;}
                }
                additions.add(new Hit(i,pitch,edit.velocity(grid.fullVelocity()?127:entry.getValue())));
            }
            if(emptyAtPress){
                if(additions.isEmpty())return;
                pending=new Pending(track,scene,now,beats(),!record.get());
                pending.hits.addAll(additions);pending.lengths.putAll(lengths);
                focus.createEmptyClip((int)Math.ceil(pending.beats));
            }else{
                for(int p:old.keySet()){
                    if(!desired.containsKey(p)){clip.clearStep(0,x(i),p);continue;}
                    var n=clip.getStep(0,x(i),p);
                    int velocity=edit.velocity(old.get(p));
                    if(velocity!=old.get(p))n.setVelocity(velocity/127.0);
                    if(lengths.containsKey(p))n.setDuration(lengths.get(p));
                }
                if(edit.transpose.amount!=0)edit.transpose.apply(clip,x(i),old.keySet());
                if(edit.nudge.hundredths!=0)edit.nudge.apply(clip,x(i),edit);
                for(var h:additions)clip.setStep(0,x(i),h.pitch,h.velocity,lengths.getOrDefault(h.pitch,Math.min(stepSize,clipEnd-(page+i)*stepSize)));
            }
            dirty=true;
        }finally{melody.cancel();}
    }
    int melodicLamp(int pad,int colour){
        if(pad<16){
            int normal=grid.lamp(pad,colour);
            if(!melody.highlighting())return normal;
            if(melody.selected(grid.pitch(pad)))return grid.isRoot(pad)?colour:PadGrid.HELD;
            return normal==PadGrid.OFF?PadGrid.OFF:PadGrid.MEDIUM;
        }
        int i=MelodicSteps.index(pad);
        if(!split || !enabled || i>=valid)return 0;
        if(chordCopy!=null && page+i==chordCopy.absolute() && i!=head)return chordCopy.flash(frameTime);
        if(melody.step>=0 && melody.edit.nudge.hundredths!=0){
            int target=melody.step+(int)Math.floor(melody.edit.nudge.first(melody.edit)+0.5+1e-9);
            if(i==target)return 120;
            if(i==melody.step)return PadGrid.DIM;
        }else if(melody.step==i)return 120;
        if(melody.step>=0 && melody.edit.lengthView && i>melody.step && head!=i && (mask&(1<<i))==0)
            for(int p:melody.pitches().keySet())if(i-melody.step<melody.edit.length(p,stepSize)-1e-6)return PadGrid.BRIGHT;
        return head==i?126:(mask&(1<<i))!=0?colour:PadGrid.DIM;
    }
    private final Quantisation settings;
    private double stepSize,clipEnd,clipStart;
    private int previous=-1,following=-1;
    private long settleUntil;
    private final PadGrid grid;
    private final DrumKit kit;
    private final LauncherCursorSlot focus;
    private final Clip clip;
    private final ClipLauncherSlot source;
    private final StringValue selectedId,focusedId,clipId;
    private final BooleanValue midi,playing,record;
    private final ColorValue colour;
    private final TimeSignatureValue meter;
    private final BeatTimeFormatter positions;
    private final SettableStringValue summary,pattern;
    private String track="",prior="",priorPattern="";
    private int note=-1,velocity,bank=-1,scene=-1,page,window,mask,head=-1,valid,dim;
    private boolean enabled,ready,dirty=true;
    private String message="";
    private int lastMask=-1,lastHead=-2,lastValid=-1;
    private long noticeUntil;
    private Pending pending;
    private final StepVelocity edits=new StepVelocity();
    private int barNumber=1,manualPage,bars=1;
    boolean manualMode(){return (grid.drums() || grid.split()) && !playing.get() && melody.step<0;}
    boolean canMove(int direction){
        return enabled && manualMode() && ready && !holding() &&
            (direction<0?previous:following)>=0;
    }
    void moveBar(int direction,long now){
        if(!canMove(direction))return;
        manualPage=direction<0?previous:following;
        noticeUntil=0;
        update(true,false,now);
    }
    private Face face;
    record Face(String title,String drum,String info,int steps,int head,int valid){}
    record Hit(int step,int pitch,int velocity){}
    static final class Pending {
        final String track;
        final int scene;
        final long expiry;
        final double beats;
        final boolean launch;
        final java.util.Map<Integer,Double> lengths=new java.util.HashMap<>();
        final ArrayList<Hit> hits=new ArrayList<>();
        Pending(String track,int scene,long now,double beats,boolean launch){
            this.track=track;this.scene=scene;expiry=now+1500;this.beats=beats;this.launch=launch;
        }
        boolean matches(String id,int index,long now){return now<expiry && scene==index && track.equals(id);}
        void toggle(Hit hit){
            if(!hits.removeIf(h->h.pitch==hit.pitch && h.step==hit.step))hits.add(hit);
        }
    }
    DrumSteps(ControllerHost host,CursorTrack selected,Transport timeline,Preferences prefs,PadGrid grid,DrumKit kit,LauncherCursorSlot focus,Quantisation settings){
        this.settings=settings;stepSize=settings.stepBeats();
        this.grid=grid;this.kit=kit;
        this.focus=focus;
        clip=host.createLauncherCursorClip(WIDTH,128);
        clip.setStepSize(stepSize);
        clip.scrollToKey(0);clip.scrollToStep(0);
        clip.addNoteStepObserver(_->dirty=true);
        source=clip.clipLauncherSlot();
        selectedId=selected.channelId();focusedId=focus.track().channelId();clipId=clip.getTrack().channelId();
        midi=selected.canHoldNoteData();colour=selected.color();
        positions=host.createBeatTimeFormatter(".",1,1,1,2);
        meter=timeline.timeSignature();record=timeline.isArrangerRecordEnabled();playing=timeline.isPlaying();
        for(Subscribable value:new Subscribable[]{selectedId,focusedId,clipId,midi,colour,
                focus.exists(),focus.isSelected(),focus.sceneIndex(),focus.hasContent(),focus.isRecording(),focus.isRecordingQueued(),
                source.sceneIndex(),source.isPlaying(),clip.exists(),clip.playingStep(),clip.getLoopStart(),
                clip.getLoopLength(),clip.getPlayStart(),clip.getPlayStop(),clip.isLoopEnabled(),
                meter.numerator(),meter.denominator(),meter.ticks(),record,playing})watch(value);
        summary=Controller.field(prefs,"7  Drum steps","Target");
        pattern=Controller.field(prefs,"7  Drum steps","Steps");
    }
    private static void watch(Subscribable value){
        ((Value)value).markInterested();
    }
    static int light(int i,int pattern,int playhead,int count,int empty){
        if(i>=count)return 0;
        return i==playhead?126:(pattern&(1<<i))!=0?120:empty;
    }
    private long frameTime;
    public int lamp(int i){
        if(stamp!=null && page+i==stamp.absolute && i<valid && i!=head)
            return ((frameTime-stamp.started)/250)%2==0?120:0;
        var b=edits.current();
        if(b!=null && b.lengthView && i>b.index+b.moved && i<valid && i!=head &&
            (mask&(1<<i))==0 && i-b.index-b.moved<b.steps+b.offset-1e-6)return PadGrid.BRIGHT;
        return light(i,mask,head,valid,dim);
    }
    Face face(){return face;}
    void clearSplit(SelectedClip selection,int pad,boolean allowed,long now){
        cancelEdits();
        boolean key=pad>=0 && pad<16;
        int i=key?-1:pad>=16 && pad<32?MelodicSteps.index(pad):-2;
        boolean validTarget=allowed && chordReady() && now>=settleUntil && (key || i>=0 && i<valid);
        int address=!validTarget?-1:key?grid.pitch(pad):x(i);
        boolean starts=validTarget && !key && !notes(i).isEmpty();
        selection.clearSplit(clip,clipId.get(),scene,i,address,starts,now);
        dirty=true;
    }
    void clearDrum(SelectedClip selection,int i,long now){
        cancelEdits();
        boolean loaded=i>=0 && i<16 && kit.populated(i);
        boolean valid=loaded && enabled && ready && focused() && aligned() && !busy() && pending==null;
        int pitch=loaded?grid.drumStart()+i:-1;
        selection.clearDrum(clip,valid,clipId.get(),source.sceneIndex().get(),pitch,loaded?kit.label(i):"",now);
        dirty=true;
    }
    boolean quantisable(SelectedClip selection){
        return selection.quantisable(clip,midi.get(),clipId.get(),source.sceneIndex().get());
    }
    void quantise(SelectedClip selection,Quantisation settings,long now){
        selection.quantise(clip,midi.get(),clipId.get(),source.sceneIndex().get(),settings,now);
    }
    void selectLane(int pitch){hit(pitch,velocity>0?velocity:100);}
    void hit(int pitch,int strike){
        if(!grid.drums() || pitch<0)return;
        if(note!=pitch)cancelEdits();
        note=pitch;velocity=grid.fullVelocity()?127:strike;
        dirty=true;noticeUntil=0;
    }
    private void notice(String text,long now){message=text;noticeUntil=OledNotice.expires(now);}
    public Clip clip(){return clip;}
    int selectedDrum(){
        return enabled && grid.drums() && bank==grid.drumStart() && track.equals(selectedId.get())?note:-1;
    }
    public double playingBeat(){
        if(!playing.get() || !source.isPlaying().get())return -1;
        int step=clip.playingStep().get();
        return step<0?-1:step*stepSize;
    }
    public double barSize(){return beats();}
    public int tint(){
        return PadLights.palette(colour.red(),colour.green(),colour.blue());
    }
    public ClipLoop.Target target(){
        String id=selectedId.get();
        if(id==null || id.isBlank() || !focus.exists().get() || !focus.isSelected().get() ||
            focus.sceneIndex().get()<0 || busy() || !id.equals(focusedId.get()) ||
            !id.equals(clipId.get()) || !focus.hasContent().get() || !clip.exists().get() ||
            focus.sceneIndex().get()!=source.sceneIndex().get())return null;
        return new ClipLoop.Target(id,focus.sceneIndex().get());
    }
    public void selectBar(double beat){
        if(!playing.get() && (grid.drums() || grid.split())){
            manualPage=Math.max(0,(int)Math.ceil(beat/stepSize-1e-6));noticeUntil=0;
        }
    }
    private double beats(){return bar(meter.numerator().get(),meter.denominator().get());}
    private boolean focused(){
        return focus.exists().get() && focus.isSelected().get() && !track.isBlank() && track.equals(focusedId.get()) &&
            track.equals(selectedId.get()) && focus.sceneIndex().get()>=0 && midi.get();
    }
    private boolean aligned(){
        return focus.hasContent().get() && clip.exists().get() && track.equals(clipId.get())
            && focus.sceneIndex().get()==source.sceneIndex().get();
    }
    private boolean busy(){return focus.isRecording().get() || focus.isRecordingQueued().get();}
    private void moveWindow(int origin){
        if((origin<=window && origin>0 && window>0) || origin<window || origin+16>window+WIDTH ||
                origin+16==window+WIDTH && clipEnd/stepSize>window+WIDTH){
            window=Math.max(0,origin-16);clip.scrollToStep(window);dirty=true;
        }
    }
    private int x(int i){return page-window+i;}
    private NoteStep$State state(int i){
        NoteStep s=clip.getStep(0,x(i),note);
        return s==null?NoteStep$State.Empty:s.state();
    }
    private void finishCreation(long now){
        Pending p=pending;
        if(p==null)return;
        if(!focused() || scene!=focus.sceneIndex().get() || !p.matches(track,scene,now) || busy()){
            pending=null;notice("RESELECT SLOT",now);return;
        }
        if(!aligned())return;
        pending=null;
        moveWindow(0);
        if(p.beats!=Math.ceil(p.beats)){
            clip.getLoopLength().set(p.beats);
            clip.getPlayStop().set(p.beats);
        }
        // Never replace notes that appeared while the new clip was being confirmed.
        for(Hit h:p.hits){
            NoteStep s=clip.getStep(0,h.step,h.pitch);
            if(s==null || s.state()==NoteStep$State.Empty){
                var b=edits.get(h.step);
                double length=p.lengths.getOrDefault(h.pitch,stepSize);
                if(b!=null && b.lengthDirty && note==h.pitch){
                    length=b.steps*stepSize;b.lengthDirty=false;
                    for(Hit next:p.hits)if(next.pitch==h.pitch && next.step>h.step)
                        length=Math.min(length,(next.step-h.step)*stepSize);
                }
                clip.setStep(0,h.step,h.pitch,h.velocity,Math.min(length,p.beats-stepSize*h.step));
            }
        }
        dirty=true;
        if(p.launch && !record.get() && !p.hits.isEmpty())clip.launch();
    }
    // Snapshot scalar values. Bitwig reuses NoteStep objects as the view scrolls.
    private record Stamp(int absolute,ChordCopy.Voice hit,long started){}
    private Stamp stamp;
    private ChordCopy chordCopy;
    boolean chordPending(){return chordCopy!=null;}
    private boolean chordReady(){
        return split && grid.split() && enabled && ready && pending==null && focused() && aligned()
            && !busy() && scene==focus.sceneIndex().get() && settings.stepBeats()==stepSize;
    }
    void copyChord(int i,boolean sourceAllowed,long now){
        melody.cancel();
        if(!chordReady() || now<settleUntil){
            chordCopy=null;notice("NO COPY TARGET",now);return;
        }
        if(i<0 || i>=valid){notice("OUTSIDE CLIP",now);return;}
        if(chordCopy==null){
            if(!sourceAllowed)return;
            chordCopy=ChordCopy.read(clip,x(i),page+i,now);
            if(chordCopy==null)notice("EMPTY STEP",now);
            else noticeUntil=0;
            return;
        }
        String error=chordCopy.paste(clip,x(i),window,WIDTH,stepSize,clipStart,clipEnd);
        if(error!=null){notice(error,now);return;}
        notice("PASTED "+(i+1)+" "+chordCopy.count(),now);
        chordCopy=null;dirty=true;
    }
    private boolean copyHeld,copyAllowed;
    void copyModifier(boolean held,boolean allowed){copyHeld=held;copyAllowed=allowed;}
    boolean copyPending(){return stamp!=null || chordPending();}
    void copyCancelled(long now){notice("COPY CANCELLED",now);}
    void abortPending(){pending=null;cancelEdits();}
    void cancelEdits(){melody.cancel();edits.cancel();stamp=null;chordCopy=null;}
    private boolean copyReady(){
        return enabled && ready && pending==null && note>=0 && grid.drums() && bank==grid.drumStart()
            && focused() && scene==focus.sceneIndex().get() && aligned()
            && !busy() && settings.stepBeats()==stepSize;
    }
    private void copyStep(int i,long now){
        edits.cancel();
        if(!copyReady() || now<settleUntil || (copyHeld && !copyAllowed)){
            stamp=null;notice("NO COPY TARGET",now);return;
        }
        if(i<0 || i>=valid){notice("OUTSIDE CLIP",now);return;}
        if(stamp==null){
            NoteStep src=clip.getStep(0,x(i),note);
            if(src==null || src.state()!=NoteStep$State.NoteOn){notice("NO HIT HERE",now);return;}
            stamp=new Stamp(page+i,new ChordCopy.Voice(note,StepVelocity.midi(src.velocity()),src.duration(),src.offset()),now);
            noticeUntil=0;
            return;
        }
        if(page+i==stamp.absolute || state(i)!=NoteStep$State.Empty){
            notice("OCCUPIED - RETRY",now);return;
        }
        var hit=stamp.hit;
        String error=ChordCopy.conflict(clip,x(i),window,WIDTH,stepSize,clipStart,clipEnd,hit);
        if(error!=null){notice(error,now);return;}
        clip.setStep(0,x(i),hit.pitch(),hit.velocity(),hit.length(),hit.offset());
        dirty=true;
        notice("PASTED "+(i+1)+" V"+stamp.hit.velocity(),now);
        stamp=null;
    }
    StepVelocity.Button editor(long now){
        var b=edits.current();
        return b!=null && b.showing(now)?b:null;
    }
    boolean holding(){return edits.current()!=null;}
    private boolean addressable(StepVelocity.Button b){
        return enabled && grid.drums() && grid.drumStart()==bank && ready && focused() &&
            scene==focus.sceneIndex().get() && aligned() && !busy() &&
            b.absolute==page+b.index && b.index<valid;
    }
    // Keep the desired value locally so fast consecutive clicks survive delayed host readback.
    private void sendEdit(StepVelocity.Button b,long now){
        if(!b.dirty())return;
        if(!focused() || scene!=focus.sceneIndex().get() || busy()){edits.forget(b.index);return;}
        if(b.released && pending==null && (now-b.down>450 || !addressable(b))){edits.forget(b.index);return;}
        if(pending!=null){
            if(!b.unsent)return;
            for(int j=0;j<pending.hits.size();j++){
                Hit h=pending.hits.get(j);
                if(h.pitch==note && h.step==b.absolute){
                    pending.hits.set(j,new Hit(h.step,note,b.velocity));b.unsent=false;break;
                }
            }
        }else if(addressable(b)){
            NoteStep target=clip.getStep(0,b.position()-window,note);
            if(target!=null && target.state()==NoteStep$State.NoteOn){
                if(b.unsent){target.setVelocity(b.velocity/127.0);b.unsent=false;}
                if(b.lengthDirty){
                    target.setDuration(b.steps*stepSize);b.lengthDirty=false;dirty=true;
                }
            }else if(b.existing || now-b.down>450){
                edits.forget(b.index);return;
            }
        }
        if(b.released && !b.dirty())edits.forget(b.index);
    }
    // Stop at the next same-pitch onset, including timing offsets, or the end of the loop.
    private double lengthLimit(StepVelocity.Button b){
        if(pending!=null){
            double end=pending.beats/stepSize;
            for(Hit h:pending.hits)if(h.pitch==note && h.step>b.absolute)end=Math.min(end,h.step);
            return end-b.absolute;
        }
        double end=clipEnd/stepSize;
        if(end>window+WIDTH)end=window+WIDTH-0.5;
        for(int j=b.position()-window+1;j<WIDTH && window+j-0.5<end;j++){
            NoteStep next=clip.getStep(0,j,note);
            if(next!=null && next.state()==NoteStep$State.NoteOn){
                end=Math.min(end,window+j+next.offset());break;
            }
        }
        return end-b.position()-b.offset;
    }
    // Bitwig truncates sub-tick values. Exact decimal targets such as 1.025 beats
    // can land just below a tick. Bias only near a grid hundredth, never accumulate it.
    static double tickSafe(double fraction){
        double grid=Math.rint(fraction*100)/100;
        if(Math.abs(fraction-grid)>0.00001 || grid>=0.5)return fraction;
        return grid==0 || grid==-0.5?grid:grid+0.000001;
    }
    private void showStart(StepVelocity.Button b){
        b.turned=true;b.lengthView=false;
        double start=Math.max(0,(b.position()+b.offset)*stepSize);
        b.nudge=positions.formatBeatTime(start,true,meter.numerator().get(),meter.denominator().get(),meter.ticks().get());
    }
    static final int LONG_ARROW=450;
    void protectHold(){
        var b=edits.current();
        if(b!=null)b.turned=true;
    }
    void arrow(int direction,boolean down,boolean fine,long now){
        var b=edits.current();
        if(b==null)return;
        if(down){
            if(b.direction!=0)return;
            showStart(b);b.direction=direction;b.arrowDown=now;b.fine=fine;
        }else if(b.direction==direction)finishArrow(b,now);
    }
    // Never modify the pending chord's commit plan while checking the lights.
    private final ChordNudge preview=new ChordNudge();
    boolean canNudge(int dir,boolean fine){
        if(melody.step>=0){
            var edit=melody.edit;
            return !edit.transpose.active() && planChord(edit.nudge.hundredths+dir*(fine?1:10),preview)==null;
        }
        var b=edits.current();
        return b!=null && drumMove(b,dir,dir*(fine?0.01:0.1)).error==null;
    }
    boolean canTranspose(int dir,boolean octave){
        return melody.step>=0 && planTranspose(melody.edit.transpose.amount+dir*(octave?12:1))==null;
    }
    private record MoveCheck(String error,int shift,double offset){
        MoveCheck(String reason){this(reason,0,0);}
    }
    private void finishArrow(StepVelocity.Button b,long now){
        int direction=b.direction;
        if(direction==0)return;
        b.direction=0;
        showStart(b);
        MoveCheck move=drumMove(b,direction,direction*(now-b.arrowDown>=LONG_ARROW?1:b.fine?0.01:0.1));
        if(move.error!=null){b.nudge=move.error;return;}
        int x=b.position()-window,shift=move.shift;
        double offset=move.offset;
        NoteStep hit=clip.getStep(0,x,note);
        if(Math.abs(offset-b.offset)>1e-8)hit.setOffset(offset);
        if(shift!=0)clip.moveStep(0,x,note,shift,0);
        b.moved+=shift;b.offset=offset;showStart(b);dirty=true;
    }
    private MoveCheck drumMove(StepVelocity.Button b,int direction,double change){
        if(!addressable(b) || pending!=null || b.dirty()){
            return new MoveCheck("NOT READY");
        }
        int pos=b.position(),x=pos-window;
        NoteStep hit=clip.getStep(0,x,note);
        if(hit==null || hit.state()!=NoteStep$State.NoteOn){return new MoveCheck("NOT READY");}
        double base=Math.rint(b.offset*100)/100;
        double relative=(Math.abs(b.offset-base)<0.00001?base:b.offset)+change;
        int shift=(int)Math.floor(relative+0.5+1e-9);
        double offset=tickSafe(Math.max(-0.5,relative-shift));
        double start=pos+relative,end=start+b.steps;
        if(start<clipStart/stepSize-1e-6 || end>clipEnd/stepSize+1e-6 ||
            x+shift<0 || x+shift>=WIDTH || pos+shift<Math.ceil(clipStart/stepSize-1e-6) ||
            pos+shift>=Math.ceil(clipEnd/stepSize-1e-6)){
            return new MoveCheck("LOOP EDGE");
        }
        // Leave other hits intact, even when nudged off the grid.
        for(int j=x+direction;j>=0 && j<WIDTH;j+=direction){
            NoteStep other=clip.getStep(0,j,note);
            if(other==null || other.state()!=NoteStep$State.NoteOn)continue;
            double at=window+j+other.offset();
            if(j==x+shift || (direction>0?end>at+1e-6:start<at+other.duration()/stepSize-1e-6)){
                return new MoveCheck("OCCUPIED");
            }
            break;
        }
        return new MoveCheck(null,shift,offset);
    }
    void wheel(int delta,long now){
        var b=edits.current();
        if(b==null || delta==0 || (pending==null && !addressable(b)))return;
        b.length(delta,lengthLimit(b));sendEdit(b,now);
    }
    void volume(int delta,long now){
        var b=edits.current();
        if(b==null)return;
        b.turn(delta);sendEdit(b,now);
    }
    public void release(int i,long now){
        var b=edits.get(i);
        if(b==null || b.released)return;
        finishArrow(b,now);
        if(b.remove(now) && addressable(b) && state(i)==NoteStep$State.NoteOn){
            clip.clearStep(0,x(i),note);dirty=true;
        }
        edits.release(i);
    }
    public void press(int i,long now){
        if(copyHeld || stamp!=null){copyStep(i,now);return;}
        if(!enabled || !grid.drums() || note<0 || !focused() || scene!=focus.sceneIndex().get() || busy())return;
        if(now<settleUntil || settings.stepBeats()!=stepSize)return;
        Hit h=new Hit(i,note,grid.fullVelocity()?127:velocity);
        if(pending!=null){
            if(pending.matches(track,scene,now) && stepSize*i<pending.beats){
                pending.toggle(h);
                if(pending.hits.contains(h))edits.start(i,0,1,now,false,h.velocity);
            }
            return;
        }
        if(!focus.hasContent().get()){
            double length=beats();
            if(stepSize*i>=length)return;
            pending=new Pending(track,scene,now,length,!record.get());
            pending.toggle(h);
            edits.start(i,0,1,now,false,h.velocity);
            focus.createEmptyClip((int)Math.ceil(length));
            return;
        }
        if(!ready || !aligned() || i>=valid)return;
        var old=state(i);
        if(old==NoteStep$State.NoteSustain){notice("HELD NOTE",now);return;}
        if(old==NoteStep$State.NoteOn){
            NoteStep sourceNote=clip.getStep(0,x(i),note);
            int actual=StepVelocity.midi(sourceNote.velocity());
            edits.start(i,page,barNumber,now,true,actual);
            edits.current().steps=sourceNote.duration()/stepSize;
            edits.current().offset=sourceNote.offset();
            return;
        }
        edits.start(i,page,barNumber,now,false,h.velocity);
        clip.toggleStep(0,x(i),note,h.velocity);
        dirty=true;
    }
    void update(boolean active,boolean switching,long now){
        frameTime=now;
        String id=selectedId.get();
        if(id==null)id="";
        if(!id.equals(track) || split!=grid.split() || !layout.equals(grid.layout()) || bank!=grid.drumStart() || switching){
            melody.reset();split=grid.split();layout=grid.layout();
            cancelEdits();
            if(!id.equals(track) || switching)manualPage=0;
            track=id;bank=grid.drumStart();note=-1;pending=null;dirty=true;noticeUntil=0;
        }
        enabled=active && !switching && (grid.drums() || split);
        if(split && (rootPad!=grid.pitch(0) || !enabled)){melody.reset();rootPad=grid.pitch(0);}
        int next=enabled && focused()?focus.sceneIndex().get():-1;
        if(next!=scene || !enabled){
            melody.reset();
            cancelEdits();
            manualPage=0;scene=next;pending=null;dirty=true;noticeUntil=0;
        }
        if(stamp!=null && !copyReady())stamp=null;
        if(chordCopy!=null && !chordReady())chordCopy=null;
        if(!enabled){mask=valid=0;ready=false;head=-1;face=null;return;}
        if(pending==null && settings.stepBeats()!=stepSize){
            melody.cancel();
            edits.cancel();
            manualPage=(int)Math.floor(manualPage*stepSize/settings.stepBeats()+1e-6);
            stepSize=settings.stepBeats();
            clip.setStepSize(stepSize);clip.scrollToStep(0);
            window=0;dirty=true;noticeUntil=0;settleUntil=now+80;
        }
        if(now<settleUntil){mask=valid=0;ready=false;head=-1;face=null;return;}
        finishCreation(now);
        boolean wasReady=ready;
        ready=scene>=0 && aligned() && !busy() && pending==null;
        if(!ready && pending==null)edits.cancel();
        double length=beats(),first=0,limit=length;
        int current=-1;
        if(ready){
            boolean loop=clip.isLoopEnabled().get();
            first=loop?clip.getLoopStart().get():clip.getPlayStart().get();
            limit=loop?first+clip.getLoopLength().get():clip.getPlayStop().get();
            if(playing.get() && source.isPlaying().get())current=clip.playingStep().get();
        }
        clipStart=first;clipEnd=limit;
        Pages pages=new Pages(first,limit,length,stepSize);
        bars=pages.bars();
        if(!ready || playing.get())manualPage=0;
        int nextPage=pages.pageFor(playing.get()?current:manualPage);
        if(holding()){
            var button=edits.current();
            int pinned=button.absolute-button.index;
            if(pages.pageFor(pinned)!=pinned || button.index>=pages.count(pinned))edits.cancel();
            else nextPage=pinned;
        }
        if(melody.step>=0){
            if(busy() || pages.pageFor(page)!=page || melody.step>=pages.count(page))melody.cancel();
            else nextPage=page;
        }
        barNumber=1+pages.barOf(nextPage);
        int pageSteps=pages.count(nextPage);
        previous=nextPage>pages.start()?pages.pageFor(nextPage-1):-1;
        following=nextPage+pageSteps<pages.end() && pageSteps>0?nextPage+pageSteps:-1;
        int count=(!split && note<0) || scene<0 || busy()?0:pageSteps;
        if(!ready && scene>=0 && focus.hasContent().get())count=0;
        if(page!=nextPage || wasReady!=ready || count!=valid)dirty=true;
        page=nextPage;valid=count;
        moveWindow(page);
        for(int i=0;i<16;i++){
            var b=edits.get(i);
            if(b!=null && b.direction!=0 && now-b.arrowDown>=LONG_ARROW)finishArrow(b,now);
            if(b!=null && b.dirty())sendEdit(b,now);
        }
        var transpose=melody.edit.transpose;
        if(melody.step>=0 && transpose.direction!=0 && now-transpose.pressed>=LONG_ARROW)finishTranspose(now);
        var arrow=melody.edit.nudge;
        if(melody.step>=0 && arrow.direction!=0 && now-arrow.down>=LONG_ARROW)finishChordArrow(now);
        head=current>=page && current<page+valid?current-page:-1;
        dim=ready?TrackButtons.colour(colour.red(),colour.green(),colour.blue(),false):PadGrid.DIM;
        if(dirty){
            dirty=false;mask=0;
            if(ready && split)for(int i=0;i<valid;i++){
                for(int pitch=0;pitch<128;pitch++){
                    var cell=clip.getStep(0,x(i),pitch);
                    if(cell!=null && cell.state()==NoteStep$State.NoteOn){mask|=1<<i;break;}
                }
            }
            if(ready && note>=0)for(int i=0;i<valid;i++)if(state(i)==NoteStep$State.NoteOn)mask|=1<<i;
        }
        String title=grid.header();
        String drum=note<0?"PLAY A PAD":PadGrid.note(note)+" "+kit.padName(note);
        int base=pages.boundary(barNumber-1);
        int parts=(pages.boundary(barNumber)-base+15)/16;
        String detail=parts>1?" P"+(1+(page-base)/16)+"/"+parts:note<0?"":"  V"+(grid.fullVelocity()?127:velocity);
        String info=now<noticeUntil?message:stamp!=null?"PASTE B"+barNumber+" V"+stamp.hit.velocity():scene<0?"SELECT LAUNCHER SLOT":
            busy()?"CLIP RECORDING":pending!=null?"CREATING CLIP":
            !focus.hasContent().get()?"S"+(scene+1)+" STEP > NEW CLIP":!ready?"WAITING FOR CLIP":
            "S"+(scene+1)+"  BAR "+barNumber+"/"+bars+detail;
        var edit=editor(now);
        if(edit!=null)info="BAR "+edit.bar+" STEP "+(edit.index+1)+" V"+edit.velocity;
        if(split){
            title=melody.step<0?"SPLIT  "+grid.layout():"EDIT STEP "+(melody.step+1);
            drum=melody.label();
            if(chordCopy!=null){
                title="COPY STEP  "+chordCopy.count();
                drum=chordCopy.label();
                if(now>=noticeUntil)info="PASTE B"+barNumber+detail;
            }
        }
        face=new Face(title,Readout.fit(drum.trim(),21),info,mask,head,valid);
        String status=split?drum+" "+info:(note<0?"-":PadGrid.note(note))+"  "+info;
        if(!prior.equals(status)){summary.set(status);prior=status;}
        if(mask==lastMask && head==lastHead && valid==lastValid)return;
        lastMask=mask;lastHead=head;lastValid=valid;
        StringBuilder marks=new StringBuilder();
        for(int i=0;i<16;i++)marks.append((mask&(1<<i))!=0?'X':i<valid?'-':'.');
        if(head>=0)marks.append("  Play ").append(head+1);
        String out=marks.toString();
        if(!priorPattern.equals(out)){pattern.set(out);priorPattern=out;}
    }
    void dismissNotice(){noticeUntil=0;}
    void diagnostics(DiagnosticPanel panel){panel.include(summary,pattern);}
}
