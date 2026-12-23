package movestudio;

import java.util.ServiceLoader;
import com.bitwig.extension.ExtensionDefinition;
import static movestudio.KeySync.Focus.*;

/** Offline checks. The mock delays readback and records writes independently. */
public final class Check {
    static final class Mock implements KeySync.Project {
        int root,scale,writes,requested=-1,steps=9;
        public KeySync.View read(){return new KeySync.View(BitwigKey.NOTES[root],"Scale "+scale);}
        public int index(KeySync.Focus f){return f==ROOT?root:scale;}
        public int size(KeySync.Focus f){return f==ROOT?12:steps;}
        public void write(KeySync.Focus f,int i,int count){
            assert f!=FOLLOW && count==size(f) && i>=0 && i<count;
            writes++;requested=i;
        }
    }
    public static void main(String[] args){
        MoveStudio controller = new MoveStudio();
        assert controller.getName().equals("Bitwig Move Studio");
        assert controller.getHardwareModel().equals(controller.getName());
        assert controller.getId().toString().equals("d09b67ac-131c-44be-b7ae-954b09771640");
        System.out.println("PASS controller name and stable ID");
        CheckPreferences.run();
        CheckRecovery.run();
        CheckDub.run();
        CheckOled.run();
        CheckReturn.run();
        CheckPages.run();
        assert ClipWindow.mixerOnly("Master") && ClipWindow.mixerOnly("Effect") && !ClipWindow.mixerOnly("Audio");
        for(int width:new int[]{4,8}){
            var horizontal=new SceneScroll();
            assert horizontal.move(0,width,width,1,0)<0;
            assert horizontal.move(0,width+2,width,1,10)==1;
            assert horizontal.move(0,width+2,width,1,20)==2;
            assert horizontal.move(0,width+2,width,1,30)<0;
            assert horizontal.confirm(2,40)==width-1;
            assert horizontal.move(2,width+2,width,-1,50)==1;
        }
        System.out.println("PASS: Return and Master classification, fast horizontal turns and both Session widths");
        new CheckTrackEdits().run();
        ExtensionDefinition e=ServiceLoader.load(ExtensionDefinition.class).findFirst().orElseThrow();
        assert e instanceof MoveStudio && ((MoveStudio)e).getHardwareDeviceMatcherList().getCount()==1;
        Mock p=new Mock(); KeySync k=new KeySync(p); Mapping m=new Mapping(); PadGrid pads=new PadGrid((_,_,_)->{});
        k.refresh(0);m.handle(k,pads,176,14,1,1);
        assert p.writes==0 && k.focus()==FOLLOW;
        m.handle(k,pads,176,3,127,2);m.handle(k,pads,176,3,0,3);
        assert k.focus()==ROOT;
        m.handle(k,pads,176,14,127,4);assert p.requested==11;
        m.handle(k,pads,176,14,3,5);assert p.requested==2;
        p.root=2;k.refresh(6);assert k.view().root().equals("D") && p.writes==2;
        k.click();m.handle(k,pads,176,14,127,8);assert p.requested==8;
        p.scale=8;k.refresh(9);m.handle(k,pads,176,14,1,10);assert p.requested==0;
        p.scale=4;p.root=6;k.refresh(11);assert p.writes==4 && k.view().title().equals("F# Scale 4");
        m.handle(k,pads,176,14,1,12);assert p.requested==5;
        k.turn(1,300);assert p.requested==5;
        int writes=p.writes;
        p.steps=-1;k.turn(1,320);assert p.writes==writes;
        p.steps=9;m.handle(k,pads,176,49,127,333);m.handle(k,pads,176,14,1,334);
        m.handle(k,pads,176,49,0,335);m.handle(k,pads,177,14,127,336);m.handle(k,pads,176,51,127,337);
        assert p.writes==writes && k.focus()==FOLLOW;
        for(int count=2;count<100;count++)for(int i=0;i<count;i++)
            assert BitwigKey.option(i/(count-1.0),count)==i;
        assert BitwigKey.scaleText(2741,0,null,"").equals("Major");
        assert BitwigKey.scaleText(1453,0,null,"").equals("Minor");
        assert BitwigKey.scaleText(0,1,new String[]{"A","B"},"").equals("B");
        Screen screen=new Screen();
        for(KeySync.Focus f:KeySync.Focus.values())screen.draw(k.view(),f,"OCT +0   C2");
        assert screen.data.length==1024 && Screen.HEADER.length==16;
        for(int i=0;i<8;i++){
            assert TrackRemotes.index(176,71+i,1)==i && TrackRemotes.index(144,i,127)==i;
            assert TrackRemotes.index(144,i,0)==-1 && TrackRemotes.index(128,i,64)==-1;
            screen.parameter(Readout.from("Cutoff Frequency","294 Hz",0.4),"K"+(i+1)+"  Polymer");
        }
        assert TrackRemotes.index(176,79,127)==-1 && TrackRemotes.index(144,68,64)==-1;
        assert TrackRemotes.useDevice(0,2) && !TrackRemotes.useDevice(1,2);
        assert !TrackRemotes.useDevice(0,0) && !TrackRemotes.useDevice(-1,2);
        for(String speed:new String[]{"1/4","1/8","1/10","1/16","1/32"}){
            int factor=Integer.parseInt(speed.substring(2));
            for(int v=0;v<128;v++){
                for(double raw:new double[]{VolumeFollow.increment(v,0),VolumeFollow.delta(v)/256.0}){
                    assert FineAdjust.scale(raw,0,false,speed)==raw;
                    assert FineAdjust.scale(raw,0,true,speed)==raw/factor;
                    assert FineAdjust.scale(raw,129,true,speed)==raw/factor;
                    for(int options:new int[]{2,5,128})assert FineAdjust.scale(raw,options,true,speed)==raw;
                }
            }
        }
        assert FineAdjust.title("K8  TRACK 8",true,true).equals("FINE K8  TRACK 8");
        assert FineAdjust.title(null,true,true).equals("FINE  LAST CLICKED");
        assert FineAdjust.title("K2",true,false).equals("K2");
        assert FineAdjust.title("K1",false,true).equals("K1");
        System.out.println("PASS: Shift fine rates, normal turns, discrete menus and OLED labels");
        var menu=new TrackRemotes.MenuTurn();
        for(int i=1;i<=7;i++)assert menu.amount(1,5,"Octave","Slow",i)==0;
        assert menu.amount(1,5,"Octave","Slow",8)==0.25;
        assert menu.amount(7,5,"Octave","Slow",9)==0;
        assert menu.amount(121,5,"Octave","Slow",10)==0;
        assert menu.amount(127,5,"Octave","Slow",11)==-0.25;
        assert menu.amount(63,5,"Octave","Slow",12)==0.25;
        assert menu.amount(7,5,"Octave","Slow",13)==0;
        assert menu.amount(1,5,"Octave","Slow",950)==0;
        assert menu.amount(7,5,"Wave","Slow",951)==0;
        menu.reset();
        assert menu.amount(1,5,"Wave","Slow",952)==0;
        assert menu.amount(4,5,"Wave","Medium",953)==0.25;
        assert menu.amount(15,5,"Wave","Very slow",954)==0;
        assert menu.amount(2,5,"Wave","Original",955)==0.5;
        assert menu.amount(127,0,"Filter","Slow",956)==-1.0/256;
        System.out.println("PASS: menu speeds, direction, bursts, idle, release, retargeting and continuous motion");
        System.out.println("PASS: eight knob CCs, touches, release filters, OLED, relative turns and Volume isolation");
        for(int i=0;i<4;i++)assert TrackButtons.slot(43-i)==i;
        assert TrackButtons.slot(44)==-1 && TrackButtons.slot(39)==-1;
        assert TrackButtons.isArrow(62) && TrackButtons.isArrow(63) && !TrackButtons.isArrow(49);
        for(int i=0;i<8;i++)assert TrackButtons.group(i)+TrackButtons.slot(43-i%4)==i;
        assert TrackButtons.adjacent(0,1,8)==4 && TrackButtons.adjacent(4,1,8)==4 && TrackButtons.adjacent(4,-1,8)==0;
        assert TrackButtons.group(5)==4 && TrackButtons.group(3)==0;
        assert TrackButtons.adjacent(0,-1,9)==0 && TrackButtons.adjacent(4,1,9)==8;
        assert TrackButtons.adjacent(8,1,9)==8 && TrackButtons.adjacent(4,-1,6)==0;
        int[] swatches={0xc84670,0xc83e2f,0xec632b,0xee894d,0x9d7b4a,0xc1a075,0xd09e39,0x469953,0x4da195,0x4397d2,0xb179e8};
        int[] matches={26,127,4,3,70,73,29,32,15,20,23};
        int[] dimTracks={116,66,72,70,70,74,80,86,94,104,110};
        for(int j=0;j<swatches.length;j++){
            int rgb=swatches[j],expected=matches[j];
            float r=(rgb>>16)/255f,g=((rgb>>8)&255)/255f,b=(rgb&255)/255f;
            assert PadLights.palette(r,g,b)==expected && DrumKit.colour(r,g,b)==expected;
            assert TrackButtons.trackColour(r,g,b,"Medium",false,false,false,false)==expected;
            assert TrackButtons.trackColour(r,g,b,"Medium",false,true,false,false)==expected;
            assert TrackButtons.trackColour(r,g,b,"Medium",false,false,true,false)==124;
            assert TrackButtons.trackColour(r,g,b,"Medium",true,false,false,false)==124;
            assert TrackButtons.colour(r,g,b,false)<=127;
            assert ClipWindow.idleColour(r,g,b)==expected;
            int idle=expected==127?67:expected;
            for(String level:new String[]{"Dim","Medium","Bright"}){
                int strip=TrackButtons.trackColour(r,g,b,level,false,false,false,false);
                assert strip==(level.equals("Dim")?dimTracks[j]:expected);
                int side=TrackButtons.sideColour(strip,level);
                assert side==(level.equals("Dim")?dimTracks[j]:level.equals("Bright") && expected==127?65:idle);
                assert TrackArm.lamp(side,"Steady red",false,true,true)==127;
                assert TrackButtons.sideColour(TrackButtons.trackColour(r,g,b,level,true,false,false,false),level)==124;
                assert TrackButtons.sideColour(TrackButtons.trackColour(r,g,b,level,false,false,true,false),level)==124;
                assert TrackButtons.sideColour(TrackButtons.trackColour(r,g,b,level,false,false,false,true),level)==120;
            }
            assert ClipWindow.sessionLight(true,true,false,false,false,false,false,true,false,expected,0)==idle;
            assert ClipWindow.clipLight(true,false,true,false,false,false,expected,false)==idle;
            assert ClipWindow.clipLight(true,true,false,false,false,false,expected,false)==PadLights.pulse(expected);
            assert ClipWindow.clipLight(true,false,false,false,true,false,expected,false)==127;
        }
        System.out.println("PASS: eleven Bitwig references match across track, pad and drum colours, steady solos and grey exclusions");
        System.out.println("PASS: 11 calibrated tracks at three levels, Arrange idle red, Mix strip and arm, mute and selection priority");
        for(int shade=0;shade<=127;shade++)assert MoveColours.idle(shade)==(shade==127?67:shade);
        int red=MoveColours.idle(127);
        assert TrackArm.lamp(red,"Steady red",false,true,false)==67;
        assert TrackArm.lamp(red,"Steady red",false,true,true)==127;
        assert TrackArm.lamp(red,"Flash",false,false,true)==67;
        assert TrackArm.lamp(red,"Flash",false,true,true)==127;
        assert ClipWindow.sessionLight(false,false,false,false,false,false,true,false,false,127,0)==66;
        assert ClipWindow.sessionLight(true,true,false,false,false,false,false,false,true,127,0)==PadLights.pulse(127);
        assert ClipWindow.sessionLight(true,true,false,false,true,false,false,false,true,127,0)==127;
        System.out.println("PASS: red idle 67, ready 66, arm and recording 127, playback pulse and other shades preserved");
        for(int id=0;id<=127;id++)assert MoveColours.dim(id)>0 && MoveColours.dim(id)<=127;
        System.out.println("PASS: all palette indices have safe dim step and drum feedback");
        for(String normal:new String[]{"Dim","Medium","Bright"}){
            assert TrackButtons.trackColour(0,0,1,normal,false,false,false,false)==TrackButtons.knobColour(0,0,1,false,normal);
            assert TrackButtons.trackColour(0,0,1,normal,true,false,false,false)==PadGrid.DIM;
            assert TrackButtons.trackColour(0,0,1,normal,false,true,false,false)==TrackButtons.trackColour(0,0,1,normal,false,false,false,false);
            assert TrackButtons.trackColour(0,0,1,normal,false,false,true,false)==PadGrid.DIM;
            assert TrackButtons.trackColour(0,0,1,normal,true,true,false,false)==PadGrid.DIM;
        }
        System.out.println("PASS: Mix and Arrange track brightness for manual mute, solo and off-bank exclusion");
        assert TrackButtons.trackColour(1,0,0,"Medium",true,false,true,true)==120;
        assert TrackButtons.trackColour(0,0,1,"Medium",false,true,false,true)==120;
        assert TrackButtons.trackColour(1,1,1,"Medium",true,false,false,false)==124;
        assert TrackButtons.trackColour(1,1,1,"Medium",false,true,false,false)==119;
        assert TrackArm.lamp(TrackButtons.trackColour(1,0,0,"Medium",true,false,false,true),"Steady red",false,false,true)==127;
        System.out.println("PASS: white selection, arm priority and neutral track colours");
        assert TrackButtons.colour(1,0,0,true)==120 && TrackButtons.colour(1,0,0,false)==66;
        assert TrackButtons.colour(0,0,1,true)==120 && TrackButtons.colour(0,0,1,false)==100;
        assert TrackButtons.colour(0,0,0,true)==120 && TrackButtons.colour(1,1,1,false)==124;
        System.out.println("PASS: track button order, page edges, selected and dim palette");
        assert TransportControls.beats(1)==1 && TransportControls.beats(127)==-1;
        assert TransportControls.beats(3)==3 && TransportControls.beats(125)==-3;
        assert TransportControls.beats(0)==0 && TransportControls.beats(64)==0;
        for(int cc:new int[]{85,86,58,56}){
            assert TransportControls.button(cc)>=0 && TransportControls.lamp(cc,false)==0;
            assert TransportControls.lamp(cc,true)==(cc==85?126:cc==86?127:120);
        }
        for(int cc:new int[]{14,49,51,54,55,62,63,79})assert TransportControls.button(cc)<0;
        System.out.println("PASS: transport CCs, state LEDs and relative beat deltas");
        CheckTransport.run();
        CheckSelectedClip.run();
        CheckLauncher.run();
        CheckSlotSelection.run();
        CheckSessionRouting.run();
        CheckBankGesture.run();
        CheckMixSteps.run();
        CheckShortcuts.run();
        CheckVolume.run();
        CheckHighlights.run();
        CheckPads.run();
        CheckDrums.run();
        CheckDrumSteps.run();
        CheckDrumClip.run();
        CheckLoop.run();
        CheckCapture.run();
        CheckCaptureWrites.run();
        CheckDevices.run();
        CheckRouting.run();
        System.out.println("PASS: discovery, read-only start, wheel, delayed reads, wrap, no feedback writes, screen");
    }
}
