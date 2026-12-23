package movestudio;

/** Shared musical time and page boundaries, independent of pad layout. */
final class StepGrid {
    private StepGrid(){}
    static double bar(int num,int den){return num>0 && den>0?4.0*num/den:4;}
    // Round absolute bar boundaries once, including fractional steps in odd metres.
    record Pages(double first,double limit,double barLength,double size){
        int stepAt(double beat){return Math.max(0,(int)Math.ceil(beat/size-1e-6));}
        int start(){return stepAt(first);}
        int end(){return stepAt(limit);}
        int bars(){return Math.max(1,(int)Math.ceil((limit-first)/barLength-1e-6));}
        int barOf(int i){return Math.clamp((int)Math.floor((i*size-first)/barLength+1e-6),0,bars()-1);}
        int boundary(int bar){return Math.min(end(),stepAt(first+bar*barLength));}
        int pageFor(int i){
            int pos=Math.clamp(i,start(),Math.max(start(),end()-1));
            int base=boundary(barOf(pos));
            return base+(pos-base)/16*16;
        }
        int count(int page){return Math.clamp(boundary(barOf(page)+1)-page,0,16);}
    }
}
