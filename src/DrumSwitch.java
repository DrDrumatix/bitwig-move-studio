package movestudio;

/** Own the full gesture, including pressure and releases after Mute is up. */
final class DrumSwitch {
    interface Bank {
        boolean populated(int slot);
        boolean state(int slot,boolean solo);
        void toggle(int slot,boolean solo);
        String label(int slot);
    }
    private int captured;
    private boolean down;
    private SlotSelection.Face notice;
    private long until;
    void modifier(boolean press){
        if(press && !down)notice=null;
        down=press;
    }
    boolean held(){return down;}
    void reset(){down=false;captured=0;notice=null;}
    SlotSelection.Face face(long now){return now<until?notice:null;}
    static int light(boolean solo,boolean active){
        return !active?124:solo?MixSteps.SOLO_YELLOW:MixSteps.MUTE_ORANGE;
    }
    boolean handle(int status,int number,int value,boolean solo,boolean ready,Bank bank,Runnable consume,long now){
        int pad=number-PadGrid.FIRST;
        if(pad<0 || pad>=32 || (status!=144 && status!=128 && status!=160))return false;
        int bit=1<<pad;
        if((captured&bit)!=0){
            if(status==128 || (status==144 && value==0))captured&=~bit;
            return true;
        }
        if(!down || status!=144 || value==0)return false;
        captured|=bit;
        consume.run();
        int slot=PadGrid.drumSlot(pad);
        if(!ready || slot<0 || !bank.populated(slot))return true;
        boolean next=!bank.state(slot,solo);
        bank.toggle(slot,solo);
        notice=new SlotSelection.Face("DRUM",bank.label(slot),solo?(next?"SOLO ON":"SOLO OFF"):(next?"MUTED":"UNMUTED"),"DRUM MACHINE");
        until=OledNotice.expires(now);
        return true;
    }
    void dismissNotice(){until=0;}
}
