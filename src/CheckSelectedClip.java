package movestudio;
import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.*;

final class CheckSelectedClip {
    boolean armed,playing=true,follow;
    void takeTest(){follow=true;
        var take=new NewTake(mock(CursorTrack.class,""),mock(LauncherCursorSlot.class,""),mock(Project.class,""),mock(Transport.class,""),()->false);
        for(String type:new String[]{"Effect","Master"}){
            kind=type;assert !take.available();
        }
        kind="Instrument";
        empty=true;assert !take.available();empty=false;
        assert take.available();take.prepare(0);
        take.update(1);take.update(100);take.update(200);
        assert edits.equals(List.of("select4","stop")):edits;
        assert !take.available() && take.face(201).name().equals("NEW CLIP");
        assert take.record(127,220);take.record(0,230);assert edits.size()==2;
        armed=true;assert take.record(127,240);take.record(127,241);take.record(0,250);
        recording=true;empty=false;take.update(260);assert take.recording();
        take.record(127,270);take.record(0,280);recording=false;take.update(290);
        assert edits.equals(List.of("select4","stop","record","launch","launchRelease")):edits;
        assert !take.recording() && !take.record(127,300);
        edits.clear();scene=7;playing=false;take.prepare(500);
        for(int i=0;i<10;i++)take.update(510+i*120);
        assert edits.equals(List.of("append","select7","select8")):edits;
        track="B";take.update(2000);assert !take.record(127,2100);
        System.out.println("PASS: New Clip skip, track stop, arm guard, take, finish, append, selection change");
    }
    boolean selected=true,recording,empty;
    int scene,left,count=8,free=4;
    int index(String key){return left+Integer.parseInt(key.split(":")[1]);}
    String track="A",kind="Instrument";
    List<String> edits=new ArrayList<>();
    <T> T mock(Class<T> type,String key){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String n=m.getName();
            return switch(n){
                case "markInterested" -> null;
                case "getItemAt" -> mock(ClipLauncherSlot.class,"cell:"+a[0]);
                case "createScene" -> {edits.add("append");selected=false;free=count++;yield null;}
                case "set" -> {assert key.equals("scrollPosition");left=(int)a[0];yield null;}
                case "copySlotsOrScenes" -> {assert index(key)==free;edits.add("copy"+free);free=-1;yield null;}
                case "select" -> {selected=true;if(follow){scene=index(key);empty=scene==free;}edits.add("select"+index(key));yield null;}
                case "stop","record","launch","launchRelease" -> {edits.add(n);yield null;}
                case "clearStepsAtY" -> {edits.add("lane "+a[0]+" "+a[1]);yield null;}
                case "quantize" -> {edits.add("quantize "+a[0]+" "+a[1]);yield null;}
                case "deleteObject","duplicateContent" -> {edits.add(n);yield null;}
                case "channelId" -> mock(m.getReturnType(),type==CursorTrack.class?"cursor":"slot");
                case "get" -> key.contains(":")?switch(key.split(":")[0]){
                    case "name" -> "A";
                    case "sceneIndex" -> index(key);
                    case "exists" -> index(key)<count;
                    case "hasContent" -> index(key)!=free && index(key)!=2;
                    case "isRecordingQueued" -> index(key)==2;
                    case "isRecording" -> false;
                    default -> throw new AssertionError(key);
                }:switch(key){
                    case "position" -> 0;
                    case "arm" -> armed;
                    case "isPlaying","isLauncherActive" -> playing;
                    case "isStopped","isArrangerRecordEnabled" -> false;
                    case "scrollPosition" -> left;
                    case "itemCount" -> count;
                    case "trackType" -> kind;
                    case "cursor" -> track;
                    case "slot","name" -> "A";
                    case "exists" -> true;
                    case "isSelected" -> selected;
                    case "isRecording","isRecordingQueued" -> recording;
                    case "hasContent" -> !empty;
                    case "sceneIndex" -> scene;
                    default -> throw new AssertionError(key);
                };
                default -> {if(!m.getReturnType().isInterface())throw new AssertionError(n);
                    yield mock(m.getReturnType(),key.startsWith("cell:")?n+key.substring(4):n);}
            };
        }));
    }
    static void run(){new CheckSelectedClip().test();new CheckSelectedClip().takeTest();}
    void test(){
        var c=new SelectedClip(mock(LauncherCursorSlot.class,""),mock(CursorTrack.class,""),mock(Project.class,""));
        for(String type:new String[]{"Effect","Master"}){
            kind=type;
            assert !c.editable();c.doubleLoop(100);
            c.tap(119,true,true,110);c.tap(119,false,true,150);
            assert edits.isEmpty();
        }
        kind="Instrument";
        System.out.println("PASS: populated mixer slot cannot trigger Note delete or loop doubling");
        for(int cc:new int[]{60,119}){
            c.tap(cc,true,true,0);c.tap(cc,false,true,500);
            c.tap(cc,true,true,600);c.cancel();c.tap(cc,false,true,620);
            c.tap(cc,true,true,650);scene++;c.tap(cc,false,true,670);
            c.tap(cc,true,true,700);c.tap(cc,false,true,780);c.tap(cc,false,true,790);c.advance(800);c.advance(880);c.advance(960);
        }
        empty=true;c.doubleLoop(800);empty=false;
        selected=false;c.doubleLoop(900);selected=true;
        recording=true;c.doubleLoop(1000);recording=false;
        track="B";c.doubleLoop(1100);track="A";c.doubleLoop(1200);
        assert edits.equals(List.of("copy4","select4","deleteObject","duplicateContent")):edits;
        assert c.face(1300).track().equals("LOOP DOUBLED") && c.face(3199)!=null && c.face(3200)==null;
        edits.clear();count=75;free=71;
        c.tap(60,true,true,3000);c.tap(60,false,true,3100);
        for(int i=0;i<15;i++)c.advance(3100+i*120);
        assert edits.equals(List.of("copy71","select71")):edits;
        edits.clear();scene=73;
        c.tap(60,true,true,6000);c.tap(60,false,true,6100);
        for(int i=0;i<15;i++)c.advance(6100+i*120);
        assert edits.equals(List.of("append","select73","copy75","select75")):edits;
        edits.clear();free=74;
        c.tap(60,true,true,9000);c.tap(60,false,true,9100);
        c.advance(9100);track="B";c.advance(9200);assert edits.isEmpty();
        track="A";var q=new Quantisation();var clip=mock(Clip.class,"clip");
        q.turn(-4);q.click();q.turn(-10);
        c.quantise(clip,true,"A",scene,q,9300);
        assert c.face(9310).track().equals("1/4  50%");
        c.quantise(clip,true,"B",scene,q,9400);
        c.quantise(clip,true,"A",scene+1,q,9500);
        c.quantise(clip,false,"A",scene,q,9600);
        recording=true;c.quantise(clip,true,"A",scene,q,9700);recording=false;
        q.turn(-20);c.quantise(clip,true,"A",scene,q,9800);
        assert edits.equals(List.of("quantize 0.5 1.0")):edits;
        edits.clear();
        for(int k=0;k<6;k++){
            c.tap(119,true,true,10000);
            recording=k==2;
            c.clearDrum(clip,k!=0,k==1?"B":"A",scene+(k==3?1:0),k==4?-1:38,"CH",10020);
            recording=false;c.tap(119,false,true,10040);
            if(k<5)assert edits.isEmpty():edits;
        }
        assert edits.size()==16:edits;
        for(int i=0;i<16;i++)assert edits.get(i).equals("lane "+i+" 38");
        System.out.println("PASS: drum pitch across channels, rejected targets and Delete release");
        System.out.println("PASS: quantise amount and grid, audio, mismatched cursors, recording and zero strength");
        System.out.println("PASS: next free, queued recording, scrolling, append once and focus cancellation");
        System.out.println("PASS: Note clip taps, holds, cancellation, selection, recording, track and double loop guards");
    }
}
