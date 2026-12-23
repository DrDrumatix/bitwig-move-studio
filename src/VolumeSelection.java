package movestudio;

/** One permanent hover probe and one edit target. No value writes while changing targets. */
final class VolumeSelection {
    interface Host {
        String candidate();
        String target();
        boolean locked();
        boolean same();
        void pin();
        void retarget();
        void clear();
    }
    private final Host host;
    private String expected="",before="";
    private long captureUntil,confirmUntil;
    private boolean assigned,confirming,capturing;
    private int clicks,pins;
    private String status="Click a parameter";
    VolumeSelection(Host host){this.host=host;}
    boolean ready(){return assigned && !confirming && !capturing && host.locked() && !host.target().isBlank();}
    int pins(){return pins;}
    String status(){return status+" "+pins+"/"+clicks;}
    void clear(){
        assigned=confirming=capturing=false;
        status="Click a parameter";
        host.clear();
    }
    private void accept(){
        confirming=capturing=false;
        assigned=true;pins++;status="Pinned";
    }
    private void failed(){
        clear();
        status="Click again";
    }
    void poll(long now,boolean click,boolean down){
        if(confirming){
            String current=host.target();
            if(host.locked() && expected.equals(current) &&
                (host.same() || !before.equals(current)))accept();
            else if(now>=confirmUntil)failed();
        }
        if(assigned && !confirming && (!host.locked() || host.target().isBlank()))clear();
        if(click){
            clicks++;
            capturing=true;
            captureUntil=now+95;
        }
        if(!capturing)return;
        // Only extend discovery while the original press is still held.
        if(!click && (!down || now>captureUntil)){capturing=false;return;}
        String candidate=host.candidate();
        if(candidate.isBlank())return;
        capturing=false;
        if(!confirming && host.locked() && host.same() && candidate.equals(host.target())){
            accept();return;
        }
        expected=candidate;
        before=host.locked()?host.target():"";
        confirming=true;assigned=false;status="Selecting";confirmUntil=now+350;
        if(host.locked())host.retarget();else host.pin();
    }
}
