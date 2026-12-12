package fr.skyvision.camera;

/** Independent approximation of the observed photo adjustment sliders. */
public final class SkyFilter {
    public static final String[] NAMES = {"Exposition", "Brillance", "Tons clairs", "Ombres", "Contraste", "Luminosité", "Point noir", "Saturation", "Éclat", "Température", "Teinte", "Netteté", "Définition", "Réduction du bruit", "Vignette"};
    public static final int[] PRESET = {80,-100,-100,100,100,-100,100,100,100,100,100,100,100,0,0};
    private static float clamp(float x) { return Math.max(0, Math.min(1,x)); }
    private static int byteOf(float x) { return Math.round(255*clamp(x)); }
    private static float lum(float r,float g,float b) { return .2126f*r+.7152f*g+.0722f*b; }
    private static float gray(int p) { return lum((p>>16)&255,(p>>8)&255,p&255)/255f; }
    private static float ramp(float x,float a,float b){float t=clamp((x-a)/(b-a));return t*t*(3-2*t);}
    private static float mix(float a,float b,float w){return a+(b-a)*w;}
    // Approximation calibrated on the visible before/after sky at 41s in the source video.
    // No geometry, texture, coordinates or artificial patterns are added.
    // Dark blue clips to black; medium blue retains gradations; bright blue becomes magenta.
    private static final float[] LEVEL={0f,.30f,.335f,.36f,.45f,.55f,.62f,.68f,.80f,1f};
    private static final float[] RED={0,0,0,.025f,.045f,.09f,.19f,.47f,.92f,1f};
    private static final float[] GREEN={0,0,0,.035f,.05f,.045f,.045f,.06f,.16f,1f};
    private static final float[] BLUE={0,0,0,.46f,.65f,.78f,.92f,.98f,1f,1f};
    private static float curve(float x,float[] y){for(int i=1;i<LEVEL.length;i++){if(x<=LEVEL[i])return mix(y[i-1],y[i],clamp((x-LEVEL[i-1])/(LEVEL[i]-LEVEL[i-1])));}return y[y.length-1];}
    public static int minimum(int index){return index>=11&&index<=13?0:-100;}
    public static int[] sanitize(int[] values){int[] out=PRESET.clone();for(int i=0;i<out.length&&i<values.length;i++)out[i]=Math.max(minimum(i),Math.min(100,values[i]));return out;}
    private static float referenceWeight(int[] values,int intensity){
        // Calibration is strongest at the observed preset and fades smoothly when edited.
        float d=0;for(int i=0;i<=10;i++)d+=Math.abs(values[i]-PRESET[i]);return clamp(1-d/350f)*clamp(intensity/100f);
    }
    public static void apply(int[] pixels,int w,int h,int[] sliders,int intensity) {
        apply(pixels,w,h,sliders,intensity,0);
    }
    /** Detail gain is independent of the original profile and uses only captured pixels. */
    public static void apply(int[] pixels,int w,int h,int[] sliders,int intensity,int detailStrength) {
        intensity=Math.max(0,Math.min(100,intensity));if(intensity==0)return;
        float enhancement=Math.max(0,Math.min(100,detailStrength))*intensity/10000f;
        sliders=sanitize(sliders);float reference=referenceWeight(sliders,intensity);
        float[] s=new float[15]; boolean nonzero=false;
        for(int i=0;i<15;i++){s[i]=sliders[i]*intensity/10000f; nonzero|=s[i]!=0;}
        if(!nonzero&&enhancement==0)return;
        float exposure=(float)Math.pow(2,s[0]*1.3f);
        float contrast=1+s[4]*.85f, saturation=1+s[7]*1.35f;
        int[] prev=new int[w], cur=new int[w], next=new int[w];
        System.arraycopy(pixels,0,cur,0,w); System.arraycopy(cur,0,prev,0,w);
        System.arraycopy(pixels,h>1?w:0,next,0,w);
        // Five untouched source rows for the second spatial scale. No feedback from output.
        int[][] rows=enhancement>0?new int[5][w]:null;
        if(rows!=null)for(int k=0;k<5;k++)System.arraycopy(pixels,Math.max(0,Math.min(h-1,k-2))*w,rows[k],0,w);
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int p=cur[x]; float r=((p>>16)&255)/255f,g=((p>>8)&255)/255f,b=(p&255)/255f;
                float originalR=r,originalG=g,originalB=b;float l=lum(r,g,b);
                float blur=(gray(cur[Math.max(0,x-1)])+gray(cur[Math.min(w-1,x+1)])+gray(prev[x])+gray(next[x]))*.25f;
                float detail=(l-blur)*(.95f*s[11]+.75f*s[12]-.75f*s[13]);
                float shift=s[1]*.19f*(1-Math.abs(2*l-1)*.65f)+s[2]*.32f*l*l+s[3]*.28f*(1-l)*(1-l)+s[5]*.28f-s[6]*.18f*(1-l)+detail;
                r=(r*exposure+shift-.5f)*contrast+.5f;
                g=(g*exposure+shift-.5f)*contrast+.5f;
                b=(b*exposure+shift-.5f)*contrast+.5f;
                float y2=lum(r,g,b);
                float chroma=Math.min(1,Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b)));
                float sat=saturation*(1+s[8]*.75f*(1-chroma));
                r=y2+(r-y2)*sat+s[9]*.13f+s[10]*.07f;
                g=y2+(g-y2)*sat-s[10]*.17f;
                b=y2+(b-y2)*sat-s[9]*.13f+s[10]*.07f;
                float micro=0;
                if(rows!=null){
                    int left=Math.max(0,x-2),right=Math.min(w-1,x+2);
                    float local=(gray(rows[0][x])+gray(rows[4][x])+gray(rows[2][left])+gray(rows[2][right])+gray(rows[0][left])+gray(rows[0][right])+gray(rows[4][left])+gray(rows[4][right]))*.125f;
                    float delta=(l-blur)*.45f+(l-local)*.55f;
                    // Soft noise gate, bounded gain and no invented spatial texture.
                    micro=Math.copySign(Math.max(0,Math.abs(delta)-.002f),delta);
                    micro=Math.max(-.075f,Math.min(.075f,micro))*enhancement;
                }
                if(reference>0){
                    float blueMask=ramp(originalB-originalR,.13f,.31f)*ramp(originalB-originalG,.06f,.20f);
                    float t=clamp(l+detail*.38f);
                    float weight=reference*blueMask;
                    r=mix(clamp(r),curve(t,RED),weight);
                    g=mix(clamp(g),curve(t,GREEN),weight);
                    b=mix(clamp(b),curve(t,BLUE),weight);
                    if(enhancement>0){
                        // Restore a fraction of the captured luminance in the clipped blue shadows.
                        float lift=enhancement*weight*(1-ramp(t,.30f,.50f));
                        float source=Math.max(0,Math.min(1,l*1.35f));
                        r=mix(r,source*.55f,lift*.65f);
                        g=mix(g,source*.65f,lift*.65f);
                        b=mix(b,source,lift*.65f);
                    }
                }
                if(enhancement>0){r=clamp(r)+micro*3f;g=clamp(g)+micro*3f;b=clamp(b)+micro*3f;}
                if(s[14]!=0){float dx=2f*x/Math.max(1,w-1)-1,dy=2f*y/Math.max(1,h-1)-1;float v=1-s[14]*.55f*Math.min(1,(dx*dx+dy*dy)*.5f);r*=v;g*=v;b*=v;}
                pixels[y*w+x]=0xff000000|(byteOf(r)<<16)|(byteOf(g)<<8)|byteOf(b);
            }
            int[] tmp=prev;prev=cur;cur=next;next=tmp;
            if(y+2<h)System.arraycopy(pixels,(y+2)*w,next,0,w);else System.arraycopy(cur,0,next,0,w);
            if(rows!=null){int[] old=rows[0];for(int k=0;k<4;k++)rows[k]=rows[k+1];rows[4]=old;if(y+3<h)System.arraycopy(pixels,(y+3)*w,old,0,w);else System.arraycopy(rows[3],0,old,0,w);}
        }
    }
    // Analysis channels use captured RGB values, not the pseudo-colour video mapping.
    public static int channel(int p,int mode){
        int r=(p>>16)&255,g=(p>>8)&255,b=p&255;
        if(mode==2)return b;if(mode==3)return g;if(mode==4)return r;
        return (54*r+183*g+19*b+128)>>8;
    }
    public static int[] histogram(int[] pixels,int mode){
        int[] h=new int[256];for(int p:pixels)h[channel(p,mode)]++;return h;
    }
    public static void analyze(int[] pixels,int mode,int strength){
        strength=Math.max(0,Math.min(100,strength));
        int[] h=histogram(pixels,mode);
        long tail=(long)pixels.length/100;
        int lo=0,hi=255;long n=0;while(lo<255&&(n+=h[lo])<=tail)lo++;
        n=0;while(hi>0&&(n+=h[hi])<=tail)hi--;
        int range=hi-lo;
        // Do not amplify uniform frames or arbitrarily tiny quantization differences.
        float gain=range<8?1f:Math.min(8f,255f/range);
        float centre=(lo+hi)*.5f;
        for(int i=0;i<pixels.length;i++){
            int v=channel(pixels[i],mode);
            float target=range<8?v:128+(v-centre)*gain;
            int out=c(Math.round(v+(target-v)*strength/100f));
            pixels[i]=0xff000000|(out<<16)|(out<<8)|out;
        }
    }
    /**
     * Diagnostic grayscale local contrast. Uses untouched source pixels at radii 1, 4 and 12.
     * A bounded noise gate and gain prevent enhancement of a perfectly uniform field.
     * Rolling horizontal/vertical sums require O(width * 25) storage, not full-frame copies.
     */
    public static void ultra(int[] pixels,int w,int h,int mode,int strength){
        if(w<=0||h<=0||pixels.length!=(long)w*h)throw new IllegalArgumentException("Dimensions");
        float amount=Math.max(0,Math.min(100,strength))/100f;
        int[] radii={1,4,12};
        int[][] rows=new int[25][w];
        int[][][] horizontal=new int[3][25][w];
        int[][] vertical=new int[3][w];
        for(int k=0;k<25;k++){
            int sy=Math.max(0,Math.min(h-1,k-12));
            for(int x=0;x<w;x++)rows[k][x]=channel(pixels[sy*w+x],mode);
            for(int j=0;j<3;j++)boxRow(rows[k],horizontal[j][k],radii[j]);
        }
        for(int j=0;j<3;j++)for(int k=12-radii[j];k<=12+radii[j];k++)
            for(int x=0;x<w;x++)vertical[j][x]+=horizontal[j][k][x];
        int start=0;
        for(int y=0;y<h;y++){
            int[] center=rows[(start+12)%25];
            for(int x=0;x<w;x++){
                float v=center[x];
                float d1=v-vertical[0][x]/9f,d4=v-vertical[1][x]/81f,d12=v-vertical[2][x]/625f;
                float d=.20f*d1+.45f*d4+.35f*d12;
                float gated=Math.copySign(Math.max(0,Math.abs(d)-.6f),d);
                float add=Math.max(-72,Math.min(72,gated*7f))*amount;
                int out=c(Math.round(v+add));
                pixels[y*w+x]=0xff000000|(out<<16)|(out<<8)|out;
            }
            if(y+1>=h)break;
            // Subtract each window's outgoing row before recycling storage.
            for(int j=0;j<3;j++){int[] outgoing=horizontal[j][(start+12-radii[j])%25];for(int x=0;x<w;x++)vertical[j][x]-=outgoing[x];}
            int sy=Math.min(h-1,y+13);
            if(y+13<h){for(int x=0;x<w;x++)rows[start][x]=channel(pixels[sy*w+x],mode);}
            else System.arraycopy(rows[(start+24)%25],0,rows[start],0,w);
            for(int j=0;j<3;j++)boxRow(rows[start],horizontal[j][start],radii[j]);
            start=(start+1)%25;
            for(int j=0;j<3;j++){int[] incoming=horizontal[j][(start+12+radii[j])%25];for(int x=0;x<w;x++)vertical[j][x]+=incoming[x];}
        }
    }
    private static void boxRow(int[] source,int[] dest,int radius){
        int w=source.length,sum=0;
        for(int i=-radius;i<=radius;i++)sum+=source[Math.max(0,Math.min(w-1,i))];
        for(int x=0;x<w;x++){dest[x]=sum;sum+=source[Math.min(w-1,x+radius+1)]-source[Math.max(0,x-radius)];}
    }
    private static int c(int x){return Math.max(0,Math.min(255,x));}
    public static int[] nv21(byte[] data,int w,int h){
        int[] out=new int[w*h];int frame=w*h;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=y*w+x,uv=frame+(y/2)*w+(x&~1);
            int yy=Math.max(0,(data[i]&255)-16),v=(data[uv]&255)-128,u=(data[uv+1]&255)-128;
            out[i]=0xff000000|(c((298*yy+409*v+128)>>8)<<16)|(c((298*yy-100*u-208*v+128)>>8)<<8)|c((298*yy+516*u+128)>>8);
        }return out;
    }
}
