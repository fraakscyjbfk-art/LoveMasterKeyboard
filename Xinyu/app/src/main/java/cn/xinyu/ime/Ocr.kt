package cn.xinyu.ime

import ai.onnxruntime.*
import java.nio.FloatBuffer
import java.io.InputStream
import kotlin.math.*

/** Horizontal screenshot text, DB segmentation then greedy CTC. No networking or gallery access. */
class Ocr(private val open:(String)->InputStream) {
    private val ort=OrtEnvironment.getEnvironment()
    private val keys=listOf("")+open("keys.txt").bufferedReader().use{it.readLines()}+" "
    private class Box(val l:Int,val t:Int,val r:Int,val b:Int)
    private fun model(type:String,work:(OrtSession)->Unit){
        val bytes=open("ch_PP-OCRv4_"+type+"_infer.onnx").use{it.readBytes()}
        OrtSession.SessionOptions().use{opts->
            opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1)
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            ort.createSession(bytes,opts).use{work(it)}
        }
    }
    private fun eval(s:OrtSession,x:FloatArray,w:Int,h:Int):FloatArray {
        OnnxTensor.createTensor(ort,FloatBuffer.wrap(x),longArrayOf(1,3,h.toLong(),w.toLong())).use{tensor->
            s.run(mapOf(s.inputNames.first() to tensor)).use{r->
                val out=(r[0] as OnnxTensor).floatBuffer
                return FloatArray(out.remaining()).also{out.get(it)}
            }
        }
    }
    private fun input(p:IntArray,width:Int,b:Box,w:Int,h:Int,det:Boolean):FloatArray {
        val a=FloatArray(w*h*3)
        val mean=if(det)floatArrayOf(0.485f,0.456f,0.406f) else floatArrayOf(.5f,.5f,.5f)
        val dev=if(det)floatArrayOf(.229f,.224f,.225f) else floatArrayOf(.5f,.5f,.5f)
        for(y in 0 until h){
            val yy=b.t+(2*y+1)*(b.b-b.t)/(2*h)
            for(x in 0 until w){
                val px=p[yy*width+b.l+(2*x+1)*(b.r-b.l)/(2*w)]
                for(k in 0..2)a[k*w*h+y*w+x]=(((px ushr (8*k)) and 255)/255f-mean[k])/dev[k]
            }
        }
        return a
    }
    private fun boxes(m:FloatArray,w:Int,h:Int,ow:Int,oh:Int):List<Box>{
        val found=mutableListOf<Box>()
        val queue=IntArray(m.size)
        for(start in m.indices){
            if(m[start]<0.32f)continue
            var head=0;var end=0;var x0=w;var x1=0;var y0=h;var y1=0
            var score=0f
            fun add(i:Int){
                if(m[i]<.32f)return
                score+=m[i];m[i]=0f;queue[end++]=i
            }
            add(start)
            while(head<end){
                val pos=queue[head++];val x=pos%w;val y=pos/w
                x0=min(x0,x);x1=max(x1,x);y0=min(y0,y);y1=max(y1,y)
                if(x>0)add(pos-1)
                if(x+1<w)add(pos+1)
                if(y>0)add(pos-w)
                if(y+1<h)add(pos+w)
            }
            val bh=y1-y0+1; val bw=x1-x0+1
            if(score/end<.53f || end<10 || bh<3 || bw<bh*.45f || bh>h*.32)continue
            val px=max(3,(bh*.78f).roundToInt())
            val py=max(3,(bh*.67f).roundToInt())
            found.add(Box(max(0,(x0-px)*ow/w),max(0,(y0-py)*oh/h),min(ow,(x1+px+1)*ow/w),min(oh,(y1+py+1)*oh/h)))
        }
        return found.sortedBy{it.t*10000+it.l}.takeLast(60)
    }
    fun read(p:IntArray,w:Int,h:Int):String{
        require(keys.size==6625 && p.size==w*h && w>0 && h>0)
        val scale=min(1f,1280f/max(w,h))
        fun size(n:Int)=max(32,(n*scale/32).roundToInt()*32)
        val dw=size(w);val dh=size(h)
        var spots:List<Box> = emptyList()
        model("det"){s->
            val prob=eval(s,input(p,w,Box(0,0,w,h),dw,dh,true),dw,dh)
            spots=boxes(prob,dw,dh,w,h)
        }
        if(spots.isEmpty())return ""
        val lines=mutableListOf<String>()
        model("rec"){s->
            for(b in spots){
                val rw=(48f*(b.r-b.l)/max(1,b.b-b.t)).roundToInt().coerceIn(16,1152)
                val out=eval(s,input(p,w,b,rw,48,false),rw,48)
                val n=keys.size
                val line=StringBuilder()
                var prev=0;var sum=0f;var count=0
                for(i in out.indices step n){
                    var top=0
                    for(j in 1 until n)if(out[i+j]>out[i+top])top=j
                    if(top>0 && top!=prev){line.append(keys[top]);count++;sum+=out[i+top]}
                    prev=top
                }
                if(count>0 && sum/count>.54f && line.isNotBlank())lines+=line.toString().trim()
            }
        }
        return lines.joinToString("\n")
    }
}
