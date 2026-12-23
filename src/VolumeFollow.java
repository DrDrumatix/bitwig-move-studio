package movestudio;

import com.bitwig.extension.controller.api.*;

/** The probe always follows Bitwig. Only the confirmed pin can receive CC 79. */
final class VolumeFollow {
    private static final class Target implements VolumeSelection.Host {
        final LastClickedParameter pin;
        final Parameter probe,param;
        final SettableBooleanValue locked;
        final BooleanValue same;
        final SettableRangedValue amount;
        final ParameterHighlights highlights;
        Target(ControllerHost host,ParameterHighlights highlights){
            this.highlights=highlights;
            LastClickedParameter follow=host.createLastClickedParameter("MOVE_VOLUME_B","Move pointer");
            pin=host.createLastClickedParameter("MOVE_VOLUME_A","Move Volume");
            probe=follow.parameter();param=pin.parameter();
            locked=pin.isLocked();same=probe.createEqualsValue(param);
            locked.markInterested();same.markInterested();
            probe.name().markInterested();probe.exists().markInterested();
            param.name().markInterested();param.exists().markInterested();
            amount=param.value();amount.markInterested();
            amount.displayedValue().markInterested();amount.discreteValueCount().markInterested();
            follow.isLocked().set(false);locked.set(false);
        }
        public String candidate(){return probe.exists().get()?probe.name().get():"";}
        public String target(){return param.exists().get()?param.name().get():"";}
        public boolean same(){return same.get();}
        public boolean locked(){return locked.get();}
        public void pin(){locked.set(true);}
        public void retarget(){highlights.clearTarget();pin.smartToggleLock();}
        public void clear(){highlights.clearTarget();locked.set(false);}
    }
    private MacClick mouse;
    private final Target target;
    private final VolumeSelection selection;
    private boolean showing;
    private final SettableStringValue targetField,valueField,statusField;
    private String previous="";
    private Readout readout;
    private int moves;
    private static final String GROUP="4  Volume encoder";
    VolumeFollow(ControllerHost host,Preferences prefs,ParameterHighlights highlights){
        target=new Target(host,highlights);
        selection=new VolumeSelection(target);
        targetField=Controller.field(prefs,GROUP,"Target");
        valueField=Controller.field(prefs,GROUP,"Value");
        statusField=Controller.field(prefs,GROUP,"Selection");
        prefs.getSignalSetting("Assignment",GROUP,"Clear target").addSignalObserver(this::clear);
        try{mouse=new MacClick();}
        catch(RuntimeException|LinkageError e){unavailable();}
    }
    private void unavailable(){mouse=null;clear();}
    private void clear(){
        selection.clear();readout=null;showing=false;moves=0;
    }
    void poll(long now){
        if(mouse==null)return;
        boolean click;
        try{click=mouse.clicked();}
        catch(Throwable e){unavailable();return;}
        int prior=selection.pins();
        selection.poll(now,click,mouse.down());
        if(prior!=selection.pins()){showing=true;moves=0;}
    }
    Parameter pinnedParameter(){return selection.ready()?target.param:null;}
    static int delta(int value){return value<64?value:value-128;}
    static boolean touch(int status,int n,int v){
        return status==0x90 && (n==8 || n==56) && v>0;
    }
    static double increment(int value,int steps){
        int ticks=delta(value);
        if(steps>=2 && steps<=128)return Math.signum(ticks)/(steps-1);
        return Math.max(-12,Math.min(12,ticks))/256.0;
    }
    boolean continuous(){return selection.ready() && !FineAdjust.discrete(target.amount.discreteValueCount().get());}
    boolean handle(int status,int n,int v,boolean shifted,FineAdjust fine){
        if(touch(status,n,v)){showing=true;return true;}
        if(status!=0xb0 || n!=79)return false;
        if(v==0)return true;
        showing=true;
        if(!selection.ready())return true;
        int steps=target.amount.discreteValueCount().get();
        fine.apply(target.amount,steps,increment(v,steps),shifted,"Volume");
        moves++;
        return true;
    }
    void update(){
        Readout item=!selection.ready()?null:Readout.from(target.target(),
            target.amount.displayedValue().get(),target.amount.get());
        String value=item==null?"-":item.value();
        String name=item==null?"-":item.name();
        String status=mouse==null?"Click detection unavailable":selection.status()+(item!=null?" | turns "+moves:"");
        String signature=name+"|"+value+"|"+status;
        if(!signature.equals(previous)){
            previous=signature;
            targetField.set(Readout.fit(name,78));valueField.set(Readout.fit(value,78));statusField.set(status);
        }
        readout=item;
    }
    void restore(){showing=selection.ready();}
    void dismiss(){showing=false;}
    boolean visible(){return showing;}
    Readout readout(){return readout;}
    void close(){clear();}
    void diagnostics(DiagnosticPanel panel){panel.include(valueField,statusField);}
}
