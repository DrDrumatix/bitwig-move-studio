package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

final class CheckTransport {
    private final List<String> commands=new ArrayList<>();
    private boolean available,playing;
    private String skip="";
    private <T> T proxy(Class<T> api,String label){
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},(_,method,args)->{
            String name=method.getName();
            return switch(name){
                case "markInterested" -> null;
                case "isRecording","isRecordingQueued","isPlaybackQueued","exists","isGroup","isLauncherActive","isStopped","isQueuedForStop","isQueuedForReturnToArrangement" ->
                    proxy(method.getReturnType(),name);
                case "launchWithOptions" -> {
                    assert args[0].equals("none") && args[1].equals("from_start");
                    commands.add("retrigger");yield null;
                }
                case "playPosition","playStartPosition","defaultLaunchQuantization","timeSignature","numerator","denominator","isPlaying","isArrangerRecordEnabled","isArrangerLoopEnabled","canUndo","canRedo" ->
                    proxy(method.getReturnType(),name);
                case "get" -> switch(label){
                    case "exists","isLauncherActive" -> !label.equals(skip);
                    case "isRecording","isRecordingQueued","isPlaybackQueued","isGroup","isStopped","isQueuedForStop","isQueuedForReturnToArrangement" -> label.equals(skip);
                    case "isPlaying" -> playing;
                    case "playPosition" -> 5.25;
                    case "playStartPosition" -> 0.0;
                    case "numerator","denominator" -> 4;
                    case "defaultLaunchQuantization" -> "1";
                    default -> available;
                };
                case "set" -> {commands.add(label+" "+args[0]);yield null;}
                case "jumpToPlayStartPosition" -> {commands.add("jump");yield null;}
                case "play","toggle","togglePlay","undo","redo" -> {commands.add(label+"."+name);yield null;}
                case "incPosition" -> {assert Boolean.FALSE.equals(args[1]);commands.add("move "+args[0]);yield null;}
                default -> throw new AssertionError(name);
            };
        }));
    }
    static void run(){
        CheckTransport test=new CheckTransport();
        var track=test.proxy(Track.class,"track");
        for(String key:List.of("exists","isGroup","isLauncherActive","isStopped","isQueuedForStop","isQueuedForReturnToArrangement")){
            test.skip=key;assert !Retrigger.eligible(track);
        }
        test.skip="";assert Retrigger.eligible(track);
        var slot=test.proxy(ClipLauncherSlot.class,"slot");
        assert !Retrigger.fire(slot);
        test.playing=true;
        for(String guard:List.of("isRecording","isRecordingQueued","isPlaybackQueued")){
            test.skip=guard;assert !Retrigger.fire(slot);
        }
        test.skip="";assert Retrigger.fire(slot) && test.commands.equals(List.of("retrigger"));
        test.playing=false;
        test.commands.clear();
        System.out.println("PASS: only active non-group tracks retrigger immediately from start");
        TransportControls c=new TransportControls(test.proxy(Transport.class,"transport"),
            test.proxy(Application.class,"app"),null,null);
        assert !c.handle(14,1,false,0);
        assert !c.handle(49,127,false,0);
        assert c.handle(56,127,false,0) && c.handle(56,0,false,1);
        assert test.commands.isEmpty();
        test.available=true;
        for(int cc:new int[]{85,86,58,56}){
            assert c.handle(cc,127,false,2);
            assert c.handle(cc,127,false,3);
            if(cc==56)assert !c.undoLit(3);
            assert c.handle(cc,0,false,4);
        }
        assert !c.undoLit(353) && c.undoLit(354);
        assert c.showUndo(2001) && !c.showUndo(2002);
        assert !OledNotice.interrupt(128,68,64) && !OledNotice.interrupt(144,68,0);
        assert !OledNotice.interrupt(160,68,110) && !OledNotice.interrupt(176,Mapping.SHIFT,127);
        assert OledNotice.interrupt(144,0,127) && OledNotice.interrupt(176,79,127);
        c.dismissNotice();assert c.notice(5)==null && !c.undoLit(5);
        System.out.println("PASS: two-second OLED notice, touch interruption, independent LED feedback");
        assert Jog.grid("1",4,4)==4 && Jog.grid("1",3,4)==3 && Jog.grid("2",6,8)==6;
        assert Jog.grid("1/4",4,4)==1 && Jog.grid("1/8",4,4)==0.5;
        Screen oled=new Screen();oled.history("UNDO");assert oled.data[0]!=0;
        c.handle(56,127,true,953);c.handle(56,127,true,954);c.handle(56,0,false,955);
        assert "REDO".equals(c.notice(960)) && test.commands.removeLast().equals("app.redo");
        test.available=false;c.handle(56,127,true,2000);c.handle(56,0,true,2001);assert !c.undoLit(2002);
        assert c.handle(14,1,true,5) && c.handle(14,127,true,6);
        assert test.commands.equals(List.of("transport.togglePlay","isArrangerRecordEnabled.toggle",
            "isArrangerLoopEnabled.toggle","app.undo","move 1.0","move -1.0")):test.commands;
        test.commands.clear();test.playing=true;
        c.handle(14,1,true,10);c.handle(14,1,true,30);
        assert test.commands.equals(List.of("playStartPosition 13.25","jump","playStartPosition 0.0",
            "playStartPosition 17.25","jump","playStartPosition 0.0")):test.commands;
        test.commands.clear();
        for(boolean running:new boolean[]{true,false}){
            test.playing=running;
            c.handle(85,127,true,2100);c.handle(85,127,false,2101);c.handle(85,0,false,2102);
            assert (running?"RESTART":"PLAY").equals(c.notice(2103)) && c.notice(4100)==null && !c.showUndo(2103);
            assert test.commands.equals(List.of(running?"jump":"transport.play"));
            test.commands.clear();
        }
        test.playing=true;
        c.relaunch=()->{test.commands.add("clips");return true;};
        c.handle(85,127,true,2900);c.handle(85,0,false,2901);
        assert test.commands.equals(List.of("clips"));test.commands.clear();
        test.available=true;c.handle(85,127,true,3000);c.handle(85,0,true,3010);
        assert "REC ON".equals(c.notice(3100)) && test.commands.isEmpty();
        test.available=false;c.clipRecording=()->true;
        c.handle(85,127,true,3200);c.handle(85,0,false,3201);
        assert test.commands.isEmpty();
        c.coverageIssue=()->"BANK LIMIT";
        for(boolean running:new boolean[]{false,true}){
            test.playing=running;
            c.handle(85,127,true,3250);c.handle(85,0,false,3251);
            assert "BANK LIMIT".equals(c.notice(3260)) && test.commands.isEmpty();
        }
        System.out.println("PASS: coverage limit blocks Shift Play without jumping, starting or relaunching");
        c.handle(85,127,false,3300);c.handle(85,0,true,3301);
        assert test.commands.equals(List.of("transport.togglePlay"));
        System.out.println("PASS: Shift Play clip retrigger, arranger jump, stopped, running, repeated CC, release order and recording guards");
        System.out.println("PASS: single actions on press, unavailable Undo, Shift-only jog, no feedback writes");
    }
}
