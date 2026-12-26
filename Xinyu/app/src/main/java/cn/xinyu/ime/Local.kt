package cn.xinyu.ime

import android.content.*
import android.net.Uri
import android.os.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.*
import java.security.*
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

val Context.pref get() = getSharedPreferences("ui",Context.MODE_PRIVATE)
fun Context.num(key:String,d:Int=0)=pref.getInt(key,d)
fun Context.put(key:String,v:Int){pref.edit().putInt(key,v).apply()}
fun Context.readClip():String {
    return runCatching {
        val clip=getSystemService(ClipboardManager::class.java)?.primaryClip ?: return ""
        if(clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE)==true) return ""
        clip.getItemAt(0).text?.toString()?.trim()?.takeLast(1200).orEmpty()
    }.getOrDefault("")
}
object PrivateNote {
    private const val name="xy_note_v1"
    private fun key():SecretKey{
        val ks=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        (ks.getKey(name,null) as? SecretKey)?.let { return it }
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(name,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    @Synchronized fun save(c:Context,s:String){
        if(s.isBlank()){erase(c); return}
        val a=Cipher.getInstance("AES/GCM/NoPadding")
        a.init(Cipher.ENCRYPT_MODE,key())
        check(a.iv.size==12)
        val enc=Base64.encodeToString(a.iv+a.doFinal(s.toByteArray()),Base64.NO_WRAP)
        check(c.pref.edit().putString("note",enc).commit())
    }
    @Synchronized fun read(c:Context):String{
        val encoded=c.pref.getString("note",null) ?: return ""
        val b=Base64.decode(encoded,Base64.NO_WRAP)
        val a=Cipher.getInstance("AES/GCM/NoPadding")
        a.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,b,0,12))
        return a.doFinal(b,12,b.size-12).decodeToString()
    }
    @Synchronized fun erase(c:Context){
        check(c.pref.edit().remove("note").commit())
        KeyStore.getInstance("AndroidKeyStore").apply {load(null); if(containsAlias(name)) deleteEntry(name)}
    }
}
data class Model(val name:String,val size:Long,val sha:String){
    fun file(c:Context)=File(c.noBackupFilesDir,sha.take(16)+".gguf")
}
object Local {
    val models=listOf(
        Model("0.6B",396705472L,"ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a"),
        Model("1.7B",1107409472L,"b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"),
        Model("4B",2497280256L,"7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5"),
        Model("8B",5027783488L,"d98cdcbd03e17ce47681435b5150e34c1417f50b5c0019dd560e4882c5745785"))
    val main=Handler(Looper.getMainLooper())
    val queue=Executors.newSingleThreadExecutor()
    private val serial=AtomicLong(0)
    private val idle=Runnable { queue.execute { runCatching { Native.release() } } }
    fun current(c:Context)=models[c.num("model").coerceIn(0,3)]
    fun ready(c:Context,m:Model)=m.file(c).length()==m.size
    fun cancel(id:Long){ if(id>0)runCatching {Native.stop(id)} }
    fun unload(){ main.removeCallbacks(idle); main.post(idle) }
    fun error(t:Throwable)=when(t.message){
        "load","memory" -> "模型未能加载，请切换到 0.6B 或释放内存。"
        "length" -> "内容有点长，请缩短后再试。"
        "size","hash" -> "模型与指定版本不符，或下载不完整。请用说明中的原文件。"
        "space" -> "手机可用空间不足，请先清理存储。"
        "missing" -> "请打开「心语 AI」准备模型。"
        "decode" -> "生成中断，请稍后重试或切换小模型。"
        "note" -> "未能解密本地偏好，请在设置中清除后重试。"
        else -> "操作未完成，请重试。若反复出现，请检查可用空间和模型。"
    }
    private fun copy(c:Context,i:Int,uri:Uri?,progress:(Int)->Unit){
        val m=models[i]
        val dst=m.file(c)
        val part=File(dst.parentFile,"import.part")
        part.delete()
        if(dst.parentFile!!.usableSpace<m.size+128_000_000L) errorOut("space")
        try {
            val dig=MessageDigest.getInstance("SHA-256")
            val stream=if(uri==null) runCatching{c.assets.open("starter.gguf")}.getOrNull() else c.contentResolver.openInputStream(uri)
            (stream?:errorOut("missing")).buffered().use {src->
                FileOutputStream(part).use { out->
                    val buf=ByteArray(512*1024)
                    var done=0L;var prev=-1
                    while(true){
                        val n=src.read(buf)
                        if(n<=0)break
                        done+=n
                        if(done>m.size)errorOut("size")
                        dig.update(buf,0,n);out.write(buf,0,n)
                        val percent=(done*100/m.size).toInt()
                        if(percent!=prev){prev=percent;main.post{progress(percent)}}
                    }
                    if(done!=m.size)errorOut("size")
                    out.fd.sync()
                }
            }
            if(dig.digest().joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}!=m.sha)errorOut("hash")
            check(part.renameTo(dst))
        } finally {part.delete()}
    }
    private fun errorOut(s:String):Nothing=throw IllegalStateException(s)
    fun install(c:Context,i:Int,uri:Uri?,onProgress:(Int)->Unit,done:(String?)->Unit){
        val app=c.applicationContext
        queue.execute{
            val result=runCatching{
                if(!ready(app,models[i]))copy(app,i,uri,onProgress)
                if(uri!=null || app.num("model")==i)app.put("model",i)
            }
            main.post{done(result.exceptionOrNull()?.let(::error))}
        }
    }
    fun request(c:Context,text:String,stance:Int=0,rank:Boolean=true,avoid:List<String> =emptyList())=
        Job(text,c.num("tone").coerceIn(0,19),c.num("stage",1).coerceIn(0,6),
            c.num("n",3).coerceIn(1,10),c.num("lang").coerceIn(0,2),"",c.num("length",1).coerceIn(0,2),
            stance.coerceIn(0,3),rank,avoid)
    @Volatile private var chars:Map<Char,Char>?=null
    private fun convert(c:Context,j:Job,lines:List<String>):List<String>{
        if(j.lang!=1)return lines
        val table=chars?:runCatching{
            c.assets.open("trad.txt").bufferedReader().useLines{seq->
                seq.filter{it.length==2}.associate{it[0] to it[1]}
            }.also{chars=it}
        }.getOrNull()?:return lines
        return lines.map{s->s.map{table[it]?:it}.joinToString("")}
    }
    fun quick(c:Context,j:Job,page:Int=0):Pick{
        j.problem()?.let{return Pick(emptyList(),it)}
        val lines=convert(c,j,j.instant(page))
        val guidance=when{
            j.scene.pause->"可不回复 · 以下为固定短句"
            lines.isEmpty() && j.lang==2 ->"英文请点「本地 AI 生成」。"
            lines.isEmpty()->"点「本地 AI 生成」让模型自由写。"
            else->j.scene.title+" · 固定短句"
        }
        return Pick(lines,guidance)
    }
    fun generate(c:Context,request:Job,done:(Pick)->Unit):Long{
        val id=serial.incrementAndGet()
        val app=c.applicationContext
        val model=current(app)
        if(request.problem()!=null || request.scene.pause){
            main.post{done(quick(app,request))}
            return id
        }
        val threads=if(c.num("power")==0)4 else 2
        main.removeCallbacks(idle)
        queue.execute{
            val result=runCatching{
                if(!ready(app,model)){
                    if(model!=models[0])errorOut("missing")
                    copy(app,0,null){}
                }
                val note=try{PrivateNote.read(app)}catch(e:Exception){errorOut("note")}
                val j=request.copy(note=note)
                val p=ReplyEngine.run(j,model.file(app).path,threads,id,Random.nextInt())
                p.copy(lines=convert(app,j,p.lines))
            }.getOrElse{
                val fallback=quick(app,request)
                val err=if(it.message=="missing")"请导入模型或安装含模型的完整版。" else error(it)
                Pick(fallback.lines,err+if(fallback.lines.isEmpty())"" else "以下为固定短句。")
            }
            main.post{
                main.removeCallbacks(idle);main.postDelayed(idle,if(model.size>2_000_000_000L)20_000 else 45_000)
                done(result)
            }
        }
        return id
    }
}
