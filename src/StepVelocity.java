package movestudio;

import java.util.Arrays;

/** Keep the physical button and its original grid step together until release. */
final class StepVelocity {
    static final int HOLD_MS=300;
    static final class Button {
        final int index,absolute,bar;
        final long down;
        final boolean existing;
        int velocity;
        boolean turned,unsent,released,lengthView,lengthDirty;
        double steps=1,offset;
        int moved,direction;
        long arrowDown;
        boolean fine;
        String nudge;
        int position(){return absolute+moved;}
        boolean dirty(){return unsent || lengthDirty;}
        void length(int clicks,double ceiling){
            if(clicks==0)return;
            nudge=null;turned=lengthView=true;
            // Never shorten a pre-existing long note by turning clockwise.
            double next=clicks>0?Math.max(steps,Math.min(ceiling,steps+clicks*0.1))
                :Math.min(steps,Math.max(0.1,steps+clicks*0.1));
            if(Math.abs(next-steps)>1e-7){steps=next;lengthDirty=true;}
        }
        Button(int index,int page,int bar,long down,boolean existing,int velocity){
            this.index=index;absolute=page+index;this.bar=bar;this.down=down;
            this.existing=existing;this.velocity=velocity;
        }
        boolean showing(long now){return !released && (turned || now-down>=HOLD_MS);}
        boolean remove(long now){return existing && !turned && now-down<HOLD_MS;}
        void turn(int delta){
            nudge=null;lengthView=false;
            turned=true;
            if(delta==0)return;
            int next=clamp(velocity+delta);
            if(next!=velocity){velocity=next;unsent=true;}
        }
        Readout display(String drum){
            if(nudge!=null)return Readout.from(Readout.fit(drum,21),nudge,0.5+offset);
            if(lengthView)return Readout.from("BAR "+bar+"  "+Readout.fit(drum,13),
                Math.round(steps*100)+"% STEP",Math.min(1,steps/4));
            return Readout.from("BAR "+bar+"  "+Readout.fit(drum,13),velocity+" / 127",velocity/127.0);
        }
        String title(){return (nudge!=null?"NUDGE       STEP ":lengthView?"LENGTH      STEP ":"VELOCITY    STEP ")+(index+1);}
    }
    private final Button[] buttons=new Button[16];
    private Button current;
    static int clamp(int v){return Math.min(127,Math.max(1,v));}
    static int midi(double normalized){return clamp((int)Math.round(normalized*127));}
    void start(int i,int page,int bar,long now,boolean existing,int velocity){
        buttons[i]=current=new Button(i,page,bar,now,existing,velocity);
    }
    Button current(){return current;}
    Button get(int i){return buttons[i];}
    void release(int i){
        Button b=buttons[i];
        if(b!=null)b.released=true;
        if(b!=null && !b.dirty())buttons[i]=null;
        if(b!=null && current==b){
            current=null;
            for(Button other:buttons)if(other!=null && !other.released && (current==null || other.down>current.down))current=other;
        }
    }
    void forget(int i){
        release(i);buttons[i]=null;
    }
    void cancel(){Arrays.fill(buttons,null);current=null;}
}
