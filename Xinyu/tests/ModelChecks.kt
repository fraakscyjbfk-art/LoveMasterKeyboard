import cn.xinyu.ime.*
import java.io.File
fun main(args:Array<String>){
    val file=args[0]
    val sample=listOf("她：开了一天会，今天好累啊","我：快下班了吧？\n她：刚下班，外面下雨了，没带伞。","周末一起去看电影吗？")
    var id=0L
    for((i,msg) in sample.withIndex()){
        val j=Job(msg,0,1,3,0,"",1,0,true)
        val begin=System.nanoTime()
        val result=ReplyEngine.run(j,file,4,++id,1337+i)
        println("["+File(file).name+" "+(System.nanoTime()-begin)/1000000+"ms] "+msg+" => "+result)
        check(result.source.startsWith("AI 优选") && result.lines.size==3 && result.lines.all{it in j.bank()})
        if(i==1)check(result.lines.none{it.contains("带伞了吗")})
        if(i==2)check(result.lines.all{it.contains("？")})
    }
    val start=System.nanoTime()
    val custom=Job("我：忙完了吗？\n她：刚下班，下雨了，我没带伞。",3,1,2,0,"",1,0,false)
    val result=ReplyEngine.run(custom,file,4,++id,258)
    println("free: "+(System.nanoTime()-start)/1000000+"ms "+result)
    check(result.lines.isNotEmpty() && result.lines.none{Regex("带伞了吗|没带伞的我|别再问有没有|^刚下班|我先走了").containsMatchIn(it)})
    val b=custom.copy(message="先别联系我了")
    check(ReplyEngine.run(b,file,4,++id,42).source.contains("尊重"))
    Native.stop(800)
    check(Native.infer(file.toByteArray(),"hello".toByteArray(),50,3,800,1)!!.isEmpty())
    Native.release()
    println("PASS")
}
