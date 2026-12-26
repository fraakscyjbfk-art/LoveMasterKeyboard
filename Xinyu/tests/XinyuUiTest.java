import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import android.content.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.text.InputType;
import cn.xinyu.ime.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=33,qualifiers="zh-rCN-w390dp-h820dp-xhdpi")
public class XinyuUiTest {
  private static TextView find(View root,String t) {
    if(root instanceof TextView && ((TextView)root).getText().toString().equals(t))return (TextView)root;
    if(root instanceof ViewGroup){
      ViewGroup z=(ViewGroup)root;
      for(int i=0;i<z.getChildCount();i++){TextView v=find(z.getChildAt(i),t); if(v!=null)return v;}
    }
    return null;
  }
  private static void hit(View v, String s){TextView button=find(v,s); assertNotNull("missing: "+s,button);button.performClick();}
  @Test public void app() {
    var handle=Robolectric.buildActivity(MainActivity.class).setup();
    var act=handle.get();var v=act.getWindow().getDecorView();
    assertNotNull(find(v,"选择当前键盘"));hit(v,"写回复");
    hit(v,"试用示例");hit(v,"查看固定短句");
    hit(v,"开会挺耗神的，先歇一会儿吧。");
    assertEquals("开会挺耗神的，先歇一会儿吧。",act.getSystemService(ClipboardManager.class).getPrimaryClip().getItemAt(0).getText().toString());
    hit(v,"清空");assertNull(find(v,"开会挺耗神的，先歇一会儿吧。"));
    hit(v,"试用示例");hit(v,"查看固定短句");
    assertNotNull(find(v,"先找个地方躲躲雨吧，别急着走。"));
    hit(v,"换一组固定短句");assertNull(find(v,"先找个地方躲躲雨吧，别急着走。"));
    hit(v,"试用示例");hit(v,"先问问");assertNotNull(find(v,"你想看哪一部呀？"));
    hit(v,"婉拒");assertNotNull(find(v,"谢谢你约我，这次我就不去了。"));
    hit(v,"答应");assertNotNull(find(v,"好呀，你想看哪一部呀？"));
    hit(v,"改天");assertNotNull(find(v,"这次想换个时间，另挑一天怎么样？"));
    hit(v,"试用示例");hit(v,"查看固定短句");
    assertNotNull(find(v,"你有想看的片子吗？我找找场次。"));
    hit(v,"清空");assertNull(find(v,"婉拒"));
    hit(v,"启用键盘");assertNotNull(find(v,"选择当前键盘"));
    hit(v,"本地设置");hit(v,"浅樱");hit(v,"繁體");hit(v,"写回复");
    assertNotNull(find(v,"本地 AI 生成"));
    handle.pause().stop().destroy();
  }
  @Test public void existingOfflineModelOnUpdate() throws Exception {
    String model=System.getProperty("model");
    org.junit.Assume.assumeTrue(model!=null && new File(model).isFile());
    Context app=RuntimeEnvironment.getApplication();
    var base=Local.INSTANCE.getModels().get(0);
    var file=base.file(app);
    file.getParentFile().mkdirs();
    java.nio.file.Files.createSymbolicLink(file.toPath(),new File(model).toPath().toAbsolutePath());
    assertTrue(Local.INSTANCE.ready(app,base));
    var handle=Robolectric.buildActivity(MainActivity.class).setup();
    var act=handle.get();var v=act.getWindow().getDecorView();
    try{
      hit(v,"写回复");assertNull(find(v,"需要准备本地模型"));
      hit(v,"试用示例");hit(v,"AI 优选");
      Local.INSTANCE.getQueue().submit(()->{}).get(90,java.util.concurrent.TimeUnit.SECONDS);
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertNotNull(find(v,"AI 优选 · 本地模型为预写短句排序"));
      var candidates=Scenes.INSTANCE.choose("今天好累啊，开了一天的会。",1,0,0).getBank();
      var first=new HashSet<String>();
      for(String line:candidates)if(find(v,line)!=null)first.add(line);
      assertEquals(3,first.size());
      hit(v,"再选一组");
      Local.INSTANCE.getQueue().submit(()->{}).get(90,java.util.concurrent.TimeUnit.SECONDS);
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertNotNull(find(v,"AI 优选 · 本地模型为预写短句排序"));
      for(String line:first)assertNull(find(v,line));
      hit(v,"自由写");hit(v,"停止生成");
      Local.INSTANCE.getQueue().submit(()->{}).get(90,java.util.concurrent.TimeUnit.SECONDS);
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertNotNull(find(v,"已停止。"));
      hit(v,"清空");assertNull(find(v,"已停止。"));
    }finally{
      handle.pause().stop().destroy(); Native.INSTANCE.release();
      java.nio.file.Files.deleteIfExists(file.toPath());
    }
  }
  @Test public void ime() {
    var h=Robolectric.buildService(LoveImeService.class).create();
    var s=h.get();
    EditorInfo info=new EditorInfo(); info.inputType=InputType.TYPE_CLASS_TEXT;
    s.onStartInput(info,false); View v=s.onCreateInputView();s.onStartInputView(info,false);
    Lexicon l=new Lexicon(n->{try{return new FileInputStream(new File(System.getProperty("assets"),n));}catch(Exception x){throw new Error(x);}});
    ReflectionHelpers.setField(s,"lex",l);
    final StringBuilder text=new StringBuilder();final AtomicInteger sent=new AtomicInteger();
    BaseInputConnection conn=new BaseInputConnection(v,true){
      public boolean commitText(CharSequence out,int pos){text.append(out);return true;}
      public boolean performEditorAction(int action){sent.incrementAndGet();return true;}
      public boolean sendKeyEvent(KeyEvent e){sent.incrementAndGet();return true;}
      public CharSequence getSelectedText(int f){return "";}
    };
    ReflectionHelpers.setField(s,"mStartedInputConnection",conn);
    for(char c:"nihao".toCharArray())hit(v,""+c);
    hit(v,"你好");assertEquals("你好",text.toString());
    hit(v,"九宫格");
    for(String key:new String[]{"6 MNO","4 GHI","4 GHI","2 ABC","6 MNO"})hit(v,key);
    hit(v,"你好");assertEquals("你好你好",text.toString());
    assertNotNull(find(v,"粘贴并回复"));
    hit(v,"26 键");
    for(char c:"wxn".toCharArray())hit(v,""+c);
    hit(v,"我想你");assertTrue(text.toString().endsWith("我想你"));
    for(char c:"shi".toCharArray())hit(v,""+c);
    assertNotNull(find(v,"更多 ›"));
    String nextWord=l.find("shi",false,false).get(14).getWord();
    assertNull(find(v,nextWord));hit(v,"更多 ›");assertNotNull(find(v,nextWord));hit(v,"清除");
    for(String layout:new String[]{"ABC","123","#+=","返回"}){
      hit(v,layout);assertNotNull(find(v,"粘贴并回复"));
    }
    h.destroy();
  }

