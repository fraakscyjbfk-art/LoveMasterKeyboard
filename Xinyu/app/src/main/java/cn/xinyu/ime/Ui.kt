package cn.xinyu.ime
import android.content.*
import android.graphics.*
import android.graphics.drawable.*
import android.text.*
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

fun Context.dp(n:Int)=(n*resources.displayMetrics.density).roundToInt()
fun lp(w:Int=-1,h:Int=-2,weight:Float=0f)=LinearLayout.LayoutParams(w,h,weight)
fun View.padding(x:Int,y:Int=x){setPadding(context.dp(x),context.dp(y),context.dp(x),context.dp(y))}
fun View.spacing(x:Int,y:Int=x)=apply{layoutParams=(layoutParams as LinearLayout.LayoutParams).apply{
    setMargins(context.dp(x),context.dp(y),context.dp(x),context.dp(y))}}
fun Context.toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
class Ui(val c:Context){
    val theme=c.num("theme")
    private val light=theme==1
    private fun color(a:String,b:String,d:String)=Color.parseColor(when(theme){1->b;2->d;else->a})
    val bg=color("#131318","#FBF6F2","#112121")
    val card=color("#202027","#FFFFFF","#1D3332")
    val key=color("#303039","#ECE6E1","#2A4342")
    val ink=color("#F8F4EC","#252025","#F2F9F7")
    val sub=color("#C0BBC3","#706570","#B2CBC8")
    val accent=if(theme==3)c.num("accent",Color.rgb(244,186,139)) else color("#F9D18C","#9E3955","#96E5D5")
    val onAccent=if(Color.luminance(accent)>0.35) Color.rgb(35,28,28) else Color.WHITE
    fun panel(fill:Int,r:Int=14)=GradientDrawable().apply{setColor(fill);cornerRadius=c.dp(r).toFloat()}
    fun col()=LinearLayout(c).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(c).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun space(h:Int)=Space(c).apply{layoutParams=lp(-1,c.dp(h))}
    fun txt(label:String,size:Int=14,col:Int=ink,bold:Boolean=false)=TextView(c).apply{
        text=label; textSize=size.toFloat(); setTextColor(col); gravity=Gravity.CENTER_VERTICAL
        includeFontPadding=false;setLineSpacing(c.dp(3).toFloat(),1f)
        if(bold)setTypeface(Typeface.DEFAULT,Typeface.BOLD)
        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
    }
    fun button(label:String,primary:Boolean=false,size:Int=14,height:Int=44,fill:Int=if(primary)accent else key,act:()->Unit)=
        txt(label,size,if(primary)onAccent else ink,primary).apply{
            gravity=Gravity.CENTER;isFocusable=true;isClickable=true;minHeight=c.dp(height)
            background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x40888888),panel(fill,if(height<43)9 else 12),null)
            padding(8,5);setOnClickListener{act()}
            accessibilityDelegate=object:View.AccessibilityDelegate(){
                override fun onInitializeAccessibilityNodeInfo(host:View,info:android.view.accessibility.AccessibilityNodeInfo){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.className=Button::class.java.name
                }
            }
        }
    fun tile()=col().apply{background=panel(card,18);padding(16,15)}
    fun field(hintText:String,limit:Int,lines:Int=3)=EditText(c).apply{
        minLines=lines;maxLines=6;gravity=Gravity.START or Gravity.TOP
        setTextColor(ink); setHintTextColor(sub);textSize=16f;hint=hintText; padding(13,12)
        background=panel(bg,12)
        isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        filters=arrayOf(InputFilter.LengthFilter(limit))
    }
    fun strip(items:List<String>,selected:Int,choose:(Int)->Unit):HorizontalScrollView{
        val sc=HorizontalScrollView(c).apply{isHorizontalScrollBarEnabled=false}
        val row=row()
        items.forEachIndexed{i,t->
            val v=button(t,i==selected,13,36){choose(i)}
            row.addView(v,lp(-2,-2));v.spacing(2,1);v.padding(13,6)
            if(i==selected)sc.post{sc.scrollTo((v.left-(sc.width-v.width)/2).coerceAtLeast(0),0)}
        }
        sc.addView(row);return sc
    }
    fun duo(a:View,b:View):LinearLayout=row().apply{
        addView(a,lp(0,-2,1f));a.spacing(2,2)
        addView(b,lp(0,-2,1f));b.spacing(2,2)
    }
}

