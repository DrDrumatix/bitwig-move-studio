package movestudio;

/** A single read-only snapshot for the display and controller diagnostics. */
record SessionView(String mode,String range,String hint,String address) {
    static String span(String axis,int start,int depth,int count){
        if(count<=start)return axis+"-";
        int end=Math.min(start+depth,count);
        return axis+(start+1)+(end==start+1?"":"-"+end);
    }
    static String bounds(int track,int width,int tracks,int scene,int depth,int scenes){
        return span("T",track,width,tracks)+" "+span("S",scene,depth,scenes);
    }
    String header(){
        if(address.isEmpty())return "SESSION";
        return address.length()<=13?"SESSION "+address:"SEL "+address;
    }
    String diagnostic(){return mode+" "+range+" "+hint+(address.isEmpty()?"":" SEL "+address);}
}
