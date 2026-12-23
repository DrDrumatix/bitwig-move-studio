package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.UUID;

/** Follow the first native Drum Machine anywhere in the selected track's main device chain. */
final class DrumKit implements DrumSwitch.Bank,DrumVolume.Bank {
    private final Device[] sounds=new Device[16];
    private final Device[] nested=new Device[16];
    Device inner(int slot){return nested[slot];}
    Device sound(int slot){return sounds[slot];}
    final DrumFocus focus=new DrumFocus();
    int focused(){
        int i=focus.slot();
        if(i>=0)focus.validate(identity(i));
        return focus.slot();
    }
    boolean select(int i,long now){
        if(i<0 || i>=16 || !populated(i))return false;
        focus.choose(i,identity(i),now);
        (nested[i].exists().get()?nested[i]:sounds[i]).selectInEditor();
        return true;
    }
    private final SettableRangedValue[] levels=new SettableRangedValue[16];
    private final StringValue[] padIds=new StringValue[16];
    public SettableRangedValue level(int i){return levels[i];}
    public String identity(int i){
        return populated(i)?channel.get()+"/"+grid.drumStart()+"/"+padIds[i].get():null;
    }
    private final SettableBooleanValue[] muted=new SettableBooleanValue[16];
    private final BooleanValue[] mutedBySolo=new BooleanValue[16];
    private final SoloValue[] solos=new SoloValue[16];
    public boolean populated(int i){
        return grid.drums() && machine.exists().get() && machine.hasDrumPads().get()
            && selection.track.equals(channel.get()) && start.get()==grid.drumStart() && instruments[i].get();
    }
    public boolean state(int i,boolean solo){return solo?solos[i].get():muted[i].get();}
    public void toggle(int i,boolean solo){
        if(solo)solos[i].toggle(false);else muted[i].toggle();
    }
    public String label(int i){
        String name=padName(grid.drumStart()+i);
        return name.isBlank()?PadGrid.note(grid.drumStart()+i):name;
    }
    // Bitwig's device ID, also used in DrivenByMoss ModelImpl.INSTRUMENT_DRUM_MACHINE.
    private static final UUID MACHINE=UUID.fromString("8ea97e45-0255-40fd-bc7e-94419741e9d1");
    private final Device machine;
    private final DrumPadBank pads;
    private final SettableIntegerValue start;
    private final StringValue channel;
    private final BooleanValue[] instruments=new BooleanValue[16];
    private final StringValue[] names=new StringValue[16];
    private final ColorValue[] colours=new ColorValue[16];
    private final PadGrid grid;
    private final SettableEnumValue preference;
    private final SettableStringValue status;
    private final Selection selection=new Selection();
    private int requested=-1;
    private long retry;
    private String last="";
    private boolean indicating;

    // A local choice on a drum track lasts until a different track or device is selected.
    // Automatic changes never overwrite the saved layout for other tracks.
    static final class Selection {
        private String track="",saved=PadGrid.IN_KEY;
        private boolean detected,override;
        boolean follow(String id,boolean found,PadGrid grid){
            if(track.equals(id) && detected==found)return false;
            boolean changed=!track.equals(id);
            track=id;detected=found;override=false;
            if(changed)grid.silence();
            grid.clearDrums();
            grid.setLayout(found?PadGrid.DRUMS:saved);
            if(found)grid.home();
            return true;
        }
        void preference(String name,PadGrid grid){
            if(name==null || !PadGrid.LAYOUTS.contains(name))return;
            saved=name;
            if(!detected)grid.setLayout(name);
        }
        boolean choose(String name,PadGrid grid){
            grid.setLayout(name);
            if(detected){override=!grid.drums();return false;}
            saved=name;
            return true;
        }
        String summary(PadGrid grid){
            if(!detected)return grid.drums()?"Drums | No Drum Machine":grid.layout();
            if(override)return grid.layout()+" | Manual";
            return "Drums | Auto | "+grid.loaded()+"/16";
        }
    }

