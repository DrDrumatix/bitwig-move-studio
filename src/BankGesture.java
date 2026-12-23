package movestudio;

/** Only an unmodified, stopped sequencer arrow enters this state. */
final class BankGesture {
    static final int HOLD_MS=400;
    enum Action { NONE, BAR, BANK, RETRY }
    private int button;
    private long started;
    private boolean pending;
    private String track;
    private int first;
    private boolean mix,drums,retry;
    void press(int cc,long now,String track,ClipWindow bank,boolean drums){
        press(cc,now,track,bank.start(),bank.vertical,drums);
        retry=bank.timedOut(now);
    }
    Action route(long now,boolean release,boolean valid,String id,Launcher launcher,boolean kit){
        var w=launcher.page();
        valid=valid && launcher.layoutMatches() && !launcher.edits.held() && !launcher.muteDown() && !launcher.arm.held();
        // Only a new press after a timeout may retry. Never queue a move after release.
        boolean ready=!due(now) || launcher.settled(now) || (retry && w.timedOut(now));
        return advance(now,release,valid,id,w.start(),w.vertical,kit,ready);
    }

    void press(int cc,long now,String track,int first,boolean mix,boolean drums){
        button=cc;started=now;pending=true;retry=false;
        this.track=track;this.first=first;this.mix=mix;this.drums=drums;
    }
    // Capacitive touches and encoder motion are independent of the navigation buttons.
    boolean interrupt(int s,int n,int v){
        if(!pending || v<=0 || (s!=176 && s!=144))return false;
        if(s==176 && (owns(n) || n==79))return false;
        if(TrackRemotes.index(s,n,v)>=0 || VolumeFollow.touch(s,n,v))return false;
        cancel();
        return true;
    }
    boolean due(long now){return pending && now-started>=HOLD_MS;}
    boolean owns(int cc){return button==cc && button!=0;}
    boolean pending(){return pending;}
    int button(){return button;}
    void cancel(){pending=false;}
    void reset(){button=0;cancel();}
    Action advance(long now,boolean release,boolean valid,String id,int start,boolean vertical,boolean kit){
        return advance(now,release,valid,id,start,vertical,kit,true);
    }
    Action advance(long now,boolean release,boolean valid,String id,int start,boolean vertical,boolean kit,boolean ready){
        Action result=Action.NONE;
        if(pending){
            if(!valid || !track.equals(id) || first!=start || mix!=vertical || drums!=kit)cancel();
            else if(due(now)){
                if(ready){result=Action.BANK;cancel();}
                else if(release)result=Action.RETRY;
            }
            else if(release)result=Action.BAR;
        }
        if(release)reset();
        return result;
    }
}
