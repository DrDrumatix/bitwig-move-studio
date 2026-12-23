package movestudio;

import com.bitwig.extension.controller.*;
import com.bitwig.extension.controller.api.*;
import com.bitwig.extension.callback.EnumValueChangedCallback;

/** Coordinate the display, project key and instrument without changing track routing. */
final class Controller extends ControllerExtension {
    private final ControllerHost host;
    private final DrumSwitch drumSwitch=new DrumSwitch();
    private final Mapping controls=new Mapping();
    private BitwigKey project;
    private KeySync key;
    private VolumeFollow volume;
    private final DrumVolume drumVolume=new DrumVolume();
    private final TrackVolume trackVolume=new TrackVolume();
    private ParameterHighlights highlights;
    private TrackRemotes remotes;
    private boolean pageMode(){return !launcher.session() || !launcher.page().vertical;}
    private final WheelGesture wheelGesture=new WheelGesture();
    private FineAdjust fine;
    private TrackButtons tracks;
    private Launcher launcher;
    private final TrackEdits trackEdits=new TrackEdits();
    private boolean trackEditReady(long time){
        return !launcher.overview() && !launcher.arm.held() && !launcher.muteDown() && !controls.shifted()
            && !loop.active() && !tracks.switching(time) && launcher.editBankReady(time);
    }
    private SelectedClip clipEdit;
    private NewTake take;
    private MidiCapture capture;
    private TransportControls transport;
    private LauncherDub dub;
    private ArrangerReturn arrange;
    private boolean canReturn(long time){
        return !launcher.overview() && !loop.active() && !launcher.arm.held() && !launcher.muteDown()
            && !launcher.edits.held() && !tracks.switching(time) && !sequence.holding()
            && sequence.melody.step<0 && !take.routed() && !launcher.recording();
    }
    private ShiftShortcuts shortcuts;
    private SettableStringValue shortcutStatus;
    private String lastStatus="";
    private LivePort live;
    private Display display;
    private PadGrid grid;
    private DrumKit kit;
    private DrumSteps sequence;
    private ClipLoop loop;
    private boolean loopDown;
    private PadLights lights;
    private SettableStringValue version,current,mode,details,midi,usb,range,activity,trackNotes;
    private PlayingNoteArrayValue playing;
    private boolean active;
    private int beat;
    private String link="Connecting",screen="Connecting",last="",lastGrid="",lastTrack="";
    private static final String GROUP="1  Project key",PADS="2  Pads";
    Controller(MoveStudio def,ControllerHost host){super(def,host);this.host=host;}
    static SettableStringValue field(Preferences prefs,String group,String name){
        SettableStringValue v=prefs.getStringSetting(name,group,80,"-");
        if(v instanceof Setting s)s.disable();
        return v;
    }
    public void init(){
        Preferences p=host.getPreferences();
        Transport timeline=host.createTransport();
        project=new BitwigKey(timeline);
        key=new KeySync(project);
        String panel="3  Move";
        version=field(p,panel,"Version");
        midi=field(p,panel,"Live ports");
        usb=field(p,panel,"Display");
        current=field(p,GROUP,"Key and scale");
        DiagnosticPanel diagnostics=new DiagnosticPanel();
        var visibility=p.getEnumSetting("Diagnostics",panel,new String[]{"Hide","Show"},"Hide");
        mode=field(p,GROUP,"Wheel");
        details=field(p,GROUP,"Scale index");
        bankStatus=field(p,panel,"Arrow input");
        bankStatus.set("Ready "+MoveStudio.VERSION);
        live=new LivePort(host,msg->link=msg);
        Application app=host.createApplication();
        transport=new TransportControls(timeline,app,getMidiOutPort(0),live);
        try{display=new Display(host,msg->screen=msg);}
        catch(RuntimeException ex){screen="Display unavailable | check USB";logFailure(ex.toString());}
        var pause=p.getSignalSetting("USB update",panel,"Pause / resume display");
        pause.addSignalObserver(()->{if(active && display!=null)display.togglePause();});
        var wheel=p.getSignalSetting("Wheel click",GROUP,"Edit / switch field");
        wheel.addSignalObserver(()->{
            if(ready()){dismissParameters();key.click();}
        });
        var back=p.getSignalSetting("Back",GROUP,"Finish editing");
        back.addSignalObserver(()->{dismissParameters();key.back();});
        var connect=p.getSignalSetting("MIDI",panel,"Connect Move");
        connect.addSignalObserver(live::connect);

        // A no-match mask prevents the raw MIDI pad, step and touch addresses
        // from reaching instruments. The grid is the single software note source.
        MidiIn input=getMidiInPort(0);
        NoteInput notes=input.createNoteInput("Bitwig Move Studio Pads","000000");
        grid=new PadGrid((s,pitch,value)->{
            notes.sendRawMidiEvent(s,pitch,value);
            if(active && live.ready() && capture!=null)capture.midi(s,pitch,value,now());
        });
        SettableEnumValue layout=p.getEnumSetting("Pad type",PADS,
            PadGrid.LAYOUTS.toArray(new String[0]),PadGrid.IN_KEY);
        p.getEnumSetting("In-scale lights",PADS,new String[]{"Normal","Bright"},"Bright")
            .addValueObserver((EnumValueChangedCallback)value->grid.insideLight((String)value));
        p.getEnumSetting("Out-of-scale lights",PADS,new String[]{"Off","Dim"},"Dim")
            .addValueObserver((EnumValueChangedCallback)value->grid.outsideLight((String)value));
        p.getEnumSetting("Piano out-of-scale",PADS,new String[]{"Off","Dim","Soft","Medium"},"Soft")
            .addValueObserver((EnumValueChangedCallback)value->grid.pianoLight((String)value));
        CursorTrack selected=host.createCursorTrack("MOVE_SELECTED","Bitwig Move Studio",0,EmptySlotCopy.SIZE,true);
        kit=new DrumKit(host,selected,grid,layout,field(p,PADS,"Active pads"));
        shortcuts=new ShiftShortcuts(timeline,host.createGroove(),key,grid,kit::choose);
        shortcutStatus=field(p,panel,"Shortcuts");
        lights=new PadLights(getMidiOutPort(0),selected.color());
        playing=selected.playingNotes();
        playing.markInterested();
        shortcuts.repeat=new NoteRepeat(notes,timeline,grid);
        playing.addValueObserver((com.bitwig.extension.callback.ObjectValueChangedCallback)v->shortcuts.repeat.observe((Object[])v));
        range=field(p,PADS,"Range");
        activity=field(p,PADS,"Last pad");
        trackNotes=field(p,PADS,"Selected track");
        p.getSignalSetting("Range",PADS+" options","Reset octave").addSignalObserver(grid::home);
        p.getSignalSetting("Held notes",PADS+" options","Release pads").addSignalObserver(grid::silence);
        highlights=new ParameterHighlights(p);
        volume=new VolumeFollow(host,p,highlights);
        remotes=new TrackRemotes(selected,p,kit);
        fine=new FineAdjust(p);
        LauncherCursorSlot focus=host.createLauncherCursorSlot();
        lights.sequence=sequence=new DrumSteps(host,selected,timeline,p,grid,kit,focus,shortcuts.quant);
        launcher=new Launcher(host,app,p,grid,timeline,sequence,selected,focus,
            (column,time)->tracks.select(column,time,grid::silence));
        launcher.loop=loop=new ClipLoop(sequence);
        launcher.arm.bind(p);
        tracks=new TrackButtons(host,selected,p,launcher);
        clipEdit=new SelectedClip(focus,selected,host.getProject());
        selected.name().markInterested();
        take=shortcuts.take=new NewTake(selected,focus,host.getProject(),timeline,
            ()->launcher.overview() || launcher.edits.held() || tracks.switching(now()));
        var retrigger=launcher.retrigger;
        transport.coverageIssue=retrigger::coverageIssue;
        dub=new LauncherDub(timeline,selected,focus,retrigger);
        transport.clipRecording=()->dub.active() || take.recording() || SessionEdits.busy(focus) || launcher.recordingInBank() || retrigger.busy();
        arrange=new ArrangerReturn(selected,timeline,transport::recordingForEdit);
        capture=new MidiCapture(host,selected,focus,timeline,()->launcher.overview() ||
            launcher.edits.held() || tracks.switching(now()) || take.routed() || transport.clipRecording.getAsBoolean());
        arrange.coverageIssue=retrigger::coverageIssue;
        capture.coverageIssue=retrigger::coverageIssue;
        trackEdits.coverageIssue=retrigger::coverageIssue;
        transport.beforeRestart=launcher::beforeRestart;
        transport.relaunch=retrigger::relaunch;
        var restart=p.getSignalSetting("Transport","6  Launcher","Retrigger playback");
        restart.addSignalObserver(()->{
            long time=now();
            transport.handle(TransportControls.PLAY,127,true,time);
            transport.handle(TransportControls.PLAY,0,true,time);
        });
        shortcuts.quant.bind(p);
        shortcuts.quant.bindAutomation(timeline.isArrangerAutomationWriteEnabled());
        shortcuts.quantise=time->{
            if(launcher.overview() || launcher.edits.held() || tracks.switching(time))return;
            sequence.cancelEdits();launcher.edits.cancel();
            sequence.quantise(clipEdit,shortcuts.quant,time);
        };
        shortcuts.doubleLoop=time->{
            if(launcher.overview() || launcher.edits.held() || tracks.switching(time))return;
            sequence.cancelEdits();launcher.edits.cancel();clipEdit.doubleLoop(time);
        };
        diagnostics.include(mode,details,bankStatus,shortcutStatus,activity,trackNotes,
            pause,wheel,back,connect,restart);
        volume.diagnostics(diagnostics);
        remotes.diagnostics(diagnostics);
        fine.diagnostics(diagnostics);
        tracks.diagnostics(diagnostics);
        launcher.diagnostics(diagnostics);
        sequence.diagnostics(diagnostics);
        diagnostics.bind(visibility);
        input.setMidiCallback(this::receive);
        active=true;
        live.connect();
        host.scheduleTask(this::tick,120);
        host.scheduleTask(this::select,120);
    }
    private void select(){
        if(!active)return;
        mousePoll.poll(15,()->{if(ready())volume.poll(now());},volume::close,
            delay->{if(active)host.scheduleTask(this::select,delay);});
    }
    private void refreshGrid(){
        key.refresh(now());
        grid.sync(project.rootPitch(),project.pitchMask());
        kit.update(now(),live.ready() && !launcher.session(),drumSwitch.held(),controls.shifted(),sequence.selectedDrum());
    }
    private void dismissParameters(){volume.dismiss();remotes.dismiss();launcher.dismiss();shortcuts.dismiss();}
    private void openOverview(long time){
        loop.close();
        sequence.cancelEdits();dismissParameters();key.back();launcher.enterOverview(time);
    }
    private boolean loopInput(int s,int n,int v,long time){
        if(s==176 && n==TransportControls.LOOP){
            boolean down=v>0;
            if(down==loopDown)return true;
            loopDown=down;
            if(!down || launcher.session() || controls.shifted()){
                transport.handle(n,v,controls.shifted(),time);return true;
            }
            if(loop.active()){loop.close();return true;}
            if(launcher.arm.held() || launcher.muteDown() || launcher.edits.held() || tracks.switching(time))return true;
            sequence.cancelEdits();dismissParameters();clipEdit.cancel();kit.focus.dismiss();key.back();
            loop.open(time);
            return true;
        }
        if(!loop.active())return false;
        if(s==176){
            if(n==Mapping.BACK){if(v>0)loop.close();return true;}
            if(n==Mapping.WHEEL){loop.turn(TransportControls.beats(v),controls.shifted(),time);return true;}
            if(n==Mapping.CLICK)return true;
            if(TrackButtons.isArrow(n)){if(v>0)loop.arrow(n==TrackButtons.LEFT?-1:1,controls.shifted(),time);return true;}
            if(n==SessionEdits.DELETE || n==SessionEdits.COPY)return true;
            if(v>0 && (n==Launcher.MODE || n==Mapping.MUTE || n==TransportControls.RECORD ||
                    n==Mapping.PLUS || n==Mapping.MINUS || TrackButtons.slot(n)>=0))loop.close();
        }
        if(s==144 && v>0 && controls.shifted() && n>=MixSteps.FIRST && n<MixSteps.FIRST+16)loop.close();
        return false;
    }
    private final BankGesture arrows=new BankGesture();
    private SlotSelection.Face bankNotice;
    private long bankUntil,arrowAt;
    private SettableStringValue bankStatus;
    private int arrowCount,requestedBank=-1;
    private long requestedAt;
    private ClipWindow requestedView;
    private String arrowInfo="";
    private void traceArrow(){
        String text=arrowCount+" "+arrowInfo;
        bankStatus.set(text.substring(0,Math.min(80,text.length())));
    }
    private int backLamp(long time){
        if(launcher.peek.visible())return 120;
        if(controls.shifted())return arrange.shiftLamp(time,canReturn(time));
        if(loop.active() || launcher.overview() || key.focus()!=KeySync.Focus.FOLLOW ||
                shortcuts.keyPage() || shortcuts.readout(time)!=null || take.canBack() ||
                !launcher.session() && remotes.nav.active())return 120;
        return arrange.idleLamp(time,launcher.canPeek() && !sequence.holding() && !tracks.switching(time));
    }
    private int arrowLamp(int dir,long time){
        boolean shift=controls.shifted();
        if(loop.active())return Navigation.light(loop.canArrow(dir,shift),false);
        if(!launcher.session() && (sequence.holding() || sequence.melody.step>=0))
            return Navigation.light(sequence.canNudge(dir,shift),false);
        if(launcher.overview())return Navigation.light(launcher.overviewBank(dir),false);
        if(tracks.switching(time))return 0;
        if(shift && pageMode())return Navigation.light(!launcher.arm.held() && !launcher.muteDown()
                && !launcher.edits.held() && remotes.pageArrow(dir),false);
        var w=launcher.page();
        boolean bank=Navigation.bank(w.start(),w.width,w.bank.itemCount().get(),dir);
        if(plainSequencer(time))return Navigation.light(sequence.canMove(dir),bank);
        return Navigation.light(bank,false);
    }
    private boolean plainSequencer(long time){
        return live.ready() && !launcher.session() && !loop.active() && !controls.shifted()
            && sequence.manualMode() && !sequence.holding() && !tracks.switching(time);
    }
    private void confirmArrow(long time){
        if(requestedBank<0)return;
        boolean changed=requestedView!=launcher.page();
        if(!changed && !requestedView.bankConfirmed() && time-requestedAt<1000)return;
        arrowInfo+=" "+(changed?"view":requestedView.start()==requestedBank && requestedView.bankConfirmed()?"ok":"check")
            +" T"+(requestedView.start()+1);
        requestedBank=-1;traceArrow();
    }
    private void advanceArrow(long time,boolean release){
        int cc=arrows.button();
        if(cc==0)return;
        ClipWindow w=launcher.page();
        boolean valid=plainSequencer(time);
        boolean waiting=arrows.pending();
        var action=arrows.route(time,release,valid,tracks.selectedId(),launcher,grid.drums());
        if(waiting && !arrows.pending() && action==BankGesture.Action.NONE){
            arrowInfo+=valid?" context changed":" route changed";traceArrow();
        }
        if(action==BankGesture.Action.BAR)arrowInfo+=" bar";
        switch(action){
            case BAR -> {
                sequence.update(true,false,time);
                sequence.moveBar(cc==TrackButtons.LEFT?-1:1,time);
            }
            case BANK -> {
                int next=tracks.bank(cc,time);
                arrowInfo+=" "+(time-arrowAt)+"ms "+(next<0?"edge":"request T"+(next+1));
                requestedBank=next;requestedAt=time;requestedView=w;traceArrow();
                int first=next<0?w.start():next;
                int end=Math.min(first+w.width,w.bank.itemCount().get());
                String message=next>=0?"TRACK BANK":cc==TrackButtons.LEFT?"FIRST BANK":"LAST BANK";
                bankNotice=new SlotSelection.Face(w.vertical?"MIX":"ARRANGE",message,"TRACKS "+(first+1)+"-"+end,"");
                bankUntil=OledNotice.expires(time);
            }
            case RETRY -> {
                arrowInfo+=" unsettled";
                bankNotice=new SlotSelection.Face("LAUNCHER","CHECK BANK","NO ACTION","RETRY NAVIGATION");
                bankUntil=OledNotice.expires(time);
            }
            case NONE -> {}
        }
    }
    private void receive(int s,int n,int v){
        if(!active || !live.ready())return;
        long time=now();
        if(s==176 && TrackButtons.isArrow(n)){
            if(v>0 && !arrows.owns(n)){
                requestedBank=-1;arrowCount++;arrowAt=time;
                arrowInfo=(n==TrackButtons.RIGHT?"R":"L")+(plainSequencer(time)?" seq":" direct");
                traceArrow();
            }
        }
        var peek=launcher.peek;
        if(s==176 && n==Mapping.BACK){
            if(peek.down()){
                if(v>0)return;
                launcher.updatePeek(time);
                if(!peek.release(time))return;
                // Dispatch a short press through the existing Back handlers exactly once.
                v=127;
            }else if(v>0 && !controls.shifted() && !arrange.held() && launcher.canPeek()
                    && !sequence.holding() && !tracks.switching(time)){
                if(arrows.interrupt(s,n,v)){arrowInfo+=" Back";traceArrow();}
                bankNotice=null;launcher.arm.forget();peek.press(time);return;
            }
        }else if((s==144 || s==128) && n>=MixSteps.FIRST && n<MixSteps.FIRST+16){
            if(launcher.peekStep(s,n,v,time,!tracks.switching(time)))return;
        }else if(peek.down() && v>0 && (s==176 || s==144)){
            peek.cancel();
        }
        // Own the release even if playback, layout or a modifier changed mid-hold.
        if(s==176 && arrows.owns(n)){
            if(v==0){
                advanceArrow(time,true);
                arrowInfo+=" "+(time-arrowAt)+"ms";
                traceArrow();
            }
            return;
        }
        if(arrows.interrupt(s,n,v)){arrowInfo+=" cancel "+s+"/"+n;traceArrow();}
        if(OledNotice.interrupt(s,n,v)){
            bankNotice=null;
            remotes.hidePage();
            if(!arrange.held())arrange.dismiss();
            dub.dismiss();trackEdits.dismiss();remotes.nav.dismiss();transport.dismissNotice();loop.dismissNotice();capture.dismissNotice();
            clipEdit.dismissNotice();take.dismissNotice();launcher.dismissNotice();
            drumSwitch.dismissNotice();kit.focus.dismiss();sequence.dismissNotice();
            shortcuts.dismissNotice();
        }
        if(wheelGesture.duplicate(s,n,v,launcher.session()))return;
        if(s==176 && n==Mapping.BACK && (arrange.held() || v>0 && controls.shifted())){
            if(v>0){
                if(!arrange.held()){dismissParameters();key.back();launcher.arm.cancelTap();}
                arrange.press(time,canReturn(time));
            }else arrange.release(time,true,canReturn(time));
            return;
        }
        if(s==176 && n==Mapping.SHIFT && v==0 && arrange.held())
            arrange.release(time,false,canReturn(time));
        if(controls.heldMode(time))openOverview(time);
        if(s==176 && n==MidiCapture.CC){
            if(v>0){
                dismissParameters();key.back();sequence.cancelEdits();loop.close();
                clipEdit.cancel();kit.focus.dismiss();
            }
            capture.button(v>0,time);return;
        }
        if(s==176 && n==Mapping.CLICK && v>0 && wheelGesture.muted() && !launcher.session()){
            launcher.padChord();launcher.arm.cancelTap();clipEdit.cancel();
            if(!controls.shifted() && !loop.active() && !tracks.switching(time) && !sequence.holding()
                && !launcher.arm.held() && !launcher.edits.held() && key.focus()==KeySync.Focus.FOLLOW
                && shortcuts.readout(time)==null && !shortcuts.keyPage()){
                dismissParameters();remotes.nav.click(true,time);
            }
            return;
        }
        if(loopInput(s,n,v,time))return;
        if(s==0xb0 && n==Mapping.BACK && v>0)take.back();
        if(s==144 && v>0 && n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT)trackEdits.invalidate();
        if(!launcher.session() && launcher.edits.held() && s==144 && v>0
                && n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT
                && !Mapping.editPad(grid,launcher.edits.deleteHeld(),n)){
            clipEdit.cancel();trackEdits.invalidate();
            kit.focus.swallow(s,n,v,true);return;
        }
        boolean erase=s==144 && v>0 && n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT
            && !launcher.session() && (grid.drums() || grid.split()) && launcher.edits.deleteHeld();
        if(kit.focus.swallow(s,n,v,erase)){
            if(erase)clipEdit.cancel();
            return;
        }
        if(erase){
            dismissParameters();kit.focus.dismiss();
            boolean allowed=launcher.edits.deleteOnly() && !controls.shifted() && !drumSwitch.held()
                && !launcher.arm.held() && !tracks.switching(time) && launcher.settled(time);
            if(grid.split()){
                sequence.update(true,tracks.switching(time),time);
                sequence.clearSplit(clipEdit,n-PadGrid.FIRST,allowed && !launcher.muteDown() && !loop.active(),time);
            }else sequence.clearDrum(clipEdit,allowed?PadGrid.drumSlot(n-PadGrid.FIRST):-1,time);
            return;
        }
        if(n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT && (s==144 || s==128 || s==160)
                && drumSwitch.handle(s,n,v,controls.shifted(),drumSwitch.held() && !launcher.session()
                && !launcher.arm.held() && grid.drums() && launcher.settled(time) && !tracks.switching(time),
                kit,launcher::padChord,time))return;
        boolean silent=s==144 && v>0 && n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT
            && controls.shifted() && !launcher.session() && grid.drums() && !drumSwitch.held();
        if(silent)kit.focus.swallow(s,n,v,true);
        if(silent){
            clipEdit.cancel();sequence.cancelEdits();dismissParameters();key.back();
            if(!tracks.switching(time) && !launcher.arm.held() && !launcher.edits.held()){
                refreshGrid();
                int i=PadGrid.drumSlot(n-PadGrid.FIRST);
                if(kit.select(i,time)){
                    sequence.update(true,false,time);
                    sequence.selectLane(grid.drumStart()+i);
                }
            }
            return;
        }
        if(s==176 && n==Mapping.BACK && v>0 && key.focus()==KeySync.Focus.FOLLOW
            && shortcuts.readout(time)==null && !shortcuts.keyPage())kit.focus.clear();
        if(drumVolume.release(s,n,v))volume.restore();
        if(trackVolume.release(s,n,v))volume.restore();
        TrackArm arm=launcher.arm;
        if(s==0xb0 && n==TransportControls.RECORD){
            if(v>0 && !arm.held()){
                sequence.cancelEdits();clipEdit.cancel();dismissParameters();key.back();
                arm.press(time);arm.shiftedAtPress=controls.shifted();arm.sessionAtPress=launcher.session();arm.takeAtPress=take.routed();
                if(launcher.overview() || launcher.muteDown() || launcher.edits.held())arm.cancelTap();
            }else if(v==0 && arm.release(time) && !launcher.overview() && arm.sessionAtPress==launcher.session()){
                if(arm.shiftedAtPress) dub.tap(time,tracks.switching(time) || take.routed() || launcher.recording() || transport.clipRecording.getAsBoolean());
                else if(dub.owned())dub.tap(time,false);
                else if(launcher.session()){launcher.recordButton(127);launcher.recordButton(0);}
                else if(arm.takeAtPress==take.routed()){
                    if(!take.record(127,time)){
                        transport.handle(n,127,false,time);transport.handle(n,0,false,time);
                    }
                    take.record(0,time);
                }
            }
            return;
        }
        var bank=launcher.page();
        int selector=TrackArm.index(s,n);
        if(s==176 && TrackButtons.slot(n)>=0 && launcher.sideMute(s,n,v,controls.shifted(),!tracks.switching(time),time)){
            if(v>0){
                arm.forget();arm.cancelTap();trackVolume.invalidate();clipEdit.cancel();
                launcher.edits.cancel();dismissParameters();key.back();
            }
            return;
        }
        if(trackEdits.intercept(s,n,v,bank.vertical,launcher.mixDrums(),launcher.edits)){
            if(v>0 && s!=128 && launcher.edits.held()){
                clipEdit.cancel();sequence.cancelEdits();arm.forget();arm.cancelTap();
                dismissParameters();key.back();
                trackEdits.apply(bank.tracks,TrackArm.column(selector,bank.vertical,0),trackEditReady(time),
                    transport.recordingForEdit(),launcher.edits,time);
            }
            return;
        }
        if(arm.intercept(s,n,v,bank.vertical,0,bank.tracks,
            arm.held() && !launcher.overview() && !launcher.muteDown() && !launcher.edits.held()
            && launcher.settled(time) && !tracks.switching(time),time))return;
        if(!launcher.mixDrums() && !arm.held() && !launcher.overview() && !launcher.muteDown() && !launcher.edits.held()
            && !(controls.shifted() && bank.vertical))
            trackVolume.press(s,n,v,bank.vertical,0,bank.tracks,launcher.settled(time));
        if(s==0xb0 && v>0 && (n==Launcher.MODE || TrackButtons.isArrow(n)))trackVolume.invalidate();
        if(!launcher.session() && launcher.edits.deleteHeld() &&
                (TrackRemotes.index(s,n,v)>=0 || Mapping.drumControl(s,n,v))){
            clipEdit.cancel();trackEdits.invalidate();return;
        }
        if(sequence.melody.step>=0 && !launcher.session() &&
                (VolumeFollow.touch(s,n,v) || s==176 && (n==79 || n==Mapping.WHEEL || n==Mapping.CLICK))){
            dismissParameters();key.back();
            sequence.update(true,tracks.switching(time),time);
            if(s==176 && n==Mapping.WHEEL)sequence.chordControl(true,TransportControls.beats(v));
            else if(s!=176 || n==79)sequence.chordControl(false,s==176?VolumeFollow.delta(v):0);
            return;
        }
        // A held step keeps its encoders after a fine nudge, even before Shift comes up.
        if(controls.heldControl(sequence.holding(),launcher.session(),s,n,v)){
            dismissParameters();key.back();
            sequence.update(true,tracks.switching(time),time);
            if(s==176 && n==Mapping.WHEEL)sequence.wheel(TransportControls.beats(v),time);
            else if(s!=176 || n==79)sequence.volume(s==176?VolumeFollow.delta(v):0,time);
            return;
        }
        if(ready() && drumVolume.handle(s,n,v,controls.shifted(),!launcher.session() && !tracks.switching(time),kit,fine)){
            dismissParameters();key.back();return;
        }
        if(ready() && trackVolume.handle(s,n,v,controls.shifted(),fine)){
            arm.forget();dismissParameters();key.back();return;
        }
        if(arm.doubleTap(s,n,v,bank.vertical,0,bank.tracks,
            !launcher.mixDrums() && !controls.shifted() && !launcher.overview() && !launcher.muteDown() && !launcher.edits.held()
            && launcher.settled(time),time)){
            dismissParameters();return;
        }
        if(arm.held() && (s==0x90 || s==0xb0) && v>0){
            arm.cancelTap();
            if(launcher.session() && s==0x90 && n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT)return;
        }
        if(s==0xb0 && (n==SessionEdits.COPY || n==SessionEdits.DELETE)){
            boolean other=launcher.edits.held();
            launcher.edits.modifier(n,v);
            if(v>0 && trackEdits.selectorDown()){clipEdit.cancel();launcher.edits.cancel();trackEdits.invalidate();return;}
            if(v>0 && !other)trackEdits.begin(bank.tracks,trackEditReady(time) && !launcher.mixDrums()
                && !sequence.holding() && sequence.melody.step<0 && grid.heldCount()==0);
            if(!launcher.session()){
                if(v>0){
                    // A pad-first gesture must never become a bare clip delete.
                    boolean padFirst=n==SessionEdits.DELETE &&
                        (sequence.holding() || sequence.melody.step>=0 || grid.heldCount()>0 || sequence.chordPending());
                    boolean cancelPaste=n==SessionEdits.COPY && sequence.copyPending();
                    sequence.cancelEdits();dismissParameters();key.back();
                    if(padFirst){clipEdit.cancel();return;}
                    if(cancelPaste){
                        clipEdit.cancel();launcher.edits.cancel();sequence.copyCancelled(time);return;
                    }
                }
                clipEdit.tap(n,v>0,!controls.shifted() && !tracks.switching(time) &&
                    (v>0?!other:!launcher.edits.held()),time);
            }else clipEdit.cancel();
            if(v>0 && launcher.session())dismissParameters();
            return;
        }
        if((s==0x90 || s==0xb0) && v>0)clipEdit.cancel();
        if(s==0xb0 && v>0 && (n==Mapping.BACK || n==TransportControls.UNDO))launcher.edits.cancel();
        if(s==0xb0 && n==Mapping.MUTE){
            drumSwitch.modifier(v>0 && !launcher.session() && grid.drums() && !launcher.arm.held());
            boolean mixMute=launcher.muteButton(v,controls.shifted(),time);
            if((mixMute || drumSwitch.held()) && v>0){
                if(drumSwitch.held()){sequence.cancelEdits();key.back();}
                dismissParameters();
            }
            return;
        }
        if(s==0xb0 && n==79 && ready())volume.poll(time);
        if(s==0xb0 && n==Mapping.SHIFT && v>0){
            sequence.protectHold();
            if(sequence.melody.step>=0)sequence.melody.edit.touched=true;
        }
        if(s==176 && (n==Mapping.PLUS || n==Mapping.MINUS) && sequence.melody.step>=0 && !launcher.session()){
            refreshGrid();sequence.update(true,tracks.switching(time),time);
            sequence.transpose(n==Mapping.PLUS?1:-1,v>0,time);
            return;
        }
        if(s==176 && TrackButtons.isArrow(n) && sequence.melody.step>=0 && !launcher.session()){
            refreshGrid();sequence.update(true,tracks.switching(time),time);
            sequence.chordArrow(n==TrackButtons.LEFT?-1:1,v>0,controls.shifted(),time);
            return;
        }
        if(s==0xb0 && TrackButtons.isArrow(n) && sequence.holding() && !launcher.session()){
            refreshGrid();sequence.update(true,tracks.switching(time),time);
            sequence.arrow(n==TrackButtons.LEFT?-1:1,v>0,controls.shifted(),time);
            return;
        }
        if(s==0xb0 && v>0 && (n==Mapping.SHIFT && !sequence.holding() && sequence.melody.step<0 || n==Launcher.MODE || n==Mapping.PLUS ||
                n==Mapping.MINUS || n==Mapping.BACK || n==TransportControls.UNDO))sequence.cancelEdits();
        if((s==0x90 || s==0x80) && n>=MixSteps.FIRST && n<MixSteps.FIRST+MixSteps.COUNT
                && !launcher.session() && !controls.shifted() && grid.drums()){
            refreshGrid();
            sequence.update(true,tracks.switching(time),time);
            if(s==0x90 && v>0){dismissParameters();key.back();kit.focus.dismiss();}
        }
        sequence.copyModifier(launcher.edits.copyHeld(),launcher.edits.copyOnly());
        if(s==144 && v>0 && n>=MixSteps.FIRST && n<MixSteps.FIRST+16 && controls.shifted())sequence.cancelEdits();
        if(launcher.step(s,n,v,time,controls.shifted()?shortcuts:null)){
            if(!controls.shifted() && s==0x90 && v>0 && launcher.page().vertical)
                dismissParameters();
            if(controls.shifted() && !launcher.muteDown() && s==0x90 && v>0 && ShiftShortcuts.available(n-MixSteps.FIRST+1)){
                volume.dismiss();remotes.dismiss();launcher.dismiss();
            }
            return;
        }
        if(s==0xb0 && shortcuts.handle(n,v,controls.shifted(),time))return;
        if(s==0xb0 && n==Launcher.MODE){
            if(v>0){shortcuts.dismiss();drumSwitch.modifier(false);}
            switch(controls.noteSession(v,time)){
                case OVERVIEW -> openOverview(time);
                case VIEW -> launcher.toggleView();
                case PADS -> {launcher.togglePads(time);dismissParameters();key.back();}
                case NONE -> {}
            }
            return;
        }
        if(launcher.overview()){
            if(s==0xb0 && (n==Mapping.BACK || TrackButtons.isArrow(n) || n==Mapping.PLUS || n==Mapping.MINUS)){
                if(v>0){
                    if(n==Mapping.BACK)launcher.exitOverview();
                    else launcher.mapPage(n);
                }
                return;
            }
            if((s==0xb0 && (TrackButtons.slot(n)>=0 || n==Mapping.WHEEL || n==Mapping.CLICK))
                    || TrackRemotes.index(s,n,v)>=0)return;
        }
        if(launcher.session()){
            if(s==176 && n==Mapping.WHEEL && controls.shifted()){
                dismissParameters();trackVolume.invalidate();launcher.arm.forget();
                launcher.moveTracks(TransportControls.beats(v),time);
                return;
            }
            int rows=SceneScroll.wheelRows(s,n,v,controls.shifted(),launcher.page().vertical);
            if(rows!=0){
                dismissParameters();
                launcher.scrollRows(rows,time);
                return;
            }
            if(launcher.page().vertical && s==0xb0 && TrackButtons.slot(n)>=0 && v>0)dismissParameters();
            if(n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT && (s==0x90 || s==0x80 || s==0xa0)){
                if(s==0x90 && v>0)dismissParameters();
                launcher.pad(s,n-PadGrid.FIRST,v,time,controls.shifted());return;
            }
            int direction=s==0xb0?SceneScroll.pageDirection(n,launcher.page().vertical):0;
            if(direction!=0){
                if(v>0){dismissParameters();launcher.scrollScenes(direction,time);}
                return;
            }
            if(s==0xb0 && (n==Mapping.BACK || n==Mapping.CLICK)){
                if(v>0){dismissParameters();key.back();}
                return;
            }
            if(launcher.encoder(s,n,v,time,tracks,controls.shifted(),fine)){volume.dismiss();remotes.dismiss();shortcuts.dismiss();return;}
        }
        if(s==176 && v>0 && !launcher.session() && !controls.shifted() &&
                key.focus()==KeySync.Focus.FOLLOW && !sequence.holding()){
            var nav=remotes.nav;
            if(n==Mapping.BACK && nav.active()){
                remotes.back();dismissParameters();return;
            }
            if(n==Mapping.WHEEL || (n==Mapping.CLICK && nav.active())){
                if(!tracks.switching(time) && !launcher.arm.held() && !launcher.edits.held() && !wheelGesture.muted()){
                    dismissParameters();kit.focus.clear();
                    if(n==Mapping.WHEEL)nav.turn(TransportControls.beats(v),time);
                    else nav.click(false,time);
                }
                return;
            }
        }
        if(s==0xb0 && transport.handle(n,v,controls.shifted(),now()))return;
        if(s==176 && TrackButtons.isArrow(n) && controls.shifted() && pageMode()){
            if(v>0 && !tracks.switching(time) && !launcher.arm.held() && !launcher.muteDown() && !launcher.edits.held()){
                dismissParameters();key.back();
                remotes.changePage(n==TrackButtons.LEFT?-1:1,time);
            }
            return;
        }
        if(s==0xb0 && TrackButtons.isArrow(n) && !launcher.session() && !controls.shifted() && sequence.manualMode()){
            if(v>0){
                dismissParameters();key.back();
                if(plainSequencer(time)){
                    arrows.press(n,time,tracks.selectedId(),bank,grid.drums());
                }
            }
            return;
        }
        if(s==0xb0 && bank.vertical && !launcher.session() && TrackButtons.slot(n)>=0 && v>0){
            clipEdit.cancel();dismissParameters();
        }
        if(s==0xb0 && tracks.handle(n,v,now(),grid::silence))return;
        if(s==0xb0 && TrackRemotes.index(s,n,v)>=0 && tracks.switching(now()))return;
        if(ready() && remotes.handle(s,n,v,now(),controls.shifted(),fine)){
            volume.dismiss();shortcuts.dismiss();key.back();return;
        }
        if(ready() && volume.handle(s,n,v,controls.shifted(),fine)){
            if(volume.visible()){shortcuts.dismiss();key.back();}
            return;
        }
        if(n>=PadGrid.FIRST && n<PadGrid.FIRST+PadGrid.COUNT &&
                (s==0x90 || s==0x80 || s==0xa0)){
            int pad=n-PadGrid.FIRST;
            boolean down=s==144 && v>0;
            if(!down && s!=160 && pad<16)sequence.melody.up(pad);
            if(grid.split() && pad>=16){
                if(s==160)return;
                if(down){
                    dismissParameters();key.back();clipEdit.cancel();
                    if(launcher.muteDown() || launcher.arm.held() || loop.active())return;
                    boolean copy=launcher.edits.copyOnly() && !controls.shifted();
                    if(launcher.edits.held() && !copy)return;
                    // Consume this gesture even if the cursor changes during update.
                    if(copy || sequence.chordPending()){
                        sequence.update(true,tracks.switching(time),time);
                        sequence.copyChord(MelodicSteps.index(pad),copy,time);
                        return;
                    }
                }
                sequence.update(true,tracks.switching(time),time);
                sequence.melodicStep(MelodicSteps.index(pad),down,time);
                return;
            }
            if(s==0x90 && v>0){
                if(tracks.switching(time))return;
                if(grid.split()){
                    dismissParameters();key.back();
                    sequence.update(true,false,time);
                    sequence.melody.play(pad,grid.pitch(pad),grid.fullVelocity()?127:v);
                    if(sequence.melody.step>=0)return;
                }
                refreshGrid();
                if(grid.drums() && grid.pitch(n-PadGrid.FIRST)>=0){
                    sequence.update(true,false,time);
                    kit.focus.dismiss();
                    drumVolume.press(n-PadGrid.FIRST,kit);
                    sequence.hit(grid.pitch(n-PadGrid.FIRST),v);
                    volume.dismiss();remotes.dismiss();
                }
            }
            grid.accept(s,n,v);
            if(s!=0xa0)lights.show(grid,true,controls.shifted());
        }else if(s==0xb0 && (ready() || n==Mapping.MINUS || n==Mapping.PLUS || n==Mapping.SHIFT)){
            if(v>0 && (n==Mapping.BACK || n==Mapping.PLUS || n==Mapping.MINUS || n==Mapping.CLICK))
                dismissParameters();
            controls.handle(key,grid,s,n,v,now());
        }
    }
    private boolean ready(){return active && live.ready();}
    private static long now(){return System.nanoTime()/1_000_000L;}
    private SlotSelection.Face feedback(long time,boolean editingKey){
        var warning=launcher.bankWarning(time);
        if(warning!=null)return warning;
        if(bankNotice!=null && time<bankUntil)return bankNotice;
        var pageNotice=remotes.pageFace(time);
        if(pageNotice!=null)return pageNotice;
        if(arrange.face(time)!=null)return arrange.face(time);
        if(trackEdits.face(time)!=null)return trackEdits.face(time);
        var armFace=launcher.mixerFace(controls.shifted());
        if(armFace==null)armFace=launcher.arm.face(time,launcher.page().vertical);
        var drumNotice=drumSwitch.face(time);
        if(drumNotice!=null && !launcher.session() && grid.drums())armFace=drumNotice;
        if(armFace==null)armFace=remotes.drumFace(time);
        String clear=launcher.drumClear(time);
        if(armFace==null && !clear.isEmpty())armFace=new SlotSelection.Face(launcher.page().vertical?"MIX":"ARRANGE",clear,"ALL TRACKS","");
        var deviceFace=remotes.deviceFace(time);
        if(deviceFace!=null && !launcher.session())armFace=deviceFace;

        var notice=OledNotice.priority(capture.face(time),armFace,take.face(time),clipEdit.face(time));
        if(notice!=null)return notice;
        if(!editingKey && dub.face(time)!=null)return dub.face(time);
        return launcher.session() && !editingKey?launcher.selectedSlot(time):null;
    }
    private final Recovery mousePoll=new Recovery("Mouse",this::logFailure);
    private final Recovery controllerPoll=new Recovery("Controller",this::logFailure);
    private void logFailure(String text){host.errorln("Bitwig Move Studio | "+text);}
    private void abortPending(){
        Recovery.cleanup(this::logFailure,arrows::reset,sequence::abortPending,clipEdit::cancel,
            capture::reset,take::reset,trackEdits::reset,launcher::abortPending,
            ()->arrange.update(now(),false,false),dub::close,shortcuts.repeat::stop,grid::silence);
    }
    private void tick(){
        if(!active)return;
        controllerPoll.poll(40,this::updateController,this::abortPending,
            delay->{if(active)host.scheduleTask(this::tick,delay);});
    }
    private void updateController(){
        if(!ready()){key.back();shortcuts.reset();}
        if(!live.ready()){launcher.peek.reset();trackEdits.reset();shortcuts.repeat.stop();controls.reset();drumSwitch.reset();launcher.arm.reset();trackVolume.reset();take.reset();clipEdit.cancel();grid.silence();}
        if(controls.heldMode(now()))openOverview(now());
        shortcuts.repeat.update();
        if(live.ready())capture.update(now());else capture.reset();
        clipEdit.advance(now());
        take.update(now());
        dub.update(now(),live.ready());
        arrange.update(now(),live.ready(),canReturn(now()));
        refreshGrid();
        sequence.update(live.ready() && !launcher.session(),tracks.switching(now()),now());
        if(!live.ready())loopDown=false;
        if(!live.ready() || tracks.switching(now()) || launcher.session())loop.close();
        else loop.sync(now());
        if(!live.ready()){arrows.reset();requestedBank=-1;bankNotice=null;}
        else {confirmArrow(now());advanceArrow(now(),false);}
        transport.clipButton=!launcher.session();
        transport.loopEditor=loop.active();
        transport.update(now(),dub.active() || launcher.recording() || take.recording(),controls.shifted());
        if(++beat>=6){beat=0;live.keepAwake();}
        volume.update();
        if(volume.visible()){shortcuts.dismiss();key.back();remotes.dismiss();launcher.dismiss();}
        if(!live.ready() || launcher.session() || tracks.switching(now()))remotes.nav.reset();
        if(!live.ready() || launcher.session())wheelGesture.reset();
        remotes.update(now(),pageMode() && live.ready() && !launcher.overview());fine.update();
        highlights.update(pageMode() && !launcher.overview()?remotes.parameters():null,volume.pinnedParameter());
        ClipWindow prior=launcher.page();
        boolean shifted=controls.shifted();
        boolean editing=launcher.edits.held();
        boolean blocked=launcher.arm.held() || launcher.peek.visible() ||
            (launcher.edits.deleteHeld() && !launcher.session() && grid.drums() && !loop.active());
        boolean canEdit=shifted && !blocked && !launcher.overview() && !editing && !tracks.switching(now());
        shortcuts.context(blocked,editing && prior.vertical && !launcher.mixDrums(),
            canEdit && take.available(),canEdit && clipEdit.editable(),canEdit && sequence.quantisable(clipEdit));
        launcher.update(live.ready(),now(),lights,shifted?shortcuts:null);
        if(prior!=launcher.page()){
            if(arrows.pending()){arrowInfo+=" layout changed";traceArrow();}
            arrows.cancel();bankNotice=null;launcher.arm.forget();trackVolume.invalidate();dismissParameters();
        }
        tracks.update(live.ready(),now(),highlights.bankShown()?remotes.assignedMask():0);
        boolean knob=remotes.visible(),mix=launcher.visible();
        Readout shortcut=shortcuts.readout(now());
        boolean editingKey=shortcuts.keyPage();
        var edit=sequence.editor(now());
        if(edit!=null){
            shortcut=edit.display(sequence.face().drum());
            editingKey=false;
        }
        String caption=edit!=null?edit.title():shortcut!=null?shortcuts.title():
            FineAdjust.title(mix?launcher.title():knob?remotes.title():null,controls.shifted(),
                mix || (knob?remotes.continuous():volume.visible() && volume.continuous()));
        var chord=sequence.chordDisplay(now());
        if(chord!=null && !launcher.session()){
            shortcut=chord;caption=sequence.chordTitle();editingKey=false;
        }
        var drumLevel=edit!=null || launcher.session()?null:drumVolume.readout(kit);
        boolean fader=chord==null && edit==null && trackVolume.visible();
        if(fader)caption=FineAdjust.title(trackVolume.title(),controls.shifted(),true);
        if(drumLevel!=null)caption=FineAdjust.title("DRUM VOLUME",controls.shifted(),true);
        long frameTime=now();
        if(display!=null && live.ready()){
            if(launcher.peek.visible()){
                display.render(key.view(),key.focus(),grid.header(),null,false,null,null,null,null,launcher.peekFace(),null);
            }else if(loop.active()){
                display.render(key.view(),key.focus(),grid.header(),null,false,null,null,transport.notice(now()),null,null,loop.face());
            }else display.render(key.view(),key.focus(),grid.header(),editingKey?grid.layout():null,
                drumLevel!=null || fader || !editingKey && (shortcut!=null || mix || knob || volume.visible()),
                drumLevel!=null?drumLevel:fader?trackVolume.readout():shortcut!=null?shortcut:mix?launcher.readout():knob?remotes.readout():volume.readout(),
                caption,loop.notice(now())!=null?loop.notice(now()):transport.notice(now()),
                launcher.session() && !editingKey?launcher.resting():null,
                feedback(frameTime,editingKey),
                key.focus()==KeySync.Focus.FOLLOW && !editingKey && shortcut==null && !mix && !knob && !volume.visible()
                    ?sequence.face():null);
        }
        if(!launcher.session())lights.show(grid,live.ready(),controls.shifted());
        if(live.ready()){
            lights.led(MidiCapture.CC,capture.light());
            lights.led(Mapping.BACK,backLamp(frameTime));
            lights.led(TrackButtons.LEFT,arrowLamp(-1,frameTime));
            lights.led(TrackButtons.RIGHT,arrowLamp(1,frameTime));
        }
        if(live.ready())shortcuts.icons(lights,controls.shifted(),launcher.muteDown() || drumSwitch.held());
        String status=shortcuts.summary();
        if(!status.equals(lastStatus)){shortcutStatus.set(status);lastStatus=status;}
        String instruction=switch(key.focus()){
            case FOLLOW -> "Click to edit";
            case ROOT -> "Editing root | click for scale";
            case SCALE -> editingKey?"Editing scale | click for pads":"Editing scale | click for root";
            case PADS -> "Editing pads | click for root";
        };
        String signature=key.view().title()+"/"+instruction+"/"+project.details()+"/"+link+"/"+screen;
        if(!signature.equals(last)){
            last=signature;
            version.set(MoveStudio.VERSION);
            current.set(key.view().title());mode.set(instruction);
            // Preferences can restore the previous session after init.
            if(arrowCount==0)bankStatus.set("Ready "+MoveStudio.VERSION);
            midi.set(link);usb.set(screen);details.set(project.details());
        }
        String span=grid.offset()+"   "+grid.span();
        String hit=grid.lastHit()+"   held "+grid.heldCount();
        if(!(span+hit).equals(lastGrid)){
            range.set(span);activity.set(hit);lastGrid=span+hit;
        }
        StringBuilder audible=new StringBuilder();
        for(Object obj:playing.get()){
            if(obj instanceof PlayingNote note && audible.length()<31)
                audible.append(PadGrid.note(note.pitch())).append(" ");
        }
        String shown=audible.length()==0?"No notes active":audible.toString().trim();
        if(!shown.equals(lastTrack)){trackNotes.set(shown);lastTrack=shown;}
    }
    public void flush(){}
    public void exit(){
        active=false;
        Recovery.cleanup(this::logFailure,
            ()->{if(display!=null)display.close();},
            ()->{if(dub!=null)dub.close();},
            ()->{if(shortcuts!=null && shortcuts.repeat!=null)shortcuts.repeat.stop();},
            ()->{if(grid!=null)grid.silence();},
            ()->{if(launcher!=null)launcher.close();},
            ()->{if(kit!=null)kit.close();},
            ()->{if(volume!=null)volume.close();},
            ()->{if(highlights!=null)highlights.close();},
            ()->{if(lights!=null)lights.clear();},
            ()->{if(tracks!=null)tracks.clear();},
            ()->{if(transport!=null)transport.clear();},
            ()->{if(live!=null)live.close();});
    }
}
