package cn.xinyu.ime

object Native {
    init { System.loadLibrary("xinyu") }
    external fun runLocal(file:ByteArray,prompt:ByteArray,maxLength:Int,threads:Int,job:Long,seed:Int,choices:Int,rows:Int):ByteArray?
    fun infer(file:ByteArray,prompt:ByteArray,maxLength:Int,threads:Int,job:Long,seed:Int)=
        runLocal(file,prompt,maxLength,threads,job,seed,0,0)
    external fun stop(job: Long)
    external fun release()
}

object Dialogue {
    val stages = listOf("刚认识", "普通朋友", "追求中", "暧昧中", "准备表白", "热恋中", "长期恋爱")
    val languages = listOf("简体中文","繁體中文","English")
    val tones = listOf("自然聊天","高情商","幽默风趣","温柔体贴","浪漫深情","轻度暧昧","亲密暧昧","主动开场","话题延伸","撒娇","早安晚安","节日祝福","生病关心","情绪安慰","化解生气","道歉和好","约会邀请","认真表白","文字润色","自定义")
    private val tips = listOf("像朋友微信聊天，顺着对方的具体细节说，简短口语","先理解对方的处境，体贴但别说教","轻松俏皮，自嘲也可以，别取笑对方","体贴，给对方休息或倾诉的选择","用生活细节表达在意，别夸张","带一点好感，别越界","表达亲密和想念，尊重彼此界限","主动分享一个轻松话题，方便接话","先接住这句话，再问一个好回答的小问题","用轻松可爱的口吻表达愿望","根据时间写早安或晚安短句","结合给出的节日送上简短祝福","关心身体和实际需要，不提诊断和药物","先听对方的感受，别急着解决问题","承认对方的感受，别反驳，别催着和好","为自己做错的事道歉，说出改进办法，不强求原谅","邀请对方一起做件具体的小事，方便拒绝","坦诚表达喜欢，不给对方压力，愿意尊重答案","把我的原话改得自然温和，保留原意，不替对方回复","遵照我提出的写作要求措辞")
    val lengths=listOf("简短","日常","多说一点")
    val canStart=setOf(7,10,11,16,17)
    fun boundary(t:String)=Scenes.stop(Conversation.read(t).last) || Scenes.quiet(Conversation.read(t).last)
    fun quick(text:String,stage:Int)=Scenes.choose(text,stage).bank.take(3)
    private fun clean(s:String) = s.replace("<|","〈").replace("|>","〉").replace(Regex("""(?i)/\s*(no_)?think\b|</?think>"""),"").trim()
    fun prompt(msg:String,tone:Int,stage:Int,count:Int,lang:Int,profile:String):String =
        prompt(Job(msg,tone,stage,count,lang,profile,1,0,false))
    private fun conversation(j:Job):String {
        val c=j.chat
        val prev=if(c.context.isEmpty())"" else "前文（仅供理解）："+clean(c.context)+"\n"
        return when(j.tone){
            18->"我的原话："+clean(j.message).takeLast(800)
            19->"写作要求："+clean(j.message).takeLast(800)
            in canStart->"主题与背景："+clean(j.message).takeLast(700)
            else->prev+"对方最后说："+clean(c.last)
        }
    }
    private fun frame(system:String,user:String)="<|im_start|>system\n"+system+"<|im_end|>\n<|im_start|>user\n"+
        user+" /no_think<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"
    private fun preference(j:Job):String {
        val p=clean(j.note).take(220)
        val style=when(j.length){0->"一句短话，12字左右";2->"一到两句，45字以内";else->"一句日常口语，25字以内"}
        val rules=if(j.stage<3)"不使用亲昵称呼。" else "别过度热情。"
        return "关系："+stages[j.stage]+"。"+rules+"风格："+tones[j.tone]+"。"+style+"。\n"+
            (if(p.isBlank()) "" else "表达习惯（勿照抄）："+p+"\n")
    }
    fun rankPrompt(j:Job,options:List<String>):String {
        val opts=options.mapIndexed{i,s->('A'+i).toString()+". "+s}.joinToString("\n")
        return frame("选择最贴合对话内容和语气的一句微信回复。只输出一个选项字母。",
            preference(j)+conversation(j)+"\n"+j.scene.hint+"\n"+opts+"\n最佳选项是")
    }
    fun prompt(j:Job):String {
        val note=clean(j.note).take(220)
        val language=if(j.lang==2)"Reply only in English." else if(j.lang==1)"用繁體中文。" else ""
        val personal=if(note.isBlank())"" else "\n我的表达习惯："+note
        val short=when(j.length){0->"极简短";2->"一到两句";else->"简短"}
        val number=listOf("","一","两","三","四","五","六","七","八","九","十")[j.count.coerceIn(1,10)]
        val relation=listOf("刚认识","是普通朋友","是朋友，我对对方有好感","有些暧昧","是朋友，还没表白","在恋爱","在一起很久了")[j.stage]
        if(j.tone==18){
            val original=if(j.chat.lastIsMine && j.chat.context.isBlank())j.chat.last else j.message
            return frame("润色这条微信，保持原意。只写改好的句子。"+language+personal,clean(original).takeLast(800))
        }
        if(j.tone==19)return frame("按要求帮我写微信，只输出消息，每条一行。"+language+personal,clean(j.message).takeLast(800))
        if(j.tone in canStart){
            val topic=clean(j.message).takeLast(700)
            return frame("我和对方"+relation+"。"+language+personal,
                "帮我写"+number+"条"+short+"的微信，每条一行。"+tips[j.tone]+"。"+(if(topic.isEmpty())"" else "\n主题："+topic))
        }
        val c=j.chat
        val context=if(c.context.isBlank())"" else "\n前文："+clean(c.context)
        val style=if(j.tone==0)"语气自然。" else tips[j.tone]+"。"
        val hint=if(j.scene.bank.isEmpty() && j.scene.title=="自由发挥")"" else j.scene.hint
        return frame("你是微信聊天助手。我和对方"+relation+"。"+style+language+personal+context,
            "对方说："+clean(c.last)+"\n"+hint+"请给出"+number+"种"+short+"的回复，每条一行。")
    }
    private val prefix=Regex("""^\s*(?:[-*•·]+|(?:选项|回复|建议|版本)?\s*[（(]?(?:\d{1,2}|[一二三四五六七八九十])\s*[.、:：)）]|(?:答复|回复|我说|我|你可以说|可以回|建议回复|推荐回复)[:：])\s*""")
    private val meta=Regex("""对方(发来|最后|说了|可能|的消息)|作为(一个|AI)|<\||<think|(?:建议|以下是|参考|你可以|我们是|输出|请回复|请告诉我|保持分寸|根据你|根据您|不要编造|不使用亲密|对方[:：]|她[:：]|我[:：])|^.{0,6}(?:版|型|风格)[：:]|^\[.+\]$|^【.{1,9}】|我也想看看你带的伞|小心着伞|为我撑|别再问有没有|不要再问|不[必要]编造|关系[:：]|简短口语|[给替]我回复|写[一二三四五六七八九十0-9]+条|预写短句|写作要求|你替我|(?:只|请)输出|[勿别]照抄|不使用亲昵|[替帮]你写|^[A-L][.、]|像朋友(微信)?聊天|日常口语|聊天助手|每条一行|请给出|对方说|只写改好|不要复述|请保持|别复述|^我想说[.。…]*$|你有想我了|别逼着我|^对吧[？?]?$|^你呢[？?]?$|[若假]如?打扰你$|语气自然|不带情绪|^示例|以下[几两三]|感情承诺|[一二两三]种回复|亲昵称呼""")
    private fun bare(s:String)=s.lowercase().replace(Regex("""[\s\p{P}\p{S}]"""),"")
    private fun similar(a:String,b:String):Boolean{
        val x=bare(a);val y=bare(b)
        if(x==y)return true
        if(minOf(x.length,y.length)<5)return false
        if(x.startsWith(y)||y.startsWith(x))return true
        val p=x.windowed(2).toSet();val q=y.windowed(2).toSet()
        return 2*p.intersect(q).size>=0.73*(p.size+q.size)
    }
    fun parse(raw:String,count:Int,source:String=""):List<String>{
        val answer=raw.substringAfterLast("</think>").substringBefore("<think>").substringBefore("<|")
        val original=Conversation.read(source).last.trim().trimEnd('。','？','！','?','!')
        val list=ArrayList<String>()
        val split=answer.replace(Regex("""[ \t]+(?=[2-9][.、]\s+)"""),"\n").lines()
        for(row in split){
            var s=row.replace(prefix,"").trim().trim('"','“','”','\'','「','」','*').trim()
            if(original.length>=4 && s.startsWith(original) && s.length>original.length && s[original.length] in "，。？！?!,、 "){
                s=s.drop(original.length).trimStart('，','。','？','！','?','!',',','、',' ')
            }
            if(s.length !in 2..155 || s.last() in "：，,、:"||s.contains('\uFFFD')||meta.containsMatchIn(s))continue
            if(bare(s).isBlank() || original.isNotBlank() && similar(s,original))continue
            if(original.length>=4 && bare(s).contains(bare(original)))continue
            if(s.length>10 && s.take(s.length/2)==s.takeLast(s.length/2))continue
            if(list.none{similar(s,it)})list+=s
            if(list.size>=count)break
        }
        return list
    }
    fun allowed(j:Job,line:String):Boolean{
        if(j.lang==2 && Regex("[一-鿿]").containsMatchIn(line))return false
        if(j.tone==18 || j.tone==19){
            if(j.tone==19)return true
            val original=if(j.chat.lastIsMine && j.chat.context.isBlank())j.chat.last else j.message
            val key=Regex("[0-9]+|今天|明天|后天|今晚|周[一二三四五六日末]|星期[一二三四五六日天]")
            if(j.lang==0 && key.findAll(original).any{!line.contains(it.value)})return false
            if(Regex("不去|不想|不能|不愿|不方便|没空|没时间|不同意|没法").containsMatchIn(original) &&
                j.lang==0 && !Regex("不|没|改天|无法").containsMatchIn(line))return false
            return bare(line)!=bare(original) && !Regex("[，,](但|不过|只是)?(如果|要是|若)[^，。？！,?!]{1,10}[。]?$").containsMatchIn(line)
        }
        if(j.stage<3 && Regex("亲爱的|老婆|宝贝|宝宝|亲亲|老公|媳妇|我爱你|想抱你").containsMatchIn(line))return false
        if(j.lang==2 && line.none{it in 'a'..'z' || it in 'A'..'Z'})return false
        if(j.lang!=2 && line.none{it in '\u3400'..'\u9fff'})return false
        if(j.lang!=2 && line.length>listOf(24,55,100)[j.length])return false
        if(j.tone !in canStart){
            val msg=j.chat.last
            if(Regex("感谢(您|你)的(关心|分享|支持|反馈|理解|信任)|谢谢(你|您)的分享|作为一名|给出以下|以下回复|作为朋友我建议").containsMatchIn(line))return false
            if(Regex("没带伞|没伞|忘了?带伞|没有伞").containsMatchIn(msg) &&
                Regex("带伞了?[吗嘛]|有伞吗|有没有伞|记得带伞|带把伞|带上伞|没带伞的我|我.{0,3}(没带|忘带|没拿|没有)伞|我先走了|我也.{0,4}伞|我[给来去].{0,5}(送伞|接你)|我没伞").containsMatchIn(line))return false
            if(msg.contains("下班") && Regex("我.{0,4}(刚下班|下班了)|^刚下班[，。]").containsMatchIn(line))return false
            if(msg.contains("开会") || msg.contains("开了一天会")){
                if(Regex("我.{0,4}(开会|开了一天会)").containsMatchIn(line))return false
            }
            if(j.scene.title=="夜里没睡着" && Regex("咖啡|吃药|安眠|我.{0,4}睡不着|我最近感觉很困").containsMatchIn(line))return false
            if(j.scene.title=="认真回应" && Regex("我.{0,4}(喜欢你|爱你|讨厌你)|分手|不合适|你是不是想我|^我不觉得|你想我了").containsMatchIn(line))return false
            if(j.scene.title=="聊花" && Regex("我也有花|你爱我的花|花的季节|你喜欢花吗").containsMatchIn(line))return false
            if(j.scene.title=="聊书" && Regex("海浪|想看多久|近期学习中|作者很有趣").containsMatchIn(line))return false
            if(j.scene.title=="聊出游" && (!line.contains("？") && !line.contains("?") || Regex("网红餐厅|一起去").containsMatchIn(line)))return false
            if(j.scene.title=="忙碌疲惫" || j.scene.title=="开会疲惫"){
                if(Regex("我.{0,4}(累了|好累|加班了)|^好累啊|早日休息|别让疲惫").containsMatchIn(line))return false
            }
            if(j.scene.bank.isNotEmpty() && Regex("星期[一二三四五六日天]|周[一二三四五六日]|[0-9]+点").findAll(line).any{!j.message.contains(it.value)})return false
            val facts=bare(msg).removePrefix("我")
            if(facts.length>=5 && bare(line).removePrefix("我").startsWith(facts.take(5)))return false
        }
        if(j.scene.invitation){
            val yes=Regex("好呀|好啊|没问题|可以呀|可以啊|好哇|我去|行啊|没问题|约好了|答应|当然可以|一起去吧|一起看吧|周末有空|我有空|我可以|我能去|有时间的|好[，,。]|[Yy]es|[Ss]ure")
            val no=Regex("不去了|不想去|不参加|去不了|不约了|没时间|改天|拒绝|换一天|下次吧|不太方便")
            when(j.stance){
                0->if(j.lang==0 && !Regex("哪|几点|什么|多久|时间|地点|想看|想吃|打算|方便|位置|计划|具体|片子|场次").containsMatchIn(line) || yes.containsMatchIn(line)||no.containsMatchIn(line)||Regex("我也想去|我也要去|约好|要不要一起|不如去|我有时间|一起看片|我都可以").containsMatchIn(line)||line.none{it=='？'||it=='?'})return false
                1->if(no.containsMatchIn(line) || j.lang==0 && !yes.containsMatchIn(line) && !Regex("好[！!呀啊哇哦]|我想去|行呀|可以的|一起|期待").containsMatchIn(line))return false
                2->if(j.lang!=2 && !Regex("改天|换|下次|另|改个|再约").containsMatchIn(line))return false
                3->if(yes.containsMatchIn(line)||j.lang!=2 && !no.containsMatchIn(line))return false
            }
        }
        return true
    }
}
data class Job(val message:String,val tone:Int,val stage:Int,val count:Int,val lang:Int,val note:String,
               val length:Int,val stance:Int,val preferBank:Boolean,val avoid:List<String> = emptyList()){
    val chat=Conversation.read(message)
    val scene=Scenes.choose(message,stage,tone,stance)
    fun problem():String?=when{
        chat.last.isEmpty() && tone !in Dialogue.canStart ->"请先输入消息，或选择「主动开场」。"
        chat.lastIsMine && tone !in Dialogue.canStart && tone!=18 && tone!=19->"最后一句标成了「我」。请补上对方的话，或改选「文字润色」。"
        else->null
    }
    fun bank():List<String>{
        if(lang==2)return if(scene.pause)listOf("I understand. I'll give you space.","Okay, I hear you.","Thanks for telling me.")else emptyList()
        val options=scene.bank
        return when(length){
            0-> options.sortedBy{it.length}
            2-> options.sortedByDescending{it.length}
            else-> options
        }
    }
    fun instant(page:Int=0):List<String>{
        val all=bank()
        if(all.isEmpty())return emptyList()
        val rows=minOf(count,3,all.size)
        return List(rows){i->all[(i+page*rows)%all.size]}
    }
}
data class Pick(val lines:List<String>,val source:String)
object ReplyEngine {
    fun run(j:Job,file:String,threads:Int,job:Long,seed:Int):Pick {
        j.problem()?.let{return Pick(emptyList(),it)}
        val all=j.bank()
        if(j.scene.pause)return Pick(all.take(j.count),"尊重对方意愿 · 固定短句，也可以不回复")
        val available=all.filterNot{it in j.avoid}
        val options=(if(available.size>=minOf(3,j.count))available else all).take(12)
        val order=options.shuffled(kotlin.random.Random(seed))
        val rank=j.preferBank && order.size>=2
        val prompt=if(rank)Dialogue.rankPrompt(j,order)else Dialogue.prompt(j)
        val max=if(rank)1 else (30+(intArrayOf(26,39,60)[j.length])*j.count).coerceAtMost(500)
        val raw=Native.runLocal(file.toByteArray(),prompt.toByteArray(),max,threads,job,seed,
            if(rank)order.size else 0,j.count)?.decodeToString().orEmpty()
        if(raw.isEmpty())return if(all.isNotEmpty())Pick(options.take(j.count),"没有可用结果 · 改用固定短句") else Pick(emptyList(),"未得到结果，可以再试一次。")
        if(rank){
            val sorted=raw.mapNotNull{order.getOrNull(it-'A')}.distinct()
            check(sorted.size==order.size)
            return Pick(sorted.take(j.count),"AI 优选 · 本地模型为预写短句排序")
        }
        val src=if(j.tone in Dialogue.canStart || j.tone==19 || j.tone==18)"" else j.message
        val kept=Dialogue.parse(raw,16,src).filter{Dialogue.allowed(j,it) && it !in j.avoid}
        if(kept.isEmpty() && all.isNotEmpty())return Pick(options.take(j.count),"生成内容不合适 · 改用固定短句")
        if(kept.isEmpty())return Pick(emptyList(),"没有合适的新句子，试试换语气或精简上下文。")
        return Pick(kept.take(j.count),"本地 AI 自由生成")
    }
}

