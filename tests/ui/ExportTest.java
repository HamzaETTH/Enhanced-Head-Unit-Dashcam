import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import com.fvision.camera.App;
import com.fvision.camera.export.LiveStatus;
import com.fvision.camera.export.DashcamExport;
import com.fvision.camera.export.SpeedUnits;
import com.fvision.camera.manager.CmdManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=App.class, qualifiers="en-rUS-w1004dp-h565dp-land-204dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ExportTest {
 Activity a;
 @Before public void setUp() throws Exception {
    CmdManager.waitForCancel=false;
    CmdManager.result=0;
    CmdManager.entered=false;
    com.huiying.cameramjpeg.UvcCamera.preview=true;
    a = Robolectric.buildActivity(Activity.class).setup().get();
    a.setTheme(a.getResources().getIdentifier("AppTheme.FullScreen.Main","style",a.getPackageName()));
    App.VIDEO_PATH = new File(Environment.getExternalStorageDirectory(),"uvccameramjpeg/VIDEO").getPath();
    CmdManager.data = Files.readAllBytes(Paths.get("../fixture.avi"));
 }
 @After public void after(){ DashcamExport.detach(a); }
 @Test public void units() throws Exception {
   java.lang.reflect.Method m=SpeedUnits.class.getDeclaredMethod("choose",String.class,String.class,String.class);
   m.setAccessible(true);
   assertEquals("km/h",m.invoke(null,"ca","US","US"));
   assertEquals("mi/h",m.invoke(null,"us","CA","CA"));
   assertEquals("km/h",m.invoke(null,"","CA","US"));
   assertEquals("mi/h",m.invoke(null,null,"GB","CA"));
   assertEquals("km/h",m.invoke(null,null,"001","CA"));
   assertEquals("mi/h",m.invoke(null,null,null,"US"));
   assertEquals("km/h",m.invoke(null,null,null,null));
   java.util.TimeZone old=java.util.TimeZone.getDefault();
   try{
     java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Toronto"));
     shadowOf((android.telephony.TelephonyManager)a.getSystemService("phone")).setNetworkCountryIso("ca");
     View view=a.getLayoutInflater().inflate(0x7f07000a,null);
     RadioGroup group=view.findViewById(0x7f060059);
     ((RadioGroup)view.findViewById(id("video_durtion"))).check(id("minute_3"));
     SpeedUnits.bind(group);
     assertEquals(0x7f060069, group.getCheckedRadioButtonId());
     assertEquals("km/h", SpeedUnits.resolve(a));
     assertEquals("Auto (km/h)",((RadioButton)group.getChildAt(0)).getText().toString());
     group.getChildAt(2).performClick();
     SpeedUnits.bind(group);
     assertEquals(0x7f060050,group.getCheckedRadioButtonId());
     assertEquals("mi/h",SpeedUnits.resolve(a));
     group.getChildAt(1).performClick();
     assertEquals("km/h",SpeedUnits.resolve(a));
     group.getChildAt(0).performClick();
     assertEquals("auto",a.getSharedPreferences("save_file_name",0).getString("speed_unit",""));
     int width=a.getResources().getDimensionPixelOffset(0x7f040001);
     view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.AT_MOST));
     view.layout(0,0,width,view.getMeasuredHeight());
     assertTrue(group.getPaddingLeft()>=24 && group.getPaddingRight()>=24);
     assertTrue(group.getHeight()>0 && view.getHeight()<720);
     for(int n=0;n<3;n++) {
       RadioButton r=(RadioButton)group.getChildAt(n);
       assertEquals(1,r.getLineCount());
       assertEquals(0,r.getLayout().getEllipsisCount(0));
     }
     Bitmap image=Bitmap.createBitmap(width,view.getHeight(),Bitmap.Config.ARGB_8888);
     Canvas canvas=new Canvas(image);
     canvas.drawColor(0xff303030);
     view.draw(canvas);
     shadowOf(Looper.getMainLooper()).idleFor(500,java.util.concurrent.TimeUnit.MILLISECONDS);
     view.draw(canvas);
     try(FileOutputStream outfile=new FileOutputStream("units.png")){
       image.compress(Bitmap.CompressFormat.PNG,100,outfile);
     }
   } finally {java.util.TimeZone.setDefault(old);}
 }
 private void draw(View view,int w,int h,String file)throws Exception{
   view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
   view.layout(0,0,w,h);
   Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   Canvas c=new Canvas(b);
   c.drawColor(0xff34424b);
   view.draw(c);
   shadowOf(Looper.getMainLooper()).idleFor(500,java.util.concurrent.TimeUnit.MILLISECONDS);
   view.draw(c);
   try(FileOutputStream o=new FileOutputStream(file+".png")){b.compress(Bitmap.CompressFormat.PNG,100,o);}
 }
 private int id(String n){return a.getResources().getIdentifier(n,"id",a.getPackageName());}
 @Test public void dialogs() throws Exception {
    for(int n=0;n<3;n++){
      FrameLayout root=new FrameLayout(a);
      View dialog=a.getLayoutInflater().inflate(n==0?0x7f07000c:n==1?0x7f07000d:0x7f070008,null);
      assertNull(dialog.findViewById(0x7f060068));
      if(n<2){
       ((TextView)dialog.findViewById(id("title"))).setText(n==0?0x7f0a002a:0x7f0a001f);
       ((TextView)dialog.findViewById(id("content"))).setText(n==0?0x7f0a002f:0x7f0a003e);
       if(n==1){
         dialog.findViewById(id("cancel_layout")).setVisibility(View.GONE);
         dialog.findViewById(id("progressBar1")).setVisibility(View.GONE);
         assertEquals("OK",a.getString(0x7f0a0040));
         assertEquals("You have the latest version.",a.getString(0x7f0a003e));
       }else ((TextView)dialog.findViewById(id("cancel"))).setText(0x7f0a0068);
      }else{
       ((TextView)dialog.findViewById(id("appversion"))).setText(a.getString(0x7f0a0005,"0224_v3.0.3_feites"));
       ((TextView)dialog.findViewById(id("deviceversion"))).setText(a.getString(0x7f0a001e,"0413_v4.7i"));
      }
      if(n==2) com.fvision.camera.export.CameraPanel.links(dialog);
      root.addView(dialog,new FrameLayout.LayoutParams(n==2?765:-2,-2,Gravity.CENTER));
      draw(root,1280,720,"prompt"+n);
    }
 }
 @Test public void releaseLinks() throws Exception {
    View view=a.getLayoutInflater().inflate(0x7f070008,null);
    com.fvision.camera.export.CameraPanel.links(view);
    int[] links={0x7f06006b,0x7f06006c};
    String[] suffix={"","/Enhanced-Head-Unit-Dashcam/releases/latest"};
    for(int i=0;i<links.length;i++){
       assertTrue(view.findViewById(links[i]).performClick());
       Intent intent=shadowOf(a).getNextStartedActivity();
       assertNotNull(intent);
       assertEquals(Intent.ACTION_VIEW,intent.getAction());
       assertEquals("https://github.com/HamzaETTH"+suffix[i],intent.getDataString());
    }
 }
 @Test public void controls() throws Exception {
    RelativeLayout root=new RelativeLayout(a);
    a.getLayoutInflater().inflate(0x7f070012,root,true);
    a.getLayoutInflater().inflate(0x7f070014,root,true);
    LiveStatus.buttons(root,true,false);
    TextView mic=root.findViewById(0x7f060022).findViewById(0x7f060043);
    TextView rec=root.findViewById(0x7f060026).findViewById(0x7f060043);
    assertEquals("Mic on",mic.getText().toString());
    assertEquals("Recording",rec.getText().toString());
    draw(root,1280,720,"controls");
    assertEquals(1,rec.getLineCount());
    LiveStatus.buttons(root,false,true);
    assertEquals("Mic off",mic.getText().toString());
    assertEquals("Rec off",rec.getText().toString());
    assertTrue(root.findViewById(0x7f060022).findViewById(0x7f060041).isActivated());
    draw(root,1280,720,"controls-off");
    LiveStatus.buttons(root,true,false);
    assertFalse(root.findViewById(0x7f060022).findViewById(0x7f060041).isActivated());
 }
 @Test public void waiting() throws Exception {
    LiveStatus overlay=(LiveStatus)a.getLayoutInflater().inflate(0x7f070013,null);
    java.lang.reflect.Method render=LiveStatus.class.getDeclaredMethod("display",int.class,long.class);
    render.setAccessible(true);
    TextView title=overlay.findViewById(android.R.id.title);
    String[] expected={"Looking for the camera","Waiting for USB access","Connecting to the camera","Starting live video","Waiting for live video"};
    for(int i=0;i<5;++i){
       render.invoke(overlay,i,6L);
       assertEquals(expected[i],title.getText().toString());
       if(i==3)draw(overlay,1280,720,"connecting");
    }
    render.invoke(overlay,0,26L);
    assertEquals("Camera not detected",title.getText().toString());
    render.invoke(overlay,3,26L);
    assertEquals("Still waiting for video",title.getText().toString());
    a.setContentView(overlay);
    shadowOf(Looper.getMainLooper()).idleFor(1200,java.util.concurrent.TimeUnit.MILLISECONDS);
    assertEquals(expected[0],title.getText().toString());
    overlay.setVisibility(View.GONE);
    title.setText("Hidden");
    shadowOf(Looper.getMainLooper()).idleFor(1200,java.util.concurrent.TimeUnit.MILLISECONDS);
    assertEquals("Hidden",title.getText().toString());
    overlay.setVisibility(View.VISIBLE);
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(expected[0],title.getText().toString());
 }
 @Test public void playbackScreen() throws Exception {
    com.fvision.camera.view.activity.PlaybackActivity host=Robolectric.buildActivity(com.fvision.camera.view.activity.PlaybackActivity.class).setup().get();
    View root=a.getLayoutInflater().inflate(0x7f070004,null);
    root.findViewById(0x7f060052).setSelected(true);
    LinearLayout stack=new LinearLayout(a);
    stack.setOrientation(LinearLayout.VERTICAL);
    stack.setBackgroundColor(0xff24313b);
    ((FrameLayout)root.findViewById(0x7f06000f)).addView(stack);
    TextView header=(TextView)a.getLayoutInflater().inflate(0x7f070007,stack,false);
    java.util.Calendar date=java.util.Calendar.getInstance();
    assertTrue(LiveStatus.heading(date.getTimeInMillis(),"EEEE").startsWith("Today"));
    date.add(java.util.Calendar.DAY_OF_MONTH,-1);
    assertTrue(LiveStatus.heading(date.getTimeInMillis(),"EEEE").startsWith("Yesterday"));
    date.add(java.util.Calendar.DAY_OF_MONTH,-1);
    assertFalse(LiveStatus.heading(date.getTimeInMillis(),"EEEE").contains("·"));
    header.setText("Today   ·   16:00 – 16:59");
    stack.addView(header);
    CmdManager.locked=false; CmdManager.locks=0;
    com.fvision.camera.bean.FileBeans item=new com.fvision.camera.bean.FileBeans();
    item.fileName="MOV01875.avi"; item.year=2026;item.month=12;item.day=25;item.hour=16;item.minute=55;item.sencond=10;
    for(int i=0;i<8;i++){
      View row=a.getLayoutInflater().inflate(0x7f07000e,stack,false);
      ((TextView)row.findViewById(0x7f060017)).setText("MOV0"+(1875-i)+".avi");
      ((TextView)row.findViewById(0x7f060016)).setText("Dec 25, 2026     16:"+(55-3*i)+":10");
      com.fvision.camera.export.ClipLock.bind(row,host,item);
      stack.addView(row);
      ((LinearLayout.LayoutParams)row.getLayoutParams()).bottomMargin=1;
    }
    draw(root,1280,720,"playback");
    View first=stack.getChildAt(1);
    ImageButton lock=first.findViewById(0x7f06006a);
    assertTrue(lock.getHeight()>=60 && lock.getVisibility()==View.VISIBLE);
    lock.performClick();
    ShadowDialog.getLatestDialog().findViewById(0x7f06000a).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(0,CmdManager.locks);
    lock.performClick();
    ShadowDialog.getLatestDialog().findViewById(0x7f060068).performClick();
    for(int i=0;i<120 && item.fileType!=2;i++){
       shadowOf(Looper.getMainLooper()).idleFor(100,java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(10);
    }
    assertEquals(1,CmdManager.locks);
    assertEquals(2,item.fileType);
    com.fvision.camera.export.ClipLock.bind(first,host,item);
    assertFalse(lock.isClickable());
    item.fileType=1;
    com.fvision.camera.export.ClipLock.bind(first,host,item);
    assertEquals(View.GONE,lock.getVisibility());
 }
 @Test public void options() throws Exception {
    View view = a.getLayoutInflater().inflate(0x7f070017,null);
    ((TextView)view.findViewById(0x7f06005f)).setText("File options");
    ((TextView)view.findViewById(0x7f06000f)).setText("MOV01875.avi");
    for(int photo=0; photo<=1; photo++){
      if(photo==1) view.findViewById(0x7f060068).setVisibility(View.GONE);
      view.measure(View.MeasureSpec.makeMeasureSpec(1280,View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.AT_MOST));
      view.layout(0,0,view.getMeasuredWidth(),view.getMeasuredHeight());
      assertTrue(view.getWidth()<=1280 && view.getHeight()<=720);
      int[] ids={0x7f060068,0x7f060048,0x7f06000a};
      String[] names={"Download","Delete","Cancel"};
      for(int i=photo;i<3;i++){
         Button b=view.findViewById(ids[i]);
         assertEquals(names[i],b.getText().toString());
         assertEquals(names[i],b.getLayout().getText().toString());
         assertEquals(0,b.getLayout().getEllipsisCount(0));
         assertTrue(b.getPaint().measureText(names[i])<=b.getWidth()-b.getPaddingLeft()-b.getPaddingRight()+1);
         assertTrue(b.getHeight()>=60);
      }
      Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
      view.draw(new Canvas(bitmap));
      shadowOf(Looper.getMainLooper()).idleFor(500,java.util.concurrent.TimeUnit.MILLISECONDS);
      view.draw(new Canvas(bitmap));
      try(FileOutputStream out=new FileOutputStream(photo==0?"video.png":"photo.png")){
         bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
      }
    }
 }
 private void waitForEnd() throws Exception {
   for(int i=0;i<500;i++){
     shadowOf(Looper.getMainLooper()).idle();
     if(CmdManager.result!=0 && com.huiying.cameramjpeg.UvcCamera.preview &&
       !(ShadowDialog.getLatestDialog()!=null && ShadowDialog.getLatestDialog().isShowing() && ShadowDialog.getLatestDialog().findViewById(android.R.id.progress)!=null && ShadowDialog.getLatestDialog().findViewById(android.R.id.progress).getVisibility()==View.VISIBLE))return;
     Thread.sleep(10);
   }
   fail("Transfer did not complete "+CmdManager.result+" "+ShadowToast.getTextOfLatestToast()+" "+ShadowLog.getLogsForTag("DashcamExport"));
 }
 @Test public void saveAndPlay() throws Exception {
    DashcamExport.start(a,"MOV01875.avi",1875);
    waitForEnd();
    assertEquals(1,CmdManager.result);
    Dialog saved=ShadowDialog.getLatestDialog();
    assertTrue(saved.isShowing());
    assertEquals("Open with…", ((Button)saved.findViewById(0x7f060068)).getText().toString());
    assertEquals("Done", ((Button)saved.findViewById(0x7f06000a)).getText().toString());
    View content=((ViewGroup)saved.findViewById(android.R.id.content)).getChildAt(0);
    content.measure(View.MeasureSpec.makeMeasureSpec(572,View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.AT_MOST));
    draw(content,572,content.getMeasuredHeight(),"saved");
    saved.findViewById(0x7f060068).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertTrue(a.isFinishing());
    Activity live=Robolectric.buildActivity(Activity.class).setup().get();
    DashcamExport.onLiveResume(live);
    DashcamExport.onLiveResume(live);
    Intent choose=shadowOf(live).getNextStartedActivity();
    assertNull(shadowOf(live).getNextStartedActivity());
    assertNotNull("Player chooser "+ShadowToast.getTextOfLatestToast(),choose);
    assertEquals(Intent.ACTION_CHOOSER,choose.getAction());
    Intent view=choose.getParcelableExtra(Intent.EXTRA_INTENT);
    assertEquals(Intent.ACTION_VIEW,view.getAction());
    assertEquals("content",view.getData().getScheme());
    assertEquals("com.fvision.camera.fileProvider",view.getData().getAuthority());
    assertEquals("video/x-msvideo",view.getType());
    assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,view.getFlags());
    assertTrue(view.getData().getPath().endsWith("/VIDEO/MOV01875.avi"));
    assertArrayEquals(CmdManager.data,Files.readAllBytes(Paths.get(App.VIDEO_PATH,"MOV01875.avi")));
 }
 @Test public void panel() throws Exception {
    com.fvision.camera.export.CameraPanel dialog = new com.fvision.camera.export.CameraPanel(a,"Downloading","MOV01875.avi");
    dialog.show();
    java.lang.reflect.Method method=dialog.getClass().getDeclaredMethod("progress",int.class,String.class);
    method.setAccessible(true);
    method.invoke(dialog,64,"Saving from camera playback in real time");
    assertEquals("64%",((TextView)dialog.findViewById(android.R.id.text1)).getText().toString());
    View frame=((android.view.ViewGroup)dialog.findViewById(android.R.id.content)).getChildAt(0);
    draw(frame,572,317,"progress");
    dialog.dismiss();
    final int[] calls={0};
    View file=a.getLayoutInflater().inflate(0x7f070017,null);
    ((TextView)file.findViewById(0x7f06000f)).setText("MOV01875.avi");
    for(int action:new int[]{0x7f06000a,0x7f060048}){
       com.fvision.camera.export.CameraPanel.confirmDelete(file.findViewById(0x7f060048),v -> calls[0]++);
       assertEquals(0,calls[0]);
       ShadowDialog.getLatestDialog().findViewById(action).performClick();
    }
    assertEquals(1,calls[0]);
 }
 @Test public void cancel() throws Exception {
    CmdManager.waitForCancel=true;
    DashcamExport.start(a,"MOV00015.avi",15);
    for(int i=0;i<100 && !CmdManager.entered;i++)Thread.sleep(5);
    assertTrue(CmdManager.entered);
    ShadowDialog.getLatestDialog().findViewById(0x7f06000a).performClick();
    waitForEnd();
    assertEquals(-1,CmdManager.result);
    assertEquals(0,new File(App.VIDEO_PATH).list().length);
 }
 @Test public void falseSuccess() throws Exception {
    java.util.Arrays.fill(CmdManager.data,8192,CmdManager.data.length,(byte)0);
    DashcamExport.start(a,"MOV00020.avi",20);
    waitForEnd();
    assertEquals(-1,CmdManager.result);
    assertEquals(0,new File(App.VIDEO_PATH).list().length);
 }
}
