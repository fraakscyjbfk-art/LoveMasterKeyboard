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
      assertNull(find(v,"需要准备本地模型"));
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
    var clipboard=s.getSystemService(ClipboardManager.class);
    clipboard.setPrimaryClip(ClipData.newPlainText("example","今天好累啊"));
    hit(v,"心语");assertNull(find(v,"今天好累啊"));
    hit(v,"粘贴消息");assertNotNull(find(v,"今天好累啊"));
    hit(v,"辛苦啦，今晚就早点休息吧。");
    assertEquals("你好你好辛苦啦，今晚就早点休息吧。",text.toString());assertEquals(0,sent.get());
    hit(v,"心语");assertNull(find(v,"今天好累啊"));
    clipboard.setPrimaryClip(ClipData.newPlainText("example","周末看电影吗？"));
    hit(v,"粘贴消息");assertNotNull(find(v,"你想看哪一部呀？"));
    hit(v,"婉拒");assertNotNull(find(v,"谢谢你约我，这次我就不去了。"));
    hit(v,"换短句");assertNull(find(v,"谢谢你约我，这次我就不去了。"));
    hit(v,"粘贴消息");assertNotNull(find(v,"你想看哪一部呀？"));
    hit(v,"清空");assertNull(find(v,"婉拒"));
    clipboard.setPrimaryClip(ClipData.newPlainText("example","我想自己静静"));
    hit(v,"粘贴消息");assertNull(find(v,"自由写"));assertNull(find(v,"AI 优选"));
    assertNotNull(find(v,"好，那我先不打扰你了。"));
    hit(v,"‹ 键盘");hit(v,"26 键");
    for(char c:"wxn".toCharArray())hit(v,""+c);
    hit(v,"我想你");assertTrue(text.toString().endsWith("我想你"));
    for(char c:"shi".toCharArray())hit(v,""+c);
    assertNotNull(find(v,"更多 ›"));
    String nextWord=l.find("shi",false,false).get(14).getWord();
    assertNull(find(v,nextWord));hit(v,"更多 ›");assertNotNull(find(v,nextWord));hit(v,"清除");
    ClipData hidden=ClipData.newPlainText("private","今天好累啊");
    android.os.PersistableBundle marked=new android.os.PersistableBundle();
    marked.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);hidden.getDescription().setExtras(marked);
    clipboard.setPrimaryClip(hidden);hit(v,"心语");hit(v,"粘贴消息");assertNull(find(v,"今天好累啊"));
    assertNotNull(find(v,"剪贴板没有普通文本，或内容已标记为敏感。"));
    hit(v,"‹ 键盘");
    clipboard.setPrimaryClip(ClipData.newPlainText("test","我：明天约个时间？\n对方：明天没空，改天吧。"));
    hit(v,"心语");hit(v,"粘贴消息");assertNotNull(find(v,"好呀，那就改天。"));
    s.onFinishInputView(true);s.onStartInput(info,false);s.onStartInputView(info,false);
    assertNull(find(v,"好呀，那就改天。"));
    hit(v,"心语");assertEquals(0,sent.get());
    info.inputType=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD;
    s.onStartInput(info,false);s.onStartInputView(info,false);assertNull(find(v,"心语"));assertNull(find(v,"粘贴消息"));
    assertNotNull(find(v,"隐私输入"));
    h.destroy();
  }
}
