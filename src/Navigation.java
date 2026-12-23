package movestudio;

/** Move's navigation button levels, independent of the pad colour palette. */
final class Navigation {
    static int light(boolean tap,boolean hold){return tap?120:hold?16:0;}
    static boolean bank(int first,int width,int count,int dir){
        return dir<0?first>0:first+width<count;
    }
}
