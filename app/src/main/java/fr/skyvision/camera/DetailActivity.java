package fr.skyvision.camera;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

public final class DetailActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Bitmap original,filtered;
    private ZoomView image;
    private TextView status;
    private Button open,compare,save,pixelButton,histButton,splitButton;
    private SeekBar splitSlider;
    private boolean split=false;
    private Spinner modeChoice;
    private HistogramView histogram;
    private int mode=0,renderedMode=0,renderedGain=0;
    private int[] sourceHistogram,resultHistogram;
    private boolean initializing=true;
    private static final String[] MODES={"Filtre vidéo","Luminance","Canal bleu","Canal vert","Canal rouge","Ultra luminance","Ultra bleu"};
    private SeekBar strength;
    private int[] values;
    private int power,details;
    private boolean showingOriginal=false,busy=false,closed=false;
    private final int PICK=42;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        values=SkyFilter.sanitize(getIntent().getIntArrayExtra("sliders")==null?SkyFilter.PRESET:getIntent().getIntArrayExtra("sliders"));
        power=getIntent().getIntExtra("intensity",100);if(power==0)power=100;
        details=Math.max(0,Math.min(100,getIntent().getIntExtra("details",70)));
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101820);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft()+8,i.getSystemWindowInsetTop()+8,i.getSystemWindowInsetRight()+8,i.getSystemWindowInsetBottom()+8);return i;});
        TextView title=new TextView(this);title.setText("SKYVISION · ULTRA DETAIL PRO");title.setTextSize(20);title.setTextColor(0xff8ce6ff);root.addView(title);
        image=new ZoomView();root.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout analysis=new LinearLayout(this);root.addView(analysis);
        modeChoice=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,MODES);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);modeChoice.setAdapter(adapter);analysis.addView(modeChoice,new LinearLayout.LayoutParams(0,-2,1));
        pixelButton=button(analysis,"1:1",()->{image.pixelZoom();});
        histButton=button(analysis,"Histogramme",()->{histogram.setVisibility(histogram.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);});
        histogram=new HistogramView();root.addView(histogram,new LinearLayout.LayoutParams(-1,Math.round(76*getResources().getDisplayMetrics().density)));histogram.setVisibility(View.GONE);
        modeChoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View view,int position,long id){if(mode==position)return;mode=position;if(!initializing)process();}public void onNothingSelected(AdapterView<?> p){}});
        LinearLayout comparison=new LinearLayout(this);root.addView(comparison);
        splitButton=button(comparison,"Avant / Après",()->{split=!split;showingOriginal=false;splitSlider.setVisibility(split?View.VISIBLE:View.GONE);display(false);});
        splitSlider=new SeekBar(this);splitSlider.setMax(100);splitSlider.setProgress(50);splitSlider.setVisibility(View.GONE);comparison.addView(splitSlider,new LinearLayout.LayoutParams(0,-2,1));
        splitSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){image.splitPosition=p/100f;image.invalidate();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        status=new TextView(this);status.setTextColor(-1);status.setText("Choisir une photo · pincer pour agrandir · déplacer au doigt");root.addView(status);
        strength=new SeekBar(this);strength.setMax(100);strength.setProgress(details);root.addView(strength);
        strength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){details=p;if(user)status.setText((mode==0?"Microcontraste":"Contraste du canal")+" : "+p+" %");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){process();}});
        LinearLayout buttons=new LinearLayout(this);root.addView(buttons);
        open=button(buttons,"Ouvrir",()->pick());compare=button(buttons,"Original",()->{split=false;splitSlider.setVisibility(View.GONE);showingOriginal=!showingOriginal;display(false);});save=button(buttons,"PNG",()->export());button(buttons,"Retour",()->finish());
        initializing=false;controls();setContentView(root);root.requestApplyInsets();if(state==null)pick();
    }
    private Button button(LinearLayout row,String name,Runnable r){Button b=new Button(this);b.setText(name);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->r.run());return b;}
    private void controls(){open.setEnabled(!busy);compare.setEnabled(!busy&&filtered!=null);save.setEnabled(!busy&&filtered!=null);strength.setEnabled(!busy&&original!=null);modeChoice.setEnabled(!busy&&original!=null);pixelButton.setEnabled(original!=null);histButton.setEnabled(original!=null);splitButton.setEnabled(!busy&&filtered!=null);splitSlider.setEnabled(!busy&&filtered!=null);}
    private void pick(){if(busy)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,PICK);}catch(Exception e){status.setText("Sélecteur de photos indisponible");}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        final Uri uri=data.getData();busy=true;controls();status.setText("Lecture de la photo…");worker.execute(()->{Bitmap decoded=null;try{
            ImageDecoder.Source source=ImageDecoder.createSource(getContentResolver(),uri);
            // ImageDecoder applies EXIF orientation. Bound working memory by device heap.
            int memory=((android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryClass();
            long limit=Math.min(12500000L,Math.max(1500000L,(long)memory*1024*1024/24));
            decoded=ImageDecoder.decodeBitmap(source,(decoder,info,src)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();double scale=Math.min(1,Math.sqrt(limit/((double)w*h)));decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));});
            final Bitmap next=decoded;runOnUiThread(()->{if(closed){next.recycle();return;}image.setBitmap(null,true);split=false;splitSlider.setVisibility(View.GONE);if(original!=null)original.recycle();if(filtered!=null)filtered.recycle();original=next;filtered=null;sourceHistogram=null;resultHistogram=null;histogram.setData(null);busy=false;showingOriginal=true;display(true);process();});
        }catch(Exception|OutOfMemoryError e){if(decoded!=null)decoded.recycle();runOnUiThread(()->fail("Lecture impossible : "+e.getClass().getSimpleName()));}});
    }
    private void process(){if(busy||original==null)return;busy=true;controls();status.setText("Analyse des détails…");final Bitmap src=original;final int gain=details;final int[] settings=values.clone();final int intensity=power, selectedMode=mode;
        worker.execute(()->{Bitmap output=null;try{int w=src.getWidth(),h=src.getHeight();int[] p=new int[w*h];src.getPixels(p,0,w,0,0,w,h);int channelMode=selectedMode==6?2:selectedMode==5?1:selectedMode;int[] originalHist=SkyFilter.histogram(p,channelMode);
            if(selectedMode==0)SkyFilter.apply(p,w,h,settings,intensity,gain);else if(selectedMode>=5)SkyFilter.ultra(p,w,h,channelMode,gain);else SkyFilter.analyze(p,selectedMode,gain);
            int[] filteredHist=SkyFilter.histogram(p,0);output=Bitmap.createBitmap(p,w,h,Bitmap.Config.ARGB_8888);final Bitmap next=output;runOnUiThread(()->{if(closed){next.recycle();return;}Bitmap old=filtered;filtered=next;sourceHistogram=originalHist;resultHistogram=filteredHist;renderedMode=selectedMode;renderedGain=gain;busy=false;showingOriginal=false;display(false);if(old!=null)old.recycle();controls();});}catch(Exception|OutOfMemoryError e){if(output!=null)output.recycle();runOnUiThread(()->fail("Analyse impossible : "+e.getClass().getSimpleName()));}});
    }
    private void display(boolean reset){image.setBitmap(showingOriginal||filtered==null?original:filtered,reset);compare.setText(showingOriginal?"Filtré":"Original");splitButton.setText(split?"Vue simple":"Avant / Après");histogram.setData(showingOriginal?sourceHistogram:resultHistogram);if(original!=null)status.setText((split?"GAUCHE : original / DROITE : filtre":showingOriginal?"ORIGINAL":MODES[renderedMode]+" · "+renderedGain+" %")+" · "+original.getWidth()+" × "+original.getHeight());}
    private void fail(String message){if(closed)return;busy=false;controls();status.setText(message);}
    private void export(){if(busy||filtered==null)return;busy=true;controls();status.setText("Enregistrement PNG…");final Bitmap b=filtered;final String suffix=new String[]{"video","luminance","bleu","vert","rouge","ultra_luminance","ultra_bleu"}[renderedMode];worker.execute(()->{Uri uri=null;try{
        ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"SkyVision_"+suffix+"_"+System.currentTimeMillis()+".png");v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/SkyVision");v.put(MediaStore.Images.Media.IS_PENDING,1);uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("MediaStore");
        try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null||!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG");}
        ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,done,null,null);runOnUiThread(()->fail("PNG enregistré dans Galerie / SkyVision"));
        }catch(Exception e){if(uri!=null)getContentResolver().delete(uri,null,null);runOnUiThread(()->fail("Export impossible : "+e.getClass().getSimpleName()));}});
    }
    @Override protected void onDestroy(){closed=true;image.setBitmap(null,true);final Bitmap a=original,b=filtered;worker.execute(()->{if(a!=null)a.recycle();if(b!=null)b.recycle();});worker.shutdown();super.onDestroy();}
    private final class HistogramView extends View {
        private int[] bins;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        HistogramView(){super(DetailActivity.this);}
        void setData(int[] h){bins=h;invalidate();}
        @Override protected void onDraw(Canvas c){c.drawColor(0xff07111e);if(bins==null)return;int max=1;for(int v:bins)max=Math.max(max,v);
            float bottom=getHeight()-23,top=5;paint.setColor(0xff46dfff);
            for(int i=0;i<256;i++){float left=i*getWidth()/256f,right=(i+1)*getWidth()/256f;float h=(float)(Math.log1p(bins[i])/Math.log1p(max))*(bottom-top);c.drawRect(left,bottom-h,right,bottom,paint);}
            paint.setColor(0xffc7d7e7);paint.setTextSize(12*getResources().getDisplayMetrics().scaledDensity);long count=0;for(int v:bins)count+=v;
            if(count>0)c.drawText(String.format(java.util.Locale.FRANCE,"0 : %.1f %%  ·  255 : %.1f %%  ·  log",100.0*bins[0]/count,100.0*bins[255]/count),4,getHeight()-3,paint);
        }
    }
    private final class ZoomView extends View {
        private Bitmap bitmap;private float zoom=1,tx,ty,px,py;private boolean pixelMode;private float splitPosition=.5f;private final Paint overlay=new Paint(Paint.ANTI_ALIAS_FLAG);private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        private final ScaleGestureDetector detector;
        ZoomView(){super(DetailActivity.this);detector=new ScaleGestureDetector(DetailActivity.this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){float old=zoom;zoom=Math.max(1,Math.min(Math.max(16,2f/Math.max(.001f,fit())),zoom*d.getScaleFactor()));float ratio=zoom/old;tx=(tx+getWidth()/2f-d.getFocusX())*ratio-getWidth()/2f+d.getFocusX();ty=(ty+getHeight()/2f-d.getFocusY())*ratio-getHeight()/2f+d.getFocusY();clamp();invalidate();return true;}});}
        void setBitmap(Bitmap b,boolean reset){bitmap=b;if(reset){zoom=1;tx=ty=0;pixelMode=false;pixelButton.setText("1:1");}clamp();invalidate();}
        void pixelZoom(){if(bitmap==null||fit()<=0)return;pixelMode=!pixelMode;zoom=pixelMode?1f/fit():1f;tx=ty=0;pixelButton.setText(pixelMode?"Ajuster":"1:1");clamp();invalidate();}
        private float fit(){return bitmap==null?1:Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());}
        private void clamp(){if(bitmap==null)return;float s=fit()*zoom;float x=Math.max(0,(bitmap.getWidth()*s-getWidth())/2),y=Math.max(0,(bitmap.getHeight()*s-getHeight())/2);tx=Math.max(-x,Math.min(x,tx));ty=Math.max(-y,Math.min(y,ty));}
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){clamp();}
        @Override protected void onDraw(Canvas c){c.drawColor(Color.BLACK);if(bitmap==null||bitmap.isRecycled())return;float s=fit()*zoom,w=bitmap.getWidth()*s,h=bitmap.getHeight()*s,x=(getWidth()-w)/2+tx,y=(getHeight()-h)/2+ty;paint.setFilterBitmap(!pixelMode);RectF dst=new RectF(x,y,x+w,y+h);
            c.drawBitmap(bitmap,null,dst,paint);
            if(split&&original!=null&&filtered!=null&&!original.isRecycled()&&!filtered.isRecycled()){
                float cut=getWidth()*splitPosition;c.save();c.clipRect(0,0,cut,getHeight());c.drawBitmap(original,null,dst,paint);c.restore();
                c.save();c.clipRect(cut,0,getWidth(),getHeight());c.drawBitmap(filtered,null,dst,paint);c.restore();
                overlay.setColor(0xff8ce6ff);overlay.setStrokeWidth(2*getResources().getDisplayMetrics().density);c.drawLine(cut,0,cut,getHeight(),overlay);
            }}
        @Override public boolean onTouchEvent(android.view.MotionEvent e){detector.onTouchEvent(e);int act=e.getActionMasked();if(act==MotionEvent.ACTION_DOWN||act==MotionEvent.ACTION_POINTER_UP){int n=act==MotionEvent.ACTION_POINTER_UP&&e.getActionIndex()==0?1:0;px=e.getX(n);py=e.getY(n);}else if(act==MotionEvent.ACTION_MOVE&&e.getPointerCount()==1&&!detector.isInProgress()){tx+=e.getX()-px;ty+=e.getY()-py;px=e.getX();py=e.getY();clamp();invalidate();}return true;}
    }
}
