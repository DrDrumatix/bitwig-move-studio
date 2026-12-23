package movestudio;

/**
 * Only explicit turns may send an edit. Render the host's confirmed values.
 * Keep pending relative edits separate from the last confirmed value so
 * successive steps in a single MIDI burst survive Bitwig's update latency.
 */
final class KeySync {
    enum Focus { FOLLOW, ROOT, SCALE, PADS }
    record View(String root,String scale) {
        String title(){return root+" "+scale;}
    }
    interface Project {
        View read();
        int index(Focus field);
        int size(Focus field);
        void write(Focus field,int index,int count);
    }
    private final Project project;
    private Focus focus=Focus.FOLLOW;
    private final Pending root=new Pending(), scale=new Pending();
    private View view=new View("-","-");

    KeySync(Project project){this.project=project;}
    Focus focus(){return focus;}
    View view(){return view;}
    void click(){focus=focus==Focus.ROOT?Focus.SCALE:Focus.ROOT;}
    void clickMenu(){
        if(focus==Focus.SCALE)focus=Focus.PADS;
        else click();
    }
    void back(){focus=Focus.FOLLOW;root.clear();scale.clear();}
    void refresh(long ms){
        view=project.read();
        root.observe(project.index(Focus.ROOT),project.size(Focus.ROOT),ms);
        scale.observe(project.index(Focus.SCALE),project.size(Focus.SCALE),ms);
    }
    boolean turn(int delta,long ms){
        if((focus!=Focus.ROOT && focus!=Focus.SCALE) || delta==0)return false;
        refresh(ms);
        int count=project.size(focus), current=project.index(focus);
        if(count<2 || current<0 || current>=count)return false;
        Pending p=focus==Focus.ROOT?root:scale;
        int start=p.active?p.target:current;
        int next=Math.floorMod(start+delta,count);
        if(next==start)return false;
        p.remember(next,count,ms);
        project.write(focus,next,count);
        return true;
    }
    // No delayed writes. A new external selection replaces the pending position.
    private static final class Pending {
        boolean active;
        int target,count,last=-1;
        long expires;
        void remember(int requested,int size,long ms){
            active=true;target=requested;count=size;expires=ms+180;
        }
        void observe(int index,int size,long ms){
            if(active && (index==target || index!=last || size!=count || ms>=expires))clear();
            last=index;
        }
        void clear(){active=false;}
    }
}
