package fr.skyvision.camera;

import android.media.*;
import android.graphics.ImageFormat;
import java.io.*;
import java.nio.ByteBuffer;

/** Worker-owned, silent H.264 MP4 from the very same filtered RGB frames as the preview. */
final class FilteredVideo {
    private final File file;
    private final int w,h,format;
    private MediaCodec codec;
    private MediaMuxer muxer;
    private boolean started;
    private int track=-1,frames,samples;
    private long first=-1,lastPts=-1;
    private final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    private final byte[] y,u,v;
    FilteredVideo(File file,int w,int h,int angle)throws IOException{
        this.file=file;this.w=w;this.h=h;y=new byte[w*h];u=new byte[w*h/4];v=new byte[w*h/4];
        MediaFormat f=MediaFormat.createVideoFormat("video/avc",w,h);
        f.setInteger(MediaFormat.KEY_BIT_RATE,Math.max(800000,w*h*5));f.setInteger(MediaFormat.KEY_FRAME_RATE,15);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        int chosen=0;String name=null;
        for(MediaCodecInfo c:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
            if(!c.isEncoder())continue;
            try{MediaCodecInfo.CodecCapabilities caps=c.getCapabilitiesForType("video/avc");if(!caps.getVideoCapabilities().isSizeSupported(w,h))continue;
                int color=0;for(int x:caps.colorFormats){if(x==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible){color=x;break;}if(x==19||x==21)color=x;}
                if(color!=0){chosen=color;name=c.getName();break;}
            }catch(IllegalArgumentException ignored){}
        }
        if(name==null)throw new IOException("Aucun encodeur AVC compatible");
        format=chosen;f.setInteger(MediaFormat.KEY_COLOR_FORMAT,format);
        try{codec=MediaCodec.createByCodecName(name);codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();muxer=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);muxer.setOrientationHint(angle);}
        catch(Exception e){abort();throw new IOException("Initialisation AVC",e);}
    }
    private static byte clip(int x){return (byte)Math.max(0,Math.min(255,x));}
    private void rgbToYuv(int[] p){
        for(int j=0;j<h;j+=2)for(int i=0;i<w;i+=2){int rr=0,gg=0,bb=0;for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){int idx=(j+dy)*w+i+dx,c=p[idx],r=(c>>16)&255,g=(c>>8)&255,b=c&255;y[idx]=clip(((66*r+129*g+25*b+128)>>8)+16);rr+=r;gg+=g;bb+=b;}int r=rr/4,g=gg/4,b=bb/4,k=(j/2)*(w/2)+i/2;u[k]=clip(((-38*r-74*g+112*b+128)>>8)+128);v[k]=clip(((112*r-94*g-18*b+128)>>8)+128);}
    }
    private static void plane(Image.Plane p,byte[] src,int width,int height){ByteBuffer b=p.getBuffer();int offset=b.position(),row=p.getRowStride(),pixel=p.getPixelStride();for(int j=0;j<height;j++)for(int i=0;i<width;i++)b.put(offset+j*row+i*pixel,src[j*width+i]);}
    void frame(int[] p,long ms)throws IOException{
        drain(false);int index=codec.dequeueInputBuffer(0);if(index<0)return;
        rgbToYuv(p);
        Image image=codec.getInputImage(index);
        if(image!=null){Image.Plane[] planes=image.getPlanes();if(planes.length!=3)throw new IOException("Format YUV");plane(planes[0],y,w,h);plane(planes[1],u,w/2,h/2);plane(planes[2],v,w/2,h/2);}
        else{ByteBuffer b=codec.getInputBuffer(index);if(b==null||format==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)throw new IOException("Entrée YUV non disponible");b.clear();b.put(y);if(format==19){b.put(u);b.put(v);}else for(int i=0;i<u.length;i++){b.put(u[i]);b.put(v[i]);}}
        if(first<0)first=ms;long pts=Math.max(lastPts+1,(ms-first)*1000);lastPts=pts;codec.queueInputBuffer(index,0,w*h*3/2,pts,0);frames++;drain(false);
    }
    private boolean drain(boolean wait)throws IOException{for(;;){int n=codec.dequeueOutputBuffer(info,wait?10000:0);
        if(n==MediaCodec.INFO_TRY_AGAIN_LATER)return false;
        if(n==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(started)throw new IOException("Format AVC modifié");track=muxer.addTrack(codec.getOutputFormat());muxer.start();started=true;continue;}
        if(n<0)continue;boolean eos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
        try{if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){if(!started)throw new IOException("MP4 non initialisé");ByteBuffer b=codec.getOutputBuffer(n);if(b==null)throw new IOException("Sortie AVC");b.position(info.offset);b.limit(info.offset+info.size);muxer.writeSampleData(track,b,info);samples++;}}finally{codec.releaseOutputBuffer(n,false);}if(eos)return true;
    }}
    File finish()throws IOException{try{if(frames==0)throw new IOException("Enregistrement trop court");long deadline=android.os.SystemClock.elapsedRealtime()+5000;int n;while((n=codec.dequeueInputBuffer(10000))<0){drain(false);if(android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("Encodeur bloqué");}codec.queueInputBuffer(n,0,0,lastPts+66667,MediaCodec.BUFFER_FLAG_END_OF_STREAM);while(!drain(true))if(android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("Fin AVC non reçue");if(!started||samples==0)throw new IOException("Aucune image encodée");muxer.stop();started=false;release();return file;}catch(Exception e){abort();throw new IOException(e.getMessage(),e);}}
    private void release(){if(codec!=null){try{codec.stop();}catch(Exception ignored){}try{codec.release();}catch(Exception ignored){}codec=null;}if(muxer!=null){try{muxer.release();}catch(Exception ignored){}muxer=null;}}
    void abort(){if(started&&muxer!=null)try{muxer.stop();}catch(Exception ignored){}started=false;release();file.delete();}
}
