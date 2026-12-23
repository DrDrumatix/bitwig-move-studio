package movestudio;

import java.util.*;

/** A tap stamps the last overlapping group. A hold stages silent edits until release. */
final class MelodicSteps {
    static final int HOLD=300;
    private final Map<Integer,Integer> chord=new TreeMap<>(),initial=new TreeMap<>(),draft=new TreeMap<>();
    final ChordEdit edit=new ChordEdit();
    Map<Integer,Integer> pitches(){return Collections.unmodifiableMap(draft);}
    boolean showing(long now){return step>=0 && (edit.touched || now-started>=HOLD && !draft.isEmpty());}
    private int down;
    int step=-1;
    private long started;
    private boolean edited;
    static int index(int pad){return (pad-16)^8;}
    void reset(){cancel();chord.clear();down=0;}
    void cancel(){edit.reset();step=-1;initial.clear();draft.clear();}
    void up(int pad){down&=~(1<<pad);}
    void play(int pad,int pitch,int velocity){
        if(pitch<0)return;
        if(step>=0){
            if(edit.transpose.active()){edit.transpose.text="RELEASE STEP";return;}
            edited=true;
            if(draft.remove(pitch)==null)draft.put(pitch,initial.getOrDefault(pitch,velocity));
        }else{
            if(down==0)chord.clear();
            down|=1<<pad;chord.put(pitch,velocity);
        }
    }
    void begin(int i,Map<Integer,Integer> notes,long now){
        cancel();step=i;started=now;edited=false;
        initial.putAll(notes);draft.putAll(notes);
    }
    boolean matches(Map<Integer,Integer> current){return initial.equals(current);}
    Map<Integer,Integer> result(long now){
        if(edit.touched || edited || now-started>=HOLD)return draft;
        return initial.isEmpty()?chord:Map.of();
    }
    boolean highlighting(){return step>=0 && (!initial.isEmpty() || !draft.isEmpty());}
    boolean selected(int pitch){return step>=0 && draft.containsKey(pitch-edit.transpose.amount);}
    String label(){
        var pitches=step>=0?draft:chord;
        if(pitches.isEmpty())return step>=0?"TAP NOTES":"PLAY NOTES";
        StringJoiner out=new StringJoiner(" ");
        for(int p:pitches.keySet())out.add(PadGrid.note(p+edit.transpose.amount));
        return out.toString();
    }
}
