package movestudio;

/** Back temporarily lends the step row to the mixer. A captured key owns its release. */
final class TrackPeek {
    private long since;
    private boolean down,visible,cancelled,early;
    private int captured;
    boolean down(){return down;}
    boolean visible(){return visible;}
    void press(long now){
        if(down)return;
        down=true;visible=cancelled=early=false;since=now;
    }
    void cancel(){cancelled=true;visible=false;}
    void reset(){down=visible=cancelled=false;captured=0;}
    void advance(long now){
        if(down && !cancelled && now-since>=BankGesture.HOLD_MS)visible=true;
    }
    boolean release(long now){
        advance(now);
        boolean tap=down && !visible && !cancelled && !early;
        down=visible=false;
        return tap;
    }
    enum Edge { PASS, SWALLOW, PRESS }
    Edge step(int status,int note,int velocity,long now){
        int i=note-MixSteps.FIRST;
        if(i<0 || i>=16 || (status!=144 && status!=128))return Edge.PASS;
        int bit=1<<i;
        boolean press=status==144 && velocity>0;
        if((captured&bit)!=0){
            if(!press)captured&=~bit;
            return Edge.SWALLOW;
        }
        if(!press || !down || cancelled)return Edge.PASS;
        captured|=bit;
        advance(now);
        if(!visible){early=true;return Edge.SWALLOW;}
        return Edge.PRESS;
    }
}
