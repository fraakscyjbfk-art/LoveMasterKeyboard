package cn.xinyu.ime

/** A paste is always a request to answer the other person, regardless of the app's last tool. */
object KeyboardReplies {
    fun request(text:String,stage:Int,lang:Int):Job {
        val base=Job(text,0,stage.coerceIn(0,6),3,lang.coerceIn(0,2),"",1,0,true)
        val tone=when(base.scene.title){
            "开会疲惫","忙碌疲惫","下雨回家","身体不适","先听对方说","夜里没睡着" -> 3
            "轻松接话" -> 2
            "认真回应","缓和分歧","回复晚了" -> 1
            "回应好感","晚安" -> if(base.stage>=3)5 else 0
            else -> 0
        }
        return if(tone==0)base else base.copy(tone=tone)
    }

    private fun key(s:String)=s.lowercase().filter{it.isLetterOrDigit()}
    private val roles=Regex("""我(?:今天|昨天|刚才|刚刚|刚|最近|终于|自己)?[\u3400-\u9fff]{2,9}""")
    private val specifics=Regex("""(?:周|星期|礼拜)[一二三四五六日天末]|(?:今天|昨天|明天|后天|今晚|昨晚|明晚|这周|上周|下周)|[0-9]+(?:点|月|日|号|年|岁|块|元|:[0-9]+)|[一二三四五六七八九十两]{1,3}点(?:钟|半)""")
    private val boilerplate=Regex("""给出.{0,4}回复|你可以这样|^你[，,]|以下是|我来帮你|好好反思|这是一种|作为一个|(?:以下|三种|多种)不同|回复[一二三123][：:]|我的建议是|我也有看到|^我也看到了""")
    private fun usable(s:String,last:String):Boolean{
        if(s.length>96 || boilerplate.containsMatchIn(s))return false
        if(specifics.findAll(s).any{it.value !in last})return false
        val a=key(last)
        val b=key(s)
        if(b.isBlank() || b==a)return false
        if(a.length>=5 && b.length>=5 && (b.contains(a) || a.contains(b)))return false
        // Catch first-person retellings even when the model has added a preamble or punctuation.
        if(roles.findAll(last).any{
            val shared=it.value.take(if(it.value[2]=='的')3 else 4)
            s.contains(shared)
        })return false
        val src=a.replace('我','你')
        val dst=b.replace('我','你')
        if(src.length>=6 && (dst==src || dst.startsWith(src)))return false
        return true
    }
    fun choose(ranked:List<String>,fast:List<String>,last:String):List<String>{
        val seen=hashSetOf(key(last))
        // Curated answers already account for the speaker and relationship.
        val result=ArrayList<String>()
        for(line in ranked+fast){
            val k=key(line)
            if(k.isBlank() || k in seen || (fast.isEmpty() && !usable(line,last)))continue
            if(result.any{old->val x=key(old);minOf(x.length,k.length)>=5 && (x.startsWith(k)||k.startsWith(x))})continue
            result.add(line);seen.add(k)
            if(result.size==3)break
        }
        return result
    }

    fun fallback(j:Job):List<String>{
        val t=j.chat.last
        val question=t.endsWith("？") || t.endsWith("?") || t.endsWith("吗")
        return when(j.lang){
            2->if(question)listOf("Let me think about that.","What's your take on it?","Can you tell me a little more?")
               else listOf("I'm listening.","How do you feel about it?","Want to tell me more?")
            1->if(question)listOf("這個我想認真想一下。","我也想聽聽你的想法。","怎麼突然想到問這個呀？")
               else listOf("嗯嗯，我在聽。","你是怎麼想的呀？","想再跟我說說嗎？")
            else->when{
                question->listOf("这个我想认真想一下。","我也想听听你的想法。","怎么突然想到问这个呀？")
                Regex("终于|总算|太棒|太好了|惊喜|好耶|真好").containsMatchIn(t)->
                    listOf("等到这一刻，心情是不是特别好？","真好，听你说我也跟着开心了。","快跟我讲讲，当时是什么感觉？")
                Regex("烦|糟|苦恼|难受|倒霉|遗憾|可惜|担心|尴尬").containsMatchIn(t)->
                    listOf("那你现在感觉怎么样？","想吐槽就跟我说，我在听。","要不要一起想想办法？")
                Regex("今天|昨天|刚刚|刚才|发现|遇到|碰到").containsMatchIn(t)->
                    listOf("后来呢？","你当时是什么感觉呀？","我还有点好奇，再跟我讲讲？")
                else->listOf("嗯嗯，我在听。","你是怎么想的呀？","想再跟我说说吗？")
            }
        }
    }
}
