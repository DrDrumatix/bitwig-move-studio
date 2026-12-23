package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Fail on any value or lock writes, including when changing display modes. */
final class CheckHighlights {
    private String mode;
    private int writes;
    private final boolean[] lit=new boolean[18];
    private <T> T mock(Class<T> type,int i){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,args)->{
            return switch(m.getName()){
                case "getEnumSetting" -> {
                    assert args[0].equals("Highlighting");
                    assert Arrays.equals((String[])args[2],new String[]{"All","Last clicked only","Off"});
                    mode=(String)args[3];yield mock(SettableEnumValue.class,-1);
                }
                case "get" -> mode;
                case "markInterested" -> null;
                case "setIndication" -> {lit[i]=(boolean)args[0];writes++;yield null;}
                default -> throw new AssertionError(m);
            };
        }));
    }
    private void verify(){
        ParameterHighlights h=new ParameterHighlights(mock(Preferences.class,-1));
        RemoteControl[] primary=new RemoteControl[8],device=new RemoteControl[8];
        for(int i=0;i<8;i++){primary[i]=mock(RemoteControl.class,i);device[i]=mock(RemoteControl.class,i+8);}
        Parameter first=mock(Parameter.class,16),second=mock(Parameter.class,17);
        assert mode.equals("Last clicked only");
        h.update(primary,null);assert writes==0;
        h.update(primary,first);h.update(device,first);
        assert writes==1 && lit[16];
        mode="All";h.update(primary,first);
        for(int i=0;i<16;i++)assert lit[i]==(i<8);
        h.update(device,first);
        for(int i=0;i<16;i++)assert lit[i]==(i>=8);
        int prior=writes;h.update(device,first);assert prior==writes;
        assert h.bankShown();
        int[] expected={127,3,7,11,44,20,23,1};
        for(int i=0;i<8;i++){
            assert TrackButtons.remoteLight(i,255,false,false)==expected[i];
            assert TrackButtons.remoteLight(i,255^(1<<i),false,false)==0;
            assert TrackButtons.remoteLight(i,255,true,false)==0;
            assert TrackButtons.remoteLight(i,255,false,true)==0;
            assert TrackButtons.remoteLight(i,255,true,true)==0;
        }
        h.update(null,first);assert !h.bankShown() && lit[16];
        for(int i=0;i<16;i++)assert !lit[i];
        h.update(primary,first);assert h.bankShown();
        System.out.println("PASS: eight Remote Controls colours, unassigned slots, mode exclusions and pinned Volume across Mix Session");
        mode="Last clicked only";h.update(device,first);
        assert lit[16];for(int i=0;i<16;i++)assert !lit[i];
        h.clearTarget();assert !lit[16];
        h.update(primary,second);assert lit[17];
        mode="Off";h.update(primary,second);
        assert Arrays.equals(lit,new boolean[18]);
        h.update(primary,first);assert !lit[16];
        mode="Last clicked only";h.update(primary,first);assert lit[16];
        h.update(device,null);assert !lit[16];
        mode="All";h.update(primary,second);h.close();
        assert Arrays.equals(lit,new boolean[18]);
        System.out.println("PASS: three live highlight settings, last-click default, both banks, pin swaps, clearing and shutdown without parameter edits");
    }
    static void run(){new CheckHighlights().verify();}
}
