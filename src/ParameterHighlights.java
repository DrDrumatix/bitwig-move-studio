package movestudio;

import com.bitwig.extension.controller.api.*;

/** Bitwig's parameter tints are independent of encoder routing and the launcher outline. */
final class ParameterHighlights {
    static final String ALL="All", LAST="Last clicked only", OFF="Off";
    private final SettableEnumValue mode;
    private Parameter[] bank;
    private Parameter target;

    ParameterHighlights(Preferences prefs){
        mode=prefs.getEnumSetting("Highlighting","3  Move",new String[]{ALL,LAST,OFF},LAST);
        mode.markInterested();
    }
    void update(Parameter[] remotes,Parameter pinned){
        String choice=mode.get();
        Parameter[] next=ALL.equals(choice)?remotes:null;
        Parameter selected=ALL.equals(choice)||LAST.equals(choice)?pinned:null;
        if(bank!=next){
            if(bank!=null)for(Parameter p:bank)p.setIndication(false);
            bank=next;
            if(bank!=null)for(Parameter p:bank)p.setIndication(true);
            // A remote and the Volume target can refer to the same underlying control.
            if(selected!=null && selected==target)selected.setIndication(true);
        }
        if(target!=selected){
            clearTarget();
            target=selected;
            if(target!=null)target.setIndication(true);
        }
    }
    boolean bankShown(){return bank!=null;}
    void clearTarget(){
        if(target!=null)target.setIndication(false);
        target=null;
    }
    void close(){
        clearTarget();
        if(bank!=null)for(Parameter p:bank)p.setIndication(false);
        bank=null;
    }
}
