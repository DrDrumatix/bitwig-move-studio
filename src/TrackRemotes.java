package movestudio;

import com.bitwig.extension.controller.api.*;

/** The selected track takes priority over the first device. Browsing uses a separate cursor. */
final class TrackRemotes {
    static final int COUNT=8, FIRST_CC=71;
    private final CursorTrack track;
    final DeviceNavigation nav;
    private final CursorRemoteControlsPage manual;
    private final RemoteControl[] manualKnobs;
    SlotSelection.Face deviceFace(long now){
        return nav.face(now,aligned()?page.getName().get():"NO DEVICE PAGE");
    }
    private final DrumKit kit;
    private final CursorRemoteControlsPage[] drumPages=new CursorRemoteControlsPage[16];
    private final RemoteControl[][] drumKnobs=new RemoteControl[16][];
    private final CursorRemoteControlsPage[] innerPages=new CursorRemoteControlsPage[16];
    private final RemoteControl[][] innerKnobs=new RemoteControl[16][];
    private int slot=-1;
    private final CursorRemoteControlsPage primary,fallback;
    private final RemoteControl[] trackKnobs,deviceKnobs;
    private CursorRemoteControlsPage page;
    private RemoteControl[] knobs;
    private final MenuTurn[] turns=new MenuTurn[COUNT];
    private final SettableEnumValue speed,drumTarget;
    private final SettableStringValue source,slots,activity;
    private String previous="",selection="",lastMove="-";
    private int shown=-1,turned;
    private long settle,noticeUntil;
    private final Device firstDevice;
    private final TrackPanel panel;
    private String revealed="";
    private boolean returning,showChanges;
    void back(){nav.reset();returning=true;}
    private void reveal(){
        if(page==primary)panel.open();
        else if(page==fallback)firstDevice.isRemoteControlsSectionVisible().set(true);
        else if(page==manual && nav.ready())nav.device.isRemoteControlsSectionVisible().set(true);
    }
    private final RemotePages automatic=new RemotePages(),browsed=new RemotePages();
    private RemotePages pages=automatic;
    TrackRemotes(CursorTrack selected,Preferences prefs,DrumKit kit){
        this.kit=kit;
        track=selected;
        nav=new DeviceNavigation(track);
        panel=new TrackPanel(track,nav.bank);
        manual=nav.device.createCursorRemoteControlsPage(COUNT);
        manualKnobs=watch(manual);
        track.position().markInterested();track.name().markInterested();track.exists().markInterested();
        primary=track.createCursorRemoteControlsPage(COUNT);
        Device device=firstDevice=track.createDeviceBank(1).getDevice(0);
        firstDevice.name().markInterested();
        fallback=device.createCursorRemoteControlsPage(COUNT);
        for(int i=0;i<16;i++){
            drumPages[i]=kit.sound(i).createCursorRemoteControlsPage(COUNT);
            drumKnobs[i]=watch(drumPages[i]);
            innerPages[i]=kit.inner(i).createCursorRemoteControlsPage(COUNT);
            innerKnobs[i]=watch(innerPages[i]);
        }
        trackKnobs=watch(primary);deviceKnobs=watch(fallback);
        for(int i=0;i<COUNT;i++)turns[i]=new MenuTurn();
        String group="5  Track remotes";
        drumTarget=prefs.getEnumSetting("Shift + drum pad",group,new String[]{"Keep kit controls","Follow sound"},"Keep kit controls");
        drumTarget.markInterested();
        speed=prefs.getEnumSetting("Menu speed",group,new String[]{"Very slow","Slow","Medium","Original"},"Slow");
        speed.markInterested();
        source=Controller.field(prefs,group,"Track / page");
        slots=Controller.field(prefs,group,"Assigned");
        activity=Controller.field(prefs,group,"Encoder");
    }
    private static RemoteControl[] watch(CursorRemoteControlsPage page){
        page.pageCount().markInterested();page.selectedPageIndex().markInterested();page.getName().markInterested();
        RemoteControl[] values=new RemoteControl[COUNT];
        for(int i=0;i<COUNT;i++){
            RemoteControl p=values[i]=page.getParameter(i);
            p.exists().markInterested();p.name().markInterested();p.value().markInterested();
            p.value().displayedValue().markInterested();p.value().discreteValueCount().markInterested();
        }
        return values;
    }
    static boolean useDevice(int pages,int devicePages){return pages==0 && devicePages>0;}
    private boolean aligned(){return (page!=manual || nav.ready()) && track.exists().get() && page.pageCount().get()>0 && pages.aligned(page.selectedPageIndex().get());}
    private boolean mapped(int i){return aligned() && knobs[i].exists().get() && !knobs[i].name().get().isBlank();}
    RemoteControl[] parameters(){return knobs;}
    int assignedMask(){
        int mask=0;
        for(int i=0;i<COUNT;i++)if(mapped(i))mask|=1<<i;
        return mask;
    }
    private void follow(long now){
        nav.update(now);
        boolean browse=nav.active();
        boolean device=useDevice(primary.pageCount().get(),fallback.pageCount().get());
        slot=!browse && "Follow sound".equals(drumTarget.get())?kit.focused():-1;
        boolean nested=slot>=0 && kit.inner(slot).exists().get() && innerPages[slot].pageCount().get()>0;
        CursorRemoteControlsPage next=browse?manual:nested?innerPages[slot]:slot>=0?drumPages[slot]:device?fallback:primary;
        if(page!=next){
            page=next;knobs=browse?manualKnobs:nested?innerKnobs[slot]:slot>=0?drumKnobs[slot]:device?deviceKnobs:trackKnobs;
        }
        boolean ready=track.exists().get() && (!browse || nav.ready());
        String key=track.channelId().get()+"/"+(browse?"device/"+nav.bank.scrollPosition().get()+"/"+nav.name():
            slot>=0?"sound/"+slot+"/"+nested:device?"first/"+firstDevice.name().get():"track");
        pages=browse?browsed:automatic;
        if(!browse){browsed.follow("",0,-1,now);revealed="";}
        if(ready){
            boolean returningToTrack=returning;
            boolean external=pages.follow(key,page.pageCount().get(),page.selectedPageIndex().get(),now);
            if((browse && !revealed.equals(key)) || returning){
                reveal();revealed=key;returning=false;
            }
            if(showChanges && (external || returningToTrack)){
                shown=-1;noticeUntil=OledNotice.expires(now);
            }
        }
        String id=key+"/"+ready+"/"+page.pageCount().get()+"/"+page.selectedPageIndex().get()+"/"+page.getName().get();
        if(!id.equals(selection)){
            selection=id;settle=now+55;turned=0;lastMove="-";
            for(MenuTurn t:turns)t.reset();
        }
    }
    private void selectPage(int index){page.selectedPageIndex().set(index);}
    void changePage(int direction,long now){
        follow(now);shown=-1;
        if(track.exists().get() && (page!=manual || nav.ready())){
            reveal();
            pages.move(direction,now,this::selectPage);
            for(MenuTurn t:turns)t.reset();
        }
        noticeUntil=OledNotice.expires(now);
    }
    boolean pageArrow(int direction){
        return track.exists().get() && (page!=manual || nav.ready()) && pages.canMove(direction);
    }
    void hidePage(){noticeUntil=0;}
    SlotSelection.Face pageFace(long now){
        if(now>=noticeUntil || page==null)return null;
        if(!track.exists().get() || (page==manual && !nav.ready()))
            return new SlotSelection.Face("TRACK","PLEASE WAIT","","");
        boolean device=page==manual || page==fallback || slot>=0;
        int count=page.pageCount().get();
        String label=(device?"DEVICE":"TRACK")+(count>0?" PAGE "+pages.number()+"/"+count:"");
        String text=count==0?"NO PAGES":aligned()?Readout.clean(page.getName().get()):"LOADING";
        String hint=page==manual?"DEVICE "+(nav.bank.scrollPosition().get()+1)+"/"+nav.bank.itemCount().get():
            page==fallback?"FIRST DEVICE":slot>=0?"DRUM SOUND":"TRACK CONTROLS";
        return new SlotSelection.Face(label,text.isBlank()?"UNTITLED":text,Readout.clean(owner()),hint);
    }
    static int index(int status,int n,int value){
        if(value<=0)return -1;
        if(status==0x90 && n>=0 && n<COUNT)return n;
        return status==0xb0 && n>=FIRST_CC && n<FIRST_CC+COUNT?n-FIRST_CC:-1;
    }
    static final class MenuTurn {
        private int pending;
        private long last;
        private String target="";
        void reset(){pending=0;}
        double amount(int value,int steps,String name,String speed,long now){
            int delta=VolumeFollow.delta(value);
            if(steps<2 || steps>128){reset();return delta/256.0;}
            int threshold=switch(speed){
                case "Very slow" -> 16;
                case "Medium" -> 4;
                case "Original" -> 1;
                default -> 8;
            };
            String id=name+"/"+steps+"/"+threshold;
            if(!target.equals(id) || now-last>800 || pending*delta<0)reset();
            target=id;last=now;
            if(threshold==1)return delta/(steps-1.0);
            // Limit accelerated MIDI bursts to one option per message.
            pending+=Math.max(-threshold,Math.min(threshold,delta));
            int move=pending/threshold;
            pending%=threshold;
            return move/(steps-1.0);
        }
    }
    boolean continuous(){return visible() && mapped(shown) && !FineAdjust.discrete(knobs[shown].value().discreteValueCount().get());}
    boolean handle(int s,int n,int v,long now,boolean shift,FineAdjust fine){
        if(n>=0 && n<COUNT && (s==0x80 || (s==0x90 && v==0)))turns[n].reset();
        int i=index(s,n,v);
        if(i<0)return false;
        follow(now);
        shown=i;
        if(s==0xb0){
            turned|=1<<i;
            if(now>=settle && mapped(i) && pages.writable(page.selectedPageIndex().get(),now)){
                SettableRangedValue p=knobs[i].value();
                int steps=p.discreteValueCount().get();
                double change=turns[i].amount(v,steps,knobs[i].name().get(),speed.get(),now);
                fine.apply(p,steps,change,shift,"K"+(i+1));
            }
        }
        return true;
    }
    void dismiss(){shown=-1;}
    boolean visible(){return shown>=0;}
    private String owner(){return page==manual?nav.name():slot>=0?kit.label(slot):page==fallback?firstDevice.name().get():track.name().get();}
    String title(){return "K"+(shown+1)+"  "+Readout.fit(Readout.clean(owner()),16);}
    SlotSelection.Face drumFace(long now){
        if(!kit.focus.notice(now) || visible())return null;
        int selected=kit.focused();
        if(selected<0)return null;
        if(slot<0)return new SlotSelection.Face("DRUM",kit.label(selected),"KIT CONTROLS",aligned()?page.getName().get():"NO TRACK PAGE");
        return new SlotSelection.Face("DRUM",owner(),aligned()?page.getName().get():"NO DEVICE PAGE","BACK FOR TRACK");
    }
    Readout readout(){
        if(!visible())return null;
        if(page.pageCount().get()>0 && !aligned())return new Readout("LOADING","PAGE "+pages.number(),0);
        if(!mapped(shown))return new Readout(aligned()?"UNASSIGNED":slot>=0 || page==manual?"NO DEVICE PAGE":"NO TRACK PAGE","SLOT "+(shown+1),0);
        RemoteControl p=knobs[shown];
        return Readout.from(p.name().get(),p.value().displayedValue().get(),p.value().get());
    }
    void update(long now,boolean enabled){
        showChanges=enabled;
        follow(now);
        String src=owner()+" / "+(aligned()?(pages.number()+"/"+page.pageCount().get()+" "+page.getName().get()):"No page");
        if(slot>=0 && page==innerPages[slot])src+=" / "+kit.inner(slot).name().get();
        StringBuilder map=new StringBuilder();
        for(int i=0;i<COUNT;i++)map.append(mapped(i)?Integer.toString(i+1):"-").append(' ');
        if(visible()){
            Readout r=readout();
            lastMove="K"+(shown+1)+" "+r.name()+" "+r.value();
        }
        String status=map+" | "+Integer.bitCount(turned)+" turned";
        String sig=src+"|"+status+"|"+lastMove;
        if(!sig.equals(previous)){
            previous=sig;source.set(Readout.fit(src,76));slots.set(status);activity.set(Readout.fit(lastMove,76));
        }
    }
    void diagnostics(DiagnosticPanel panel){panel.include(source,slots,activity);}
}
