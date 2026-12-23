package movestudio;

import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import static java.lang.foreign.ValueLayout.*;

/** Read the left-button count and held state only while Bitwig is foreground.
 * No event tap, pointer coordinates, keyboard state, synthetic input or files. */
final class MacClick {
    private final Arena memory=Arena.ofAuto();
    private final MemorySegment serial=memory.allocate(8,8);
    private final MemorySegment pid=memory.allocate(JAVA_INT);
    private final MethodHandle front,process,count,button;
    private final int self=(int)ProcessHandle.current().pid();
    private int previous;
    private boolean primed,held;
    MacClick(){
        SymbolLookup os=SymbolLookup.libraryLookup(
            "/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices",memory);
        Linker linker=Linker.nativeLinker();
        front=linker.downcallHandle(os.find("GetFrontProcess").orElseThrow(()->new IllegalStateException("Front process unavailable")),
            FunctionDescriptor.of(JAVA_INT,ADDRESS));
        process=linker.downcallHandle(os.find("GetProcessPID").orElseThrow(()->new IllegalStateException("Process ID unavailable")),
            FunctionDescriptor.of(JAVA_INT,ADDRESS,ADDRESS));
        count=linker.downcallHandle(os.find("CGEventSourceCounterForEventType").orElseThrow(()->new IllegalStateException("Click counter unavailable")),
            FunctionDescriptor.of(JAVA_INT,JAVA_INT,JAVA_INT));
        button=linker.downcallHandle(os.find("CGEventSourceButtonState").orElseThrow(),
            FunctionDescriptor.of(JAVA_BOOLEAN,JAVA_INT,JAVA_INT));
    }
    boolean clicked() throws Throwable {
        if((int)front.invokeExact(serial)!=0 || (int)process.invokeExact(serial,pid)!=0 ||
            pid.get(JAVA_INT,0)!=self){primed=held=false;return false;}
        // 0 = combined session, 1 = left mouse down.
        int current=(int)count.invokeExact(0,1);
        boolean down=(boolean)button.invokeExact(0,0);
        boolean changed=(primed && current!=previous) || (down && !held);
        previous=current;held=down;primed=true;
        return changed;
    }
    boolean down(){return held;}
}
