package movestudio;

import java.util.Locale;

/** OLED payload. A changing bar and the host's own value string share one frame. */
record Readout(String name,String value,int bars) {
    static Readout from(String name,String formatted,double amount){
        double bounded=Double.isFinite(amount)?Math.max(0,Math.min(1,amount)):0;
        String value=formatted==null || formatted.isBlank()
            ?String.format(Locale.ROOT,"%.1f%%",bounded*100):formatted;
        return new Readout(clean(name),clean(value),(int)Math.round(118*bounded));
    }
    static String clean(String s){
        return s.replace('−','-').replace("∞","INF").replace("♯","#").replace("♭","b")
                .replace("°"," DEG").replace("µ","u").replace("·"," ").replace('_',' ')
                .replaceAll("\\s+"," ").trim();
    }
    static String fit(String text,int limit){
        if(text.length()<=limit)return text;
        int half=(limit-2)/2;
        return text.substring(0,limit-half-2)+".."+text.substring(text.length()-half);
    }
}