    DrumKit(ControllerHost host,CursorTrack selected,PadGrid grid,SettableEnumValue preference,SettableStringValue status){
        this.grid=grid;this.preference=preference;this.status=status;
        channel=selected.channelId();channel.markInterested();
        DeviceBank machines=selected.createDeviceBank(1);
        machines.setDeviceMatcher(host.createBitwigDeviceMatcher(MACHINE));
        machine=machines.getDevice(0);
        machine.exists().markInterested();machine.hasDrumPads().markInterested();
        pads=machine.createDrumPadBank(16);
        pads.setIndication(false);
        start=pads.scrollPosition();start.markInterested();
        DeviceMatcher instrument=host.createInstrumentMatcher();
        for(int i=0;i<16;i++){
            DrumPad p=(DrumPad)pads.getItemAt(i);
            levels[i]=p.volume().value();
            levels[i].markInterested();levels[i].displayedValue().markInterested();
            padIds[i]=p.channelId();padIds[i].markInterested();
            muted[i]=p.mute();muted[i].markInterested();
            mutedBySolo[i]=p.isMutedBySolo();mutedBySolo[i].markInterested();
            solos[i]=p.solo();solos[i].markInterested();
            names[i]=p.name();names[i].markInterested();
            colours[i]=p.color();colours[i].markInterested();
            // An empty channel, a custom name or an FX alone does not count as a sound.
            DeviceBank chain=p.createDeviceBank(1);
            chain.setDeviceMatcher(instrument);
            sounds[i]=chain.getDevice(0);
            // Chain presets may wrap a Sampler preceded by note effects.
            DeviceBank inside=sounds[i].getCursorSlot().createDeviceBank(1);
            inside.setDeviceMatcher(instrument);
            nested[i]=inside.getDevice(0);
            nested[i].exists().markInterested();
            nested[i].name().markInterested();
            instruments[i]=sounds[i].exists();
            instruments[i].markInterested();
        }
        preference.markInterested();
    }
    String padName(int pitch){
        int i=pitch-grid.drumStart();
        if(i<0 || i>=16 || !selection.detected || start.get()!=grid.drumStart() || !instruments[i].get())return "";
        String label=names[i].get();
        return label==null?"":Readout.clean(label);
    }
    private String observed="";
    void choose(String name){
        if(selection.choose(name,grid)){
            preference.set(name);
            observed=name;
        }
    }
    // Use saturated pad colours. A green drum chain on Bitwig's Classic palette
    // has some blue in it, but should still use Move's green, not cyan.
    static int colour(float r,float g,float b){
        int matched=MoveColours.match(r,g,b);
        if(matched!=0)return matched;
        float max=Math.max(r,Math.max(g,b)),span=max-Math.min(r,Math.min(g,b));
        if(span<.04f)return PadGrid.NEUTRAL;
        float h=60*(max==r?(g-b)/span:max==g?2+(b-r)/span:4+(r-g)/span);
        if(h<0)h+=360;
        if(h<10 || h>=348)return 127;
        if(h<25)return 2;
        if(h<38)return 3;
        if(h<69)return 8;
        if(h<95)return 10;
        if(h<155)return 126;
        if(h<180)return 15;
        if(h<207)return 16;
        if(h<225)return 17;
        if(h<252)return 125;
        if(h<287)return 23;
        return 26;
    }
    static int playingColour(int colour,boolean mute,boolean solo,boolean excluded){
        if(!mute && (solo || !excluded))return colour;
        return MoveColours.dim(colour);
    }
    static int laneColour(int colour,boolean mute,boolean solo,boolean excluded,boolean selected){
        if(selected && !mute && (solo || !excluded))return PadGrid.HELD;
        return playingColour(colour,mute,solo,excluded);
    }
    void update(long now,boolean notes,boolean overlay,boolean solo,int selectedPitch){
        String saved=preference.get();
        if(!observed.equals(saved) && saved!=null){
            observed=saved;
            selection.preference(saved,grid);
        }
        boolean detected=machine.exists().get() && machine.hasDrumPads().get();
        String id=channel.get();
        if(selection.follow(id==null?"":id,detected,grid))requested=-1;
        if(!notes || !grid.drums())focus.clear();
        boolean show=notes && detected && grid.drums();
        if(show!=indicating){pads.setIndication(show);indicating=show;}
        if(detected && grid.drums()){
            int wanted=grid.drumStart();
            if(start.get()!=wanted){
                grid.clearDrums();
                if(requested!=wanted || now>=retry){
                    start.set(wanted);requested=wanted;retry=now+500;
                }
            }else{
                requested=-1;
                boolean anySolo=false;
                for(int i=0;i<16;i++)anySolo|=solos[i].get();
                for(int i=0;i<16;i++){
                    ColorValue c=colours[i];
                    grid.drumLight(i,!instruments[i].get()?0:overlay?DrumSwitch.light(solo,state(i,solo)):
                        laneColour(colour(c.red(),c.green(),c.blue()),muted[i].get(),solos[i].get(),anySolo || mutedBySolo[i].get(),notes && selectedPitch==wanted+i));
                }
            }
        }else grid.clearDrums();
        String summary=selection.summary(grid);
        if(!last.equals(summary)){last=summary;status.set(summary);}
    }
    void close(){if(indicating)pads.setIndication(false);}
}
