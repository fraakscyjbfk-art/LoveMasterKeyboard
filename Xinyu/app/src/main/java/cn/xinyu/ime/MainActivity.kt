package cn.xinyu.ime

import android.app.*
import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*

class MainActivity:Activity(){
    private lateinit var u:Ui
    private lateinit var outer:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var content:LinearLayout
    private lateinit var state:TextView
    private var page=0
    private var editor:EditText?=null
    private var draft=""
    private var status=""
    private var rows=listOf<String>()
    private var output:LinearLayout?=null
    private var start:TextView?=null
    private var task=0L
    private var revision=0L
    private var preparing=false
    private var scanning=false
    private var modelInfo=""
    private var pending=0
    private var userNote:EditText?=null

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        page=savedInstanceState?.getInt("page")?:1
        pending=savedInstanceState?.getInt("pending")?:0
        if(intent.getBooleanExtra("options",false))page=2
        draw()
        if(!Local.ready(this,Local.models[0]) && assets.list("")?.contains("starter.gguf")==true) install(0,null)
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putInt("page",page);out.putInt("pending",pending)
        super.onSaveInstanceState(out)
    }
    private fun draw(){
        rememberDraft()
        u=Ui(this)
        window.statusBarColor=u.bg;window.navigationBarColor=u.bg
        window.setDecorFitsSystemWindows(false)
        outer=u.col().apply{setBackgroundColor(u.bg);setOnApplyWindowInsetsListener{v,ins->
            val bars=ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);ins
        }}
        val head=u.row().apply{padding(20,13)}
        head.addView(u.txt("心语 AI",25,u.ink,true),lp(0,-2,1f))
        state=u.txt("",12,u.accent,true);head.addView(state)
        outer.addView(head)
        val nav=u.row().apply{padding(14,2)}
        listOf("写回复","启用键盘","本地设置").forEachIndexed{i,t->
            val b=u.button(t,i==page,14,42){if(page!=i){rememberDraft();page=i;draw()}}
            nav.addView(b,lp(0,-2,1f));b.spacing(3,1)
        }
        outer.addView(nav)
        scroll=ScrollView(this).apply{isFillViewport=true;isVerticalScrollBarEnabled=false}
        content=u.col().apply{padding(16,14)}
        scroll.addView(content);outer.addView(scroll,lp(-1,0,1f));setContentView(outer)
        window.insetsController?.setSystemBarsAppearance(if(u.theme==1)24 else 0,24)
        refresh()
        when(page){0->chat();1->onboard();else->settings()}
    }
    private fun rememberDraft(){
        editor?.let{draft=it.text.toString()}
        editor=null;output=null;start=null;userNote=null;offerBar=null;freeBtn=null;fixedBtn=null
    }
    private fun refresh(){
        val m=Local.current(this)
        state.text=when{
            preparing->modelInfo
            Local.ready(this,m)->"●  本机运行  ·  "+m.name
            else->"本地模型待准备"
        }
    }
    private fun block(title:String,body:LinearLayout.()->Unit){
        val panel=u.tile()
        panel.addView(u.txt(title,17,u.ink,true))
        panel.addView(u.space(10));panel.body()
        content.addView(panel);content.addView(u.space(12))
    }
    private fun LinearLayout.note(t:String){
        addView(u.txt(t,13,u.sub).apply{setLineSpacing(dp(4).toFloat(),1f)})
        addView(u.space(8))
    }
    private fun LinearLayout.picker(key:String,items:List<String>,default:Int=0,action:()->Unit={}){
        val group=u.col()
        fun paint(){
            group.removeAllViews()
            group.addView(u.strip(items,num(key,default)){i->
                if(i!=num(key,default)){put(key,i); cancel();prior=emptyList();batch=0;rows=emptyList();status="";render();paint();action()}
            })
        }
        addView(group);paint()
    }
    private var stance=0
    private var batch=0
    private var prior=listOf<String>()
    private var offerBar:LinearLayout?=null
    private var offerShown=false
    private var freeBtn:TextView?=null
    private var fixedBtn:TextView?=null
    private var exampleIndex=0
    private fun job(rank:Boolean=true)=Local.request(this,draft,stance,rank,prior)
    private fun resetChoices(){
        batch=0;prior=emptyList();stance=0;offerShown=false
    }
    private fun showOffer(){
        val host=offerBar?:return
        val offer=job().scene.invitation
        if(offer && !offerShown){
            host.removeAllViews()
            host.addView(u.space(7))
            host.addView(u.txt("收到邀约，你想怎么回？",14,u.accent,true))
            host.addView(u.space(4))
            host.addView(u.strip(Scenes.choices,stance){i->
                cancel();stance=i;offerShown=false;prior=emptyList();batch=0;instant()
            })
            offerShown=true
        }else if(!offer && host.childCount>0){
            host.removeAllViews();offerShown=false;stance=0
        }
    }
    private fun chat(){
        if(!Local.ready(this,Local.current(this)) && assets.list("")?.contains("starter.gguf")!=true){
            block("需要准备本地模型"){
                note("轻量包可沿用已导入的模型。首次安装可改装完整版，或到本地设置导入指定模型。固定短句和拼音现在就能用。")
                addView(u.button("选择模型",true){page=2;draw()})
            }
        }
        block("想怎么回？"){
            note("聊天时不用打开本应用。复制对方的话，点心语键盘的「粘贴并回复」，就能从最多三句回复里挑一句。")
            note("在这里也能试写。分行标注「我：」「对方：」，以最后一句为准。")
            val box=u.field("例如  刚下班，外面下雨了，没带伞。",1200)
            box.setText(draft);box.setSelection(box.length())
            editor=box;addView(box)
            box.addTextChangedListener(object:TextWatcher{
                override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
                override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
                override fun afterTextChanged(s:Editable?){
                    draft=s.toString();cancel();resetChoices();rows=emptyList();status="";render()
                }
            })
            addView(u.space(7))
            val tools=u.row()
            fun item(t:String,f:()->Unit){
                val v=u.button(t,false,13,39,act=f)
                tools.addView(v,lp(0,-2,1f));v.spacing(2,1)
            }
            item("粘贴"){val s=readClip();if(s.isEmpty())toast("没有可读的普通文本")else setDraft(s)}
            item("读截图"){if(!scanning)choose(101,"image/*")}
            item("清空"){revision++;scanning=false;setDraft("");cancel();status="";rows=emptyList();render()}
            addView(tools)
            val labels=u.row()
            fun speaker(name:String){
                val b=u.button("＋"+name+"说",false,13,35,u.card){
                    val s=draft.trimEnd()
                    if(s.length>1190){toast("请先删掉较早的内容");return@button}
                    setDraft(s+(if(s.isNotBlank())"\n" else "")+name+"：")
                    box.requestFocus()
                    getSystemService(InputMethodManager::class.java)?.showSoftInput(box,InputMethodManager.SHOW_IMPLICIT)
                }
                labels.addView(b,lp(0,-2,1f))
            }
            speaker("我");speaker("对方")
            labels.addView(u.button("试用示例",false,13,35,u.card){
                val cases=listOf("今天好累啊，开了一天的会。","我：下班了吗？\n对方：刚下班，外面下雨了，没带伞。","对方：周末一起去看电影吗？","我：周六有空去看电影吗？\n对方：好呀")
                setDraft(cases[exampleIndex++%cases.size])
            },lp(0,-2,1f))
            addView(labels)
            offerBar=u.col();offerShown=false;addView(offerBar)
            addView(u.space(6));note("关系阶段 · 左右滑动")
            picker("stage",Dialogue.stages,1)
            addView(u.space(8));note("回复方式")
            picker("tone",Dialogue.tones)
            addView(u.space(8))
            picker("length",Dialogue.lengths,1)
            addView(u.space(10))
            start=u.button("AI 优选",true,15,46){
                if(task!=0L){cancel();status="已停止。";render()}else generate(true)
            }
            freeBtn=u.button("自由写",false,15,46){if(task==0L)generate(false)}
            addView(u.duo(start!!,freeBtn!!))
            fixedBtn=u.button("查看固定短句",false,13,37,u.card){cancel();instant()}
            addView(fixedBtn)
        }
        output=u.col();content.addView(output);render()
        content.addView(u.txt("AI 优选会给预写短句排序。未匹配场景时切换到自由生成。点候选只会复制，发送前请核对。",13,u.sub).apply{padding(5,3)})
    }
    private fun setDraft(s:String){
        draft=s.takeLast(1200);editor?.apply{setText(draft);setSelection(length())}
    }
    private fun cancel(){
        if(task!=0L){Local.cancel(task);task=0}
    }
    private fun instant(){
        val p=Local.quick(this,job(),batch++)
        rows=p.lines;status=p.source;render()
    }
    private fun generate(rank:Boolean){
        val plan=job(rank)
        if(preparing){toast("等模型准备完成再试");return}
        plan.problem()?.let{status=it;rows=emptyList();render();return}
        if(plan.scene.pause){instant();return}
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(outer.windowToken,0)
        rows=emptyList()
        status=if(rank && plan.bank().isNotEmpty()) "正在本机挑选回复…" else "正在本机生成，首次加载稍慢…"
        var id=0L
        id=Local.generate(this,plan){p->
            if(id==task && !isDestroyed){
                task=0;rows=p.lines;status=p.source
                prior=if(p.source.startsWith("AI 优选") || p.source.startsWith("本地 AI"))rows else emptyList()
                render()
                if(page==0)scroll.post{output?.let{scroll.smoothScrollTo(0,(it.top-dp(92)).coerceAtLeast(0))}}
            }
        }
        task=id;render()
        scroll.post{output?.let{scroll.smoothScrollTo(0,(it.top-dp(110)).coerceAtLeast(0))}}
    }
    private fun render(){
        val box=output?:return
        showOffer()
        val plan=job()
        start?.text=when{
            task>0->"停止生成"
            plan.scene.pause->"尊重对方意愿"
            plan.bank().isEmpty()->"本地 AI 生成"
            prior.isNotEmpty()->"再选一组"
            else->"AI 优选"
        }
        freeBtn?.apply{
            visibility=if(plan.scene.pause || plan.bank().isEmpty())View.GONE else View.VISIBLE
            isEnabled=task==0L;alpha=if(isEnabled)1f else .5f
        }
        fixedBtn?.apply{
            visibility=if(plan.bank().isEmpty() || plan.scene.pause) View.GONE else View.VISIBLE
            text=if(batch>0 && plan.bank().size>plan.count.coerceAtMost(3))"换一组固定短句" else "查看固定短句"
        }
        box.removeAllViews()
        if(status.isNotEmpty())box.addView(u.txt(status,14,u.accent,true).apply{padding(4,8)})
        rows.forEach{line->
            val v=u.button(line,false,16,54,u.card){
                val clip=ClipData.newPlainText("心语",line)
                clip.description.extras=PersistableBundle().apply{putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true)}
                getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(clip)
                toast("已复制，请在聊天框核对后发送")
            }.apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;padding(16,13)}
            box.addView(v,lp());v.spacing(0,4)
        }
        box.addView(u.space(8))
    }

    private fun onboard(){
        block("01   允许使用心语"){
            note("打开系统设置，启用「心语 AI」。Android 会显示第三方输入法提示。输入密码、验证码时建议使用手机自带的安全键盘。")
            addView(u.button("打开输入法设置",true){
                runCatching{startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))}.onFailure{toast("请在系统设置中搜索「输入法」")}
            })
        }
        block("02   切换输入法"){
            note("在列表中选择「心语 AI」。要切换回其他键盘，点键盘顶部的「切换」。")
            addView(u.button("选择当前键盘",true){getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()})
        }
        block("03   练习一下"){
            note("在这里试打 nihao，或在九宫格按 64426。在微信等应用复制对方的话，点聊天输入框，再点键盘左上角「粘贴并回复」。选一句填入，确认后自己发送。全程留在聊天窗口即可。键盘会自动选择语气，无需先在这里试写。")
            addView(u.field("在这里试试键盘",400,2))
        }
        block("只处理你选择的内容"){
            note("不会自行读取聊天记录或监听剪贴板。输入法隐藏时清空本次候选。应用内的临时草稿可点「清空」删除。复制到系统剪贴板后由系统管理。")
        }
    }
    private fun settings(){
        block("本机模型 · Qwen3"){
            note("可沿用原来的模型。快速回复可试 0.6B，想让模型自由写作可试 4B。8B 对内存和电量要求更高。")
            Local.models.forEachIndexed{i,m->
                val ready=Local.ready(this@MainActivity,m)
                val hot=ready && num("model")==i
                val label=when{hot->"使用中";ready->"切换";i==0 && assets.list("")?.contains("starter.gguf")==true->"准备";else->"导入"}
                val box=u.row()
                box.addView(u.txt(m.name+"   ·   "+listOf("397 MB","1.11 GB","2.50 GB","5.03 GB")[i],14,u.ink,true),lp(0,-2,1f))
                if(i>0 && ready)box.addView(u.button("移除",false,12,37){
                    if(!preparing)confirm("移除 "+m.name+" 的本地副本？"){
                        cancel(); Local.unload()
                        if(!m.file(this@MainActivity).delete()){toast("未能移除模型");return@confirm}
                        if(num("model")==i)put("model",0)
                        draw()
                    }
                },lp(-2,-2))
                val button=u.button(label,hot,13,39){
                    if(preparing){toast("正在准备模型");return@button}
                    if(ready){
                        if(!hot){cancel();Local.unload();put("model",i);draw()}
                    }else if(label=="准备")install(0,null)
                    else{pending=i;choose(102,"*/*")}
                }
                box.addView(button,lp(dp(78),-2));button.spacing(3,4);addView(box)
            }
            note("只接受说明中指定的 Q4_K_M 文件。导入时先校验大小和 SHA-256，复制一份到应用私有目录。")
            picker("power",listOf("均衡 · 4 线程","节能 · 2 线程"))
        }
        block("回复偏好"){
            note("应用内条数 · 键盘自动推荐最多 3 条")
            val opt=u.col()
            fun count(){
                opt.removeAllViews()
                opt.addView(u.strip((1..10).map{it.toString()},num("n",3)-1){put("n",it+1);count()})
            }
            count();addView(opt);addView(u.space(12))
            note("回复长度 · 仅用于应用内写回复");picker("length",Dialogue.lengths,1)
            addView(u.space(10));note("AI 输出语言");picker("lang",Dialogue.languages)
            addView(u.space(10));note("键盘候选字形 · 繁体采用单字转换")
            picker("trad",listOf("简体","繁體"))
        }
        block("我的说话习惯"){
            note("选填。写下你常用的口吻、她的喜好或避开的称呼。保存后每次本地生成都会参考，所有会话共用。不会自动收集聊天。")
            val note=u.field("比如  句子短一点，别叫宝贝。她喜欢芍药和散步。",220,3)
            userNote=note;addView(note)
            fun reveal(){
                Local.queue.execute{
                    val r=runCatching{PrivateNote.read(applicationContext)}
                    runOnUiThread{if(userNote===note && !isDestroyed)r.onSuccess{note.setText(it)}.onFailure{toast("读取失败，请清除后重设")}}
                }
            }
            addView(u.space(8))
            addView(u.duo(u.button("查看已存",false,14,41){reveal()},u.button("加密保存",true,14,41){
                val s=note.text.toString()
                if(s.isBlank()){toast("请先写下偏好");return@button}
                Local.queue.execute{
                    val ok=runCatching{PrivateNote.save(applicationContext,s)}.isSuccess
                    runOnUiThread{if(!isDestroyed){if(ok)note.text.clear();toast(if(ok)"偏好已加密保存" else "保存失败，请重试")}}
                }
            }))
            addView(u.button("清除已存偏好与当前草稿",false,13,42){
                confirm("清除本地偏好、当前草稿与候选？"){
                    revision++;cancel();draft="";resetChoices();rows=emptyList();status="";note.text.clear()
                    Local.queue.execute{
                        val ok=runCatching{PrivateNote.erase(applicationContext)}.isSuccess
                        runOnUiThread{if(!isDestroyed)toast(if(ok)"已清除应用内偏好和草稿" else "偏好清除失败，请在系统设置清除应用数据")}
                    }
                }
            })
        }
        block("键盘外观"){
            picker("theme",listOf("黑金","浅樱","青黛","自选色")){draw()}
            if(u.theme==3){
                addView(u.space(10))
                val color=u.field("六位色值，如 F8BD99",6,1);color.isSingleLine=true;addView(color)
                addView(u.button("应用强调色"){
                    val s=color.text.toString().trim()
                    if(s.matches(Regex("[0-9a-fA-F]{6}"))){put("accent",Color.parseColor("#"+s));draw()}else toast("请输入六位十六进制色值")
                })
            }
        }
        block("关于心语 AI  1.2"){
            note("专为 Android 13 及以上的 POCO F5 准备。设备端运行，不含互联网权限。轻量模型可能误解语境，使用前请逐句确认。")
            addView(u.button("查看开源组件与许可",false,14,43){
                val names=assets.list("licenses")?:emptyArray()
                AlertDialog.Builder(this@MainActivity).setTitle("组件许可").setItems(names){_,i->
                    val text=assets.open("licenses/"+names[i]).bufferedReader().use{it.readText()}
                    AlertDialog.Builder(this@MainActivity).setTitle(names[i]).setMessage(text).setPositiveButton("关闭",null).show()
                }.show()
            })
        }
    }
    private fun confirm(label:String,action:()->Unit){
        AlertDialog.Builder(this).setMessage(label).setNegativeButton("取消",null).setPositiveButton("确认"){_,_->action()}.show()
    }
    private fun install(i:Int,uri:Uri?){
        if(preparing)return
        cancel();preparing=true;modelInfo="正在准备模型";refresh()
        Local.install(this,i,uri,{percent->if(!isDestroyed){modelInfo="正在校验  "+percent+"%";refresh()}}){msg->
            preparing=false
            if(!isDestroyed){
                refresh();if(page==2)draw()
                if(msg!=null)toast(msg)else if(uri!=null)toast("模型已校验并启用")
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun choose(code:Int,kind:String){
        runCatching{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type=kind},code)}
            .onFailure{toast("没有可用的文件选择器")}
    }
    @Deprecated("Platform result callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK)return
        val uri=data?.data?:return
        if(requestCode==102){install(pending,uri);return}
        if(requestCode!=101 || scanning)return
        val token=++revision;val old=draft
        scanning=true;cancel();status="正在本机识别截图…";rows=emptyList();render()
        Local.queue.execute{
            val text=runCatching{
                val src=ImageDecoder.createSource(contentResolver,uri)
                val b=ImageDecoder.decodeBitmap(src){decoder,info,_->
                    val size=info.size
                    val scale=minOf(1.0,2400.0/maxOf(size.width,size.height))
                    decoder.setTargetSize((size.width*scale).toInt().coerceAtLeast(1),(size.height*scale).toInt().coerceAtLeast(1))
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                }
                val w=b.width;val h=b.height;val pixels=IntArray(w*h)
                b.getPixels(pixels,0,w,0,0,w,h);b.recycle()
                Ocr{assets.open(it)}.read(pixels,w,h)
            }.getOrDefault("")
            runOnUiThread{
                if(!isDestroyed && token==revision){
                    scanning=false
                    if(draft!=old)status="草稿已更改，未覆盖。"
                    else if(text.isBlank())status="未识别到文字。可裁剪聊天区域后重试。"
                    else{setDraft(text);status="请核对识别结果，删掉无关行后再点生成。"}
                    render()
                }
            }
        }
    }
    override fun onDestroy(){cancel();revision++;super.onDestroy()}
}
