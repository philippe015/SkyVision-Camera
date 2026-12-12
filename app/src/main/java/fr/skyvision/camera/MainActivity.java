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
    private Button shutter, toggle, videoButton, gallery, photoGallery;
    private SeekBar zoom, adjustment, scale;
    private LinearLayout adjustmentPanel;
    private Spinner adjustmentChoice;
    private TextView adjustmentValue;
    private boolean updatingAdjustment;
    private volatile boolean recording;
    private boolean videoBusy;
    private FilteredVideo video; // worker thread only
    private long recordStart;
    private Uri lastVideo,lastPhoto;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){if(recording){long s=(SystemClock.elapsedRealtime()-recordStart)/1000; say(String.format(Locale.FRANCE,"● REC  %02d:%02d · filtre en direct",s/60,s%60));timer.postDelayed(this,500);}}};
    private Camera camera;
    private int cameraId=-1, orientation=90, pw,ph;
    private int generation=0;
    private volatile int[] sliders=SkyFilter.PRESET.clone();
    private volatile int intensity=100, detailStrength=70;
    private Button detailButton, explorer;
    private volatile boolean active=true;
    private boolean resumed, capturing;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean();
    private long lastFrame;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private Button button(String text){Button b=new Button(this);b.setText(text);b.setAllCaps(false);return b;}
    private void say(String s){status.setText(s);}
    @Override public void onCreate(Bundle b){super.onCreate(b);
        android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);
        intensity=Math.max(0,Math.min(100,prefs.getInt("intensity",100)));active=prefs.getBoolean("active",true);detailStrength=Math.max(0,Math.min(100,prefs.getInt("detailStrength",70)));
        if(!prefs.getBoolean("directFilterMigrated",false)){active=true;if(intensity==0)intensity=100;if(detailStrength==0)detailStrength=70;prefs.edit().putBoolean("directFilterMigrated",true).putInt("detailStrength",detailStrength).putBoolean("active",active).putInt("intensity",intensity).apply();}
        int[] saved=SkyFilter.PRESET.clone();for(int i=0;i<saved.length;i++)saved[i]=prefs.getInt("slider"+i,saved[i]);sliders=SkyFilter.sanitize(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101820);root.setPadding(dp(10),dp(8),dp(10),dp(8));
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(10)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(10)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});
        TextView title=new TextView(this);title.setText("SKYVISION  ·  CAMÉRA  1.6");title.setTextSize(21);title.setTextColor(0xff8ce6ff);title.setPadding(0,0,0,dp(8));root.addView(title);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        texture=new TextureView(this);frame.addView(texture,new FrameLayout.LayoutParams(-1,-1));
        preview=new ImageView(this);preview.setBackgroundColor(Color.BLACK);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        preview.setOnClickListener(v->{try{if(camera!=null&&!capturing)camera.autoFocus((ok,c)->{});}catch(Exception ignored){}});
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){startCamera();}public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}public boolean onSurfaceTextureDestroyed(SurfaceTexture t){stopCamera();return true;}public void onSurfaceTextureUpdated(SurfaceTexture t){}});
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setText("Initialisation de la caméra…");status.setPadding(0,dp(8),0,dp(4));root.addView(status);
        TextView strength=new TextView(this);strength.setText("Intensité du filtre : "+intensity+" %");strength.setTextColor(Color.WHITE);root.addView(strength);
        scale=new SeekBar(this);scale.setMax(100);scale.setProgress(intensity);root.addView(scale);
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int v,boolean u){intensity=v;strength.setText("Intensité du filtre : "+v+" %");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){persist();}});
        createAdjustmentPanel(root);
        LinearLayout controls=new LinearLayout(this);root.addView(controls);
        toggle=button(active?"Filtre : ON":"Aperçu original");controls.addView(toggle,new LinearLayout.LayoutParams(0,-2,1));toggle.setOnClickListener(v->{active=!active;toggle.setText(active?"Filtre : ON":"Aperçu original");persist();});
        Button config=button("Réglages");controls.addView(config,new LinearLayout.LayoutParams(0,-2,1));config.setOnClickListener(v->settings());
        Button reset=button("Vidéo 100 %");controls.addView(reset,new LinearLayout.LayoutParams(0,-2,1));reset.setOnClickListener(v->{sliders=SkyFilter.PRESET.clone();detailStrength=0;detailButton.setText("Détails : OFF");active=true;toggle.setText("Filtre : ON");scale.setProgress(100);syncAdjustment();persist();if(!recording)say("Préréglage vidéo restauré");});
        LinearLayout analysisRow=new LinearLayout(this);root.addView(analysisRow);
        detailButton=button(detailStrength==0?"Détails : OFF":"Détails : "+detailStrength+" %");analysisRow.addView(detailButton,new LinearLayout.LayoutParams(0,-2,1));
        detailButton.setOnClickListener(v->{detailStrength=detailStrength==0?40:detailStrength<=40?70:detailStrength<=70?100:0;detailButton.setText(detailStrength==0?"Détails : OFF":"Détails : "+detailStrength+" %");if(detailStrength>0){active=true;toggle.setText("Filtre : ON");}persist();});
        explorer=button("Analyser une photo");analysisRow.addView(explorer,new LinearLayout.LayoutParams(0,-2,1));explorer.setOnClickListener(v->{if(capturing||videoBusy)return;startActivity(new Intent(this,DetailActivity.class).putExtra("sliders",sliders).putExtra("intensity",intensity).putExtra("details",detailStrength==0?70:detailStrength));});
        TextView zoomLabel=new TextView(this);zoomLabel.setText("Zoom caméra");root.addView(zoomLabel);
        zoom=new SeekBar(this);zoom.setEnabled(false);root.addView(zoom);zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int v,boolean u){if(u&&camera!=null&&!capturing)try{Camera.Parameters p=camera.getParameters();if(p.isZoomSupported()){p.setZoom(Math.min(v,p.getMaxZoom()));camera.setParameters(p);zoomLabel.setText("Zoom : "+p.getZoomRatios().get(p.getZoom())/100f+"×");}}catch(Exception ignored){}}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        LinearLayout shooting=new LinearLayout(this);root.addView(shooting);
        shutter=button("PHOTO FILTRÉE");shutter.setEnabled(false);shooting.addView(shutter,new LinearLayout.LayoutParams(0,dp(58),1));shutter.setOnClickListener(v->capture());
        videoButton=button("● VIDÉO");videoButton.setEnabled(false);shooting.addView(videoButton,new LinearLayout.LayoutParams(0,dp(58),1));videoButton.setOnClickListener(v->{if(recording)stopVideo();else startVideo();});
        LinearLayout recent=new LinearLayout(this);root.addView(recent);
        photoGallery=button("Dernière photo");photoGallery.setEnabled(false);recent.addView(photoGallery,new LinearLayout.LayoutParams(0,-2,1));photoGallery.setOnClickListener(v->{if(lastPhoto!=null)try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(lastPhoto,"image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){say("Photo disponible dans Galerie / SkyVision");}});
        gallery=button("Dernière vidéo");gallery.setEnabled(false);recent.addView(gallery,new LinearLayout.LayoutParams(0,-2,1));gallery.setOnClickListener(v->{if(lastVideo!=null)try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(lastVideo,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){say("Vidéo disponible dans Galerie / SkyVision");}});
        TextView note=new TextView(this);note.setText("Une photo filtrée PNG par déclenchement · MP4 sans son");note.setTextColor(0xffb0c5d3);note.setTextSize(12);root.addView(note);
        setContentView(root);root.requestApplyInsets();
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    @Override protected void onResume(){super.onResume();resumed=true;startCamera();}
    @Override protected void onPause(){resumed=false;persist();stopVideo();stopCamera();super.onPause();}
    @Override protected void onDestroy(){timer.removeCallbacks(tick);worker.shutdown();super.onDestroy();}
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
            Camera.Size pic=null;for(Camera.Size s:p.getSupportedPictureSizes()){long n=(long)s.width*s.height;if(n<=12500000&&(pic==null||n>(long)pic.width*pic.height))pic=s;}
            if(pic!=null)p.setPictureSize(pic.width,pic.height);
            if(p.getSupportedFocusModes()!=null&&p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            p.setJpegQuality(100);p.setRotation(orientation);camera.setParameters(p);
            Camera.Size actual=camera.getParameters().getPreviewSize();pw=actual.width;ph=actual.height;
            camera.setDisplayOrientation(orientation);camera.setPreviewTexture(texture.getSurfaceTexture());
            camera.setPreviewCallback(this::frame);camera.startPreview();generation++;zoom.setEnabled(p.isZoomSupported());if(p.isZoomSupported()){zoom.setMax(p.getMaxZoom());zoom.setProgress(p.getZoom());}refreshButtons();say("Caméra prête · filtre expérimental");
        }catch(Exception e){stopCamera();say("Caméra indisponible : "+e.getClass().getSimpleName());}
    }
    private void stopCamera(){stopVideo();generation++;capturing=false;if(shutter!=null)shutter.setEnabled(false);if(videoButton!=null)videoButton.setEnabled(false);if(zoom!=null)zoom.setEnabled(false);if(camera!=null){try{camera.setPreviewCallback(null);camera.stopPreview();}catch(Exception ignored){}try{camera.release();}catch(Exception ignored){}camera=null;}}
    private void frame(byte[] data,Camera c){
        long now=SystemClock.elapsedRealtime();if(data==null||capturing||now-lastFrame<(recording?66:90)||!busy.compareAndSet(false,true))return;lastFrame=now;
        final byte[] copy=data.clone();final int w=pw,h=ph,angle=orientation,gen=generation;final int[] values=sliders.clone();final int power=active?intensity:0, details=detailStrength;
        worker.execute(()->{try{int[] pixels=SkyFilter.nv21(copy,w,h);SkyFilter.apply(pixels,w,h,values,power,details);if(video!=null){try{video.frame(pixels,now);}catch(Exception e){video.abort();video=null;runOnUiThread(()->videoError("Vidéo interrompue : "+e.getClass().getSimpleName()));}}Bitmap raw=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);Bitmap rotated=rotate(raw,angle);if(rotated!=raw)raw.recycle();runOnUiThread(()->{if(gen==generation&&resumed&&!capturing)preview.setImageBitmap(rotated);else rotated.recycle();});}catch(Exception ignored){}finally{busy.set(false);}});
    }
    private void persist(){android.content.SharedPreferences.Editor e=getPreferences(MODE_PRIVATE).edit().putInt("intensity",intensity).putBoolean("active",active).putInt("detailStrength",detailStrength);int[] s=sliders;for(int i=0;i<s.length;i++)e.putInt("slider"+i,s[i]);e.apply();}
    private void refreshButtons(){if(explorer!=null)explorer.setEnabled(!capturing&&!videoBusy);if(shutter!=null)shutter.setEnabled(camera!=null&&!capturing&&!videoBusy);if(videoButton!=null){videoButton.setEnabled(camera!=null&&!capturing&&(!videoBusy||recording));videoButton.setText(recording?"■ ARRÊTER":videoBusy?"Sauvegarde…":"● VIDÉO");}}
    private void startVideo(){if(camera==null||capturing||videoBusy)return;videoBusy=true;recording=true;recordStart=SystemClock.elapsedRealtime();refreshButtons();timer.removeCallbacks(tick);timer.post(tick);final int w=pw,h=ph,angle=orientation;
        worker.execute(()->{try{video=new FilteredVideo(new File(getCacheDir(),"sky_"+System.nanoTime()+".mp4"),w,h,angle);}catch(Exception e){runOnUiThread(()->videoError("Encodeur vidéo indisponible : "+e.getClass().getSimpleName()));}});
    }
    private void videoError(String message){recording=false;videoBusy=false;timer.removeCallbacks(tick);refreshButtons();say(message);}
    private void stopVideo(){if(!recording)return;recording=false;timer.removeCallbacks(tick);refreshButtons();say("Enregistrement du MP4…");worker.execute(()->{if(video==null){runOnUiThread(()->videoError("Aucune vidéo enregistrée"));return;}FilteredVideo v=video;video=null;try{File file=v.finish();try{Uri uri=saveVideo(file);runOnUiThread(()->{videoBusy=false;lastVideo=uri;gallery.setEnabled(true);refreshButtons();say("Vidéo enregistrée dans Galerie / SkyVision");});}finally{file.delete();}}catch(Exception e){v.abort();runOnUiThread(()->videoError("Sauvegarde vidéo impossible : "+e.getMessage()));}});}
    private Uri saveVideo(File file)throws IOException{ContentValues values=new ContentValues();values.put(MediaStore.Video.Media.DISPLAY_NAME,"SkyVision_"+System.currentTimeMillis()+".mp4");values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");values.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/SkyVision");values.put(MediaStore.Video.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException("MediaStore");try{try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Flux indisponible");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);getContentResolver().update(uri,done,null,null);return uri;}catch(Exception e){getContentResolver().delete(uri,null,null);throw e;}}
    private Bitmap rotate(Bitmap b,int angle){if(angle==0)return b;Matrix m=new Matrix();m.postRotate(angle);return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);}
    private Bitmap orient(Bitmap b,int exif){Matrix m=new Matrix();switch(exif){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;default:return b;}return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);}
    private void capture(){if(camera==null||capturing||videoBusy)return;
        // The original switch is a preview/video comparison only; photo always uses the filter.
        active=true;toggle.setText("Filtre : ON");if(intensity==0)scale.setProgress(100);
        boolean neutral=true;for(int v:sliders)if(v!=0){neutral=false;break;}
        if(neutral&&detailStrength==0){sliders=SkyFilter.PRESET.clone();syncAdjustment();}
        persist();capturing=true;refreshButtons();say("Capture et traitement du filtre…");final int[] values=sliders.clone();final int power=intensity,details=detailStrength;final int gen=generation;
        try{camera.setPreviewCallback(null);camera.takePicture(null,null,(data,c)->{try{if(camera==c){c.startPreview();c.setPreviewCallback(this::frame);}}catch(Exception ignored){}worker.execute(()->saveFilteredPhoto(data,values,power,details,gen));});}catch(Exception e){capturing=false;stopCamera();startCamera();say("Échec de capture");}
    }
    private void saveFilteredPhoto(byte[] jpeg,int[] values,int power,int details,int gen){String id=Long.toString(System.currentTimeMillis());String message;Bitmap bitmap=null;Uri saved=null;
        try{if(jpeg==null||jpeg.length==0)throw new IOException("Capture vide");
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);opts.inSampleSize=1;while((long)opts.outWidth*opts.outHeight/((long)opts.inSampleSize*opts.inSampleSize)>12500000)opts.inSampleSize*=2;opts.inJustDecodeBounds=false;opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;bitmap=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);if(bitmap==null)throw new IOException("JPEG illisible");
            int exif=new ExifInterface(new ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            int w=bitmap.getWidth(),h=bitmap.getHeight();int[] pix=new int[w*h];bitmap.getPixels(pix,0,w,0,0,w,h);SkyFilter.apply(pix,w,h,values,power,details);bitmap.setPixels(pix,0,w,0,0,w,h);pix=null;
            Bitmap corrected=orient(bitmap,exif);if(corrected!=bitmap){bitmap.recycle();bitmap=corrected;}final Bitmap result=bitmap;
            saved=save("SkyVision_"+id+"_filtre.png",out->{if(!result.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG non écrit");});message="Photo filtrée enregistrée · "+result.getWidth()+" × "+result.getHeight();
        }catch(Exception|OutOfMemoryError e){message="Photo filtrée non enregistrée : "+e.getClass().getSimpleName();}finally{if(bitmap!=null)bitmap.recycle();}
        final String result=message;final Uri photo=saved;runOnUiThread(()->{if(photo!=null){lastPhoto=photo;photoGallery.setEnabled(true);}if(gen==generation){capturing=false;refreshButtons();say(result);}});
    }
    private interface Writer {void write(OutputStream out)throws IOException;}
    private Uri save(String name,Writer writer)throws IOException {ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/SkyVision");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("MediaStore");try{try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Flux indisponible");writer.write(out);}ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,done,null,null);return uri;}catch(Exception|OutOfMemoryError e){getContentResolver().delete(uri,null,null);throw e;}}
    private void createAdjustmentPanel(LinearLayout root){
        adjustmentPanel=new LinearLayout(this);adjustmentPanel.setOrientation(1);adjustmentPanel.setPadding(0,dp(4),0,dp(4));adjustmentPanel.setVisibility(View.GONE);root.addView(adjustmentPanel);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);adjustmentPanel.addView(top);
        adjustmentChoice=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,SkyFilter.NAMES);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);adjustmentChoice.setAdapter(adapter);top.addView(adjustmentChoice,new LinearLayout.LayoutParams(0,-2,1));
        adjustmentValue=new TextView(this);adjustmentValue.setTextColor(0xff8ce6ff);adjustmentValue.setTextSize(17);top.addView(adjustmentValue);
        Button restore=button("Vidéo");top.addView(restore);restore.setOnClickListener(v->{int i=adjustmentChoice.getSelectedItemPosition();if(i<0)return;int[] copy=sliders.clone();copy[i]=SkyFilter.PRESET[i];sliders=copy;active=true;toggle.setText("Filtre : ON");syncAdjustment();persist();});
        adjustment=new SeekBar(this);adjustmentPanel.addView(adjustment);
        adjustmentChoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){syncAdjustment();}public void onNothingSelected(AdapterView<?> p){}});
        adjustment.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){if(!user||updatingAdjustment)return;int i=adjustmentChoice.getSelectedItemPosition();if(i<0)return;int[] copy=sliders.clone();copy[i]=v+SkyFilter.minimum(i);sliders=copy;active=true;toggle.setText("Filtre : ON");adjustmentValue.setText(signed(copy[i]));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){persist();}});
        syncAdjustment();
    }
    private String signed(int v){return (v>0?"+":"")+v;}
    private void syncAdjustment(){if(adjustment==null)return;int i=adjustmentChoice.getSelectedItemPosition();if(i<0)return;updatingAdjustment=true;int min=SkyFilter.minimum(i);adjustment.setMax(100-min);adjustment.setProgress(sliders[i]-min);adjustmentValue.setText(signed(sliders[i]));updatingAdjustment=false;}
    private void settings(){boolean show=adjustmentPanel.getVisibility()!=View.VISIBLE;adjustmentPanel.setVisibility(show?View.VISIBLE:View.GONE);if(show)syncAdjustment();}
}
