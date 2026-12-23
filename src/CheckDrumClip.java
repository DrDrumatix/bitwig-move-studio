package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import static movestudio.DrumSteps.Hit;

/** Simulate independent Launcher slot, clip and track cursors with delayed feedback. */
final class CheckDrumClip {
    private java.util.Set<Integer> triad;
    private final ArrayList<ChordCopy.Voice> copied=new ArrayList<>();
    private final ArrayList<String> deleted=new ArrayList<>();
    private double size,duration=0.19,offset;
    private int nextNote=-1,neighbourPitch=36,sustain=-1;
    private double neighbourOffset=Double.NaN,neighbourDuration=Double.NaN;
    private int scene,clipScene=-1,creates,launches,head=-1;
    private boolean selected=true;
    private boolean checkPaste,content,record,busy;
    private String track="kit";
    private final ArrayList<Hit> writes=new ArrayList<>();
    private int velocityWrites,clears,step=-1,actual=64;
    private Object value(String id){
        return switch(id){
            case "channelId" -> track;
            case "sceneIndex" -> scene;
            case "clipIndex" -> clipScene;
            case "isSelected" -> selected;
            case "exists","isLoopEnabled","canHoldNoteData" -> true;
            case "hasContent" -> content;
            case "isRecordingQueued","isRecording" -> busy;
            case "isArrangerRecordEnabled" -> record;
            case "isPlaying" -> head>=0;
            case "playingStep" -> head;
            case "getLoopStart" -> 0.0;
            case "getLoopLength" -> 8.0;
            case "ticks" -> 100;
            case "numerator","denominator" -> 4;
            default -> throw new AssertionError(id);
        };
    }
    private <T> T mock(Class<T> type,String id){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String n=m.getName();
            return switch(n){
                case "markInterested","setDeviceMatcher","setIndication","scrollToKey",
                    "scrollToStep","addNoteStepObserver","disable","set" -> null;
                case "formatBeatTime" -> {
                    assert (boolean)a[1] && (int)a[2]==4 && (int)a[3]==4 && (int)a[4]==100;
                    yield "start="+Math.round((double)a[0]*600);
                }
                case "setStepSize" -> {size=(double)a[0];yield null;}
                case "getStep" -> {
                    int x=(int)a[1],p=(int)a[2];
                    if(x==step && (triad==null?p==36:triad.contains(p)))yield mock(NoteStep.class,n);
                    if(x==sustain && p==36)yield mock(NoteStep.class,"held");
                    yield x==nextNote && p==neighbourPitch?mock(NoteStep.class,"neighbour"):null;
                }
                case "state" -> id.equals("held")?NoteStep$State.NoteSustain:NoteStep$State.NoteOn;
                case "duration" -> id.equals("neighbour") && Double.isFinite(neighbourDuration)?neighbourDuration:duration;
                case "offset" -> id.equals("neighbour") && Double.isFinite(neighbourOffset)?neighbourOffset:offset;
                case "setOffset" -> {offset=(double)a[0];assert offset>=-0.5 && offset<0.5;yield null;}
                case "moveStep" -> {
                    if(triad!=null){
                        assert (int)a[0]==0 && (int)a[1]==step && (int)a[3]==0;
                        assert triad.remove((int)a[2]) && triad.add((int)a[2]+(int)a[4]);
                        yield null;
                    }
                    assert (int)a[0]==0 && (int)a[1]==step && (int)a[2]==36 && (int)a[4]==0;
                    step+=(int)a[3];yield null;
                }
                case "setDuration" -> {duration=(double)a[0];yield null;}
                case "velocity" -> actual/127.0;
                case "setVelocity" -> {
                    velocityWrites++;actual=StepVelocity.midi((double)a[0]);yield null;
                }
                case "clearStepsAtX","clearStepsAtY" -> {deleted.add(n+" "+a[0]+" "+a[1]);yield null;}
                case "clearStep" -> {
                    assert (int)a[0]==0 && (int)a[1]==step && (int)a[2]==36;
                    clears++;yield null;
                }
                case "get" -> value(id);
                case "getItemAt" -> mock(DrumPad.class,n);
                case "red","green","blue" -> 0f;
                case "createEmptyClip" -> {assert (int)a[0]==4;creates++;yield null;}
                case "launch" -> {launches++;yield null;}
                case "toggleStep","setStep" -> {
                    assert (int)a[0]==0;
                    if(a.length==6)copied.add(new ChordCopy.Voice((int)a[2],(int)a[3],(double)a[4],(double)a[5]));
                    if(checkPaste)assert n.equals("setStep") && (double)a[4]==0.19;
                    writes.add(new Hit((int)a[1],(int)a[2],(int)a[3]));yield null;
                }
                default -> {
                    if(!m.getReturnType().isInterface())throw new AssertionError(m);
                    yield mock(m.getReturnType(),n.equals("sceneIndex") && id.equals("clipLauncherSlot")?"clipIndex":n);
                }
            };
        }));
    }
    private void melodic(){
        var g=new PadGrid((_,_,_)->{});g.sync(0,0xab5);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        for(int i=0;i<16;i++)assert MelodicSteps.index(i<8?24+i:8+i)==i;
        g.split(true);seq.update(true,false,0);
        var m=seq.melody;
        for(int i:new int[]{0,2,4})m.play(i,g.pitch(i),80+i);
        for(int i:new int[]{4,0,2})m.up(i);
        seq.melodicStep(0,true,10);seq.melodicStep(0,false,90);
        assert creates==1 && writes.isEmpty();
        content=true;clipScene=0;seq.update(true,false,100);
        assert launches==1 && writes.equals(java.util.List.of(new Hit(0,48,80),new Hit(0,52,82),new Hit(0,55,84))):writes;
        seq.melodicStep(4,true,110);seq.melodicStep(4,false,150);
        assert writes.size()==6 && writes.get(5).equals(new Hit(4,55,84));
        System.out.println("PASS: Split row order, remembered triad, individual velocities, creation and single launch");
        step=8;
        seq.melodicStep(8,true,200);assert m.selected(36);
        m.play(1,50,88);m.play(2,52,77);m.play(1,50,99);
        seq.melodicStep(8,false,600);
        assert writes.size()==7 && writes.get(6).equals(new Hit(8,52,77)) && clears==0;
        seq.melodicStep(8,true,700);seq.melodicStep(8,false,1100);assert clears==0;
        seq.melodicStep(8,true,1200);seq.melodicStep(8,false,1300);assert clears==1;
        seq.melodicStep(7,true,1400);m.play(1,50,33);selected=false;
        seq.melodicStep(7,false,1500);assert writes.size()==7;
        selected=true;seq.melodicStep(7,true,1600);seq.update(true,true,1610);
        seq.melodicStep(7,false,1700);assert writes.size()==7;
        System.out.println("PASS: Silent build, remove one pitch, hold unchanged, tap clear, selection loss and switch cancellation");
        for(String name:new String[]{"Chromatic","Piano","In-Key"}){
            g.setLayout(name);seq.update(true,false,1900);
            assert g.split() && m.step<0 && m.label().equals("PLAY NOTES");
            m.play(0,g.pitch(0),55);m.up(0);
        }
        for(String name:new String[]{"In-Key","Chromatic","Piano"}){
            g.setLayout(name);seq.update(true,false,2000);
            int[] before=new int[16];
            for(int i=0;i<16;i++)before[i]=seq.melodicLamp(i,13);
            m.begin(0,java.util.Map.of(g.pitch(0),85,g.pitch(2),90),2005);
            assert seq.melodicLamp(0,13)==13 && seq.melodicLamp(2,13)==PadGrid.HELD;
            m.play(0,g.pitch(0),90);assert seq.melodicLamp(0,13)==PadGrid.MEDIUM;
            m.begin(0,java.util.Map.of(g.pitch(2),90),2010);
            for(int i=0;i<16;i++)assert seq.melodicLamp(i,13)==
                (g.pitch(i)==g.pitch(2)?PadGrid.HELD:before[i]==0?0:PadGrid.MEDIUM);
            m.play(2,g.pitch(2),80);assert seq.melodicLamp(2,13)==PadGrid.MEDIUM;
            m.begin(1,java.util.Map.of(),2040);
            for(int i=0;i<16;i++)assert seq.melodicLamp(i,13)==before[i];
            m.play(2,g.pitch(2),80);
            assert seq.melodicLamp(2,13)==PadGrid.HELD && seq.melodicLamp(0,13)==PadGrid.MEDIUM;
            m.cancel();
            for(int i=0;i<16;i++)assert seq.melodicLamp(i,13)==before[i];
        }
        System.out.println("PASS: Split chord contrast, dark gaps, empty step, live draft and restored lights on three keyboards");
        g.setLayout("Drums");assert !g.split();
        System.out.println("PASS: Split layout reset, pitch memory across maps and automatic drum exclusion");
    }
    private void chordControls(){
        var g=new PadGrid((_,_,_)->{});g.sync(0,0xab5);g.split(true);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        content=true;clipScene=0;step=4;nextNote=8;duration=.25;
        seq.update(true,false,0);
        seq.melodicStep(4,true,10);seq.chordControl(false,10);seq.chordControl(true,3);
        assert seq.chordDisplay(30).value().equals("130% STEP");
        assert actual==64 && duration==.25;
        seq.melodicStep(4,false,50);assert clears==0 && actual==74 && Math.abs(duration-.325)<1e-6;
        seq.melodicStep(4,true,100);seq.chordControl(true,50);
        assert seq.chordDisplay(120).value().equals("400% STEP");
        seq.chordControl(false,-4);assert seq.chordDisplay(130).value().equals("70 / 127");
        seq.melodicStep(4,false,180);assert duration==1 && actual==70;
        System.out.println("PASS: Held Split controls, rapid release, OLED switching and next onset cap");
        seq.melodicStep(4,true,200);seq.chordControl(false,-10);seq.cancelEdits();seq.melodicStep(4,false,240);
        assert actual==70 && duration==1;
        seq.melodicStep(4,true,300);seq.chordControl(false,10);duration=.5;seq.melodicStep(4,false,360);
        assert actual==70 && duration==.5;
        seq.melodicStep(4,true,400);seq.chordControl(true,-3);selected=false;seq.melodicStep(4,false,480);
        assert duration==.5 && clears==0;
        System.out.println("PASS: Chord cancellation, host timing edit and slot loss preserve edits");
        double d=DrumSteps.chordDuration(1.3,.25,4);
        assert (int)((float)d*400.0)==130;
        assert DrumSteps.chordDuration(d/.25,.25,4)==d;
        assert DrumSteps.chordDuration(1.3,.25,1.3)==.325;
        assert DrumSteps.chordDuration(1,.25,4)==.25;
        assert DrumSteps.chordDuration(1.3,1./6,4)==1.3*(1./6);
        System.out.println("PASS: Chord duration displayed tick rounding without drift or overshooting the next onset");
        var edit=new ChordEdit();
        var pitches=java.util.Map.of(48,72,52,82,55,92);
        edit.timing.put(48,new ChordEdit.Timing(.125,0));
        edit.volume(pitches.values(),50);
        assert edit.velocity(72)==107 && edit.velocity(82)==117 && edit.velocity(92)==127;
        edit.volume(pitches.values(),-200);assert edit.velocity(72)==1 && edit.velocity(92)==21;
        edit.wheel(pitches.keySet(),30,.25,p->p==52?1.5:8);
        assert edit.display(pitches,.25,"C").value().equals("100-150% STEP");
        edit.wheel(pitches.keySet(),-30,.25,_ -> 8);
        assert edit.display(pitches,.25,"C").value().equals("10-60% STEP");
        System.out.println("PASS: Chord velocity spread, unequal lengths, per-pitch boundaries and minimum duration");
    }
    private void chordNudges(){
        var g=new PadGrid((_,_,_)->{});g.sync(0,0xab5);g.split(true);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        content=true;clipScene=0;step=4;nextNote=8;duration=.25;
        seq.update(true,false,0);seq.melodicStep(4,true,10);
        seq.chordArrow(1,true,false,20);seq.chordArrow(1,false,false,30);
        seq.chordArrow(-1,true,true,35);seq.chordArrow(-1,false,false,45);
        assert offset==0 && seq.chordTitle().startsWith("NUDGE");
        assert seq.chordDisplay(46).value().equals("start=614");
        seq.melodicStep(4,false,50);
        assert Math.abs(offset-.09)<.00001 && clears==0 && actual==64 && duration==.25;
        seq.melodicStep(4,true,100);seq.chordArrow(1,true,false,140);
        seq.update(true,false,600);seq.update(true,false,1100);
        assert seq.melody.edit.nudge.hundredths==100 && step==4;
        seq.chordArrow(1,false,false,1110);seq.melodicStep(4,false,1120);
        assert step==5 && Math.abs(offset-.09)<.00001;
        System.out.println("PASS: Split preview, fine at arrow-down, rapid release and one whole step on hold");
        seq.melodicStep(5,true,1200);seq.chordArrow(-1,true,false,1210);seq.melodicStep(5,false,1250);
        assert Math.abs(offset+.01)<.00001;
        seq.melodicStep(5,true,1300);seq.chordArrow(1,true,false,1310);seq.chordArrow(1,false,false,1320);
        seq.cancelEdits();seq.melodicStep(5,false,1340);assert Math.abs(offset+.01)<.00001;
        seq.melodicStep(5,true,1500);seq.chordArrow(1,true,false,1510);seq.chordArrow(1,false,false,1520);
        nextNote=6;seq.melodicStep(5,false,1580);assert Math.abs(offset+.01)<.00001;
        System.out.println("PASS: Step released before arrow, Back cancellation and late same-pitch collision");
        var edit=new ChordEdit();
        edit.timing.put(36,new ChordEdit.Timing(.25,0));
        edit.timing.put(42,new ChordEdit.Timing(.25,.02));
        edit.timing.put(48,new ChordEdit.Timing(.25,-.05));
        var n=edit.nudge;
        var clip=seq.clip();
        assert "OCCUPIED".equals(n.plan(clip,edit,10,5,0,64,.25,0,32));
        assert "LOOP EDGE".equals(n.plan(clip,edit,-10,0,0,64,.25,0,32));
        assert "LOOP EDGE".equals(n.plan(clip,edit,10,31,0,64,.25,0,32));
        nextNote=9;
        assert n.plan(clip,edit,109,5,0,64,.25,0,32)==null && n.moves.size()==3;
        for(var move:n.moves)assert move.columns()==1 && Math.abs(move.offset()-.09-edit.timing.get(move.pitch()).offset())<.00001;
        assert n.plan(clip,edit,-51,5,0,64,.25,0,32)==null;
        for(var move:n.moves)assert Math.abs(move.columns()+move.offset()+.51-edit.timing.get(move.pitch()).offset())<.00001;
        System.out.println("PASS: Three-note timing differences, early and late loop edges and one blocked pitch");
    }
    private void transposition(){
        var g=new PadGrid((_,_,_)->{});g.sync(0,0xab5);g.split(true);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        content=true;clipScene=0;step=2;duration=.325;offset=.09;
        triad=new java.util.TreeSet<>(java.util.Set.of(48,52,55));
        seq.update(true,false,0);seq.melodicStep(2,true,5);
        assert seq.canTranspose(1,false) && seq.canTranspose(-1,true) && seq.canNudge(1,true);
        assert triad.contains(48) && seq.melody.edit.nudge.hundredths==0;
        System.out.println("PASS: chord navigation previews leave notes and pending moves untouched");
        seq.transpose(1,true,10);seq.transpose(1,false,30);
        assert seq.chordDisplay(35).value().equals("+1 ST");
        assert seq.melody.label().equals("C#2 F2 G#2") && seq.melody.selected(53);
        assert triad.contains(48);seq.melodicStep(2,false,50);
        assert triad.equals(java.util.Set.of(49,53,56)) && g.pitch(0)==48;
        seq.melodicStep(2,true,100);seq.transpose(-1,true,110);seq.update(true,false,560);seq.update(true,false,1200);
        assert seq.chordDisplay(1200).value().equals("-12 ST");
        seq.transpose(-1,false,1300);seq.melodicStep(2,false,1310);
        assert triad.equals(java.util.Set.of(37,41,44));
        assert velocityWrites==0 && clears==0 && writes.isEmpty() && duration==.325 && offset==.09;
        System.out.println("PASS: Split semitone preview, single octave hold, unchanged timing and keyboard");
        seq.melodicStep(2,true,1400);
        for(int i=0;i<4;i++){seq.transpose(1,true,1401+i*10);seq.transpose(1,false,1405+i*10);}
        seq.melodicStep(2,false,1500);assert triad.equals(java.util.Set.of(41,45,48));
        seq.melodicStep(2,true,1600);
        for(int i=0;i<4;i++){seq.transpose(-1,true,1601+i*10);seq.transpose(-1,false,1605+i*10);}
        seq.melodicStep(2,false,1700);assert triad.equals(java.util.Set.of(37,41,44));
        System.out.println("PASS: Shared chord pitches vacated in the right order in both directions");
        seq.melodicStep(2,true,1800);seq.transpose(-1,true,1810);seq.transpose(-1,false,1840);
        nextNote=3;seq.melodicStep(2,false,1850);
        assert triad.equals(java.util.Set.of(37,41,44));
        seq.melodicStep(2,true,1900);seq.transpose(-1,true,1910);seq.transpose(-1,false,1940);
        assert seq.chordDisplay(1941).value().equals("OCCUPIED");
        seq.melodicStep(2,false,1950);assert triad.contains(37);
        seq.melodicStep(2,true,2000);seq.transpose(1,true,2010);seq.cancelEdits();seq.melodicStep(2,false,2600);
        assert triad.contains(37);
        triad.clear();triad.addAll(java.util.Set.of(0,64,127));
        for(int sign:new int[]{-1,1}){
            seq.melodicStep(2,true,3000);seq.transpose(sign,true,3010);seq.transpose(sign,false,3020);
            assert seq.chordDisplay(3021).value().equals("PITCH LIMIT");seq.melodicStep(2,false,3040);
        }
        assert triad.equals(java.util.Set.of(0,64,127));
        System.out.println("PASS: Transpose collision, late conflict, cancellation and MIDI pitch limits");
        triad.clear();triad.addAll(java.util.Set.of(48,52,55));
        seq.melodicStep(2,true,3100);seq.transpose(1,true,3200);seq.melodicStep(2,false,3700);
        seq.transpose(1,false,3701);assert triad.equals(java.util.Set.of(60,64,67));
        seq.melodicStep(2,true,3800);seq.transpose(-1,true,3810);seq.transpose(-1,false,3820);
        selected=false;seq.melodicStep(2,false,3830);
        assert triad.equals(java.util.Set.of(60,64,67));
        System.out.println("PASS: Transpose step-first release and selection loss");
    }
    private void chordCopy(){
        var g=new PadGrid((_,_,_)->{});g.sync(0,0xab5);g.split(true);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        content=true;clipScene=0;step=2;duration=.325;offset=.09;
        triad=new java.util.TreeSet<>(java.util.Set.of(48,52,55));
        seq.update(true,false,0);seq.copyChord(0,true,1);assert !seq.copyPending();
        seq.copyChord(2,true,10);seq.update(true,false,11);
        assert seq.copyPending() && seq.melodicLamp(26,3)==120 && seq.face().info().contains("PASTE");
        seq.update(true,false,260);assert seq.melodicLamp(26,3)==0;
        seq.copyChord(2,false,265);assert seq.chordPending() && writes.isEmpty();
        seq.moveBar(1,280);assert seq.chordPending() && seq.melodicLamp(26,3)!=120;
        seq.copyChord(15,false,290);assert seq.chordPending() && writes.isEmpty();
        actual=88;duration=.25;offset=0;
        seq.copyChord(4,false,300);
        assert !seq.copyPending() && writes.equals(java.util.List.of(new Hit(20,48,64),new Hit(20,52,64),new Hit(20,55,64)));
        assert copied.size()==3;
        for(var v:copied)assert v.length()==.325 && v.offset()==.09;
        seq.moveBar(-1,350);assert seq.melodicLamp(26,3)==3 && clears==0;
        System.out.println("PASS: Split source flash, empty and occupied steps, loop edge, cross-bar snapshot and paste");
        seq.copyChord(2,true,400);seq.cancelEdits();assert !seq.chordPending();
        seq.copyChord(2,true,420);selected=false;seq.update(true,false,440);
        seq.copyChord(4,false,450);assert !seq.copyPending() && writes.size()==3;
        selected=true;seq.update(true,false,500);seq.copyChord(2,true,520);
        busy=true;seq.update(true,false,540);assert !seq.chordPending();
        System.out.println("PASS: Chord clipboard cancellation, deselection and recording protection");
        var data=java.util.List.of(new ChordCopy.Voice(48,35,.325,.09),
            new ChordCopy.Voice(52,30,.18,-.14),new ChordCopy.Voice(36,100,.44,.01));
        var copy=new ChordCopy(2,0,data);
        nextNote=11;
        assert copy.paste(seq.clip(),10,0,64,.25,0,8).contains("OCCUPIED");
        assert copy.paste(seq.clip(),0,0,64,.25,0,8).contains("LOOP EDGE");
        assert copy.paste(seq.clip(),11,0,64,.25,0,8).contains("OCCUPIED");
        assert writes.size()==3;
        assert copy.paste(seq.clip(),6,0,64,.25,0,8)==null;
        assert copied.subList(3,6).equals(data);
        System.out.println("PASS: Per-note velocity, length, early and late offsets, blocked last pitch prevents all writes");
    }
    private void splitDelete(){
        var g=new PadGrid((_,_,_)->{throw new AssertionError("Delete played a note");});
        g.sync(0,0xab5);g.split(true);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        var slot=new CheckSelectedClip();
        var selection=new SelectedClip(slot.mock(LauncherCursorSlot.class,""),slot.mock(CursorTrack.class,""),slot.mock(Project.class,""));
        content=true;clipScene=0;step=6;track="A";
        triad=java.util.Set.of(48,52,55);
        seq.update(true,false,0);
        java.util.function.IntConsumer erase=pad->{
            selection.tap(SessionEdits.DELETE,true,true,10);
            seq.clearSplit(selection,pad,true,30);
            selection.tap(SessionEdits.DELETE,false,true,50);
            assert slot.edits.isEmpty():slot.edits;
        };
        erase.accept(30);assert deleted.equals(java.util.List.of("clearStepsAtX 0 6"));
        erase.accept(31);assert deleted.size()==1 && selection.face(51).track().equals("EMPTY STEP");
        step=25;seq.moveBar(1,100);erase.accept(17);
        assert deleted.get(1).equals("clearStepsAtX 0 25");
        System.out.println("PASS: Split chord deletion, empty step, second row and second bar, no clip deletion");
        erase.accept(0);erase.accept(7);
        assert deleted.get(2).equals("clearStepsAtY 0 48") && deleted.get(3).equals("clearStepsAtY 0 60");
        g.setLayout("Piano");seq.update(true,false,120);
        erase.accept(8);assert deleted.size()==4;
        erase.accept(9);assert deleted.get(4).equals("clearStepsAtY 0 49");
        g.setLayout("Chromatic");seq.update(true,false,140);
        erase.accept(1);assert deleted.get(5).equals("clearStepsAtY 0 37");
        System.out.println("PASS: Exact Split MIDI pitches, octave distinction, Piano gaps and Chromatic");
        selection.tap(119,true,true,150);slot.scene=1;seq.clearSplit(selection,0,true,160);
        selection.tap(119,false,true,165);slot.scene=0;
        busy=true;erase.accept(0);busy=false;selected=false;erase.accept(0);selected=true;
        clipScene=1;erase.accept(0);clipScene=0;
        selection.tap(119,true,true,170);seq.clearSplit(selection,0,false,180);
        selection.tap(119,false,true,185);
        assert deleted.size()==6 && slot.edits.isEmpty();
        assert writes.isEmpty() && creates==0 && launches==0;
        System.out.println("PASS: Split delete target drift, recording, mismatched cursors and modifier rejection");
    }
    private DrumSteps copyDrum(double timing,double beats){
        var g=new PadGrid((_,_,_)->{});g.setLayout(PadGrid.DRUMS);
        var h=mock(ControllerHost.class,"host");var t=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(h,t,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(h,t,mock(Transport.class,""),mock(Preferences.class,""),g,kit,h.createLauncherCursorSlot(),new Quantisation());
        clipScene=0;content=true;step=2;duration=beats;offset=timing;actual=87;
        seq.update(true,false,100);seq.hit(36,60);seq.update(true,false,400);
        seq.copyModifier(true,true);seq.press(2,450);seq.release(2,470);seq.copyModifier(false,false);
        assert seq.copyPending() && writes.isEmpty();
        return seq;
    }
    private void rejected(DrumSteps seq,int i,long now){
        seq.press(i,now);seq.release(i,now+1);
        assert seq.copyPending() && writes.isEmpty() && copied.isEmpty() && clears==0;
    }
    private void drumOverlap(){
        var seq=copyDrum(.09,1.0);
        nextNote=8;neighbourOffset=0;
        rejected(seq,7,500);
        rejected(seq,4,510);
        seq.update(true,false,710);assert seq.lamp(2)==0;
        seq.update(true,false,960);assert seq.lamp(2)==120;
        System.out.println("PASS: long kick and late tail blocked before next kick, source keeps flashing");
        nextNote=15;neighbourOffset=-.3;
        seq.moveBar(1,1000);seq.update(true,false,1150);
        rejected(seq,12,1160);
        offset=0;duration=.1;actual=42;
        seq.press(11,1200);seq.release(11,1210);
        assert !seq.copyPending() && writes.equals(java.util.List.of(new Hit(27,36,87)));
        assert copied.equals(java.util.List.of(new ChordCopy.Voice(36,87,1.0,.09)));
        System.out.println("PASS: loop overflow blocked, retry across bars restores copied velocity, length and late offset");
    }
    private void drumEarly(){
        var seq=copyDrum(-.2,.25);
        rejected(seq,0,500);
        nextNote=6;neighbourOffset=0;neighbourDuration=.25;
        rejected(seq,7,520);
        nextNote=8;neighbourOffset=-.3;
        rejected(seq,7,540);
        sustain=7;nextNote=-1;rejected(seq,7,560);sustain=-1;
        nextNote=8;neighbourOffset=-.2;
        seq.press(7,580);seq.release(7,581);
        assert copied.equals(java.util.List.of(new ChordCopy.Voice(36,87,.25,-.2)));
        System.out.println("PASS: early start, previous tail, early neighbour, sustain and exact adjacency");
    }
    private void drumEnd(){
        var seq=copyDrum(0,.25);
        seq.moveBar(1,510);seq.update(true,false,700);
        nextNote=31;neighbourPitch=38;
        seq.press(15,720);seq.release(15,721);
        assert writes.equals(java.util.List.of(new Hit(31,36,87))) && !seq.copyPending();
        System.out.println("PASS: final step ending exactly at loop end with simultaneous snare");
        var late=new ChordCopy.Voice(36,87,.25,.09);
        var early=new ChordCopy.Voice(36,87,.25,-.09);
        assert ChordCopy.conflict(seq.clip(),63,16,64,.25,0,32,late).contains("WINDOW EDGE");
        assert ChordCopy.conflict(seq.clip(),0,16,64,.25,0,32,early).contains("WINDOW EDGE");
        assert ChordCopy.conflict(seq.clip(),15,16,64,.25,8,16,late).contains("LOOP EDGE");
        assert ChordCopy.conflict(seq.clip(),16,16,64,.25,8,16,early).contains("LOOP EDGE");
        assert ChordCopy.conflict(seq.clip(),16,16,64,.25,8,16,late)==null;
        System.out.println("PASS: shifted window, nonzero loop start and unseen boundaries");
    }
    static void run(){
        new CheckDrumClip().drumOverlap();new CheckDrumClip().drumEarly();new CheckDrumClip().drumEnd();
        new CheckDrumClip().splitDelete();new CheckDrumClip().chordCopy();new CheckDrumClip().transposition();new CheckDrumClip().chordNudges();new CheckDrumClip().chordControls();new CheckDrumClip().melodic();new CheckDrumClip().verify();new CheckDrumClip().selectionLoss();}
    private void selectionLoss(){
        var g=new PadGrid((_,_,_)->{});g.setLayout(PadGrid.DRUMS);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,g,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),g,kit,host.createLauncherCursorSlot(),new Quantisation());
        seq.update(true,false,0);seq.hit(36,85);selected=false;seq.press(0,2);assert creates==0;
        selected=true;seq.press(0,4);assert creates==1;
        selected=false;content=true;clipScene=0;seq.update(true,false,20);
        assert writes.isEmpty() && launches==0;
        selected=true;step=4;seq.update(true,false,30);seq.press(4,40);assert seq.holding();
        selected=false;seq.release(4,50);assert clears==0;
        selected=true;seq.press(4,60);selected=false;seq.volume(1,62);seq.wheel(1,63);
        assert velocityWrites==0 && duration==0.19;
        seq.press(6,80);assert writes.isEmpty();
        System.out.println("PASS: deselection with unchanged scene blocks creation, launch, release and edits");
    }
    private void verify(){
        var grid=new PadGrid((_,_,_)->{});grid.setLayout(PadGrid.DRUMS);
        var host=mock(ControllerHost.class,"host");var cursor=mock(CursorTrack.class,"cursor");
        var kit=new DrumKit(host,cursor,grid,mock(SettableEnumValue.class,""),mock(SettableStringValue.class,""));
        var settings=new Quantisation();
        var seq=new DrumSteps(host,cursor,mock(Transport.class,""),mock(Preferences.class,""),grid,kit,host.createLauncherCursorSlot(),settings);
        seq.update(true,false,0);seq.press(0,1);assert creates==0;
        seq.hit(36,45);seq.press(0,2);seq.release(0,3);seq.press(4,4);seq.release(4,5);assert creates==1;
        content=true;seq.update(true,false,10);assert writes.isEmpty() && launches==0;
        clipScene=0;seq.update(true,false,20);
        assert writes.equals(java.util.List.of(new Hit(0,36,45),new Hit(4,36,45))) && launches==1;
        head=17;seq.update(true,false,30);assert seq.face().head()==1;
        assert seq.playingBeat()==4.25 && seq.selectedDrum()==36;
        grid.toggleFullVelocity();seq.hit(38,33);seq.press(7,31);
        assert seq.selectedDrum()==38;
        assert writes.get(2).equals(new Hit(23,38,127)) && launches==1;
        busy=true;seq.update(true,false,40);seq.press(1,41);assert writes.size()==3;
        busy=content=false;head=-1;scene=1;seq.update(true,false,50);seq.press(2,51);
        scene=clipScene=2;content=true;seq.update(true,false,55);assert writes.size()==3 && launches==1;
        content=false;seq.update(true,false,60);seq.press(3,61);
        record=content=true;seq.update(true,false,70);assert writes.size()==4 && launches==1;
        track="other";seq.update(true,false,80);seq.press(5,81);assert writes.size()==4;
        seq.hit(36,12);step=4;seq.update(true,false,100);
        seq.press(4,101);assert seq.editor(400)==null && seq.editor(401).velocity==64;
        seq.release(4,450);assert clears==0 && velocityWrites==0;
        seq.press(4,500);seq.volume(3,510);assert seq.editor(511).velocity==67;
        seq.volume(-1,520);seq.release(4,521);assert actual==66 && clears==0;
        head=20;step=20;seq.update(true,false,600);seq.press(4,601);
        head=1;seq.update(true,false,1000);assert seq.editor(1000).bar==2;
        seq.volume(99,1010);assert actual==127;
        seq.volume(-180,1020);assert actual==1;
        seq.release(4,1030);assert !seq.holding() && clears==0;
        seq.update(true,false,1100);assert seq.face().head()==1;
        step=4;seq.press(4,1101);seq.volume(-1,1103);seq.release(4,1105);assert clears==0;
        seq.press(4,1110);seq.release(4,1130);assert clears==1;
        seq.press(4,1140);scene++;seq.update(true,false,1150);seq.volume(5,1151);seq.release(4,1160);
        assert clears==1 && velocityWrites==4 && writes.size()==4;
        scene=clipScene;step=-1;seq.update(true,false,1200);seq.press(5,1210);
        seq.volume(-2,1211);seq.release(5,1212);step=5;seq.update(true,false,1250);
        assert actual==125 && velocityWrites==5;
        seq.press(5,1300);seq.cancelEdits();seq.release(5,1340);assert clears==1;
        seq.press(5,1400);seq.hit(38,46);seq.volume(1,1401);seq.release(5,1402);
        assert clears==1 && velocityWrites==5;
        grid.toggleFullVelocity();content=false;head=-1;
        seq.update(true,false,1500);seq.hit(36,41);seq.press(2,1501);
        seq.volume(2,1503);seq.release(2,1510);content=true;
        seq.update(true,false,1520);
        assert writes.get(5).equals(new Hit(2,36,43)) && launches==1;
        seq.update(true,false,1600);
        assert seq.canMove(1) && !seq.canMove(-1);
        seq.moveBar(1,1610);seq.moveBar(1,1615);
        assert seq.face().info().contains("BAR 2/2") && !seq.canMove(1);
        seq.hit(38,67);seq.update(true,false,1620);
        seq.press(2,1630);seq.moveBar(-1,1640);seq.release(2,1650);
        assert writes.getLast().equals(new Hit(18,38,67)) && seq.face().info().contains("BAR 2/2");
        seq.moveBar(-1,1700);seq.moveBar(-1,1710);
        assert seq.face().info().contains("BAR 1/2");
        seq.moveBar(1,1730);head=3;seq.update(true,false,1740);
        assert !seq.manualMode() && seq.face().head()==3 && seq.face().info().contains("BAR 1/2");
        head=21;seq.update(true,false,1750);assert seq.face().info().contains("BAR 2/2");
        head=-1;seq.update(true,false,1760);assert seq.canMove(1);
        seq.moveBar(1,1770);scene++;clipScene=scene;seq.update(true,false,1780);
        assert seq.canMove(1) && launches==1;
        int before=writes.size();
        settings.open();settings.click();settings.click();settings.turn(-2);
        seq.update(true,false,1800);seq.update(true,false,1900);
        assert size==0.5 && seq.face().valid()==8 && writes.size()==before;
        seq.press(8,1901);seq.release(8,1902);assert writes.size()==before;
        seq.moveBar(1,1910);seq.press(1,1911);seq.release(1,1912);
        assert writes.getLast().step()==9;
        settings.turn(3);seq.update(true,false,2000);seq.update(true,false,2090);
        assert size==1.0/6 && seq.face().info().contains("BAR 2/2 P1/2");
        seq.moveBar(1,2100);assert seq.face().valid()==8 && !seq.canMove(1);
        seq.press(7,2101);seq.release(7,2102);assert writes.getLast().step()==47;
        seq.moveBar(-1,2110);seq.moveBar(-1,2120);
        assert seq.face().info().contains("BAR 1/2 P2/2");
        head=24;seq.update(true,false,2200);assert seq.face().head()==0;
        head=43;seq.update(true,false,2300);assert seq.face().head()==3 && seq.face().valid()==8;
        assert writes.size()==before+2 && clears==1;
        head=-1;step=0;actual=73;seq.hit(36,111);seq.update(true,false,2400);
        checkPaste=true;
        int original=writes.size();
        seq.copyModifier(true,true);seq.press(1,2410);seq.release(1,2420);
        assert !seq.copyPending() && writes.size()==original;
        seq.press(0,2430);seq.release(0,2440);seq.copyModifier(false,false);
        assert seq.copyPending() && !seq.holding();
        seq.press(0,2450);assert seq.copyPending() && writes.size()==original;
        seq.moveBar(1,2460);seq.moveBar(1,2470);
        seq.press(3,2480);seq.release(3,2490);
        assert !seq.copyPending() && writes.size()==original+1 && writes.getLast().equals(new Hit(27,36,73));
        seq.moveBar(-1,2500);seq.moveBar(-1,2510);
        seq.copyModifier(true,true);seq.press(0,2520);assert seq.copyPending();
        seq.cancelEdits();assert !seq.copyPending();
        seq.press(0,2530);scene++;clipScene=scene;seq.update(true,false,2540);assert !seq.copyPending();
        assert writes.size()==original+1 && clears==1;
        seq.hit(36,99);seq.update(true,false,3000);seq.press(0,3001);
        seq.update(true,false,3010);assert seq.lamp(0)==120;
        seq.update(true,false,3260);assert seq.lamp(0)==0;
        seq.moveBar(1,3270);assert seq.lamp(0)!=0;
        seq.moveBar(-1,3280);assert seq.lamp(0)==0;
        seq.copyModifier(false,false);seq.press(2,3281);assert seq.lamp(0)==120;
        seq.copyModifier(true,true);seq.press(0,3300);seq.update(true,false,3560);
        assert seq.lamp(0)==0;seq.cancelEdits();assert seq.lamp(0)==120;
        seq.copyModifier(false,false);step=0;nextNote=2;duration=size;
        seq.press(0,3600);seq.wheel(3,3601);seq.wheel(-1,3602);
        assert Math.abs(duration/size-1.2)<1e-6 && seq.editor(3603).title().startsWith("LENGTH");
        assert seq.lamp(1)==PadGrid.BRIGHT;
        seq.wheel(22,3604);assert Math.abs(duration/size-2)<1e-6;
        seq.volume(2,3605);assert actual==75 && seq.editor(3606).title().startsWith("VELOCITY");
        seq.wheel(-28,3607);assert Math.abs(duration/size-0.1)<1e-6 && actual==75;
        seq.release(0,3610);assert clears==1;
        seq.press(0,3620);seq.volume(0,3621);seq.release(0,3622);assert clears==1;
        seq.press(0,3700);
        assert !seq.canNudge(-1,false) && seq.canNudge(1,false);
        System.out.println("PASS: kick at loop start only allows right nudge");
        seq.arrow(-1,true,false,3710);seq.arrow(-1,false,false,3730);
        assert offset==0 && seq.editor(3731).nudge.equals("LOOP EDGE");
        seq.arrow(1,true,false,3740);seq.arrow(1,false,false,3750);assert Math.abs(offset-0.1)<2e-6;
        assert seq.editor(3751).display("BD").value().equals("start=10");
        seq.arrow(-1,true,true,3760);seq.release(0,3770);assert Math.abs(offset-0.09)<2e-6 && clears==1;
        seq.press(0,3800);seq.arrow(1,true,false,3810);seq.update(true,false,4300);
        seq.arrow(1,false,false,4310);assert step==1 && Math.abs(offset-0.09)<2e-6;
        seq.arrow(1,true,false,4400);seq.arrow(1,false,false,4900);
        assert step==1 && seq.editor(4901).nudge.equals("OCCUPIED");seq.release(0,4910);
        nextNote=-1;step=15;offset=0.4;seq.press(15,5000);
        seq.arrow(1,true,false,5010);seq.arrow(1,false,false,5020);
        assert step==16 && Math.abs(offset+0.5)<1e-6;
        assert seq.editor(5021).display("BD").value().equals("start=1550");
        System.out.println("PASS: absolute nudge time includes grid position, signed offset and triplet resolution");
        seq.arrow(-1,true,false,5030);seq.arrow(-1,false,false,5040);
        assert step==15 && Math.abs(offset-0.4)<2e-6;
        seq.arrow(1,true,false,5050);scene++;clipScene=scene;seq.update(true,false,5600);
        assert step==15 && !seq.holding() && clears==1;
        double right=DrumSteps.tickSafe(0.1);
        assert (int)(((4+right)*0.25-1)*400)==10;
        assert (int)(((4+DrumSteps.tickSafe(right-0.01))*0.25-1)*400)==9;
        assert DrumSteps.tickSafe(right)==right && DrumSteps.tickSafe(right-0.1)==0;
        assert DrumSteps.tickSafe(0.12345)==0.12345;
        System.out.println("PASS: tick boundary 10 to 09 without accumulating timing bias");
        System.out.println("PASS: nudge early release, 10%, 1%, long press once, edge, occupied, grid crossing and scene cancellation");
        System.out.println("PASS: Volume velocity, wheel length on triplets, next hit, minimum, lighting and touch protection");
        System.out.println("PASS: source flashes only on original page and stops after paste or cancel");
        System.out.println("PASS: copy one hit, empty source, occupied retry, triplet bar, velocity, duration, cancel and scene change");
        System.out.println("PASS: independent grid sizes, short pages, last triplet, bar preservation and playback");
        System.out.println("PASS: stopped bar navigation, boundaries, drum changes, held step, playback and clip reset");
        System.out.println("PASS: step inspection, quick tap, both wheel directions, bounds, bar pinning, delayed note and cancellation");
        System.out.println("PASS: delayed clip creation, single launch, record protection, cursor changes, bar two and Full Velocity");
    }
}
