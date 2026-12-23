package movestudio;

import com.bitwig.extension.controller.api.*;

/** Independent single-device window. Never scroll the automatic fallback bank. */
final class DeviceNavigation {
    final DeviceBank bank;
    final Device device;
    private final CursorTrack track;
    // Keep a separate reference to the chosen device across edits to the chain.
    private final PinnableCursorDevice anchor;
    private final BooleanValue sameDevice;
    private boolean confirming;
    private String chosen="";
    private String owner="";
    private int wanted=-1,total=-1;
    private boolean selecting;
    private long until,deadline;
    private String warning="";
    DeviceNavigation(CursorTrack track){
        this.track=track;
        track.channelId().markInterested();
        bank=track.createDeviceBank(1);
        bank.setSkipDisabledItems(false);
        bank.setShouldIncludeTrackControlsDevices(false);
        bank.itemCount().markInterested();bank.scrollPosition().markInterested();
        device=bank.getDevice(0);
        anchor=track.createCursorDevice("MOVE_BROWSE_ANCHOR","Move device anchor",0,CursorDeviceFollowMode.FOLLOW_SELECTION);
        anchor.isPinned().markInterested();
        sameDevice=device.createEqualsValue(anchor);sameDevice.markInterested();
        device.exists().markInterested();device.name().markInterested();
        device.isEnabled().markInterested();device.isExpanded().markInterested();
    }
    static int target(int from,int delta,int count){
        if(count<=0)return -1;
        int base=from<0?(delta>0?-1:count):from;
        return Math.max(0,Math.min(count-1,base+delta));
    }
    boolean active(){return wanted>=0;}
    boolean aligned(){
        return active() && owner.equals(track.channelId().get()) && total==bank.itemCount().get()
            && bank.scrollPosition().get()==wanted && device.exists().get();
    }
    private boolean confirmed(){
        return anchor.isPinned().get() && sameDevice.get() && chosen.equals(device.name().get());
    }
    boolean ready(){return aligned() && !selecting && !confirming && confirmed();}
    void reset(){confirming=false;wanted=-1;selecting=false;until=0;warning="";}
    void dismiss(){until=0;}
    private void show(String text,long now){warning=text;until=OledNotice.expires(now);}
    void update(long now){
        String id=track.channelId().get();
        int count=bank.itemCount().get();
        if(!owner.equals(id) || total!=count){
            reset();owner=id;total=count;
        }
        if(!active())return;
        if((selecting || confirming) && now>=deadline){
            reset();show("CHECK DEVICE",now);return;
        }
        if(selecting && aligned()){
            chosen=device.name().get();
            anchor.selectDevice(device);
            anchor.isPinned().set(true);
            device.selectInEditor();selecting=false;confirming=true;
            if(confirmed()){confirming=false;show("",now);}
        }else if(aligned()){
            if(confirmed()){
                if(confirming)show("",now);
                confirming=false;
            }else if(!confirming){
                reset();show("CHECK DEVICE",now);
            }
        }else if(!selecting){
            reset();show("CHECK DEVICE",now);
        }
    }
    void turn(int delta,long now){
        update(now);
        if(delta==0)return;
        if(owner.isBlank() || total<=0){show("NO DEVICES",now);return;}
        wanted=target(wanted,delta,total);
        confirming=false;selecting=true;deadline=now+800;
        bank.scrollPosition().set(wanted);
        show("",now);
    }
    void click(boolean bypass,long now){
        update(now);
        if(!ready()){show(active()?"PLEASE WAIT":"TURN WHEEL",now);return;}
        if(bypass)anchor.isEnabled().toggle();
        else anchor.isExpanded().toggle();
        show("",now);
    }
    String name(){return ready()?Readout.clean(device.name().get()):"LOADING";}
    SlotSelection.Face face(long now,String page){
        if(now>=until)return null;
        if(!warning.isEmpty())return new SlotSelection.Face("DEVICE",warning,track.name().get(),"");
        if(!ready())return new SlotSelection.Face("DEVICE","LOADING","","");
        return new SlotSelection.Face("DEVICE "+(wanted+1)+"/"+total,name(),
            (device.isEnabled().get()?"ON":"BYPASSED")+"  "+(device.isExpanded().get()?"OPEN":"FOLDED"),page);
    }
}
