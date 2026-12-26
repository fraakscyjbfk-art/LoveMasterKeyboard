package cn.xinyu.ime

import java.io.InputStream
import java.util.zip.GZIPInputStream

class Lexicon(open:(String)->InputStream){
    data class Candidate(val word:String,val length:Int)
    private val full=HashMap<String,MutableList<String>>()
    private val nine=HashMap<String,MutableList<String>>()
    private val first=HashMap<String,MutableList<String>>()
    private val first9=HashMap<String,MutableList<String>>()
    private val trad=HashMap<Char,Char>()
    private val frequent=HashSet<String>()
    init {
        open("trad.txt").bufferedReader().useLines { lines->lines.forEach{
            if(it.length==2)trad[it[0]]=it[1]
        }}
        open("initials.txt").bufferedReader().useLines { lines->lines.forEach{
            val k=it.substringBefore(' ');val word=it.substringAfter(' ')
            first.getOrPut(k){ArrayList(2)}.add(word)
            first9.getOrPut(code(k)){ArrayList(2)}.add(word)
            frequent.add(word)
        }}
        GZIPInputStream(open("words.gz")).bufferedReader().useLines{ lines->
            lines.forEach{
                val k=it.substringBefore(' ');val w=it.substringAfter(' ')
                full.getOrPut(k){ArrayList(2)}.add(w)
                nine.getOrPut(code(k)){ArrayList(2)}.add(w)
            }
        }
    }
    fun traditional(s:String)=s.map{trad[it]?:it}.joinToString("")
    // Find an exact, non-overlapping path for the entire buffer. Prefer common multi-character phrases.
    private fun join(code:String,dict:Map<String,List<String>>):String?{
        if(code.length !in 6..48)return null
        val cost=IntArray(code.length+1){1_000_000}
        val words=arrayOfNulls<String>(cost.size)
        val next=IntArray(cost.size)
        cost[code.length]=0
        for(i in code.indices.reversed()){
            for(j in minOf(code.length,i+30) downTo i+1){
                if(cost[j]>=1_000_000)continue
                val word=dict[code.substring(i,j)]?.firstOrNull()?:continue
                val penalty=when{word in frequent->4;word.length==1->13;else->10}
                val candidate=cost[j]+penalty
                if(candidate<cost[i]){cost[i]=candidate;words[i]=word;next[i]=j}
            }
        }
        if(cost[0]>=1_000_000 || next[0]==code.length)return null
        var i=0
        val b=StringBuilder()
        while(i<code.length){b.append(words[i]);i=next[i]}
        return b.toString()
    }
    fun find(s:String,isNine:Boolean,isTrad:Boolean):List<Candidate>{
        if(s.isEmpty())return emptyList()
        val dict=if(isNine)nine else full
        val initials=if(isNine) first9 else first
        val out=ArrayList<Candidate>()
        val used=HashSet<String>()
        val levels=(minOf(32,s.length) downTo 1).mapNotNull{n->dict[s.take(n)]?.let{n to it}}
        fun collect(n:Int,word:String){
            val form=if(isTrad)traditional(word)else word
            if(!used.add(form))return
            out.add(Candidate(form,n))
        }
        dict[s]?.take(2)?.forEach{collect(s.length,it)}
        initials[s]?.take(6)?.forEach{collect(s.length,it)}
        if(dict[s].isNullOrEmpty())join(s,dict)?.let{collect(s.length,it)}
        for((n,l) in levels)for(w in l.take(if(n==s.length)14 else 5))collect(n,w)
        for((n,l) in levels)for(w in l){
            if(out.size>=320)return out
            collect(n,w)
        }
        return out
    }
    companion object{
        const val digits="22233344455566677778889999"
        fun code(k:String)=k.map{digits[it-'a']}.joinToString("")
    }
}
