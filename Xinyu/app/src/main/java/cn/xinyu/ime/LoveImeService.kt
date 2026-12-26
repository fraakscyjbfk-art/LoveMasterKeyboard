package cn.xinyu.ime
import android.content.*
import android.inputmethodservice.InputMethodService
import android.os.*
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
    private var message=""
    private var stance=0
    private var batch=0
    private var prior=listOf<String>()
    private var task=0L
    private var lines=listOf<String>()
    private var status=""
    private var ticker:Runnable?=null
    private var shown=true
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
        if(!restarting)reset()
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
    override fun onFinishInputView(finishingInput:Boolean){shown=false;reset();super.onFinishInputView(finishingInput)}
    override fun onFinishInput(){reset();super.onFinishInput()}
    override fun onWindowHidden(){
        shown=false;reset();root?.removeAllViews();super.onWindowHidden()
    }
    override fun onWindowShown(){super.onWindowShown();shown=true;paint()}
    override fun onDestroy(){destroyed=true;reset();root=null;lexLoader.shutdownNow();Local.unload();super.onDestroy()}

    private fun reset(){
        clearTask()
        stopTick()
        caps=false;buffer="";ai=false;clearMessage()
        candidates=null
    }
    private fun clearTask(){if(task>0){Local.cancel(task);task=0}}
    private fun stopTick(){ticker?.let{Local.main.removeCallbacks(it)};ticker=null}
    private fun chooseKeyboard(){stopTick();getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()}
    private fun settings(){
        runCatching{startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("options",true))}
            .onFailure{toast("请从桌面打开「心语 AI」")}
    }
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
    private fun switchToChat(){
        if(locked)return
        buffer="";ai=true;clearMessage();paint()
    }
    private fun clearMessage(){
        clearTask();message="";status="";lines=emptyList();batch=0;stance=0;prior=emptyList()
    }
    private fun toKeyboard(){clearMessage();ai=false;paint()}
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
            if(!locked)bar.key("心语",1.25f,true,true){switchToChat()}
            else bar.key("隐私输入",1.5f,false,true,true){}
            if(!locked)bar.key(if(board==1)"26 键" else "九宫格",1.22f,false,true,true){selectLayout(if(board==1)0 else 1)}
            bar.key("切换",1f,false,true,true){chooseKeyboard()}
            if(!locked)bar.key("设置",1f,false,true,true){settings()}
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
            val r=u.row();r.addView(h,lp(0,-1,1f))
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
    private fun plan(preferBank:Boolean=true)=Local.request(this,message,stance,preferBank,prior)
    private fun fixed(){
        clearTask()
        val result=Local.quick(this,plan(),batch++)
        status=result.source;lines=result.lines;paint()
    }
    private fun compose(root:LinearLayout){
        val height=if(compact)(resources.configuration.screenHeightDp*.60).toInt() else minOf(375,(resources.configuration.screenHeightDp*.56).toInt())
        val sc=ScrollView(this)
        root.addView(sc,lp(-1,dp(height)))
        val body=u.col().apply{padding(4,1)}
        sc.addView(body)
        val top=row(body)
        top.key("‹ 键盘",1.05f,false,true,true){toKeyboard()}
        top.key("粘贴消息",1.6f,true,true){
            clearMessage()
            message=readClip()
            if(message.isEmpty()){
                status="剪贴板没有普通文本，或内容已标记为敏感。";paint()
            }else fixed()
        }
        top.key("清空",.88f,false,true,true){clearMessage();paint()}
        top.key("切换",.88f,false,true,true){chooseKeyboard()}
        val j=plan()
        val matched=j.bank().isNotEmpty()
        val hint=if(message.isEmpty())"先复制消息，再点「粘贴消息」。点回复只填入，不发送。"
            else if(message.length>62 || message.contains('\n'))"回复「"+j.chat.last.takeLast(52)+"」"
            else message
        body.addView(u.txt(hint,13,u.sub).apply{
            maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;padding(6,4)
        })
        if(j.scene.invitation)body.addView(u.strip(Scenes.choices,stance){
            stance=it;batch=0;prior=emptyList();fixed()
        })
        body.addView(u.strip(Dialogue.stages,j.stage){setChoice("stage",it)})
        body.addView(u.strip(Dialogue.tones,j.tone){setChoice("tone",it)})
        val r=row(body)
        if(task!=0L)r.key("停止生成",1.5f,true,true){clearTask();status="已停止";paint()}
        else if(j.scene.pause)r.key("尊重对方意愿",1.45f,true,true){fixed()}
        else {
            val button=when{
                !matched->"本地 AI 生成"
                prior.isNotEmpty()->"再选一组"
                else->"AI 优选"
            }
            r.key(button,1.16f,true,true){ask(true)}
            if(matched)r.key("自由写",.9f,false,true){ask(false)}
        }
        if(matched && !j.scene.pause)r.key(if(batch>0)"换短句" else "固定短句",1f,false,true){fixed()}
        r.key("设置",.72f,false,true){settings()}
        if(status.isNotEmpty())body.addView(u.txt(status,12,u.accent).apply{padding(6,4)})
        for(line in lines){
            val v=u.button(line,false,15,43,u.card){
                if(shown && !locked && ai && !destroyed && line in lines){
                    val selected=currentInputConnection?.getSelectedText(0)
                    if(!selected.isNullOrEmpty()){toast("已选中文字，请先点一下要插入的位置");return@button}
                    write(line);toKeyboard()
                }
            }.apply{gravity=Gravity.CENTER_VERTICAL or Gravity.START;padding(12,9)}
            body.addView(v,lp());v.spacing(1,2)
        }
        if(lines.isEmpty() && task==0L)body.addView(u.txt("左右滑动选语气。想改自己的消息，可以复制草稿并选择「文字润色」。",13,u.sub).apply{padding(7,6)})
    }
    private fun setChoice(key:String,i:Int){
        clearTask();put(key,i);lines=emptyList();status="";batch=0;prior=emptyList()
        if(!plan().scene.invitation)stance=0
        if(message.isNotEmpty() || num("tone") in Dialogue.canStart)fixed() else paint()
    }
    private fun ask(rank:Boolean){
        val request=plan(rank)
        request.problem()?.let{status=it;lines=emptyList();paint();return}
        if(request.scene.pause){fixed();return}
        lines=emptyList()
        status=Local.current(this).name+if(rank && request.bank().isNotEmpty())" · 正在本机优选…" else " · 本机生成中，首次加载稍慢…"
        var token=0L
        token=Local.generate(this,request){p->
            if(token==task && !destroyed && shown && ai && !locked){
                task=0;lines=p.lines;status=p.source
                prior=if(p.source.startsWith("AI 优选") || p.source.startsWith("本地 AI"))lines else emptyList()
                paint()
            }
        }
        task=token;paint()
    }
}
