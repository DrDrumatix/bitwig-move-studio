package movestudio;

/** Keep physical button edges separate from the mode-specific wheel actions. */
final class WheelGesture {
    private boolean mute,clicked;
    boolean duplicate(int status,int key,int value,boolean session){
        if(status!=176)return false;
        if(key==Mapping.MUTE)mute=value>0 && !session;
        if(key!=Mapping.CLICK)return false;
        if(value>0 && clicked)return true;
        clicked=value>0;
        return false;
    }
    boolean muted(){return mute;}
    void reset(){mute=clicked=false;}
}
