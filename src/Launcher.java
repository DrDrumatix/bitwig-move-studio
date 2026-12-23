package movestudio;

import com.bitwig.extension.controller.api.*;

/** The visible bank is the sole source of pad coordinates, track selection and lamps. */
final class Launcher {
    static final int MODE=50;
    private final ClipWindow arrange,mix;
    private final SceneRows rows;
    final Retrigger retrigger;
    final TrackArm arm=new TrackArm();
    final SessionEdits edits=new SessionEdits();
    private final SessionOverview map;
    private final SceneScroll scroll=new SceneScroll();
    private final MixSteps steps;
    private final SlotSelection selection;
    private final MixSteps.Lane sequence;
    ClipLoop loop;
    private boolean looping(){return loop!=null && loop.active();}
    private ClipWindow active;
    private final Application app;
    private final StringValue layout;
    private final PadGrid notes;
    private final SettableStringValue overview,action,restartStatus;
    private long restartCheck;
    private String before;
    private ClipWindow restartPage;
    private final ClipLauncherSlot[] held=new ClipLauncherSlot[32];
    private boolean session,recordReady,recordHeld;
    private final BooleanValue arranger;
    private final Transport transport;
    private int knob=-1;
    private long settle,alertUntil;
    private String last="",recent="Ready";
    Launcher(ControllerHost host,Application app,Preferences prefs,PadGrid notes,Transport timeline,
            MixSteps.Lane sequence,CursorTrack cursor,LauncherCursorSlot focus,MixSteps.Selector selector){
        this.sequence=sequence;
        retrigger=new Retrigger(host);
        this.notes=notes;
        this.app=app;
        transport=timeline;
        transport.isPlaying().markInterested();
        arranger=timeline.isArrangerRecordEnabled();arranger.markInterested();
        layout=app.panelLayout();layout.markInterested();
        arrange=new ClipWindow(host,false);mix=new ClipWindow(host,true);
        rows=new SceneRows(mix);map=new SessionOverview(host);
        cursor.name().markInterested();
        steps=new MixSteps(mix.tracks,host.getMidiOutPort(0),cursor,selector,host.getProject());
        steps.arm=arm;
        for(Track t:arrange.tracks){
            t.mute().markInterested();t.solo().markInterested();
        }
        selection=new SlotSelection(focus,selector);
        active=arrange;
        overview=Controller.field(prefs,"6  Launcher","Layout");
        action=Controller.field(prefs,"6  Launcher","Last pad");
        restartStatus=Controller.field(prefs,"6  Launcher","Shift + Play");
        for(var window:new ClipWindow[]{mix,arrange})
            for(Track t:window.tracks)t.launcherClipProgress().markInterested();
        for(var window:new ClipWindow[]{mix,arrange})for(Track t:window.tracks){
            Parameter v=t.volume();
            v.value().markInterested();v.value().displayedValue().markInterested();
        }
    }
    boolean recordingInBank(){
        for(var slot:active.cells)if(SessionEdits.busy(slot))return true;
        return false;
    }
    // Snapshot playback, without using the visible tracks to decide which clips to launch.
    private String playback(){
        var text=new StringBuilder(transport.isPlaying().get()?
            String.format(java.util.Locale.ROOT,"%.1f",transport.playPosition().get()):"Stopped");
        for(var track:restartPage.tracks){
            if(track.exists().get() && track.isLauncherActive().get() && !track.isStopped().get()){
                text.append("/").append(Math.round(track.launcherClipProgress().get()*100));
                if(text.length()>=10)break;
            }
        }
        return text.toString();
    }
    void beforeRestart(long now){
        restartPage=active;
        before=playback();restartCheck=now+230;
    }
    ClipWindow page(){return active;}
    boolean session(){return session;}
    void dismiss(){knob=-1;selection.dismiss();}
    boolean visible(){return knob>=0;}
    static String otherView(String current){
        return Application.PANEL_LAYOUT_MIX.equals(current)
            ?Application.PANEL_LAYOUT_ARRANGE:Application.PANEL_LAYOUT_MIX;
    }
    void toggleView(){
        // orient() follows Bitwig's confirmed layout, including changes made with Tab.
        app.setPanelLayout(otherView(layout.get()));
    }
    boolean overview(){return map.open();}
    void enterOverview(long now){
        if(!session)togglePads(now);
        orient(now);releaseAll();dismiss();scroll.reset();steps.cancelMute();
        horizontal.reset();map.enter(active);
    }
    void exitOverview(){map.close();}
    void mapPage(int cc){map.navigate(cc);}
    void togglePads(long now){
        if(map.open()){map.close();return;}
        steps.cancelMute();
        notes.silence();releaseAll();dismiss();selection.reset();session=!session;
        alertUntil=0;recordReady=false;recordHeld=false;recent="Ready";orient(now);
    }
    boolean recording(){return session && recordReady && !arranger.get();}
    void recordButton(int v){
        if(v!=0 && !recordHeld){alertUntil=0;recordReady=!arranger.get() && !recordReady;dismiss();}
        recordHeld=v!=0;
    }
    enum Intent { LAUNCH, RECORD, STOP, IDLE, UNARMED, WAIT, ARRANGER }
    static Intent intent(boolean occupied,boolean queued,boolean ready,boolean armed,boolean playing,boolean arranger){
        if(queued)return Intent.WAIT;
        if(arranger && (occupied || ready))return Intent.ARRANGER;
        if(occupied)return Intent.LAUNCH;
        if(ready)return armed?Intent.RECORD:Intent.UNARMED;
        return playing?Intent.STOP:Intent.IDLE;
    }
    void orient(long now){
        ClipWindow next=Application.PANEL_LAYOUT_MIX.equals(layout.get())?mix:arrange;
        if(next==active)return;
        steps.cancelMute();
        releaseAll();dismiss();scroll.reset();
        int scene=active.firstScene();
        active.bank.setShouldShowClipLauncherFeedback(false);
        active=next;horizontal.reset();
        active.bank.setShouldShowClipLauncherFeedback(true);
        int first=scene/active.depth*active.depth;
        if(active.vertical)first=SceneScroll.clamp(first,active.bank.sceneBank().itemCount().get(),active.depth);
        if(active.firstScene()!=first || !active.bankConfirmed())active.requestScenes(first,now);
        settle=now+90;
        if(map.open())map.enter(active);
    }
    private void release(int i){
        if(held[i]!=null){held[i].launchRelease();held[i]=null;}
    }
    void releaseAll(){
        edits.cancel();rows.releaseAll();
        for(int i=0;i<held.length;i++)release(i);
    }
    boolean layoutMatches(){return active.vertical==Application.PANEL_LAYOUT_MIX.equals(layout.get());}
    boolean editBankReady(long now){return settled(now) && !scroll.pending(now) && layoutMatches();}
    private long bankWarning;
    SlotSelection.Face bankWarning(long now){
        return now<bankWarning?new SlotSelection.Face("LAUNCHER","CHECK BANK","NO ACTION","RETRY NAVIGATION"):null;
    }
    boolean settled(long now){
        boolean ok=active.bankConfirmed();
        if(!ok && active.timedOut(now))bankWarning=OledNotice.expires(now);
        if(ok)bankWarning=0;
        return ok && now>=settle && !horizontal.pending(now) && !scroll.pending(now);
    }
    final TrackPeek peek=new TrackPeek();
    boolean canPeek(){
        return mixDrums() && !looping() && !steps.anyStepDown() && !arm.held() &&
            !muteDown() && !edits.held() && Application.PANEL_LAYOUT_MIX.equals(layout.get());
    }
    void updatePeek(long now){
        if(!peek.down())return;
        // Selecting a melodic track can change the pad layout during this hold.
        if(active!=mix || session || looping() || !Application.PANEL_LAYOUT_MIX.equals(layout.get())
                || (!peek.visible() && !notes.drums()))peek.cancel();
        peek.advance(now);
    }
    boolean peekStep(int status,int note,int value,long now,boolean stable){
        updatePeek(now);
        var edge=peek.step(status,note,value,now);
        if(edge==TrackPeek.Edge.PRESS && stable && settled(now))
            steps.selectOrStop(note-MixSteps.FIRST,now);
        return edge!=TrackPeek.Edge.PASS;
    }
    SlotSelection.Face peekFace(){
        if(!peek.visible())return null;
        int first=mix.start(),end=Math.min(first+mix.width,mix.bank.itemCount().get());
        return new SlotSelection.Face("MIX  "+(first+1)+"-"+end,"TRACK SELECT",steps.selectedLabel(),"ODD SELECT  EVEN STOP");
    }
    boolean overviewBank(int dir){return map.canBank(dir);}
    boolean mixDrums(){return active==mix && !session && notes.drums();}
    private MixSteps.Lane lane(){return looping()?loop:!session && notes.drums()?sequence:null;}
    boolean arrangeMixer(){return active==arrange && steps.mixerHeld();}
    int sideLight(Track t){return steps.sideLight(t);}
    boolean sideMute(int s,int n,int v,boolean shifted,boolean stable,long now){
        return steps.side(s,n,v,arrange.tracks,active==arrange,
            stable && settled(now) && !arm.held() && !edits.held() && !map.open()
            && Application.PANEL_LAYOUT_ARRANGE.equals(layout.get()),shifted);
    }
    String drumClear(long now){return mixDrums() || active==arrange?steps.message(now):"";}
    void padChord(){steps.padChord();}
    SlotSelection.Face mixerFace(boolean shifted){return steps.mixerFace(active==mix,shifted);}
    boolean muteDown(){return steps.muteDown();}
    boolean muteButton(int velocity,boolean shift,long now){
        if(active==arrange ? !Application.PANEL_LAYOUT_ARRANGE.equals(layout.get()) || map.open() || looping() || edits.held()
                : !Application.PANEL_LAYOUT_MIX.equals(layout.get())){
            steps.cancelMute();
            return false;
        }
        if(velocity>0 && arm.held())return false;
        steps.muteButton(velocity>0,shift,now);
        return true;
    }
    boolean step(int status,int note,int velocity,long now,ShiftShortcuts shifted){
        if(status==0xb0 && note==Mapping.SHIFT && velocity>0)steps.shiftPressed();
        // Delete is not a drum step toggle. Never create a hit or a clip here.
        if(edits.deleteHeld() && !session && notes.drums() && !looping()
                && status==144 && velocity>0 && note>=MixSteps.FIRST && note<MixSteps.FIRST+16)return true;
        return steps.handle(status,note,velocity,active==mix && settled(now)
            && Application.PANEL_LAYOUT_MIX.equals(layout.get()),shifted,now,lane());
    }
    void abortPending(){edits.cancel();steps.cancelMute();arm.reset();peek.reset();}
    void close(){try{releaseAll();}finally{steps.clear();}}
    int rowLamp(int row,long now){
        return map.open()?0:rows.lamp(row,(now/220)%2==0,transport.isPlaying().get());
    }
    String rowLabel(int row){return rows.loaded(row)?rows.label(row):"-";}
    void scene(int row,int value,long now){
        if(value==0){edits.sceneEdge(row,false);rows.release(row);return;}
        if(!edits.sceneEdge(row,true))return;
        if(map.open() || !active.vertical || !Application.PANEL_LAYOUT_MIX.equals(layout.get()) || !settled(now) || scroll.pending(now))return;
        if(edits.held()){
            if(!session)return;
            boolean busy=false;
            for(int c=0;c<mix.width;c++)busy|=SessionEdits.busy(mix.cells[SceneRows.pad(row,c)]);
            edits.scene(mix.bank.sceneBank().getScene(row),rows.label(row),busy?"RECORDING":retrigger.sceneBlock(mix.firstScene()+row),now);
            settle=now+160;return;
        }
        if(arranger.get() && !transport.isPlaying().get()){
            recent="Arranger Record on";return;
        }
        if(rows.press(row))recent=rows.label(row)+" Launch";
    }
    private final SceneScroll horizontal=new SceneScroll();
    void moveTracks(int delta,long now){
        if(!session || map.open() || delta==0)return;
        int count=active.bank.itemCount().get(),start=active.start();
        // An arrow or Overview can land on a short final page. Back out one column per click.
        int depth=Math.max(1,Math.min(active.width,count-start));
        int next=horizontal.move(start,count,depth,delta,now);
        if(next>=0)requestTracks(next,now);
    }
    void scrollTracks(int first,long now){
        horizontal.reset();
        requestTracks(first,now);
    }
    private void requestTracks(int first,long now){
        arm.forget();
        releaseAll();dismiss();settle=now+90;
        active.requestBank(first,now);
    }
    void scrollScenes(int direction,long now){
        if(active.vertical){scrollRows(direction*active.depth,now);return;}
        int next=active.firstScene()+direction*active.depth;
        if(next<0 || next>=active.bank.sceneBank().itemCount().get())return;
        releaseAll();dismiss();settle=now+90;
        active.requestScenes(next,now);
    }
    void scrollRows(int delta,long now){
        if(!session || active!=mix || !Application.PANEL_LAYOUT_MIX.equals(layout.get()))return;
        SceneBank bank=mix.bank.sceneBank();
        int next=scroll.move(mix.firstScene(),bank.itemCount().get(),mix.depth,delta,now);
        if(next<0)return;
        releaseAll();dismiss();
        mix.requestScenes(next,now);
    }
    void pad(int status,int i,int velocity,long now,boolean shifted){
        SlotSelection.Edge edge=selection.edge(status,i,velocity,shifted,now);
        if(edge==SlotSelection.Edge.IGNORE)return;
        if(edge==SlotSelection.Edge.RELEASE){release(i);return;}
        orient(now);
        if(held[i]!=null || !map.open() && !settled(now)){if(edits.held())edits.cancel();return;}
        if(map.open()){
            if(edits.held())return;
            var b=map.target(i);
            if(b==null)return;
            map.close();releaseAll();dismiss();scroll.reset();settle=now+120;
            active.requestBank(b.track(),now);
            active.requestScenes(b.scene(),now);
            recent="Bank T"+(b.track()+1)+" S"+(b.scene()+1);
            return;
        }
        if(!active.valid(i))return;
        if(!active.addressed(i)){edits.cancel();bankWarning=OledNotice.expires(now);return;}
        int row=ClipWindow.track(i,active.vertical);
        int scene=ClipWindow.scene(i,active.vertical);
        Track track=active.tracks[row];ClipLauncherSlot slot=active.cells[i];
        String where="T"+(1+active.start()+row)+" S"+(1+active.firstScene()+scene);
        alertUntil=0;
        if(edits.held()){edits.pad(slot,where,track,now);return;}
        if(edge==SlotSelection.Edge.SELECT){
            selection.select(i,row,active.firstScene()+scene,track.channelId().get(),where,slot,now);
            recent=where+" Selecting";
            return;
        }
        boolean playing=MixSteps.canStop(track);
        switch(intent(slot.hasContent().get() || slot.isRecording().get(),slot.isRecordingQueued().get(),
                      recording(),track.arm().get(),playing,arranger.get() && !transport.isPlaying().get())){
            case LAUNCH -> {held[i]=slot;slot.launch();recent=where+" Launch "+slot.name().get();}
            case RECORD -> {
                slot.record();
                if(!transport.isPlaying().get())transport.play();
                recent=where+" Record";
            }
            case ARRANGER -> recent=where+" Arranger Record on";
            case STOP -> {track.stop();recent=where+" Stop";}
            case IDLE -> recent=where+" Empty";
            case UNARMED -> {recent=where+" Arm track first";alertUntil=OledNotice.expires(now);}
            case WAIT -> recent=where+" Record queued";
        }
    }
    SlotSelection.Face selectedSlot(long now){
        if(edits.face(now)!=null)return edits.face(now);
        return selection.face(now,arranger.get()?"ARRANGER REC ON":recording()?"CLIP REC READY":
            active.vertical?"SESSION MIX":"SESSION ARRANGE");
    }
    boolean encoder(int status,int cc,int v,long now,TrackButtons tracks,boolean shift,FineAdjust fine){
        if(!active.vertical)return false;
        int i=TrackRemotes.index(status,cc,v);
        if(i<0)return false;
        if(!settled(now))return true;
        selection.dismiss();
        knob=i;
        Track t=active.tracks[i];
        tracks.select(i,now,notes::silence);
        if(status==0xb0 && settled(now) && t.exists().get())
            fine.apply(t.volume().value(),0,VolumeFollow.increment(v,0),shift,"Mix K"+(i+1));
        return true;
    }
    String title(){return "K"+(knob+1)+"  TRACK "+(active.start()+knob+1);}
    Readout readout(){
        Track t=active.tracks[knob];
        if(!t.exists().get())return new Readout("NO TRACK","-",0);
        SettableRangedValue p=t.volume().value();
        return Readout.from(t.name().get(),p.displayedValue().get(),p.get());
    }
    private SessionView resting;
    SessionView resting(){return resting;}
    SessionView summary(long now){
        if(map.open())return map.summary();
        String range=SessionView.bounds(active.start(),active.width,active.bank.itemCount().get(),
            active.firstScene(),active.depth,active.bank.sceneBank().itemCount().get());
        String feedback=steps.message(now);
        String hint=arranger.get()?"ARRANGER REC ON":now<alertUntil?"ARM TRACK FIRST":recording()?"CLIP REC READY":
            !feedback.isEmpty()?feedback:active.vertical?"WHEEL ROW  +/- PAGE":"+/- SCENES";
        boolean stable=layoutMatches() && now>=settle && !horizontal.pending(now) && !scroll.pending(now)
            && active.bankAligned();
        return new SessionView(active.vertical?"MIX":"ARRANGE",range,hint,stable?active.selectedAddress():"");
    }
    void update(boolean online,long now,PadLights lights,ShiftShortcuts shifted){
        if(restartCheck!=0 && now>=restartCheck){
            restartStatus.set(Readout.fit(before+">"+playback(),78));restartCheck=0;
        }
        if(!online){peek.reset();edits.reset();map.close();scroll.reset();selection.reset();steps.update(false,false);recordHeld=recordReady=false;releaseAll();lights.show(notes,false,false);return;}
        if(arranger.get())recordReady=false;
        orient(now);
        horizontal.confirm(active.start(),now);
        if(active==mix){
            int edge=scroll.confirm(mix.firstScene(),now);
            if(edge>=0)rows.reveal(edge);
        }
        updatePeek(now);
        steps.advanceMute(now);
        arm.update(now,active==mix);
        steps.update(true,active==mix,shifted,(peek.visible() || mixDrums() && arm.held())?null:lane(),(now/220)%2==0,active==arrange);
        lights.led(MODE,session?120:0);
        if(map.open())map.show(lights,transport.isPlaying().get(),now);
        else if(session)lights.session(active,now,recording(),transport.isPlaying().get());
        SlotSelection.Face slot=session?selectedSlot(now):null;
        if(slot!=null)recent=slot.where()+" "+slot.name();
        resting=session?summary(now):null;
        String text=session?resting.diagnostic():layout.get()+" NOTES";
        if(!(text+recent).equals(last)){
            last=text+recent;overview.set(Readout.fit(text,75));action.set(Readout.fit(recent,75));
        }
    }
    void dismissNotice(){alertUntil=0;arm.dismissNotice();steps.dismissNotice();edits.dismissNotice();}
    void diagnostics(DiagnosticPanel panel){panel.include(overview,action,restartStatus);}
}
