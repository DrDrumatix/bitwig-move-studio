package movestudio;

import java.util.function.*;

/** Guard recurring host polls only. Never resubmit a MIDI event or an edit. */
final class Recovery {
    private final Consumer<String> report;
    private final String name;
    private int failures;
    Recovery(String name,Consumer<String> report){this.name=name;this.report=report;}

    static void cleanup(Consumer<String> log,Runnable... actions){
        for(var action:actions){
            try{action.run();}
            catch(RuntimeException | LinkageError e){
                try{log.accept(e.toString());}catch(RuntimeException | LinkageError ignored){}
            }
        }
    }
    void poll(int interval,Runnable work,Runnable abort,IntConsumer schedule){
        try{
            work.run();
            failures=0;
        }catch(RuntimeException | LinkageError e){
            if(++failures==1)cleanup(report,abort,()->report.accept(name+" | "+e.getClass().getSimpleName()+" | recovering"));
        }finally{
            schedule.accept(failures==0?interval:Math.min(1000,interval<<Math.min(6,failures)));
        }
    }
}
