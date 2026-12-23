package movestudio;

import com.bitwig.extension.controller.api.*;
import com.bitwig.extension.api.MemoryBlock;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;

final class CheckRecovery {
    private final ArrayList<Integer> writes=new ArrayList<>();
    private int shortAt=-1,throwAt=-1;
    private String status;
    private boolean missing,offline;
    private <T> T mock(Class<T> type,int size){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->switch(m.getName()){
            case "hardwareDevice" -> missing?null:mock(UsbDevice.class,0);
            case "iface" -> mock(UsbInterface.class,0);
            case "pipe" -> mock(UsbOutputPipe.class,0);
            case "endpointAddress" -> (byte)1;
            case "transferType" -> UsbTransferType.BULK;
            case "allocateMemoryBlock" -> mock(MemoryBlock.class,((Number)a[0]).intValue());
            case "createByteBuffer" -> ByteBuffer.allocate(size);
            case "write","writeAsync" -> {
                int n=((MemoryBlock)a[0]).createByteBuffer().capacity();
                writes.add(n);
                if(offline || writes.size()==throwAt)throw new IllegalStateException("USB offline");
                int sent=writes.size()==shortAt?n-1:n;
                assert a.length==2;
                assert (int)a[1]>0 && (int)a[1]<=15;
                yield sent;
            }
            default -> throw new AssertionError(m);
        }));
    }
    private long time;
    private Display open(){return new Display(mock(ControllerHost.class,0),s->status=s,()->time);}
    private void draw(Display d){
        d.render(new KeySync.View("C","Major"),KeySync.Focus.FOLLOW,"Piano",null,false,null,null,null,null,null,null);
    }
    static void run(){
        assert new MoveStudio().getVersion().equals(MoveStudio.VERSION);
        var c=new CheckRecovery();var d=c.open();c.shortAt=1;c.draw(d);
        assert c.writes.equals(java.util.List.of(16)) && !d.ready();
        c.time=249;c.draw(d);assert c.writes.size()==1;
        c.time=250;c.draw(d);assert d.ready() && c.writes.equals(java.util.List.of(16,16,1024));
        c.draw(d);assert c.writes.size()==3;
        System.out.println("PASS: synchronous header first, no orphan payload, throttled retry, idle frame suppression");
        c.time=750;c.shortAt=5;c.draw(d);assert !d.ready();
        c.time=1000;c.draw(d);assert d.ready() && c.writes.size()==7;
        d.togglePause();c.time=3000;c.draw(d);assert c.writes.size()==7 && !d.ready();
        d.togglePause();c.draw(d);assert d.ready() && c.writes.size()==9;
        d.close();d.togglePause();c.time=5000;c.draw(d);assert !d.ready() && c.writes.size()==9;
        System.out.println("PASS: short payload recovery, immediate redraw on resume and no transfers after exit");
        c=new CheckRecovery();d=c.open();c.offline=true;
        for(int i=0;i<20;i++){c.time=i*500;c.draw(d);}
        assert !d.ready() && c.writes.size()==3 && c.status.contains("paused");
        c.offline=false;d.togglePause();c.draw(d);assert d.ready();
        c.throwAt=7;c.time+=600;c.draw(d);assert !d.ready();
        c.time+=300;c.draw(d);assert d.ready();
        c=new CheckRecovery();c.missing=true;d=c.open();d.togglePause();c.draw(d);
        assert c.writes.isEmpty() && !d.ready();
        System.out.println("PASS: persistent USB errors pause after three attempts, manual recovery, missing display");
        var events=new ArrayList<String>();
        Recovery.cleanup(events::add,()->{throw new IllegalStateException();},()->events.add("notes"),
            ()->{throw new LinkageError();},()->events.add("ports"));
        assert events.size()==4 && events.get(1).equals("notes") && events.getLast().equals("ports");
        System.out.println("PASS: failed cleanup actions do not suppress later releases");
        for(int rate:new int[]{15,40}){
            var r=new Recovery("test",events::add);
            var delays=new ArrayList<Integer>();events.clear();
            for(int i=0;i<10;i++)r.poll(rate,()->{throw new IllegalStateException();},()->events.add("abort"),delays::add);
            assert events.size()==2 && delays.size()==10 && delays.getLast()<=1000;
            r.poll(rate,()->{},()->events.add("again"),delays::add);
            assert delays.getLast()==rate && events.size()==2;
        }
        System.out.println("PASS: both recurring polls survive exceptions with capped backoff and one warning per outage");
        var grid=new PadGrid((s,_,_)->{
            if(s==128){events.add("off");if(events.size()==1)throw new IllegalStateException();}
        });
        events.clear();grid.sync(0,0xab5);
        for(int i=0;i<3;i++)grid.accept(144,PadGrid.FIRST+i,100);
        try{grid.silence();assert false;}catch(IllegalStateException expected){}
        assert events.size()==3 && grid.heldCount()==0;
        System.out.println("PASS: failed note off still releases every remaining held pitch");
    }
}
