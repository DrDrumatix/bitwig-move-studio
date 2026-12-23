package movestudio;

/** Scene 1 swatches matched on the physical Move. Entries are indexed colours, not velocities. */
final class MoveColours {
    // Sampled display RGB and approximate sRGB equivalents. Use a bounded match
    // so custom colours outside the calibration retain the existing hue mapping.
    private record Swatch(int display,int rgb,int led){}
    private static final Swatch[] MATCHES={
        new Swatch(0xc84670,0xd93870,26),  // pink
        new Swatch(0xc83e2f,0xd92d22,127), // red
        new Swatch(0xec632b,0xff5701,4),   // orange
        new Swatch(0xee894d,0xfe823c,3),   // light orange
        new Swatch(0x9d7b4a,0xa37941,70),  // brown
        new Swatch(0xc1a075,0xc79e6e,73),  // tan
        new Swatch(0xd09e39,0xd99b11,29),  // yellow
        new Swatch(0x469953,0x0b9b4a,32),  // green
        new Swatch(0x4da195,0x1ba395,15),  // teal
        new Swatch(0x4397d2,0x0099d7,20),  // blue
        new Swatch(0xb179e8,0xbb76ef,23)   // purple
    };
    private static int distance(int r,int g,int b,int rgb){
        int x=r-(rgb>>16),y=g-((rgb>>8)&255),z=b-(rgb&255);
        return x*x+y*y+z*z;
    }
    static int match(float red,float green,float blue){
        int r=Math.round(red*255),g=Math.round(green*255),b=Math.round(blue*255);
        int best=38*38,led=0;
        for(Swatch s:MATCHES){
            int d=Math.min(distance(r,g,b,s.display),distance(r,g,b,s.rgb));
            if(d<best){led=s.led;best=d;}
        }
        return led;
    }
    // Chart 5: keep steady 127 distinct from idle red (67) and record-ready (66).
    // Only use this on surfaces where the same light also indicates arm or recording.
    static int idle(int colour){return colour==127?67:colour;}
    static int dim(int led){
        int base=switch(led){case 127->1;case 126,32->11;case 125->18;case 29->8;default->led;};
        return base>=1 && base<=26?64+2*base:PadGrid.DIM;
    }
}
