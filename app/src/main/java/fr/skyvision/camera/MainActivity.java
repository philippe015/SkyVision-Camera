package fr.skyvision.camera;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("deprecation")
public final class MainActivity extends Activity {
    private TextureView texture;
    private ImageView preview;
    private TextView status;
    private Button shutter, toggle;
    private Camera camera;
    private int cameraId=-1, orientation=90, pw,ph;
    private int generation=0;
    private volatile int[] sliders=SkyFilter.PRESET.clone();
    private volatile int intensity=100;
    private volatile boolean active=true;
    private boolean resumed, capturing;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean();
    private long lastFrame;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private Button button(String text){Button b=new Button(this);b.setText(text);b.setAllCaps(false);return b;}
    private void say(String s){status.setText(s);}
    @Override public void onCreate(Bundle b){super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101820);root.setPadding(dp(10),dp(8),dp(10),dp(8));
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(10)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(10)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});
        TextView title=new TextView(this);title.setText("SKYVISION  ·  CAMÉRA");title.setTextSize(21);title.setTextColor(0xff8ce6ff);title.setPadding(0,0,0,dp(8));root.addView(title);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        texture=new TextureView(this);frame.addView(texture,new FrameLayout.LayoutParams(-1,-1));
        preview=new ImageView(this);preview.setBackgroundColor(Color.BLACK);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        preview.setOnClickListener(v->{try{if(camera!=null&&!capturing)camera.autoFocus((ok,c)->{});}catch(Exception ignored){}});
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){startCamera();}public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}public boolean onSurfaceTextureDestroyed(SurfaceTexture t){stopCamera();return true;}public void onSurfaceTextureUpdated(SurfaceTexture t){}});
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setText("Initialisation de la caméra…");status.setPadding(0,dp(8),0,dp(4));root.addView(status);
        TextView strength=new TextView(this);strength.setText("Intensité du filtre : 100 %");strength.setTextColor(Color.WHITE);root.addView(strength);
        SeekBar scale=new SeekBar(this);scale.setMax(100);scale.setProgress(100);root.addView(scale);
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int v,boolean u){intensity=v;strength.setText("Intensité du filtre : "+v+" %");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        LinearLayout controls=new LinearLayout(this);root.addView(controls);
        toggle=button("Filtre : ON");controls.addView(toggle,new LinearLayout.LayoutParams(0,-2,1));toggle.setOnClickListener(v->{active=!active;toggle.setText(active?"Filtre : ON":"Original");});
        Button config=button("Réglages");controls.addView(config,new LinearLayout.LayoutParams(0,-2,1));config.setOnClickListener(v->settings());
        Button reset=button("Préréglage");controls.addView(reset,new LinearLayout.LayoutParams(0,-2,1));reset.setOnClickListener(v->{sliders=SkyFilter.PRESET.clone();active=true;toggle.setText("Filtre : ON");scale.setProgress(100);say("Préréglage vidéo restauré");});
        shutter=button("●   PHOTOGRAPHIER");shutter.setEnabled(false);root.addView(shutter,new LinearLayout.LayoutParams(-1,dp(58)));shutter.setOnClickListener(v->capture());
        TextView note=new TextView(this);note.setText("Original + image traitée dans Galerie / SkyVision · hors ligne");note.setTextColor(0xffb0c5d3);note.setTextSize(12);root.addView(note);
        setContentView(root);root.requestApplyInsets();
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    @Override protected void onResume(){super.onResume();resumed=true;startCamera();}
    @Override protected void onPause(){resumed=false;stopCamera();super.onPause();}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==7){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startCamera();else say("Autorisez la caméra dans les paramètres Android.");}}
    private void startCamera(){
        if(!resumed||camera!=null||!texture.isAvailable()||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            Camera.CameraInfo info=new Camera.CameraInfo();cameraId=-1;
            for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){cameraId=i;break;}}
            if(cameraId<0){say("Aucune caméra arrière disponible");return;}
            orientation=info.orientation;camera=Camera.open(cameraId);Camera.Parameters p=camera.getParameters();
            Camera.Size ps=null;for(Camera.Size s:p.getSupportedPreviewSizes()){if((s.width&1)!=0||(s.height&1)!=0)continue;if(ps==null||Math.abs(s.width*s.height-640*480)<Math.abs(ps.width*ps.height-640*480))ps=s;}
            if(ps!=null)p.setPreviewSize(ps.width,ps.height);
            p.setPreviewFormat(ImageFormat.NV21);
            Camera.Size pic=null;for(Camera.Size s:p.getSupportedPictureSizes()){long n=(long)s.width*s.height;if(n<=12000000&&(pic==null||n>(long)pic.width*pic.height))pic=s;}
            if(pic!=null)p.setPictureSize(pic.width,pic.height);
            if(p.getSupportedFocusModes()!=null&&p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            p.setJpegQuality(95);p.setRotation(orientation);camera.setParameters(p);
            Camera.Size actual=camera.getParameters().getPreviewSize();pw=actual.width;ph=actual.height;
            camera.setDisplayOrientation(orientation);camera.setPreviewTexture(texture.getSurfaceTexture());
            camera.setPreviewCallback(this::frame);camera.startPreview();generation++;shutter.setEnabled(true);say("Caméra prête · filtre expérimental");
        }catch(Exception e){stopCamera();say("Caméra indisponible : "+e.getClass().getSimpleName());}
    }
    private void stopCamera(){generation++;capturing=false;if(shutter!=null)shutter.setEnabled(false);if(camera!=null){try{camera.setPreviewCallback(null);camera.stopPreview();}catch(Exception ignored){}try{camera.release();}catch(Exception ignored){}camera=null;}}
    private void frame(byte[] data,Camera c){
        long now=SystemClock.elapsedRealtime();if(data==null||capturing||now-lastFrame<90||!busy.compareAndSet(false,true))return;lastFrame=now;
        final byte[] copy=data.clone();final int w=pw,h=ph,angle=orientation,gen=generation;final int[] values=sliders.clone();final int power=active?intensity:0;
        worker.execute(()->{try{int[] pixels=SkyFilter.nv21(copy,w,h);SkyFilter.apply(pixels,w,h,values,power);Bitmap raw=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);Bitmap rotated=rotate(raw,angle);if(rotated!=raw)raw.recycle();runOnUiThread(()->{if(gen==generation&&resumed&&!capturing)preview.setImageBitmap(rotated);else rotated.recycle();});}catch(Exception ignored){}finally{busy.set(false);}});
    }
    private Bitmap rotate(Bitmap b,int angle){if(angle==0)return b;Matrix m=new Matrix();m.postRotate(angle);return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);}
    private Bitmap orient(Bitmap b,int exif){Matrix m=new Matrix();switch(exif){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;default:return b;}return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);}
    private void capture(){if(camera==null||capturing)return;capturing=true;shutter.setEnabled(false);say("Capture en cours…");final int[] values=sliders.clone();final int power=active?intensity:0;final int gen=generation;
        try{camera.setPreviewCallback(null);camera.takePicture(null,null,(data,c)->{try{if(camera==c){c.startPreview();c.setPreviewCallback(this::frame);}}catch(Exception ignored){}worker.execute(()->savePair(data,values,power,gen));});}catch(Exception e){capturing=false;stopCamera();startCamera();say("Échec de capture");}
    }
    private void savePair(byte[] jpeg,int[] values,int power,int gen){String id=Long.toString(System.currentTimeMillis());String message;boolean original=false;Bitmap bitmap=null;
        try{save("SkyVision_"+id+"_original.jpg",out->out.write(jpeg));original=true;
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);opts.inSampleSize=1;while((long)opts.outWidth*opts.outHeight/((long)opts.inSampleSize*opts.inSampleSize)>12000000)opts.inSampleSize*=2;opts.inJustDecodeBounds=false;opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;bitmap=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);if(bitmap==null)throw new IOException("JPEG illisible");
            int exif=new ExifInterface(new ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            int w=bitmap.getWidth(),h=bitmap.getHeight();int[] pix=new int[w*h];bitmap.getPixels(pix,0,w,0,0,w,h);SkyFilter.apply(pix,w,h,values,power);bitmap.setPixels(pix,0,w,0,0,w,h);pix=null;
            Bitmap corrected=orient(bitmap,exif);if(corrected!=bitmap){bitmap.recycle();bitmap=corrected;}final Bitmap result=bitmap;
            save("SkyVision_"+id+"_filtre.jpg",out->{if(!result.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("JPEG non écrit");});message="Deux photos enregistrées dans Galerie / SkyVision";
        }catch(Exception|OutOfMemoryError e){message=(original?"Original enregistré ; filtre échoué : ":"Enregistrement échoué : ")+e.getClass().getSimpleName();}finally{if(bitmap!=null)bitmap.recycle();}
        final String result=message;runOnUiThread(()->{if(gen==generation){capturing=false;shutter.setEnabled(camera!=null);say(result);}});
    }
    private interface Writer {void write(OutputStream out)throws IOException;}
    private void save(String name,Writer writer)throws IOException {ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/SkyVision");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("MediaStore");try{try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Flux indisponible");writer.write(out);}ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,done,null,null);}catch(Exception|OutOfMemoryError e){getContentResolver().delete(uri,null,null);throw e;}}
    private void settings(){ScrollView scroll=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(1);list.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(list);int[] draft=sliders.clone();for(int i=0;i<draft.length;i++){final int index=i;TextView label=new TextView(this);label.setText(SkyFilter.NAMES[i]+" : "+draft[i]);list.addView(label);SeekBar s=new SeekBar(this);s.setMax(i==13?100:200);s.setProgress(i==13?Math.max(0,draft[i]):draft[i]+100);list.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean u){draft[index]=index==13?v:v-100;label.setText(SkyFilter.NAMES[index]+" : "+draft[index]);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});}new AlertDialog.Builder(this).setTitle("Réglages du filtre").setView(scroll).setNegativeButton("Annuler",null).setPositiveButton("Appliquer",(d,w)->{sliders=draft;active=true;toggle.setText("Filtre : ON");}).show();}
}
