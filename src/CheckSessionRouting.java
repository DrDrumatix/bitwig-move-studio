package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;

/** Exercise Launcher.pad through the production banks. Reject any unexpected writes. */
final class CheckSessionRouting {
    private boolean mix,content,testing;
    private final int[] lamps=new int[16];
    private int toggles;
    private boolean mixerTest;
    private void heldArrow(boolean vertical){
        mix=vertical;
        var h=proxy(ControllerHost.class,"host",0);
        var t=proxy(CursorTrack.class,"cursor",0);
        var l=new Launcher(h,h.createApplication(),h.getPreferences(),new PadGrid((_,_,_)->{}),
            h.createTransport(),null,t,h.createLauncherCursorSlot(),(i,_)->column=i);
        l.orient(0);
        var keys=new TrackButtons(h,t,h.getPreferences(),l);
        var g=new BankGesture();
        var w=l.page();
        l.scrollTracks(0,100);
        // Delay the acknowledgement of a scene change without changing tracks.
        w.requestScenes(4,110);
        g.press(63,120,"kit",w,true);
        assert !g.interrupt(144,0,127);
        assert g.route(520,false,true,"kit",l,true)==BankGesture.Action.NONE && g.pending();
        sceneStart=4;
        assert g.route(560,false,true,"kit",l,true)==BankGesture.Action.NONE && g.pending();
        cellStart=4;
        assert g.route(600,false,true,"kit",l,true)==BankGesture.Action.BANK;
        assert keys.bank(g.button(),600)==w.width;
        assert g.route(700,true,true,"kit",l,true)==BankGesture.Action.NONE;
        assert moves.equals(java.util.List.of(0,4,w.width));
        System.out.println("PASS: "+(mix?"Mix":"Arrange")+" hold waits for scene and slot feedback, then requests one bank");
        g.press(63,800,"kit",w,false);
        assert g.route(1200,true,true,"kit",l,false)==BankGesture.Action.RETRY;
        bankStart=w.width;
        assert g.route(1300,false,true,"kit",l,false)==BankGesture.Action.NONE && !g.pending();
        assert l.settled(1350);
        g.press(62,1400,"kit",w,false);
        mix=!mix;
        assert g.route(1800,false,true,"kit",l,false)==BankGesture.Action.NONE && !g.pending();
        mix=vertical;
        g.reset();g.press(62,1900,"kit",w,false);
        assert g.route(2300,true,true,"kit",l,false)==BankGesture.Action.BANK;
        assert keys.bank(62,2300)==0;
        System.out.println("PASS: release while blocked, layout invalidation, fresh Split hold and reverse bank");
    }
    private void checkBanks(boolean vertical){
        mix=vertical;trackCount=18;
        var host=proxy(ControllerHost.class,"host",0);
        var cursor=proxy(CursorTrack.class,"cursor",0);
        var l=new Launcher(host,host.createApplication(),host.getPreferences(),new PadGrid((_,_,_)->{}),
            host.createTransport(),null,cursor,host.createLauncherCursorSlot(),(i,_)->column=i);
        l.orient(0);
        var keys=new TrackButtons(host,cursor,host.getPreferences(),l);
        int width=mix?8:4;
        assert keys.bank(62,200)==-1;
        assert keys.bank(63,300)==width;
        assert keys.bank(63,420)==-1;
        bankStart=width;
        assert keys.bank(62,900)==0;
        bankStart=0;
        assert l.settled(1100);
        bankStart=16-width;
        assert keys.bank(63,1200)==16;
        bankStart=16;
        assert keys.bank(63,1800)==-1 && moves.equals(java.util.List.of(width,0,16));
        assert launch+release+record+stop+selected+deletes+duplicates+copies==0 && !l.session();
        System.out.println("PASS: bank width "+width+", bounds, partial bank, delayed confirmation, no scene or clip actions");
    }
    private int recordingTrack=-1,bankStart,trackCount=16,presses;
    private int sceneStart,cellStart,sceneCount=16,recordingScene=-1;
    private boolean queued;
    private void safety(){
        mix=true;recordingTrack=8;
        var host=proxy(ControllerHost.class,"host",0);
        var grid=new PadGrid((_,_,_)->{});
        var cursor=proxy(CursorTrack.class,"cursor",0);
        var l=new Launcher(host,host.createApplication(),host.getPreferences(),grid,
            host.createTransport(),new MixSteps.Lane(){
                public void press(int i,long now){presses++;}
                public int lamp(int i){return 0;}
            },cursor,host.createLauncherCursorSlot(),(i,_)->column=i);
        var scan=l.retrigger;
        l.togglePads(0);
        recordingTrack=8;
        assert scan.busy();
        for(int cc:new int[]{119,60}){
            long time=queued?600:300;
            l.edits.modifier(cc,127);l.scene(0,127,time);l.scene(0,0,time+1);l.edits.modifier(cc,0);
            queued=true;
        }
        System.out.println("PROBE recording T9 deletes="+deletes+" queued duplicates="+duplicates);
        assert deletes==0 && duplicates==0;
        assert "RECORDING".equals(scan.sceneBlock(0));
        recordingTrack=-1;
        assert scan.sceneBlock(0)==null;
        trackCount=65;
        assert "BANK LIMIT".equals(scan.sceneBlock(0));
        trackCount=16;
        assert "BANK LIMIT".equals(scan.sceneBlock(64));
        System.out.println("PASS: off-bank recording and queued recording block scene edits, scan limits fail closed");
        new TrackButtons(host,cursor,host.getPreferences(),l).handle(63,127,1000,()->{});
        assert moves.contains(8);
        column=-1;
        l.step(144,20,100,1120,null);l.step(128,20,0,1130,null);
        System.out.println("PROBE unconfirmed bank selector="+column+" (safe -1)");
        assert column==-1;
        bankStart=8;
        l.step(144,20,100,1200,null);l.step(128,20,0,1210,null);
        assert column==2;
        System.out.println("PASS: delayed arrow bank ignores stale selector and accepts after acknowledgement");
        l.togglePads(2000);grid.setLayout(PadGrid.DRUMS);
        l.edits.modifier(119,127);l.step(144,19,100,2110,null);
        l.edits.modifier(119,0);l.step(128,19,0,2120,null);
        assert presses==0;
        l.step(144,19,100,2150,null);l.step(128,19,0,2160,null);
        assert presses==1;
        System.out.println("PASS: Delete plus drum step never adds a hit and normal press resumes");
        assert !l.session() && l.canPeek();
        var peek=l.peek;
        peek.press(2200);assert peek.release(2599);
        peek.press(2700);assert !peek.release(3100);
        peek.press(3300);
        assert l.peekStep(144,19,100,3580,true) && !peek.visible();
        assert !peek.release(3600) && l.peekStep(128,19,0,3650,true) && stop==0;
        System.out.println("PASS: short Back, exact hold threshold, early step neither edits nor stops");
        peek.press(4000);l.updatePeek(4400);
        assert peek.visible() && l.peekFace().name().equals("TRACK SELECT");
        for(int i=0;i<16;i++){
            int before=stop;
            assert l.peekStep(144,16+i,127,4500,true);
            assert l.peekStep(144,16+i,127,4501,true);
            assert stop==before+i%2 && column==i/2;
            assert l.peekStep(144,16+i,0,4502,true);
        }
        assert stop==8 && presses==1 && record+launch+deletes+duplicates==0;
        System.out.println("PASS: all eight selectors and eight stops, duplicate downs and MIDI zero releases");
        assert l.peekStep(144,22,80,4600,true);
        grid.setLayout(PadGrid.PIANO);l.updatePeek(4650);
        assert peek.visible() && !peek.release(4700);
        assert l.peekStep(128,22,0,4750,true) && !peek.visible() && !l.canPeek();
        grid.setLayout(PadGrid.DRUMS);
        assert !l.peekStep(144,22,100,4800,true);
        l.step(144,22,100,4800,null);assert !l.canPeek();
        l.step(128,22,0,4900,null);assert presses==2 && l.canPeek();
        System.out.println("PASS: Back-first release after layout change, sequencer restored and held step protected");
        peek.press(5000);assert l.peekStep(144,17,99,5410,false) && stop==8;
        l.togglePads(5500);l.updatePeek(5500);assert !peek.visible() && !peek.release(5501);
        assert l.peekStep(128,17,0,5502,true);
        peek.reset();assert !peek.down() && !peek.visible();
        System.out.println("PASS: stale bank, view cancellation, late release, disconnect reset");
    }
    private final double[] faders=new double[16];
    private final boolean[] armed=new boolean[8];
    private void checkArm(){
        testing=true;
        TrackArm arm=new TrackArm();
        Track[] tracks=new Track[8];
        for(int i=0;i<8;i++)tracks[i]=proxy(Track.class,"track",i);
        var f=new TrackVolume();
        var fine=new FineAdjust(proxy(Preferences.class,"prefs",0));
        var dv=new DrumVolume();
        var kit=new DrumVolume.Bank(){
            String id="kit";
            public String identity(int i){return id;}
            public SettableRangedValue level(int i){return proxy(SettableRangedValue.class,"value",i);}
            public String label(int i){return "Pad "+i;}
        };
        for(int i=0;i<16;i++){
            int pad=i/4*8+i%4;
            dv.press(pad,kit);
            assert dv.handle(144,8,100,false,true,kit,fine);
            assert !dv.release(160,68+pad,0);
            assert dv.handle(176,79,118,false,true,kit,fine);
            assert dv.handle(176,79,10,true,true,kit,fine);
            assert faders[i]==-9.0/256;
            assert dv.release(i%2==0?128:144,68+pad,0);
            assert !dv.handle(176,79,2,false,true,kit,fine);
            faders[i]=0;
        }
        dv.press(0,kit);dv.press(1,kit);
        assert dv.handle(176,79,4,false,true,kit,fine);
        assert !dv.release(128,69,0);
        assert dv.handle(176,79,7,false,true,kit,fine);
        kit.id="another";
        assert dv.handle(176,79,8,false,true,kit,fine);
        assert faders[0]==7.0/256 && faders[1]==4.0/256;
        dv.reset();kit.id=null;dv.press(0,kit);
        assert dv.handle(176,79,5,false,true,kit,fine) && faders[0]==7.0/256;
        java.util.Arrays.fill(faders,0);
        System.out.println("PASS: all 16 drum faders, fine, pressure, release, multiple holds, empty slot and stale bank");
        for(int j=0;j<16;j++){
            int i=j%8, status=j>=8?144:176,n=j>=8?16+2*i:43-i%4;
            f.press(status,n,127,j>=8,i/4*4,tracks,true);
            assert f.handle(144,8,94,false,fine) && f.visible();
            assert f.handle(176,79,10,false,fine);
            assert f.handle(176,79,118,true,fine);
            assert faders[i]==9.0/256;
            faders[i]=0;
            assert f.release(j>=8?128:176,n,0);
            assert !f.visible() && !f.handle(176,79,2,false,fine);
        }
        f.press(144,17,100,true,0,tracks,true);assert !f.handle(176,79,5,false,fine);
        f.press(176,43,127,false,0,tracks,true);f.invalidate();
        assert f.handle(176,79,12,false,fine) && faders[0]==0;
        System.out.println("PASS: held track volume, eight columns, side banks, fine, release and invalidation");
        arm.press(0);assert arm.release(120);assert !arm.release(123);
        arm.press(0);arm.press(490);assert !arm.release(501);
        arm.press(0);arm.cancelTap();assert !arm.release(12);
        for(int i=0;i<8;i++){
            int cc=43-i%4;
            arm.press(0);
            assert arm.intercept(176,cc,127,false,i/4*4,tracks,true,1);
            assert arm.intercept(176,cc,127,false,i/4*4,tracks,true,2);
            assert armed[i] && arm.lamp(tracks[i],120)==127;
            assert !arm.release(30);
            assert arm.intercept(176,cc,0,true,0,tracks,true,40);
        }
        assert toggles==8;
        assert TrackArm.lamp(120,"Flash",false,true,true)==127;
        assert TrackArm.lamp(120,"Flash",false,false,true)==120;
        assert TrackArm.lamp(66,"Flash",false,false,true)==66;
        assert TrackArm.lamp(66,"Steady red",false,false,true)==127;
        assert TrackArm.lamp(66,"Hold Record",false,true,true)==66;
        assert TrackArm.lamp(66,"Flash",false,true,false)==66;
        arm.press(60);
        for(int i=0;i<16;i++){
            int n=MixSteps.FIRST+i;
            assert arm.intercept(144,n,95,true,0,tracks,true,62);
            assert arm.intercept(128,n,64,true,0,tracks,true,64);
            assert !armed[i/2];
        }
        assert arm.intercept(176,43,127,true,0,tracks,true,70);
        assert arm.intercept(144,16,127,true,0,tracks,false,80);
        assert toggles==16 && !arm.release(100);
        arm.reset();
        for(int j=0;j<16;j++){
            boolean session=j>=8;
            int i=j%8, status=session?144:176,n=session?16+2*i:43-i%4;
            armed[i]=false;
            assert !arm.doubleTap(status,n,127,session,i/4*4,tracks,true,0);
            assert !arm.doubleTap(status,n,0,session,i/4*4,tracks,true,50);
            assert !arm.doubleTap(status,n,127,session,i/4*4,tracks,true,400);
            assert !armed[i];
            assert !arm.doubleTap(status,n,0,session,i/4*4,tracks,true,440);
            assert arm.doubleTap(status,n,127,session,i/4*4,tracks,true,550);
            assert armed[i];
        }
        assert !arm.doubleTap(144,17,127,true,0,tracks,true,600);
        assert !arm.doubleTap(144,17,127,true,0,tracks,true,640);
        assert selected+launch+record+stop==0;
        System.out.println("PASS: side and odd double taps, both halves, timeout and even steps");
        System.out.println("PASS: Record taps, holds, side buttons, odd steps, arm lights and release order");
    }
    private int copies,deletes,duplicates;
    private final java.util.List<Integer> moves=new java.util.ArrayList<>();
    private boolean multi;
    private int marked=-1;
    private int column,scene,selected,launch,release,record,stop;
    private Object value(String key){
        return switch(key){
            case "panelLayout" -> mix?"MIX":"ARRANGE";
            case "exists","arm","isLauncherActive","isPlaying" -> true;
            case "hasContent" -> content;
            case "isGroup","isArrangerRecordEnabled","isStopped","isQueuedForStop","isRecording","isRecordingQueued" -> false;
            case "name" -> "Loop";
            case "channelId" -> "kit";
            case "trackType" -> "Instrument";
            case "clipCount" -> 1;
            case "isPlaybackQueued","mute","solo","isMetronomeEnabled" -> false;
            case "value" -> 0.0;
            case "sceneIndex" -> scene;
            case "itemCount" -> 16;
            case "scrollPosition" -> 0;
            default -> throw new AssertionError(key);
        };
    }
    private <T> T proxy(Class<T> type,String key,int index){return proxy(type,key,index,-1);}
    private <T> T proxy(Class<T> type,String key,int index,int row){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String name=m.getName();
            return switch(name){
                case "markInterested", "setEnabled","disable","setShouldShowClipLauncherFeedback" -> null;
                case "inc" -> {assert key.equals("value");faders[index]+=(double)a[0];yield null;}
                case "scrollPosition" -> proxy(m.getReturnType(),type==SceneBank.class?"scenePosition":"scrollPosition",index);
                case "sceneIndex" -> proxy(m.getReturnType(),type==ClipLauncherSlot.class?"cellScene":"sceneIndex",index);
                case "itemCount" -> proxy(m.getReturnType(),type==SceneBank.class?"sceneCount":"itemCount",index);
                case "get" -> mixerTest && key.equals("trackType") && (index==2 || index==3)?(index==2?"Effect":"Master"):
                    key.equals("sceneCount")?sceneCount:key.equals("cellScene")?cellStart+index:key.equals("scenePosition")?sceneStart:key.equals("position")?index+bankStart:key.equals("scrollPosition")?bankStart:key.equals("itemCount")?trackCount:
                    key.equals("isSelected")?index==marked && (row==1 || multi):
                    key.equals("isRecording")?row>=0 && row==recordingTrack && (recordingScene<0 || index==recordingScene) && !queued:
                    key.equals("isRecordingQueued")?row>=0 && row==recordingTrack && (recordingScene<0 || index==recordingScene) && queued:key.equals("getEnumSetting")?"1/10":testing && key.equals("arm")?armed[index]:value(key);
                case "toggle" -> {assert key.equals("arm");armed[index]=!armed[index];toggles++;yield null;}
                case "sendMidi" -> {
                    int i=(int)a[1]-MixSteps.FIRST;
                    if((int)a[0]==144 && i>=0 && i<16)lamps[i]=(int)a[2];
                    yield null;
                }
                case "set" -> {if(type==SettableStringValue.class)yield null;if(testing && key.equals("arm")){armed[index]=(boolean)a[0];yield null;}assert key.equals("scrollPosition") || key.equals("scenePosition");moves.add((int)a[0]);yield null;}
                case "getItemAt" -> type==TrackBank.class?proxy(Track.class,"track",(int)a[0]):
                    proxy(ClipLauncherSlot.class,"slot",(int)a[0],index);
                case "select" -> {assert type==ClipLauncherSlot.class;scene=index;selected++;yield null;}
                case "copySlotsOrScenes" -> {assert ((Object[])a[0]).length==1;copies++;yield null;}
                case "deleteObject" -> {deletes++;yield null;}
                case "duplicateObject" -> {duplicates++;yield null;}
                case "launch" -> {launch++;yield null;}
                case "launchRelease" -> {release++;yield null;}
                case "record" -> {record++;yield null;}
                case "stop" -> {stop++;yield null;}
                default -> {
                    if(!m.getReturnType().isInterface())throw new AssertionError(m);
                    yield proxy(m.getReturnType(),name,index,row);
                }
            };
        }));
    }
    private void deleteAt(Launcher l,long t){
        l.edits.modifier(119,127);l.pad(144,24,100,t,false);
        l.pad(128,24,0,t+1,false);l.edits.modifier(119,0);
    }
    private void delayed(boolean vertical){
        mix=vertical;content=true;
        var h=proxy(ControllerHost.class,"host",0);
        var l=new Launcher(h,h.createApplication(),h.getPreferences(),new PadGrid((_,_,_)->{}),
            h.createTransport(),null,proxy(CursorTrack.class,"cursor",0),h.createLauncherCursorSlot(),(i,_)->column=i);
        l.orient(0);l.togglePads(100);l.scrollScenes(1,1000);
        for(long t:new long[]{1080,1125,1520,2000,2200}){
            deleteAt(l,t);
            l.pad(144,24,90,t+2,true);l.pad(128,24,0,t+3,false);
            l.pad(144,24,90,t+4,false);l.pad(128,24,0,t+5,false);
            assert deletes+selected+launch+release+record+stop==0;
        }
        assert l.bankWarning(2210)!=null;
        l.edits.modifier(60,127);
        for(int i:new int[]{24,25}){l.pad(144,i,100,2220+i,false);l.pad(128,i,0,2221+i,false);}
        if(mix){l.scene(0,127,2250);l.scene(0,0,2251);}
        l.edits.modifier(60,0);
        assert copies+duplicates==0;
        sceneStart=mix?4:8;
        deleteAt(l,2300);assert deletes==0;
        cellStart=sceneStart;
        deleteAt(l,2400);assert deletes==1 && l.bankWarning(2401)==null;
        System.out.println("PASS: delayed "+(mix?"Mix":"Arrange")+" scene and slot acknowledgement blocks edits, selection and launch until ready");
        if(mix){
            l.scrollRows(1,2500);l.scrollRows(1,2501);
            sceneStart=cellStart=5;deleteAt(l,2600);assert deletes==1;
            sceneStart=cellStart=6;assert l.settled(3050);
            System.out.println("PASS: rapid wheel turns ignore intermediate scene acknowledgements");
        }
        l.scrollTracks(8,3100);
        assert !l.settled(4099) && !l.settled(4100);
        deleteAt(l,4100);assert deletes==1;
        assert l.page().canNavigate(4200);
        l.scrollTracks(8,4200);bankStart=8;
        deleteAt(l,4400);assert deletes==2;
        System.out.println("PASS: "+(mix?"Mix":"Arrange")+" timed-out track request blocks Delete, explicit retry recovers");
    }
    private void coverage(){
        var r=new Retrigger(proxy(ControllerHost.class,"host",0));
        trackCount=sceneCount=63;assert !r.busy();
        trackCount=sceneCount=64;assert !r.busy();
        recordingScene=recordingTrack=63;assert r.busy();
        queued=true;assert r.busy();
        assert "RECORDING".equals(r.sceneBlock(63)) && r.sceneBlock(62)==null;
        System.out.println("PASS: last track and last scene detect active and queued recordings at 64");
        recordingTrack=64;trackCount=65;
        assert r.busy() && !r.relaunch() && "BANK LIMIT".equals(r.coverageIssue());
        recordingTrack=0;recordingScene=64;trackCount=64;sceneCount=65;
        assert r.busy() && !r.relaunch() && "BANK LIMIT".equals(r.coverageIssue());
        assert r.sceneBlock(0)==null && "BANK LIMIT".equals(r.sceneBlock(64));
        recordingTrack=-1;assert r.busy();
        sceneCount=64;assert !r.busy();
        System.out.println("PASS: independent track and scene overflow, local scene scope and recovery");
    }
    private void mixerChannels(boolean vertical){
        mixerTest=testing=true;mix=vertical;trackCount=4;
        var h=proxy(ControllerHost.class,"host",0);
        var cursor=proxy(CursorTrack.class,"cursor",0);
        var l=new Launcher(h,h.createApplication(),h.getPreferences(),new PadGrid((_,_,_)->{}),
            h.createTransport(),null,cursor,h.createLauncherCursorSlot(),(i,_)->column=i);
        l.orient(0);l.togglePads(100);
        var arm=l.arm;var bank=l.page().tracks;
        var fine=new FineAdjust(h.getPreferences());
        var vol=new TrackVolume();
        for(int i:new int[]{2,3}){
            int s=mix?144:176,n=mix?16+2*i:43-i,up=mix?128:176;
            assert ClipWindow.mixerOnly(bank[i]);
            vol.press(s,n,127,mix,0,bank,true);
            assert vol.handle(176,79,120,false,fine) && vol.release(up,n,0);
            assert faders[i]==-8.0/256;
            arm.press(500);
            assert arm.intercept(s,n,127,mix,0,bank,true,520);
            assert !arm.release(530) && arm.intercept(up,n,0,mix,0,bank,true,540);
            for(int v:new int[]{127,0,127,0})arm.doubleTap(s,n,v,mix,0,bank,true,600);
            assert !armed[i] && toggles==0;
            for(int cc:new int[]{60,119}){
                var e=new TrackEdits();l.edits.modifier(cc,127);e.begin(bank,true);
                assert e.intercept(s,n,127,mix,false,l.edits);
                e.apply(bank,i,true,false,l.edits,620);
                assert e.face(621).name().equals("MIXER ONLY");
                l.edits.modifier(cc,0);
                assert e.intercept(up,n,0,mix,false,l.edits);
            }
        }
        assert faders[0]==0 && faders[1]==0;
        l.recordButton(127);l.recordButton(0);
        for(boolean filled:new boolean[]{false,true}){
            content=filled;
            for(int p=0;p<32;p++){
                int i=ClipWindow.track(p,mix);
                if(i!=2 && i!=3)continue;
                assert !l.page().valid(p) && l.page().lamp(p,900,true,true)==0;
                for(boolean shift:new boolean[]{false,true}){
                    l.pad(144,p,99,900,shift);l.pad(128,p,0,910,false);
                }
            }
        }
        assert record+launch+stop+selected+deletes+copies+duplicates==0;
        System.out.println("PASS: "+(mix?"Mix":"Arrange")+" FX and Master volume, Record chord, double tap, edit and pad protections");
        arm.press(950);
        assert arm.lamp(bank[2],120)==0 && arm.lamp(bank[3],0)==0;
        arm.release(1500);
        assert arm.lamp(bank[2],120)==120;
        System.out.println("PASS: mixer channels never advertise arming and selection returns on release");
    }
    static void run(){new CheckSessionRouting().safety();
        for(boolean mix:new boolean[]{false,true})new CheckSessionRouting().mixerChannels(mix);
        for(boolean mix:new boolean[]{false,true})new CheckSessionRouting().heldArrow(mix);
        new CheckSessionRouting().coverage();
        for(boolean vertical:new boolean[]{false,true})new CheckSessionRouting().delayed(vertical);
        new CheckSessionRouting().checkBanks(false);new CheckSessionRouting().checkBanks(true);
        new CheckSessionRouting().checkArm();
        for(boolean mix:new boolean[]{false,true})new CheckSessionRouting().verify(mix);
        System.out.println("PASS: Launcher.pad, 256 shifted selections with active playback and record readiness, ordinary launch/release, stop and record");
    }
    private void verify(boolean vertical){
        mix=vertical;
        var host=proxy(ControllerHost.class,"host",0);
        var l=new Launcher(host,host.createApplication(),host.getPreferences(),new PadGrid((_,_,_)->{}),
            host.createTransport(),null,proxy(CursorTrack.class,"cursor",0),host.createLauncherCursorSlot(),(i,_)->column=i);
        l.orient(0);
        assert !l.session() && l.page().vertical==mix;
        if(vertical){
            var buttons=new TrackButtons(host,proxy(CursorTrack.class,"cursor",0),host.getPreferences(),l);
            for(int i=0;i<4;i++){
                buttons.handle(43-i,127,100,()->{});
                buttons.handle(43-i,0,101,()->{});
            }
            assert launch==4 && release==4 && !l.session();
            launch=release=0;
            l.step(144,30,100,102,null);l.step(128,30,0,103,null);
            assert column==7;
            System.out.println("PASS: Mix Note launches all four scenes and selects column eight");
        }
        var initial=l.page();
        sceneCount=3;marked=2;
        assert l.summary(100).range().equals(mix?"T1-8 S1-3":"T1-4 S1-3");
        assert l.summary(100).header().equals("SESSION T2 S3");
        content=true;assert l.summary(5000).header().equals("SESSION T2 S3");
        multi=true;assert l.summary(5001).header().equals("SESSION");multi=false;
        cellStart=1;assert l.summary(5002).address().isEmpty();cellStart=0;
        bankStart=8;sceneStart=cellStart=64;sceneCount=67;
        assert l.summary(5003).address().equals("T10 S67");
        assert l.summary(5003).range().endsWith("S65-67");
        marked=-1;content=false;sceneCount=16;bankStart=sceneStart=cellStart=0;
        System.out.println("PASS: selected slot, partial pages, multi-selection and stale scene in "+(mix?"Mix":"Arrange"));
        assert Navigation.light(true,true)==120 && Navigation.light(false,true)==16 && Navigation.light(false,false)==0;
        assert Navigation.bank(0,8,11,1) && !Navigation.bank(0,8,11,-1);
        assert !Navigation.bank(8,8,11,1) && Navigation.bank(8,8,11,-1);
        assert !Navigation.bank(0,4,4,1);
        l.loop=new ClipLoop(new CheckLoop());
        assert l.loop.open(101);
        var lights=new PadLights(host.getMidiOutPort(0),proxy(ColorValue.class,"",0));
        var sh=new ShiftShortcuts(host.createTransport(),host.createGroove(),null,new PadGrid((_,_,_)->{}),null);
        l.update(true,102,lights,null);
        assert lamps[0]==120 && lamps[1]==3;
        l.update(true,103,lights,sh);
        for(int i=0;i<16;i++)assert lamps[i]==sh.stepLight(i+1,false):"Loop + Shift "+i;
        l.update(true,104,lights,null);
        assert lamps[0]==120 && lamps[1]==3 && l.loop.active();
        l.loop.close();
        System.out.println("PASS: Loop bar LEDs yield to Shift shortcuts and return in "+(mix?"Mix":"Arrange"));
        if(mix)assert l.rowLamp(0,110)==126;
        l.enterOverview(110);
        if(mix){
            for(int row=0;row<4;row++)assert l.rowLamp(row,120)==0;
            l.exitOverview();
            assert l.rowLamp(0,130)==126;
            l.enterOverview(140);
            System.out.println("PASS: Overview hides four Mix scene buttons and restores playing scene");
        }
        assert !l.overviewBank(-1) && !l.overviewBank(1);
        System.out.println("PASS: navigation levels, partial banks and Overview edges");
        assert l.overview() && l.session() && l.page()==initial;
        l.pad(144,7,127,200,false);l.pad(128,7,0,220,false);
        assert l.overview() && moves.isEmpty();
        l.pad(144,17,127,250,false);l.pad(128,17,0,280,false);
        assert !l.overview() && l.session() && moves.equals(java.util.List.of(mix?8:4,mix?4:8));
        assert selected+launch+release+record+stop==0;
        bankStart=mix?8:4;cellStart=sceneStart=mix?4:8;
        assert l.settled(490);
        l.togglePads(500);assert !l.session() && l.page()==initial;
        l.togglePads(600);assert l.session() && l.page()==initial;
        bankStart=sceneStart=cellStart=0;
        l.enterOverview(700);mix=!mix;l.orient(725);
        assert l.overview() && l.page().vertical==mix;
        l.exitOverview();mix=vertical;l.orient(770);
        assert !l.overview() && l.session() && moves.size()==2;
        assert l.page().vertical==mix;
        long time=1000;
        for(boolean ready:new boolean[]{false,true}){
            if(ready){l.recordButton(127);l.recordButton(0);}
            assert l.recording()==ready;
            for(boolean loaded:new boolean[]{false,true}){
                content=loaded;
                for(int p=0;p<32;p++){
                    int before=selected;
                    l.pad(144,p,90,time,true);
                    l.pad(160,p,127,time+1,false);
                    l.pad(144,p,90,time+2,false);
                    l.pad(p%2==0?128:144,p,0,time+3,p%3==0);
                    assert selected==before+1 && column==ClipWindow.track(p,mix) && scene==ClipWindow.scene(p,mix);
                    assert l.selectedSlot(time+4).name().equals(content?"Loop":"EMPTY SLOT");
                    assert l.recording()==ready && launch+release+record+stop==0;
                    time+=10;
                }
            }
        }
        content=true;
        l.edits.modifier(60,127);
        l.pad(144,24,99,time,false);l.pad(128,24,0,time,false);
        l.pad(144,17,99,time,false);l.edits.modifier(60,0);l.pad(128,17,0,time,false);
        assert copies==1;
        l.edits.modifier(119,127);
        l.pad(144,17,99,time,false);l.pad(144,17,99,time,false);l.pad(128,17,0,time,false);
        l.edits.modifier(119,0);
        assert deletes==1;
        if(mix){
            l.edits.modifier(60,127);l.scene(0,127,time);l.scene(0,0,time);l.edits.modifier(60,0);
            time+=300;
            l.edits.modifier(119,127);l.scene(1,127,time);l.scene(1,0,time);l.edits.modifier(119,0);
            assert duplicates==1 && deletes==2;
            time+=300;
        }
        assert launch+release+record+stop==0;
        System.out.println("PASS: copy, overwrite and delete isolation, Mix="+mix);
        content=false;l.pad(144,24,77,time,false);l.pad(128,24,0,time,true);
        assert record==1;
        l.recordButton(127);l.recordButton(0);
        l.pad(144,24,77,time,false);l.pad(128,24,0,time,false);assert stop==1;
        content=true;l.pad(144,24,77,time,false);l.pad(128,24,0,time,true);
        assert launch==1 && release==1;
    }
}