  private static List<String> replies(LoveImeService s){return ReflectionHelpers.getField(s,"lines");}
  private static void finishModel() throws Exception {
    Local.INSTANCE.getQueue().submit(()->{}).get(90,java.util.concurrent.TimeUnit.SECONDS);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  }
  private static void noOptions(View v){
    var labels=new ArrayList<>(List.of("心语","设置","粘贴消息","本地 AI 生成","AI 优选","换短句","再选一组","自由写","停止生成","清空"));
    labels.addAll(Dialogue.INSTANCE.getStages());
    labels.addAll(Dialogue.INSTANCE.getTones());
    labels.addAll(Scenes.INSTANCE.getChoices());
    for(String label:labels)assertNull(label,find(v,label));
  }
  private static void onlyReplies(View v, List<String> lines){
    if(v instanceof TextView){
      String label=((TextView)v).getText().toString();
      assertTrue("unexpected text: "+label, label.equals("粘贴并回复")||label.equals("‹ 键盘")||lines.contains(label));
    }else if(v instanceof ViewGroup){
      var g=(ViewGroup)v;
      for(int i=0;i<g.getChildCount();i++)onlyReplies(g.getChildAt(i),lines);
    }
  }
  private static EditorInfo chat(){
    var info=new EditorInfo();info.packageName="test.chat";info.inputType=InputType.TYPE_CLASS_TEXT;
    return info;
  }
  @Test public void pasteWithoutOpeningApp() throws Exception {
    String model=System.getProperty("model");
    org.junit.Assume.assumeTrue(model!=null && new File(model).isFile());
    var app=RuntimeEnvironment.getApplication();
    var file=Local.INSTANCE.getModels().get(0).file(app);
    file.getParentFile().mkdirs();
    java.nio.file.Files.createSymbolicLink(file.toPath(),new File(model).toPath().toAbsolutePath());
    app.getSharedPreferences("ui",0).edit().putInt("tone",18).putInt("n",10).apply();
    var h=Robolectric.buildService(LoveImeService.class).create();
    var s=h.get();var info=chat();
    s.onStartInput(info,false);View v=s.onCreateInputView();s.onStartInputView(info,false);
    var clip=s.getSystemService(ClipboardManager.class);
    var sent=new AtomicInteger();var commits=new AtomicInteger();var text=new StringBuilder("草稿");
    var selected=new StringBuilder("原有文字");
    BaseInputConnection conn=new BaseInputConnection(v,true){
      public boolean commitText(CharSequence out,int pos){commits.incrementAndGet();text.append(out);return true;}
      public boolean performEditorAction(int action){sent.incrementAndGet();return true;}
      public boolean sendKeyEvent(KeyEvent e){sent.incrementAndGet();return true;}
      public CharSequence getSelectedText(int f){return selected;}
    };
    ReflectionHelpers.setField(s,"mStartedInputConnection",conn);
    try {
      String msg="周末看电影吗？";
      clip.setPrimaryClip(ClipData.newPlainText("example",msg));
      assertTrue(replies(s).isEmpty());noOptions(v);hit(v,"粘贴并回复");
      assertNull(find(v,msg));noOptions(v);
      assertTrue((long)ReflectionHelpers.getField(s,"task")>0L);
      finishModel();
      var list=replies(s);assertEquals(3,new HashSet<>(list).size());
      onlyReplies(v,list);assertEquals("草稿",text.toString());
      for(String row:list){assertTrue(row.endsWith("？"));assertNotNull(find(v,row));}
      assertNull(Shadows.shadowOf(app).getNextStartedActivity());
      var button=find(v,list.get(0));button.performClick();assertEquals(0,commits.get());
      selected.setLength(0);button.performClick();button.performClick();
      assertEquals("草稿"+list.get(0),text.toString());assertEquals(1,commits.get());
      assertEquals(msg,clip.getPrimaryClip().getItemAt(0).getText().toString());
      assertTrue(replies(s).isEmpty());assertNotNull(find(v,"q"));
      // Novel text without a matching phrase triggers generation immediately.
      String fresh="今天在阳台上发现我种的小番茄终于变红了";
      assertTrue(KeyboardReplies.INSTANCE.request(fresh,1,0).bank().isEmpty());
      clip.setPrimaryClip(ClipData.newPlainText("example",fresh));
      hit(v,"粘贴并回复");noOptions(v);assertNull(find(v,fresh));finishModel();
      var generated=replies(s);
      assertEquals(3,new HashSet<>(generated).size());
      for(String row:generated){assertNotNull(find(v,row));assertNotEquals(fresh,row);}
      for(String row:generated)assertFalse(row.contains("我种的"));
      System.out.println("Synthetic open topic: "+generated);
      // Replace the clipboard while the first request is running.
      clip.setPrimaryClip(ClipData.newPlainText("example","今天好累啊"));
      hit(v,"粘贴并回复");
      clip.setPrimaryClip(ClipData.newPlainText("example","我想自己静静"));
      hit(v,"粘贴并回复");finishModel();noOptions(v);
      assertEquals(3,replies(s).size());onlyReplies(v,replies(s));
      assertNotNull(find(v,"好，那我先不打扰你了。"));
      var old=find(v,"好，那我先不打扰你了。");
      hit(v,"‹ 键盘");old.performClick();assertTrue(replies(s).isEmpty());
      assertEquals(1,commits.get());assertEquals(0,sent.get());
      assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }finally{
      h.destroy();finishModel();java.nio.file.Files.deleteIfExists(file.toPath());
    }
  }

