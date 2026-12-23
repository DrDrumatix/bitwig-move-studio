package movestudio;

/** Channel 1. Only physical pad messages are forwarded to the note input. */
final class Mapping {
    static final int WHEEL=14,CLICK=3,BACK=51,SHIFT=49,MINUS=54,PLUS=55,MUTE=88;
    static boolean editPad(PadGrid grid,boolean delete,int note){
        if(delete)return grid.drums() || grid.split();
        return grid.split() && note>=PadGrid.FIRST+16;
    }
    boolean heldControl(boolean holding,boolean session,int s,int n,int v){
        return holding && !session && drumControl(s,n,v);
    }
    static boolean drumControl(int s,int n,int v){
        return VolumeFollow.touch(s,n,v) || s==176 && (n==79 || n==WHEEL || n==CLICK);
    }
    private boolean shifted,modeDown,pending;
    private long pressed;
    static final int HOLD_MS=500;
    void reset(){shifted=modeDown=pending=false;}
    boolean shifted(){return shifted;}
    enum ModePress { NONE, PADS, VIEW, OVERVIEW }
    ModePress noteSession(int value,long now){
        if(modeDown==(value>0))return ModePress.NONE;
        modeDown=value>0;
        if(modeDown){
            pending=!shifted;pressed=now;
            return shifted?ModePress.VIEW:ModePress.NONE;
        }
        if(!pending)return ModePress.NONE;
        pending=false;
        return now-pressed>=HOLD_MS?ModePress.OVERVIEW:ModePress.PADS;
    }
    boolean heldMode(long now){
        if(!pending || now-pressed<HOLD_MS)return false;
        pending=false;return true;
    }
    void handle(KeySync key,PadGrid grid,int status,int number,int value,long ms){
        if(status!=0xb0)return;
        if(number==SHIFT){shifted=value!=0;return;}
        if(number==BACK && value>0){key.back();return;}
        if(number==PLUS || number==MINUS){
            if(value>0)grid.shift(number==PLUS?1:-1,shifted);
            return;
        }
        if(shifted)return;
        if(number==CLICK && value>0)key.click();
        if(number==WHEEL && value!=0)key.turn(value<64?value:value-128,ms);
    }
}
