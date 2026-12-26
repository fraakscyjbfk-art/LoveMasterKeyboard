package cn.xinyu.ime
import android.content.*
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import java.util.concurrent.Executors

class LoveImeService:InputMethodService(){
    private var root:LinearLayout?=null
    private lateinit var u:Ui
    private var board=0 // 0 full pinyin, 1 T9, 2 ABC, 3 symbols, 4 numeric
    private var previous=0
    private var caps=false
    private var buffer=""
    private var locked=false
    private var ai=false
    private var revision=0L
    private var task=0L
    private var instant:Runnable?=null
    private var lines=listOf<String>()
    private var status=""
    private var ticker:Runnable?=null
    private var shown=false
    private val compact get()=resources.configuration.screenHeightDp<490
    private val kh get()=if(compact)34 else 46
    private val lexLoader=Executors.newSingleThreadExecutor()
    @Volatile private var lex:Lexicon?=null
    private var lexFail=false
    private var destroyed=false
    private var candidates:LinearLayout?=null

    override fun onCreate(){
        super.onCreate()
        u=Ui(this)
        lexLoader.execute{
            val loaded=runCatching{Lexicon{assets.open(it)}}.getOrNull()
            Local.main.post{if(!destroyed){lex=loaded;lexFail=loaded==null;refreshCandidates()}}
        }
    }
    override fun onEvaluateFullscreenMode()=false
    override fun onCreateInputView():View{
        u=Ui(this);root=u.col();paint()
        return root!!
    }
    override fun onStartInput(attribute:EditorInfo?,restarting:Boolean){
        super.onStartInput(attribute,restarting)
        if(!restarting){reset();root?.removeAllViews()}
        val flags=attribute?.inputType?:0
        val variation=flags and InputType.TYPE_MASK_VARIATION
        val type=flags and InputType.TYPE_MASK_CLASS
        val numeric=type==InputType.TYPE_CLASS_NUMBER || type==InputType.TYPE_CLASS_PHONE || type==InputType.TYPE_CLASS_DATETIME
        locked=type==InputType.TYPE_NULL || numeric ||
            (type==InputType.TYPE_CLASS_TEXT && variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
              InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            ((attribute?.imeOptions?:0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0 && attribute?.packageName!=packageName
        if(locked)reset()
        if(!restarting || locked)board=when{
            numeric -> 4
            locked || variation==InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation==InputType.TYPE_TEXT_VARIATION_URI ->2
            else->num("layout").coerceIn(0,2)
        }
    }
    override fun onStartInputView(info:EditorInfo?,restarting:Boolean){
        super.onStartInputView(info,restarting)
        shown=true;u=Ui(this);paint()
    }
    override fun onFinishInputView(finishingInput:Boolean){shown=false;reset();root?.removeAllViews();super.onFinishInputView(finishingInput)}
    override fun onFinishInput(){shown=false;reset();root?.removeAllViews();super.onFinishInput()}
    override fun onWindowHidden(){
        shown=false;reset();root?.removeAllViews();super.onWindowHidden()
    }
    override fun onWindowShown(){super.onWindowShown();shown=true;paint()}
    override fun onDestroy(){destroyed=true;reset();root=null;lexLoader.shutdownNow();Local.unload();super.onDestroy()}

    private fun reset(){
        stopTick();clearReplies()
        caps=false;buffer=""
        candidates=null
    }
    private fun clearReplies(){
        revision++
        instant?.let{Local.main.removeCallbacks(it)}
        instant=null
        if(task!=0L)Local.cancel(task)
        task=0L;ai=false;status="";lines=emptyList()
    }
    private fun stopTick(){ticker?.let{Local.main.removeCallbacks(it)};ticker=null}
    private fun chooseKeyboard(){stopTick();getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()}
    private fun write(s:String){
        if(s.isEmpty())return
        val ic=currentInputConnection?:return
        if(!ic.commitText(s,1))toast("请点一下输入框再试")
    }
    private fun back(){
        if(buffer.isNotEmpty()){buffer=buffer.dropLast(1);refreshCandidates();return}
        val ic=currentInputConnection?:return
        if(!locked && !ic.getSelectedText(0).isNullOrEmpty())ic.commitText("",1)
        else if(!ic.deleteSurroundingTextInCodePoints(1,0))ic.deleteSurroundingText(1,0)
    }
    private fun typed():List<Lexicon.Candidate> = lex?.find(buffer,board==1,num("trad")==1).orEmpty()
    private fun accept(c:Lexicon.Candidate){write(c.word);buffer=buffer.drop(c.length);refreshCandidates()}
    private fun flush(){
        if(buffer.isNotEmpty()){
            while(buffer.isNotEmpty()){
                val c=typed().firstOrNull()
                if(c==null){write(buffer);buffer="";break}
                write(c.word);buffer=buffer.drop(c.length)
            }
            refreshCandidates()
        }
    }
    private fun selectLayout(i:Int){
        buffer="";caps=false
        if(i==3 || i==4){if(board<3)previous=board}
        board=i
        if(!locked && i in 0..2)put("layout",i)
        paint()
    }
    private fun paint(){
        val box=root?:return
        if(!shown||destroyed)return
        stopTick()
        box.removeAllViews();box.setBackgroundColor(u.bg);box.padding(4,4)
        candidates=null
        if(ai && !locked){compose(box);return}
        candidates=u.col()
        box.addView(candidates,lp(-1,dp(if(compact)40 else 46)))
        refreshCandidates()
        when(board){
            1->t9(box)
            3->symbols(box)
            4->numbers(box)
            else->letters(box)
        }
    }
    private fun row(box:LinearLayout)=u.row().also{box.addView(it,lp(-1,dp(kh)))}
    private fun LinearLayout.key(label:String,w:Float=1f,accent:Boolean=false,small:Boolean=false,alt:Boolean=false,f:()->Unit):TextView{
        val k=u.button(label,accent,if(small)13 else if(label.length>2)15 else 19,if(compact)29 else 36,
            if(accent)u.accent else if(alt)u.card else u.key,f).apply{
            padding(1,0);isSingleLine=true
            setOnLongClickListener(null)
            isLongClickable=false
        }
        addView(k,lp(0,-1,w));k.spacing(2,if(compact)2 else 3)
        return k
    }
    private fun LinearLayout.erase(w:Float=1.4f){
        val b=key("⌫",w,alt=true){back()}
        b.contentDescription="退格"
        b.setOnLongClickListener{
            stopTick()
            val job=object:Runnable{
                override fun run(){
                    if(ticker!==this || !b.isPressed || !shown){stopTick();return}
                    back();Local.main.postDelayed(this,85)
                }
            }
            ticker=job;job.run();true
        }
        b.setOnTouchListener{_,e->if(e.actionMasked in listOf(MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP))stopTick();false}
    }
    private fun refreshCandidates(){
        val area=candidates?:return
        area.removeAllViews()
        val bar=u.row()
        if(buffer.isEmpty()){
            if(!locked)bar.key("粘贴并回复",1.95f,true,true){pasteAndReply()}
            else bar.key("隐私输入",1.5f,false,true,true){}
            if(!locked)bar.key(if(board==1)"26 键" else "九宫格",1.22f,false,true,true){selectLayout(if(board==1)0 else 1)}
            bar.key("切换",1f,false,true,true){chooseKeyboard()}
            bar.key("收起",1f,false,true,true){requestHideSelf(0)}
            area.addView(bar,lp(-1,-1))
        }else{
            val list=typed()
            val h=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
            val raw=u.button(buffer,true,14,34){write(buffer);buffer="";refreshCandidates()}
            bar.addView(raw,lp(-2,-1));raw.spacing(2,3)
            var loaded=0
            var more:TextView?=null
            fun nextBatch(){
                more?.let{bar.removeView(it)}
                val end=minOf(loaded+14,list.size)
                while(loaded<end){
                    val c=list[loaded++]
                    val v=u.button(c.word,false,18,34,u.bg){accept(c)}
                    v.padding(12,1);bar.addView(v,lp(-2,-1))
                }
                if(loaded<list.size){
                    more=u.button("更多 ›",false,13,34,u.card){nextBatch()}
                    bar.addView(more,lp(-2,-1))
                }
            }
            nextBatch()
            if(list.isEmpty())bar.addView(u.txt(when{lexFail->"词库未载入";lex==null->"词库载入中…";else->" 继续输入拼音"},13,u.sub))
            h.addView(bar,FrameLayout.LayoutParams(-2,-1))
            val r=u.row()
            if(!locked)r.key("粘贴并回复",.56f,true,true){pasteAndReply()}
            r.addView(h,lp(0,-1,1f))
            r.key("清除",.19f,false,true,true){buffer="";refreshCandidates()}
            area.addView(r,lp(-1,-1))
        }
    }
    private fun append(s:String){
        if(buffer.length>=32){toast("先选一个候选词");return}
        buffer+=s;refreshCandidates()
    }
    private fun letters(box:LinearLayout){
        for((i,keys) in listOf("qwertyuiop","asdfghjkl","zxcvbnm").withIndex()){
            val r=row(box)
            if(i==1)r.padding(14,0)
            if(i==2){
                if(board==0)r.key("中",1.45f,false,true,true){selectLayout(2)}
                else r.key(if(caps)"⇧●" else "⇧",1.45f,caps,false,true){caps=!caps;paint()}
            }
            keys.forEach{ch->
                val k=if(caps)ch.uppercase() else ch.toString()
                r.key(k){if(board==0)append(k)else write(k)}
            }
            if(i==2)r.erase()
        }
        bottom(box)
    }
    private fun t9(box:LinearLayout){
        for((i,group) in listOf(listOf("，","2 ABC","3 DEF"),listOf("4 GHI","5 JKL","6 MNO"),listOf("7 PQRS","8 TUV","9 WXYZ")).withIndex()){
            val r=row(box)
            group.forEach{s->r.key(s){if(s=="，"){flush();write(s)} else append(s.take(1))}}
            when(i){
                0->r.erase(.83f)
                1->r.key("。",.83f,alt=true){flush();write("。")}
                else->r.key("？",.83f,alt=true){flush();write("？")}
            }
        }
        bottom(box)
    }
    private fun numbers(box:LinearLayout){
        listOf("123","456","789").forEachIndexed{i,s->
            val r=row(box)
            s.forEach{ch->r.key(ch.toString()){write(ch.toString())}}
            when(i){0->r.erase(1f);1->r.key(".",alt=true){write(".")};else->r.key("-",alt=true){write("-")}}
        }
        val r=row(box)
        r.key("ABC",small=true,alt=true){selectLayout(if(locked)2 else previous)}
        r.key("0"){write("0")};r.key("#+=",small=true,alt=true){selectLayout(3)}
        r.key("收起",accent=true,small=true){requestHideSelf(0)}
    }
    private fun symbols(box:LinearLayout){
        for(s in listOf("1234567890",if(locked)"!?,:;()~^@" else "，。？！、：；…～@","+-*/=_#%&")){
            val r=row(box)
            s.forEach{ch->r.key(ch.toString()){write(ch.toString())}}
            if(s.startsWith("+"))r.erase(1.3f)
        }
        bottom(box)
    }
    private fun bottom(box:LinearLayout){
        val r=row(box)
        r.key(if(board==3)"返回" else "符号",1.05f,false,true,true){selectLayout(if(board==3)previous else 3)}
        r.key("123",1f,false,true,true){selectLayout(4)}
        r.key(if(board==2)"," else "，",.7f){flush();write(if(board==2)"," else "，")}
        r.key("空格",2.3f,false,true){
            if(buffer.isEmpty())write(" ") else typed().firstOrNull()?.let{accept(it)}?:flush()
        }
        r.key(if(board==2)"." else "。",.7f){flush();write(if(board==2)"." else "。")}
        r.key(if(locked && board==2)"符号" else if(board==2)"中文" else "ABC",1f,false,true,true){
            if(locked)selectLayout(if(board==2)3 else 2) else selectLayout(if(board==2)0 else 2)
        }
        r.key(if(buffer.isEmpty())"收起" else "确认",1.15f,true,true){
            if(buffer.isNotEmpty())flush()else requestHideSelf(0)
        }
    }
    private fun active(version:Long)=version==revision && ai && shown && !locked && !destroyed

    // Only an explicit tap reads the clipboard. Never put incoming text in the host field.
    private fun pasteAndReply(){
        if(locked || !shown || destroyed)return
        clearReplies()
        val text=readClip()
        if(text.isBlank()){
            paint();toast("请先复制对方的文字。已标记为敏感的内容不会读取。");return
        }
        val j=KeyboardReplies.request(text,num("stage",1),num("lang"))
        if(j.problem()!=null){
            paint();toast("请复制对方最后说的那句话");return
        }
        ai=true
        val version=revision
        val fast=Local.quick(this,j).lines
        if(j.scene.pause){
            lines=fast;paint();return
        }
        status="正在想怎么回…"
        paint()
        task=Local.generate(this,j){p->
            if(!active(version))return@generate
            task=0L
            instant?.let{Local.main.removeCallbacks(it)}
            instant=null
            // Never move a suggestion after it has become a tap target.
            if(lines.isNotEmpty())return@generate
            lines=KeyboardReplies.choose(p.lines,fast,j.chat.last)
            status=if(lines.isEmpty())"暂用通用短句" else ""
            if(lines.size<3){
                val extra=KeyboardReplies.fallback(j)
                lines=KeyboardReplies.choose(lines,extra,j.chat.last)
            }
            paint()
        }
        if(fast.isNotEmpty()){
            // Keep common replies responsive during first-run model extraction or a slow load.
            instant=Runnable{
                if(active(version) && task!=0L && lines.isEmpty()){
                    lines=fast;status="";paint()
                }
                instant=null
            }.also{Local.main.postDelayed(it,1500)}
        }
    }
    private fun insertReply(line:String,version:Long){
        if(!active(version) || line !in lines)return
        val ic=currentInputConnection
        if(ic==null){toast("请点一下输入框再试");return}
        if(!ic.getSelectedText(0).isNullOrEmpty()){
            toast("已选中文字，请先点一下要插入的位置");return
        }
        if(ic.commitText(line,1)){clearReplies();paint()} else toast("请点一下输入框再试")
    }
    private fun compose(root:LinearLayout){
        val version=revision
        val bar=u.row()
        root.addView(bar,lp(-1,dp(if(compact)40 else 46)))
        bar.key("粘贴并回复",1.95f,true,true){pasteAndReply()}
        bar.addView(u.space(1),lp(0,1,2.1f))
        bar.key("‹ 键盘",1.12f,false,true,true){clearReplies();paint()}
        val sc=ScrollView(this)
        root.addView(sc,lp(-1,dp(4*kh)))
        val body=u.col()
        sc.addView(body)
        if(status.isNotEmpty())body.addView(u.txt(status,13,u.sub).apply{
            gravity=Gravity.CENTER
            minHeight=dp(if(lines.isEmpty())4*kh else 24)
        })
        for(line in lines){
            val v=u.button(line,false,16,if(compact)40 else 55,u.card){
                insertReply(line,version)
            }.apply{
                gravity=Gravity.CENTER_VERTICAL or Gravity.START
                padding(14,if(compact)5 else 9)
            }
            body.addView(v,lp());v.spacing(2,2)
        }
    }
}
