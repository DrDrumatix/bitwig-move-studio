package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Host feedback can arrive later than a button press, and the bank can move. */
final class CheckMixSteps {
    private final boolean[] exists=new boolean[8],launcher=new boolean[8],stopped=new boolean[8],queued=new boolean[8];
    private final int[] selects=new int[8],stops=new int[8],led=new int[16];
    private int sent,first,selected=0;
    private int muteLamp;
    private boolean cursorMuted,cursorSolo,mixerTest;
    private int cursorWrites,cursorSoloWrites,unmutes,unsolos;
    private final int[] muteWrites=new int[8],soloWrites=new int[8];
    private final boolean[] mute=new boolean[8],solo=new boolean[8];
    private <T> T mock(Class<T> type,int index,String id){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            return switch(m.getName()){
                case "trackType","exists","position","color","isLauncherActive","isStopped","isQueuedForStop","mute","solo","channelId",
                     "tempo","value","displayedValue","isMetronomeEnabled","getShuffleAmount","getEnabled" ->
                    mock(m.getReturnType(),index,m.getName());
                case "get" -> switch(id){
                    case "trackType" -> mixerTest && index>=2?(index==2?"Effect":"Master"):"Instrument";
                    case "position" -> index<0?selected:first+index;
                    case "channelId" -> "id"+selected;
                    case "exists" -> index<0?selected>=0:exists[index];
                    case "isLauncherActive" -> launcher[index];
                    case "isStopped" -> stopped[index];
                    case "isQueuedForStop" -> queued[index];
                    case "mute" -> index<0?cursorMuted:mute[index];
                    case "solo" -> index<0?cursorSolo:solo[index];
                    case "isMetronomeEnabled" -> false;
                    case "value" -> 0.0;
                    default -> throw new AssertionError(id);
                };
                case "red" -> 1f;
                case "green","blue" -> 0f;
                case "markInterested" -> null;
                case "stop" -> {stops[index]++;yield null;}
                case "unmuteAll" -> {unmutes++;yield null;}
                case "unsoloAll" -> {unsolos++;yield null;}
                case "toggle" -> {
                    if(id.equals("mute")){assert a==null;if(index<0)cursorWrites++;else muteWrites[index]++;}
                    else{assert id.equals("solo") && a.length==1 && Boolean.FALSE.equals(a[0]);
                         if(index<0)cursorSoloWrites++;else soloWrites[index]++;}
                    yield null;
                }
                case "sendMidi" -> {
                    if((int)a[0]==176){assert (int)a[1]==88;muteLamp=(int)a[2];yield null;}
                    assert (int)a[0]==0x90;
                    led[(int)a[1]-16]=(int)a[2];sent++;yield null;
                }
                default -> throw new AssertionError(m);
            };
        }));
    }
    private void mixerStop(){
        mixerTest=true;
        Track[] bank=new Track[4];
        Arrays.fill(exists,true);Arrays.fill(launcher,true);
        for(int i=0;i<4;i++)bank[i]=mock(Track.class,i,"");
        var s=new MixSteps(bank,mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (i,_)->selects[i]++,mock(Project.class,-1,""));
        for(int i=0;i<8;i++){s.handle(144,16+i,127,true);s.handle(128,16+i,0,true);}
        queued[3]=true;s.update(true,true,null,null,true);
        assert selects[2]==1 && selects[3]==1 && stops[0]==1 && stops[1]==1;
        assert stops[2]+stops[3]==0 && led[5]==0 && led[7]==0;
        System.out.println("PASS: mixer-only odd selection works while even stop and queued-stop LEDs stay inactive");
    }
    private void mixerSwitches(boolean mix){
        mixerTest=true;Arrays.fill(exists,true);
        Track[] bank=new Track[4];
        for(int i=0;i<4;i++)bank[i]=mock(Track.class,i,"");
        var s=new MixSteps(bank,mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (_,_)->{throw new AssertionError();},mock(Project.class,-1,""));
        var sh=new ShiftShortcuts(mock(Transport.class,-1,""),mock(Groove.class,-1,""),null,new PadGrid((_,_,_)->{}),null);
        for(boolean shifted:new boolean[]{false,true}){
            var layer=shifted?sh:null;int expected=shifted?8:3;
            s.muteButton(true,shifted,100);s.advanceMute(450);
            for(int i=2;i<4;i++){
                if(mix){
                    s.handle(144,16+2*i,127,true,layer,460);
                    s.handle(128,16+2*i,0,true,layer,470);
                }else{
                    s.side(176,43-i,127,bank,true,true,shifted);
                    s.side(176,43-i,0,bank,true,true,shifted);
                }
                (shifted?solo:mute)[i]=true;
                s.update(true,mix,layer,null,true,!mix);
                assert (mix?led[2*i]:s.sideLight(bank[i]))==expected;
            }
            s.muteButton(false,shifted,510);s.advanceMute(1000);
            assert Arrays.equals(shifted?soloWrites:muteWrites,new int[]{0,0,1,1,0,0,0,0});
            assert cursorWrites+cursorSoloWrites==0;
        }
        System.out.println("PASS: "+(mix?"Mix":"Arrange")+" independent FX and Master mute, additive solo and host LED feedback");
    }
    static void run(){
        for(boolean mix:new boolean[]{false,true})new CheckMixSteps().mixerSwitches(mix);
        new CheckMixSteps().mixerStop();new CheckMixSteps().verify();new CheckMixSteps().arrange();}
    private void arrange(){
        Track[] bank=new Track[4];
        Arrays.fill(exists,true);
        for(int i=0;i<4;i++)bank[i]=mock(Track.class,i,"");
        var s=new MixSteps(bank,mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (_,_)->{throw new AssertionError();},mock(Project.class,-1,""));
        var sh=new ShiftShortcuts(mock(Transport.class,-1,""),mock(Groove.class,-1,""),null,new PadGrid((_,_,_)->{}),null);
        for(boolean shifted:new boolean[]{false,true}){
            var shift=shifted?sh:null;
            s.muteButton(true,shifted,100);
            s.advanceMute(400);
            s.update(true,false,shift,null,true,true);
            assert muteLamp==120 && s.mixerHeld();
            for(int i=0;i<4;i++){
                int key=43-i;
                assert s.side(176,key,127,bank,true,true,shifted);
                assert s.side(176,key,127,bank,true,true,shifted);
                assert (shifted?soloWrites:muteWrites)[i]==1;
                assert s.sideLight(bank[i])==0;
                (shifted?solo:mute)[i]=true;
                assert s.sideLight(bank[i])==(shifted?8:3);
                if(i==3)s.muteButton(false,false,500);
                assert s.side(176,key,0,bank,true,true,shifted);
            }
            s.advanceMute(900);
            assert !s.mixerHeld() && cursorWrites+cursorSoloWrites==0;
            tap(s,shifted,1000);s.update(true,false,shift,null,true,true);s.advanceMute(1300);
            assert (shifted?cursorSoloWrites:cursorWrites)==1;
            tap(s,shifted,1400);tap(s,shifted,1500);s.advanceMute(2000);
            assert (shifted?unsolos:unmutes)==1;
            cursorWrites=cursorSoloWrites=0;
        }
        s.muteButton(true,false,2100);
        assert !s.side(176,43,127,bank,false,true,false);
        assert s.side(176,43,127,bank,true,false,false);
        s.muteButton(false,false,2150);s.advanceMute(2500);
        assert muteWrites[0]==1 && cursorWrites==0;
        System.out.println("PASS: Arrange tap, hold, double-tap, four side selectors, feedback, release order and unstable bank");
    }
    private void verifyMuteTap(MixSteps s){
        s.muteButton(true,false,1000);s.advanceMute(1299);s.update(true,true);
        assert led[0]==120 && !s.mixerHeld() && cursorWrites==0;
        assert s.mixerFace(true,false)==null;
        s.muteButton(false,false,1299);s.muteButton(false,false,1299);
        s.advanceMute(1548);assert cursorWrites==0;s.advanceMute(1549);
        assert cursorWrites==1;
        s.update(true,true);assert muteLamp==0;
        cursorMuted=true;s.update(true,true);assert muteLamp==120;
        s.muteButton(true,false,1600);s.muteButton(false,false,1650);s.advanceMute(1900);
        assert cursorWrites==2;
        cursorMuted=false;s.update(true,true);assert muteLamp==0;
        s.muteButton(true,false,2000);s.muteButton(true,false,2290);
        s.muteButton(false,false,2300); // Release before the next LED update.
        s.muteButton(true,false,2500);s.advanceMute(2800);s.update(true,true);
        assert s.mixerHeld() && led[0]==0;
        assert s.mixerFace(true,false).equals(new SlotSelection.Face("MIX","TRACK MUTE","ODD STEPS","ORANGE"));
        assert s.mixerFace(true,true).equals(new SlotSelection.Face("MIX","TRACK SOLO","ODD STEPS","YELLOW"));
        assert s.mixerFace(false,true).equals(new SlotSelection.Face("ARRANGE","TRACK SOLO","TRACK BUTTONS","YELLOW"));
        assert s.mixerFace(false,false).equals(new SlotSelection.Face("ARRANGE","TRACK MUTE","TRACK BUTTONS","ORANGE"));
        s.muteButton(false,false,3100);
        assert s.mixerFace(true,false)==null && s.mixerFace(false,true)==null;
        System.out.println("PASS: held mixer OLED prompts follow layout, Shift and release without toggling switches");
        s.muteButton(true,false,3400);s.handle(144,17,127,true);
        s.muteButton(false,false,3420);s.handle(128,17,0,true);
        s.muteButton(true,false,3500);selected=1;s.muteButton(false,false,3560);
        selected=-1;s.muteButton(true,false,3600);s.muteButton(false,false,3660);
        selected=0;s.muteButton(true,false,3700);s.update(false,false);s.muteButton(false,false,3760);
        s.muteButton(true,false,3800);s.update(true,false);s.muteButton(false,false,3860);
        assert cursorWrites==2 && !s.mixerHeld();
        selected=19;s.muteButton(true,false,3900);s.muteButton(false,false,3960);s.advanceMute(4210);
        assert cursorWrites==3; // Cursor follows the selected track outside the bank.
        selected=0;s.update(true,true);
        System.out.println("PASS: tap mute, host LED, 299/300 ms boundary, hold, Shift, stop, selection changes, missing track and cancellation");
    }
    private void verifySoloTap(MixSteps s,ShiftShortcuts sh){
        s.muteButton(true,true,1000);s.advanceMute(1299);s.update(true,true,sh);
        assert s.muteDown() && !s.mixerHeld() && led[0]==120 && cursorSoloWrites==0;
        s.muteButton(false,true,1299);s.muteButton(false,false,1299);
        s.advanceMute(1548);assert cursorSoloWrites==0;s.advanceMute(1549);
        assert cursorSoloWrites==1 && !s.muteDown();
        s.update(true,true,sh);assert muteLamp==0;
        cursorSolo=true;s.update(true,true,sh);assert muteLamp==120;
        s.update(true,true);assert muteLamp==0;
        s.muteButton(true,true,1550);s.update(true,true);s.muteButton(false,false,1600);s.advanceMute(1850);
        assert cursorSoloWrites==2;
        cursorSolo=false;cursorMuted=true;s.update(true,true,sh);assert muteLamp==0;
        cursorMuted=false;
        s.muteButton(true,false,1851);s.shiftPressed();s.muteButton(false,false,1890);s.advanceMute(2140);
        assert cursorSoloWrites==3;
        s.muteButton(true,true,2150);s.muteButton(false,true,2450);
        s.muteButton(true,true,2500);s.advanceMute(2800);s.update(true,true,sh);
        assert s.mixerHeld() && led[0]==0;
        s.muteButton(false,false,2810);
        s.muteButton(true,true,2900);s.handle(144,17,127,true,sh,2910);
        s.muteButton(false,true,2920);s.handle(128,17,0,true);
        s.muteButton(true,true,3000);selected=1;s.muteButton(false,true,3020);
        selected=0;s.muteButton(true,true,3100);s.update(false,false);s.muteButton(false,true,3120);
        s.muteButton(true,true,3200);s.update(true,false);s.muteButton(false,true,3220);
        assert cursorSoloWrites==3 && cursorWrites==3;
        System.out.println("PASS: additive solo tap, both release orders, shifted lamp, 299/300 ms boundary, stop and cancellation");
    }
    private void tap(MixSteps s,boolean solo,long time){
        s.muteButton(true,solo,time);s.muteButton(false,false,time+50);
    }
    private void verifyDouble(){
        MixSteps s=new MixSteps(new Track[0],mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (_,_) -> {throw new AssertionError();},mock(Project.class,-1,""));
        tap(s,false,0);s.advanceMute(298);s.muteButton(true,false,299);
        s.advanceMute(360);assert cursorWrites==0 && unmutes==0;
        s.muteButton(false,false,400);s.advanceMute(700);
        assert unmutes==1 && unsolos==0 && cursorWrites==0 && s.message(700).equals("ALL UNMUTED");
        tap(s,true,800);tap(s,true,900);s.advanceMute(1200);
        assert unsolos==1 && unmutes==1 && cursorSoloWrites==0 && s.message(1200).equals("SOLOS CLEARED");
        assert !s.message(2100).isEmpty() && s.message(3100).isEmpty();
        tap(s,false,2200);tap(s,true,2300);s.advanceMute(2700);
        assert cursorWrites==1 && cursorSoloWrites==1;
        tap(s,false,3000);tap(s,false,3300);s.advanceMute(3650);
        assert cursorWrites==3;
        tap(s,true,3800);s.muteButton(true,true,3950);s.advanceMute(4250);
        s.muteButton(false,true,4300);assert cursorSoloWrites==2;
        tap(s,false,4500);s.muteButton(true,false,4600);
        s.handle(144,16,127,false);s.handle(128,16,0,false);
        s.muteButton(false,false,4650);assert cursorWrites==4;
        tap(s,true,4700);s.update(false,false);s.advanceMute(5100);
        tap(s,true,5200);s.update(true,false);s.advanceMute(5600);
        tap(s,false,5700);selected=2;s.advanceMute(6200);
        assert cursorSoloWrites==2 && cursorWrites==4 && unmutes==1 && unsolos==1;
        System.out.println("PASS: global clear commands, no transient toggles, 249/250 ms gap, Shift mismatch, hold, chord, mode, track and disconnect");
    }
    private void drumLayer(){
        Track[] bank=new Track[8];
        Arrays.fill(exists,true);Arrays.fill(launcher,true);
        for(int i=0;i<8;i++)bank[i]=mock(Track.class,i,"");
        MixSteps s=new MixSteps(bank,mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (_,_)->{throw new AssertionError();},mock(Project.class,-1,""));
        ShiftShortcuts sh=new ShiftShortcuts(mock(Transport.class,-1,""),mock(Groove.class,-1,""),null,new PadGrid((_,_,_)->{}),null);
        var lane=new MixSteps.Lane(){
            int hits,ups;
            public void press(int i,long time){hits++;}
            public void release(int i,long time){ups++;}
            public int lamp(int i){return i%4==0?120:0;}
        };
        for(boolean soloMode:new boolean[]{false,true}){
            var shift=soloMode?sh:null;
            for(int i=0;i<16;i++){
                s.muteButton(true,soloMode,100);
                s.handle(144,16+i,111,true,shift,105,lane);
                (soloMode?solo:mute)[i/2]=true;
                s.update(true,true,shift,lane);
                assert led[i]==(i%2==1?0:soloMode?8:3);
                if(i%4<2)s.muteButton(false,false,120);
                s.handle(128,16+i,0,true,null,130,lane);
                s.muteButton(false,false,150);
                s.update(true,true,null,lane);
                assert led[i]==lane.lamp(i);
            }
        }
        assert lane.hits+lane.ups+cursorWrites+cursorSoloWrites==0;
        s.muteButton(true,false,200);s.padChord();s.muteButton(false,false,230);
        s.muteButton(true,true,250);s.padChord();s.muteButton(false,true,290);
        assert cursorWrites+cursorSoloWrites+unmutes+unsolos==0;
        s.muteButton(true,false,500);s.muteButton(false,false,551);s.advanceMute(801);
        assert cursorWrites==1 && cursorSoloWrites==0;
        s.muteButton(true,true,810);s.muteButton(false,false,870);s.advanceMute(1120);
        assert cursorWrites==1 && cursorSoloWrites==1;
        s.muteButton(true,false,1200);s.update(true,true,null,lane);
        assert led[0]==120;
        s.advanceMute(1500);s.update(true,true,null,lane);
        assert led[0]==3;
        s.muteButton(false,false,1501);
        s.muteButton(true,true,1600);s.muteButton(false,true,1900);
        assert cursorWrites==1 && cursorSoloWrites==1 && unmutes+unsolos==0;
        System.out.println("PASS: drum single taps, Shift released first, 300 ms holds, no global clear");
        for(int i=0;i<8;i++)assert muteWrites[i]==1 && soloWrites[i]==1 && stops[i]==0;
        tap(s,false,2000);s.update(true,true,null,lane);tap(s,false,2150);
        assert unmutes==1 && unsolos==0 && s.message(2200).equals("ALL UNMUTED");
        tap(s,true,3400);s.update(true,true,sh,lane);tap(s,true,3550);
        assert unmutes==1 && unsolos==1 && s.message(3600).equals("SOLOS CLEARED");
        s.advanceMute(4800);s.update(true,true,null,lane);
        assert cursorWrites==1 && cursorSoloWrites==1 && !s.message(4800).isEmpty() && s.message(5700).isEmpty();
        assert lane.hits+lane.ups==0 && led[0]==120;
        System.out.println("PASS: drum double taps clear only the requested switches and preserve the lane");
        s.handle(144,20,127,true,null,4900,lane);s.handle(128,20,0,true,null,4920,lane);
        assert lane.hits==1 && lane.ups==1;
        System.out.println("PASS: drum mute and solo, release orders, no step or clip edits, sequencer restored");
    }
    private void verify(){
        new CheckMixSteps().drumLayer();
        Track[] bank=new Track[8];
        Arrays.fill(exists,true);
        for(int i=0;i<8;i++)bank[i]=mock(Track.class,i,"");
        MixSteps s=new MixSteps(bank,mock(MidiOut.class,0,""),mock(CursorTrack.class,-1,""),
            (i,_)->selects[i]++,mock(Project.class,-1,""));
        new CheckMixSteps().verifyDouble();
        s.update(true,false);assert sent==16;
        assert !s.handle(0x90,15,127,true) && !s.handle(0x90,32,127,true);
        assert !s.handle(0xb0,16,127,true) && !s.handle(0x91,16,127,true);
        assert !s.handle(0xa0,16,98,true) && !s.handle(0x90,68,85,true);
        s.update(true,true);assert led[0]==120 && led[2]==0;
        verifyMuteTap(s);
        ShiftShortcuts sh=new ShiftShortcuts(mock(Transport.class,-1,""),mock(Groove.class,-1,""),null,new PadGrid((_,_,_)->{}),null);
        verifySoloTap(s,sh);
        for(int i=0;i<8;i++){
            int n=16+2*i;
            for(int b=n;b<n+2;b++){
                assert s.handle(0x90,b,127,false);
                s.handle(0x90,b,127,true);s.handle(0x90,b,0,true);
            }
            assert selects[i]==0 && stops[i]==0;
            s.handle(144,n+1,127,true);s.handle(128,n+1,1,true);
            assert stops[i]==0; // Arranger playback is not a Launcher clip.
            launcher[i]=true;stopped[i]=true;
            s.handle(144,n+1,127,true);s.handle(144,n+1,0,true);assert stops[i]==0;
            stopped[i]=false;
            s.handle(144,n,87,true);s.handle(144,n,101,true);s.handle(128,n,30,true);
            assert selects[i]==1 && stops[i]==0;
            selected=i;s.update(true,true);
            assert led[2*i]==120 && led[2*i+1]==127;
            if(i>0)assert led[2*i-2]!=120;
            s.handle(144,n+1,70,true);s.handle(144,n+1,127,true);s.handle(144,n+1,0,true);
            assert stops[i]==1 && selects[i]==1;
            queued[i]=true;s.update(true,true,null,null,false);assert led[2*i+1]==0;
            s.update(true,true,null,null,true);assert led[2*i+1]==127;
            s.handle(144,n+1,1,true);s.handle(128,n+1,0,true);assert stops[i]==1;
            queued[i]=false;stopped[i]=true;s.update(true,true);assert led[2*i+1]==0;
        }
        int before=sent;s.update(true,true);assert sent==before;
        s.muteButton(true,false,0);
        for(int i=0;i<8;i++){
            int n=16+2*i;
            assert muteWrites[i]==0 && soloWrites[i]==0;
            s.handle(144,n,127,true);s.handle(144,n,127,true,sh,0);s.handle(144,n,0,true,sh,0);
            s.update(true,true);assert muteLamp==120 && led[2*i]==0;
            mute[i]=true;s.update(true,true);assert led[2*i]==3;
            s.handle(144,n,127,true,sh,0);s.muteButton(false,false,20);s.handle(128,n,0,true);
            s.muteButton(true,true,0);s.advanceMute(300);s.update(true,true,sh);assert led[2*i]==0;
            solo[i]=true;s.update(true,true,sh);assert led[2*i]==8;
            assert muteWrites[i]==1 && soloWrites[i]==1 && selects[i]==1 && stops[i]==1;
        }
        mute[2]=false;solo[6]=false;
        s.update(true,true);assert led[4]==0 && led[12]==3;
        s.update(true,true,sh);assert led[4]==8 && led[12]==0;
        s.muteButton(false,false,350);s.update(true,true);assert led[14]==120 && muteLamp==0 && cursorWrites==3 && cursorSoloWrites==3;
        first=8;selected=9;Arrays.fill(exists,2,8,false);stopped[0]=false;
        s.update(true,true);assert led[0]!=120 && led[1]==127 && led[2]==120 && led[3]==0;
        for(int i=4;i<16;i++){
            assert led[i]==0;
            s.handle(144,16+i,127,true);s.handle(128,16+i,0,true);
            assert selects[i/2]==1 && stops[i/2]==1;
        }
        s.muteButton(true,true,0);s.advanceMute(300);s.update(true,true,sh);
        assert led[0]==8 && led[1]==127 && led[2]==8 && led[14]==0;
        s.handle(144,30,127,true,sh,0);s.handle(128,30,0,true);assert soloWrites[7]==1;
        s.update(true,false);assert !s.mixerHeld() && muteLamp==0 && Arrays.equals(led,new int[16]);
        s.muteButton(true,false,0);s.update(false,false);assert !s.mixerHeld();
        System.out.println("PASS: all eight mute and additive solo targets, CC 88, delayed host feedback, release orders, bank and reconnect");
        s.handle(144,16,127,true);s.update(false,false);s.handle(144,16,127,true);
        assert selects[0]==3;s.update(true,true);s.clear();assert Arrays.equals(led,new int[16]);
        System.out.println("PASS: 8 select/stop pairs, isolated Launcher stops, idle and Arranger guards, selection, queue LEDs, partial banks and releases");
    }
}