  @Test public void privacyAndReset() throws Exception {
    var h=Robolectric.buildService(LoveImeService.class).create();
    var s=h.get();var info=chat();
    s.onStartInput(info,false);View v=s.onCreateInputView();s.onStartInputView(info,false);
    var clip=s.getSystemService(ClipboardManager.class);
    clip.clearPrimaryClip();hit(v,"粘贴并回复");assertTrue(replies(s).isEmpty());
    ClipData hidden=ClipData.newPlainText("private","今天好累啊");
    android.os.PersistableBundle marked=new android.os.PersistableBundle();
    marked.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);hidden.getDescription().setExtras(marked);
    clip.setPrimaryClip(hidden);hit(v,"粘贴并回复");assertTrue(replies(s).isEmpty());
    assertEquals(0L,(long)ReflectionHelpers.getField(s,"task"));
    clip.setPrimaryClip(ClipData.newPlainText("test","对方：在吗？\n我：我在"));
    hit(v,"粘贴并回复");assertTrue(replies(s).isEmpty());assertNull(find(v,"‹ 键盘"));
    clip.setPrimaryClip(ClipData.newPlainText("test","我：明天约个时间？\n对方：明天没空，改天吧。"));
    hit(v,"n");hit(v,"粘贴并回复");finishModel();assertEquals(3,replies(s).size());
    assertNotNull(find(v,"好呀，那就改天。"));noOptions(v);
    hit(v,"‹ 键盘");assertNotNull(find(v,"清除"));hit(v,"清除");
    hit(v,"粘贴并回复");s.onFinishInputView(true);s.onFinishInput();finishModel();
    s.onStartInput(info,false);s.onStartInputView(info,false);assertTrue(replies(s).isEmpty());
    assertNull(find(v,"好呀，那就改天。"));
    for(int cls:new int[]{InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_CLASS_NUMBER,InputType.TYPE_CLASS_PHONE,InputType.TYPE_CLASS_TEXT}){
      info.inputType=cls;
      if(cls==InputType.TYPE_CLASS_TEXT)info.imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
      s.onStartInput(info,false);s.onStartInputView(info,false);
      assertNull(find(v,"粘贴并回复"));assertNotNull(find(v,"隐私输入"));
    }
    h.destroy();
  }
  @Test public void automaticReplyQuality(){
    var auto=KeyboardReplies.INSTANCE;
    String msg="今天在阳台上发现我种的小番茄终于变红了";
    var rows=auto.choose(List.of("周二小番茄熟了呀！","明天我过来看看。","哎呀，我种的小番茄终于变红啦！","吃起来甜吗？","吃起来甜吗","你种了多久呀？",msg),List.of(),msg);
    assertEquals(List.of("吃起来甜吗？","你种了多久呀？"),rows);
    for(String example:List.of("吃饭了吗？","你怎么还没睡","今天晚霞好美啊","昨晚做了个梦","我路上遇到一只小猫","我最近在单曲循环一首歌","你觉得两个人在一起最重要的是什么？")){
      var j=auto.request(example,1,0);
      assertEquals(3,j.getCount());assertTrue(j.bank().size()>=3);
    }
    assertEquals(3,auto.request("加班好累",1,0).getTone());
    assertTrue(auto.request("请别再联系我",5,0).getScene().getPause());
  }
}
