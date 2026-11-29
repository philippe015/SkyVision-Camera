package fr.skyvision.camera;

/** Independent approximation of the observed photo adjustment sliders. */
public final class SkyFilter {
    public static final String[] NAMES = {"Exposition", "Brillance", "Tons clairs", "Ombres", "Contraste", "Luminosité", "Point noir", "Saturation", "Éclat", "Température", "Teinte", "Netteté", "Définition", "Réduction du bruit", "Vignette"};
    public static final int[] PRESET = {80,-100,-100,100,100,-100,100,100,100,100,100,100,100,0,0};
    private static float clamp(float x) { return Math.max(0, Math.min(1,x)); }
    private static int byteOf(float x) { return Math.round(255*clamp(x)); }
    private static float lum(float r,float g,float b) { return .2126f*r+.7152f*g+.0722f*b; }
    private static float gray(int p) { return lum((p>>16)&255,(p>>8)&255,p&255)/255f; }
    public static void apply(int[] pixels,int w,int h,int[] sliders,int intensity) {
        if (intensity==0) return;
        float[] s=new float[15]; boolean nonzero=false;
        for(int i=0;i<15;i++){s[i]=sliders[i]*intensity/10000f; nonzero|=s[i]!=0;}
        if(!nonzero)return;
        float exposure=(float)Math.pow(2,s[0]*1.3f);
        float contrast=1+s[4]*.85f, saturation=1+s[7]*1.35f;
        int[] prev=new int[w], cur=new int[w], next=new int[w];
        System.arraycopy(pixels,0,cur,0,w); System.arraycopy(cur,0,prev,0,w);
        System.arraycopy(pixels,h>1?w:0,next,0,w);
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int p=cur[x]; float r=((p>>16)&255)/255f,g=((p>>8)&255)/255f,b=(p&255)/255f;
                float l=lum(r,g,b);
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
                if(s[14]!=0){float dx=2f*x/Math.max(1,w-1)-1,dy=2f*y/Math.max(1,h-1)-1;float v=1-s[14]*.55f*Math.min(1,(dx*dx+dy*dy)*.5f);r*=v;g*=v;b*=v;}
                pixels[y*w+x]=0xff000000|(byteOf(r)<<16)|(byteOf(g)<<8)|byteOf(b);
            }
            int[] tmp=prev;prev=cur;cur=next;next=tmp;
            if(y+2<h)System.arraycopy(pixels,(y+2)*w,next,0,w);else System.arraycopy(cur,0,next,0,w);
        }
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
