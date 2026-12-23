package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;

final class CheckReturn {
    private boolean selected=true,any=true,queued,busy,group;
    private String id="A",type="Instrument";
    private int local,global;
    private <T> T mock(Class<T> api,String field,boolean project){
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},(_,m,_)->{
            String key=m.getName();
            return switch(key){
                case "markInterested" -> null;
                case "returnToArrangement" -> {if(project)global++;else local++;yield null;}
                case "get" -> switch(field){
                    case "isLauncherActive" -> project?any:selected;
                    case "isQueuedForReturnToArrangement" -> queued;
                    case "channelId","name" -> id;
                    case "position" -> 0;
                    case "exists" -> true;
                    case "isGroup" -> group;
                    case "trackType" -> type;
                    default -> throw new AssertionError(field);
                };
                default -> {if(!m.getReturnType().isInterface())throw new AssertionError(key);
                    yield mock(m.getReturnType(),key,project);}
            };
        }));
    }
    static void run(){
        var t=new CheckReturn();
        var r=new ArrangerReturn(t.mock(Track.class,"",false),t.mock(Transport.class,"",true),()->t.busy);
        assert r.lamp(0)==120;
        assert r.shiftLamp(0,true)==120;
        t.busy=true;assert r.shiftLamp(0,true)==0:"Recording must block Shift + Back";t.busy=false;
        assert r.shiftLamp(0,false)==0;
        r.coverageIssue=()->"BANK LIMIT";assert r.shiftLamp(0,true)==0;
        r.coverageIssue=()->null;
        t.selected=false;assert r.shiftLamp(0,true)==16;
        t.any=false;assert r.shiftLamp(0,true)==0;
        t.any=t.selected=t.queued=true;
        assert r.shiftLamp(0,true)==120 && r.shiftLamp(220,true)==0;
        assert r.shiftLamp(0,false)==0 && r.idleLamp(0,false)==120;
        System.out.println("PASS: Shift Back blocked, recording, coverage, hold-only, queued and plain Back cues");
        t.queued=true;assert r.lamp(0)==120 && r.lamp(220)==0;t.queued=false;
        t.selected=false;assert r.lamp(0)==0;t.selected=true;
        r.press(0,true);r.press(10,true);r.release(110,false,true);r.release(140,true,true);
        assert t.local==1 && t.global==0;
        t.queued=true;r.update(200,true,true);assert r.face(200).name().equals("QUEUED");
        t.selected=t.queued=false;r.update(500,true,true);assert r.face(500).name().equals("ARRANGER");
        r.press(600,true);r.release(700,true,true);assert t.local==1;
        r.press(900,true);r.update(1899,true,true);assert t.global==0;
        r.update(1900,true,true);r.update(2000,true,true);r.release(2100,true,true);
        assert t.local==1 && t.global==1;
        t.any=false;r.update(2200,true,true);assert r.face(2200).name().equals("ARRANGER");
        assert r.face(4200)==null;
        System.out.println("PASS: source light, queued and confirmed returns, Shift-first release, exactly one global command");
        t.any=t.selected=true;
        r.press(4300,true);t.id="B";r.release(4350,true,true);
        t.busy=true;r.press(4500,true);r.release(6000,true,true);t.busy=false;
        r.press(6100,true);r.update(7200,false,true);r.release(7300,true,true);
        r.press(7400,true);r.release(7500,true,false);
        for(String type:new String[]{"Effect","Master","Instrument"}){
            t.type=type;t.group=type.equals("Instrument");r.press(7600,true);r.release(7700,true,true);
        }
        assert t.local==1 && t.global==1;
        System.out.println("PASS: stale selection, recording, offline, busy, FX, Master and group return guards");
    }
}
