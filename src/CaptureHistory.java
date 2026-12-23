package movestudio;
import java.util.*;

/** Only mapped pad output enters this volatile history. Times are quarter notes. */
final class CaptureHistory {
    static final int CELLS=256;
    record Event(int pitch,int velocity,double start,double end){}
    record Note(int key,int velocity,int x,double offset,double duration){}
    record Phrase(int bars,double beats,List<Note> notes){}
    private final ArrayDeque<Event> played=new ArrayDeque<>();
    private final Event[] held=new Event[128];
    private int down;
    private long last=-1;
    private double clock,tempo=120,bar=4,lastEnd;
    private boolean running;
    private String owner="";
    void clear(){played.clear();Arrays.fill(held,null);down=0;}
    boolean any(){return down!=0 || !played.isEmpty();}
    void time(String track,long now,double bpm,double meter){
        if(!owner.equals(track) || meter!=bar){clear();owner=track;bar=meter;}
        if(last>=0)clock+=Math.max(0,now-last)*tempo/60000.0;
        last=now;if(bpm>0)tempo=bpm;
    }
    void midi(int status,int pitch,int velocity,boolean playing,double position){
        if(status==144 && velocity>0){
            if(down==0 && (clock-lastEnd>=2*bar || running!=playing))clear();
            if(!any()){
                running=playing;
                clock=playing?Math.max(0,position):0;
            }
            if(held[pitch]==null){
                held[pitch]=new Event(pitch,velocity,clock,clock);down++;
            }
        }else if(status==128 || status==144){
            Event e=held[pitch];
            if(e==null)return;
            held[pitch]=null;down--;lastEnd=clock;
            played.addLast(new Event(pitch,e.velocity,e.start,clock));
            while(played.size()>2048 || played.getFirst().end<clock-8*bar)played.removeFirst();
        }
    }
    Phrase snapshot(){
        if(!any())return null;
        var events=new ArrayList<>(played);
        for(Event e:held)if(e!=null)events.add(new Event(e.pitch,e.velocity,e.start,clock));
        events.sort(Comparator.comparingDouble(Event::start));
        double first=events.getFirst().start;
        double tail=events.stream().mapToDouble(e->Math.max(e.start+0.001,e.end)).max().orElseThrow();
        double origin=running?Math.floor(first/bar)*bar:first;
        int bars=Math.max(1,(int)Math.ceil((tail-origin)/bar-1e-7));
        if(bars>8){origin+=(bars-8)*bar;bars=8;}
        double beats=bars*bar,cell=beats/CELLS;
        List<Note> notes=new ArrayList<>();
        BitSet occupied=new BitSet();
        for(Event e:events){
            if(e.end<origin)continue;
            double start=Math.max(0,e.start-origin);
            double duration=Math.min(beats-start,Math.max(0.001,e.end-origin-start));
            if(duration<0.00001)continue;
            double exact=start/cell;
            int x=(int)Math.floor(exact+0.5),key=x*128+e.pitch;
            if(occupied.get(key))throw new IllegalStateException("DENSE NOTES");
            occupied.set(key);
            notes.add(new Note(e.pitch,e.velocity,x,exact-x,duration));
        }
        return notes.isEmpty()?null:new Phrase(bars,beats,List.copyOf(notes));
    }
}
