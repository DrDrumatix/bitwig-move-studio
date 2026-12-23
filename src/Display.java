package movestudio;

import com.bitwig.extension.api.MemoryBlock;
import com.bitwig.extension.controller.api.*;
import java.util.function.Consumer;

/** Only the controller thread writes frames. Never queue a native transfer past exit. */
final class Display {
    private final Screen screen=new Screen();
    private final MemoryBlock header,pixels;
    private final UsbOutputPipe pipe;
    private final Consumer<String> report;
    private KeySync.View drawn;
    private KeySync.Focus focus;
    private String headerText="";
    private boolean showingParameter;
    private String showingUndo;
    private Readout previous;
    private String caption;
    private SessionView sessionPage;
    private SlotSelection.Face previousSlot;
    private String padType;
    private DrumSteps.Face previousDrum;
    private static final int TIMEOUT_MS=10;
    private final java.util.function.LongSupplier clock;
    private int failures;
    private long retryAt,refreshAt;
    private boolean closed,confirmed,paused,redraw=true;

    Display(ControllerHost host,Consumer<String> report){
        this(host,report,()->System.nanoTime()/1_000_000L);
    }
    Display(ControllerHost host,Consumer<String> report,java.util.function.LongSupplier clock){
        this.clock=clock;
        this.report=report;
        HardwareDevice device=host.hardwareDevice(0);
        UsbPipe endpoint=device instanceof UsbDevice usb?usb.iface(0).pipe(0):null;
        pipe=endpoint instanceof UsbOutputPipe output && output.endpointAddress()==1 &&
                output.transferType()==UsbTransferType.BULK?output:null;
        header=host.allocateMemoryBlock(Screen.HEADER.length);
        header.createByteBuffer().put(Screen.HEADER);
        pixels=host.allocateMemoryBlock(screen.data.length);
        if(pipe==null)report.accept("Select Move Display");
    }
    void render(KeySync.View view,KeySync.Focus mode,String title,String layout,boolean showParameter,Readout target,String label,String undo,SessionView session,SlotSelection.Face slot,DrumSteps.Face drum){
        long now=clock.getAsLong();
        if(closed || paused || pipe==null || now<retryAt)return;
        try{
            boolean changed=showParameter ? (!java.util.Objects.equals(target,previous) || !java.util.Objects.equals(label,caption))
                    : !view.equals(drawn) || mode!=focus || !title.equals(headerText) || !java.util.Objects.equals(layout,padType);
            if(redraw || !java.util.Objects.equals(sessionPage,session) || !java.util.Objects.equals(previousSlot,slot) || !java.util.Objects.equals(undo,showingUndo) || (undo==null && (changed || showParameter!=showingParameter || !java.util.Objects.equals(previousDrum,drum)))){
                previousSlot=slot;
                previousDrum=drum;
                showingUndo=undo;
                sessionPage=session;
                padType=layout;
                caption=label;
                if(undo!=null)screen.history(undo);
                else if(showParameter)screen.parameter(target,label);
                else if(slot!=null)screen.slot(slot);
                else if(session!=null)screen.session(session);
                else if(layout!=null)screen.keyMenu(view,mode,layout);
                else if(drum!=null)screen.drums(drum);
                else screen.draw(view,mode,title);
                previous=target;showingParameter=showParameter;headerText=title;
                pixels.createByteBuffer().put(screen.data);
                drawn=view;focus=mode;redraw=false;
            }else if(now<refreshAt)return;
            if(pipe.write(header,TIMEOUT_MS)!=Screen.HEADER.length){failed(now,"Short header");return;}
            if(pipe.write(pixels,TIMEOUT_MS)!=screen.data.length){failed(now,"Short frame");return;}
            refreshAt=now+500;
            failures=0;
            if(!confirmed){confirmed=true;report.accept("Connected | 128 x 64");}
        }catch(RuntimeException ex){failed(now,ex.getClass().getSimpleName());}
    }
    private void failed(long now,String cause){
        confirmed=false;redraw=true;
        if(++failures>=3){
            paused=true;
            report.accept(cause+" | paused, use Resume");
        }else{
            retryAt=now+250L*failures;
            report.accept(cause+" | retry "+failures+"/2");
        }
    }
    void togglePause(){
        if(closed || pipe==null)return;
        paused=!paused;
        if(paused)report.accept("USB idle | paused");
        else {redraw=true;confirmed=false;failures=0;retryAt=0;report.accept("Resuming display");}
    }
    boolean ready(){return confirmed && !closed && !paused;}
    void close(){closed=true;}
}
