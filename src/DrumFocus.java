package movestudio;

/** A silent selection owns its pressure and release even if Shift comes up first. */
final class DrumFocus {
    private int captured;
    private int slot=-1;
    private String identity;
    private long until;
    void clear(){slot=-1;identity=null;until=0;}
    void reset(){clear();captured=0;}
    boolean swallow(int status,int number,int v,boolean select){
        int i=number-PadGrid.FIRST;
        if(i<0 || i>=32 || (status!=144 && status!=128 && status!=160))return false;
        int bit=1<<i;
        if((captured&bit)!=0){
            if(status==128 || (status==144 && v==0))captured&=~bit;
            return true;
        }
        if(select && status==144 && v>0)captured|=bit;
        return false;
    }
    void choose(int index,String id,long now){
        slot=index;identity=id;until=OledNotice.expires(now);
    }
    int slot(){return slot;}
    void validate(String id){if(identity==null || !identity.equals(id))clear();}
    boolean notice(long now){return slot>=0 && now<until;}
    void dismiss(){until=0;}
}
