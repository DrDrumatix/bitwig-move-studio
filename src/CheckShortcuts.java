package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;

final class CheckShortcuts {
    private int pulses,notes;
    private double tempo=110,amount=0.3;
    private boolean groove,metro,auto;
    private int autoWrites;
    private int writes,mixActions;
    private final int[] icons=new int[128], leds=new int[16];
    private <T> T mock(Class<T> type,String id){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String name=m.getName();
            return switch(name){
                case "markInterested" -> null;
                case "trackType","tempo","isMetronomeEnabled","getEnabled","getShuffleAmount","position","color","isLauncherActive","isStopped","isQueuedForStop","exists","solo","mute","channelId" ->
                    mock(m.getReturnType(),name);
                case "value" -> mock(m.getReturnType(),id);
                case "displayedValue" -> mock(m.getReturnType(),"display");
                case "get" -> switch(id){
                    case "getEnabled" -> groove?1.0:0.0;
                    case "isMetronomeEnabled" -> metro;
                    case "trackType" -> "Instrument";
                    case "arm" -> auto;
                    case "display" -> Math.round(100*amount)+" %";
                    case "getShuffleAmount" -> amount;
                    case "tempo" -> tempo/666;
                    case "exists","isLauncherActive" -> true;
                    case "isStopped","isQueuedForStop","solo","mute" -> false;
                    case "position" -> 0;
                    case "channelId" -> "track0";
                    default -> throw new AssertionError(id);
                };
                case "set" -> {assert id.equals("arm");auto=(boolean)a[0];autoWrites++;yield null;}
                case "stop" -> {mixActions++;yield null;}
                case "getRaw" -> {assert id.equals("tempo");yield tempo;}
                case "toggle" -> {
                    if(id.equals("isMetronomeEnabled")){metro=!metro;writes++;}
                    else mixActions++;
                    yield null;
                }
                case "setImmediately" -> {assert id.equals("getEnabled");groove=(double)a[0]>0;writes++;yield null;}
                case "inc" -> {assert id.equals("getShuffleAmount");amount+=(double)a[0];writes++;yield null;}
                case "incRaw" -> {assert id.equals("tempo");tempo+=(double)a[0];writes++;yield null;}
                case "sendMidi" -> {
                    if((int)a[0]==176)icons[(int)a[1]]=(int)a[2];
                    else if((int)a[0]==153){
                        int i=(int)a[1]-16;
                        assert leds[i]==126 && (int)a[2]==PadGrid.DIM;
                        pulses++;
                    }
                    else {notes++;assert (int)a[2]>=0 && (int)a[2]<128;assert (int)a[0]==144;leds[(int)a[1]-16]=(int)a[2];}
                    yield null;
                }
                default -> throw new AssertionError(m);
            };
        }));
    }
    static void run(){new CheckShortcuts().test();}
    private void test(){
        Check.Mock project=new Check.Mock();
        KeySync key=new KeySync(project);key.refresh(0);
        var events=new ArrayList<String>();
        PadGrid grid=new PadGrid((s,n,v)->events.add(s+"/"+n+"/"+v));grid.sync(0,0xab5);
        var saved=new ArrayList<String>();
        ShiftShortcuts sh=new ShiftShortcuts(mock(Transport.class,""),mock(Groove.class,""),key,grid,saved::add);
        MidiOut out=mock(MidiOut.class,"");
        PadLights lamps=new PadLights(out,mock(ColorValue.class,""));
        Track[] tracks=new Track[8];Arrays.fill(tracks,mock(Track.class,""));
        MixSteps steps=new MixSteps(tracks,out,mock(CursorTrack.class,""),(_,_)->mixActions++,mock(Project.class,""));
        var head=new int[]{0};
        MixSteps.Lane loop=new MixSteps.Lane(){
            public int lamp(int i){return i==head[0]?MixSteps.LOOP_HEAD:i==0?120:3;}
            public void press(int i,long t){throw new AssertionError();}
            public void release(int i,long t){throw new AssertionError();}
        };
        for(int i=0;i<100;i++){
            steps.update(false,false,null);
            head[0]=0;
            steps.update(true,true,null,loop);
            assert pulses==2*i+1 && leds[0]==126;
            int initial=notes;
            for(int frame=0;frame<100;frame++)steps.update(true,true,null,loop);
            assert notes==initial && pulses==2*i+1;
            head[0]=1;steps.update(true,true,null,loop);
            assert pulses==2*i+2 && leds[0]==120 && leds[1]==126;
            head[0]=-1;steps.update(true,true,null,loop);
            assert leds[0]==120 && leds[1]==3;
            steps.clear();
            assert Arrays.stream(leds).sum()==0;
        }
        assert mixActions==0;
        System.out.println("PASS: 100 simulated reconnects, pulse ordering, 10000 unchanged frames and clean stop");
        sh.context(false,false,true,true,true);
        sh.quant.open();sh.quant.click();sh.quant.turn(-20);
        sh.icons(lamps,true);steps.update(true,true,sh);
        assert icons[31]==0 && leds[15]==0 && icons[30]==120 && leds[14]!=0;
        sh.quant.turn(20);sh.quant.open();sh.icons(lamps,true);steps.update(true,true,sh);
        assert icons[31]==120 && leds[15]!=0;
        System.out.println("PASS: zero strength hides only Quantise and restoring strength relights both indicators");
        sh.quant.bindAutomation(mock(SettableBooleanValue.class,"arm"));
        CheckRepeat.verify(sh,grid);
        for(boolean drums:new boolean[]{true,false}){
            grid.setLayout(drums?PadGrid.DRUMS:PadGrid.IN_KEY);
            for(int mask=0;mask<32;mask++){
                sh.context((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0);
                sh.icons(lamps,true);steps.update(true,true,sh);
                for(int n=1;n<=16;n++){
                    boolean expected=(mask&1)==0 && ((mask&2)==0 || n%2==0) && switch(n){
                        case 3,5,6,7,9,10,11 -> true;
                        case 4 -> !drums;
                        case 14 -> (mask&4)!=0;
                        case 15 -> (mask&8)!=0;
                        case 16 -> (mask&16)!=0;
                        default -> false;
                    };
                    assert (icons[15+n]!=0)==expected && (leds[n-1]!=0)==expected:n+"/"+mask;
                }
            }
        }
        System.out.println("PASS: 64 Shift contexts, printed icons and step LEDs, melodic and drum layouts");
        sh.context(false,false,false,true,true);
        for(boolean session:new boolean[]{false,true}){
            auto=true;autoWrites=0;
            steps.handle(144,18,95,session,sh,0);steps.handle(128,18,0,session,sh,1);
            for(int i=0;i<3;i++){
                sh.handle(3,127,false,2);sh.handle(3,127,false,2);sh.handle(3,0,false,3);
            }
            assert sh.readout(4).name().equals("AUTOMATION ARM") && sh.readout(4).value().equals("ON");
            assert autoWrites==0;
            auto=false;assert sh.readout(5).value().equals("OFF");
            assert !sh.handle(14,1,true,6) && !auto;
            sh.handle(14,5,false,7);sh.handle(14,1,false,8);assert auto;
            sh.handle(51,127,false,9);assert sh.icon(3,false)!=0 && sh.readout(10)==null;
            sh.press(3,11);assert sh.readout(11).value().equals("1/16");
            for(int i=0;i<3;i++){sh.handle(3,127,false,12);sh.handle(3,0,false,13);}
            sh.handle(14,127,false,14);assert !auto && autoWrites==3;
            sh.handle(3,127,false,15);sh.handle(3,0,false,16);
            assert sh.readout(17).value().equals("1/16") && sh.quant.factor()==1 && sh.quant.stepBeats()==.25;
            sh.dismiss();assert sh.icon(3,false)==0;
        }
        System.out.println("PASS: Automation Arm host feedback, Note and Session wheel, icon, startup, no grid or Record edits");
        int[] applied={0};
        sh.quantise=_ -> applied[0]++;
        int[] doubled={0};
        sh.doubleLoop=_ -> doubled[0]++;
        for(boolean mix:new boolean[]{false,true}){
            steps.handle(144,30,99,mix,sh,0);steps.handle(144,30,99,mix,sh,1);steps.handle(128,30,0,mix);
            assert doubled[0]==(mix?2:1) && mixActions==0;
            steps.handle(144,18,90,mix,sh,5);steps.handle(128,18,0,mix);
            assert sh.readout(7).value().equals("1/16");
            sh.handle(14,126,false,8);assert sh.quant.beats()==0.5;
            sh.handle(3,127,false,9);sh.handle(3,0,false,10);
            sh.handle(14,118,false,11);assert sh.quant.factor()==0.5;
            steps.handle(144,31,110,mix,sh,12);steps.handle(144,31,110,mix,sh,13);
            steps.handle(128,31,0,mix);
            assert applied[0]==(mix?2:1) && mixActions==0 && sh.readout(15)==null;
            sh.quant.turn(10);sh.quant.open();sh.quant.turn(2);
            sh.icons(lamps,true);steps.update(true,mix,sh);
            assert icons[49]==120;
            for(int i=0;i<16;i++){
                boolean on=List.of(3,4,5,6,7,9,10,11,15,16).contains(i+1);
                assert (icons[16+i]==120)==on && (leds[i]!=0)==on;
                if(!on){steps.handle(144,16+i,127,mix,sh,0);steps.handle(128,16+i,0,mix);}
            }
            sh.icons(lamps,false);steps.update(true,mix);
            assert icons[49]==0 && leds[0]==(mix?120:0) && leds[1]==(mix?127:0);
        }
        assert writes==0 && mixActions==0 && project.writes==0;
        steps.muteButton(true,true,0);
        steps.advanceMute(300);
        sh.icons(lamps,true,true);steps.update(true,true,sh);
        assert icons[88]==120 && icons[49]==120;
        for(int i=0;i<16;i++){
            assert icons[16+i]==0 && leds[i]==(i%2==0?0:127);
            steps.handle(144,16+i,127,true,sh,0);
            steps.handle(128,16+i,0,true,sh,0);
        }
        assert mixActions==16 && writes==0 && sh.readout(0)==null && !sh.keyPage() && !grid.fullVelocity();
        mixActions=0;
        steps.muteButton(false,true,350);sh.icons(lamps,true,false);steps.update(true,true,sh);
        assert mixActions==0;
        steps.muteButton(true,true,400);steps.handle(144,24,127,true,sh,410);
        steps.muteButton(false,false,420);steps.handle(128,24,0,true);
        assert mixActions==1 && !sh.keyPage() && writes==0;
        mixActions=0;
        assert icons[88]==0 && icons[20]==120 && leds[4]!=0;
        steps.handle(144,21,127,true,sh,1);
        steps.handle(144,21,127,true,sh,2);
        steps.handle(144,21,127,true);steps.handle(128,21,55,true);
        assert metro && writes==1 && sh.icon(6,false)>0 && sh.readout(3).value().equals("ON");
        metro=false;assert sh.icon(6,false)==0 && sh.readout(2000)!=null && sh.readout(2001)==null;
        steps.handle(144,20,127,true,sh,1400);steps.handle(144,20,0,true,sh,1401);
        assert writes==1 && !sh.handle(14,1,true,1410);
        assert sh.handle(14,1,false,1411) && tempo==111;
        sh.handle(14,127,false,1412);assert tempo==110;
        sh.handle(3,127,false,1413);sh.handle(3,0,false,1414);
        assert !sh.handle(14,1,false,1415);
        steps.handle(144,22,127,true,sh,1500);steps.handle(128,22,0,true);
        assert !groove && writes==3;
        sh.handle(3,127,false,1501);sh.handle(3,127,false,1502);sh.handle(3,0,false,1503);
        assert groove && writes==4 && sh.icon(7,false)>0;
        sh.handle(14,1,false,1504);assert Math.abs(amount-0.31)<1e-6;
        sh.handle(14,127,false,1505);assert Math.abs(amount-0.3)<1e-6;
        sh.handle(51,127,false,1506);assert !sh.handle(14,1,false,1507);
        steps.handle(144,24,127,true,sh,1600);steps.handle(144,24,0,true);
        assert sh.keyPage() && key.focus()==KeySync.Focus.ROOT && project.writes==0;
        sh.handle(14,1,false,1610);assert project.requested==1;
        sh.handle(3,127,false,1620);sh.handle(3,0,false,1621);
        assert key.focus()==KeySync.Focus.SCALE;
        sh.handle(3,127,false,1622);sh.handle(3,0,false,1623);
        assert key.focus()==KeySync.Focus.PADS && !key.turn(1,1624);
        assert !sh.handle(14,1,true,1624) && saved.isEmpty();
        sh.handle(14,1,false,1625);
        assert grid.pitch(0)==36 && saved.equals(List.of("Chromatic"));
        sh.handle(14,1,false,1626);
        assert grid.layout().equals("Piano") && grid.pitch(0)==48 && grid.pitch(31)==-1;
        sh.handle(14,1,false,1626);sh.handle(14,4,false,1626);
        assert grid.drums() && grid.pitch(0)==36 && grid.pitch(4)==-1;
        assert saved.equals(List.of("Chromatic","Piano","Drums")) && project.writes==1;
        sh.handle(51,127,false,1627);
        assert grid.drums() && key.focus()==KeySync.Focus.FOLLOW;
        sh.press(9,1628);
        for(int i=0;i<2;i++){sh.handle(3,127,false,1628);sh.handle(3,0,false,1628);}
        sh.handle(14,126,false,1629);assert grid.layout().equals("Chromatic");
        sh.handle(14,126,false,1629);
        assert saved.equals(List.of("Chromatic","Piano","Drums","Chromatic","In-Key")) && project.writes==1 && mixActions==0;
        sh.handle(3,127,false,1629);sh.handle(3,0,false,1629);
        assert sh.title().equals("4/4 SEQUENCER LAYOUT");
        assert sh.readout(1629).value().equals("PLAY");
        sh.handle(14,1,false,1629);assert grid.split();
        sh.handle(3,127,false,1629);sh.handle(3,0,false,1629);
        assert key.focus()==KeySync.Focus.ROOT;
        sh.press(4,1629);assert !grid.split();
        sh.handle(51,127,false,1630);assert key.focus()==KeySync.Focus.FOLLOW;
        steps.handle(144,25,127,true,sh,1700);steps.handle(144,25,0,true,sh,1701);
        grid.accept(144,68,27);grid.accept(160,68,48);
        sh.press(10,1702);grid.accept(128,68,4);
        grid.accept(144,69,33);grid.accept(144,69,0);
        assert events.equals(List.of("144/48/127","160/48/48","128/48/4","144/50/33","128/50/0")):events;
        assert mixActions==0;
        steps.handle(144,25,127,true);steps.handle(144,25,0,true);assert mixActions==1;
        int[] presses={0},releases={0};
        MixSteps.Lane lane=new MixSteps.Lane(){
            public int lamp(int i){return i==0?126:120;}
            public void press(int i,long time){presses[0]++;assert i==0;}
            public void release(int i,long time){if(i==0)releases[0]++;}
        };
        steps.update(true,false,null,lane);assert leds[0]==126 && leds[1]==120;
        steps.handle(144,16,88,false,null,1800,lane);steps.handle(144,16,88,false,null,1801,lane);
        steps.handle(128,16,0,false,sh,1802,lane);steps.handle(144,17,88,false,sh,1803,lane);
        steps.handle(144,17,0,false,null,1804,lane);assert presses[0]==1 && mixActions==1;
        steps.update(true,false,sh,lane);assert leds[0]==0;
        steps.update(true,false,null,lane);assert leds[0]==126;
        for(int status:new int[]{128,144}){
            steps.handle(144,16,90,false,null,1830,lane);
            steps.handle(status,16,0,false,null,1910,lane);
            steps.handle(128,16,0,false,null,1911,lane);
        }
        // A held drum step must also release under Shift after a fine nudge.
        assert presses[0]==3 && releases[0]==3;
        sh.reset();assert sh.readout(2000)==null && !sh.keyPage();
        System.out.println("PASS: Shift icons 5/6/7/9/10, mixer isolation, both releases, tempo, groove, metronome, key and velocity");
    }
}
