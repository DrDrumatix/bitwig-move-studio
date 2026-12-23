package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.*;

final class CheckTrackEdits {
    private String id="test";
    private boolean group;
    private List<String> calls=new ArrayList<>();
    private <T> T mock(Class<T> api,String label){
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},(_,m,_)->switch(m.getName()){
            case "trackType","exists","channelId","isGroup","position","name" -> mock(m.getReturnType(),m.getName());
            case "get" -> switch(label){
                case "exists" -> true;
                case "isGroup" -> group;
                case "trackType" -> "Instrument";
                case "position" -> 1;
                default -> id;
            };
            case "duplicateObject","deleteObject" -> {calls.add(m.getName());yield null;}
            default -> throw new AssertionError(m);
        }));
    }
    void run(){
        Track[] bank={mock(Track.class,"")};
        var e=new TrackEdits();
        var m=new SessionEdits();
        for(boolean mix:new boolean[]{true,false}){
            int s=mix?144:176,n=mix?16:43,cc=mix?119:60;
            m.modifier(cc,127);e.begin(bank,true);
            assert e.intercept(s,n,127,mix,false,m);
            e.apply(bank,0,true,false,m,1);
            assert e.face(1).track().equals(mix?"TRACK DELETED":"TRACK DUPLICATED");
            assert !m.copyOnly() && !m.deleteOnly();
            assert e.intercept(s,n,127,mix,false,m);
            e.apply(bank,0,true,false,m,2);
            m.modifier(cc,0);
            assert e.intercept(mix?128:s,n,0,mix,false,m);
            assert !e.selectorDown();
        }
        assert calls.equals(List.of("deleteObject","duplicateObject"));
        System.out.println("PASS: Track duplication and deletion, duplicate press protection and release after modifier");
        m.modifier(119,127);
        assert !e.intercept(144,17,127,true,false,m);
        assert !e.intercept(176,43,127,true,false,m);
        assert !e.intercept(144,16,127,true,true,m);
        for(int i=0;i<5;i++){
            m.reset();m.modifier(119,127);e.begin(bank,true);
            if(i==0)id="replacement";
            group=i==1;
            e.apply(i==2?bank.clone():bank,0,i!=3,i==4,m,i);
        }
        assert calls.size()==2;
        System.out.println("PASS: Scene, stop and drum exclusions, track identity, group, bank, modifier and recording guards");
    }
}
