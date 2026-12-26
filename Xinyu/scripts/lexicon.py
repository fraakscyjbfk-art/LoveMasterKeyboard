"""Optional rebuild: Python 3, jieba 0.42.1, pypinyin 0.54.0, opencc-python-reimplemented 0.1.7."""
import gzip,re,importlib.util
from pathlib import Path
from pypinyin import lazy_pinyin
root=Path(__file__).resolve().parents[1]/'app/src/main/assets'
def pkg(name):return Path(importlib.util.find_spec(name).origin).parent
words={}
for row in (pkg('jieba')/'dict.txt').read_text().splitlines():
    word,freq,*_=row.split()
    if re.fullmatch('[一-鿿]{1,6}',word) and (len(word)==1 or int(freq)>=43):
        words[word]=int(freq)
for i,ch in enumerate('我你他她它们的是了好不有很在呀啊吗呢哦就都要没想会和对嗯到还也可以那这去吧有点今天下班累晚安早上谢谢真得爱吃饭开心笑啦困见面再聊天玩回家做给挺着嘛别行请等叫于时带看忙哈懂听说来让该陪附近好哦在干嘛喜欢你知道') :
    words[ch]=max(words.get(ch,0),4000000-i)
for i,w in enumerate('你好 你好吗 在吗 在干嘛 你在干嘛 干嘛呢 在做什么 想你 我想你 我好想你 想你了 我想你了 我喜欢你 喜欢你 我爱你 爱你 爱你哦 见面 一起 一起吃饭 今晚 明天 下午好 晚上好 早安 晚安 早上好 午安 睡了 睡吧 做个好梦 睡了吗 早点休息 别熬夜 辛苦了 辛苦啦 辛苦你了 今天辛苦了 今天好累啊 今天好累 我累了 好累 好困 有点累 心情不好 不开心 想抱抱 抱抱你 想见你 见到你 开心点 开心吗 我懂 我在呢 我陪你 在的 不急 不用急 没关系 没事 谢谢 谢谢你 不客气 真的 真的吗 是吗 是的 好的 好呀 可以呀 好啊 没问题 好吧 可以吗 等一下 等会儿 哈哈 哈哈哈 哈哈哈哈 怎么了 怎么啦 怎么办 为什么 你说 我在听 我知道了 你呢 我也是 我也是呀 还好吗 还好 还行 放心 注意安全 下班了 下班了吗 到家了 到家了吗 你到家了吗 吃饭了吗 吃了吗 吃点什么 买杯咖啡 奶茶 喝水 一会儿 周末 周末有空吗 有空吗 有空 没空 改天 约会 看电影 散步 聊天 再聊 我去找你 等你 先忙 你先忙 忙完了 再见 拜拜 明天见 好久不见 好久没见 生日快乐 节日快乐 新年快乐 圣诞快乐 情人节快乐 宝贝 宝宝 亲爱的 漂亮 好看 可爱 快乐 温柔 心动 认真 在一起 我愿意 当然 对不起 抱歉 别生气 原谅我 不好意思 没事的 别难过 慢慢来 多喝水 别着急 等你有空 想吃什么 女朋友 男朋友 喜欢 朋友 心语 输入法 恋爱 键盘 情话 成都 上海 重庆 长大 长沙 银行 重新 开心 快乐 了解 手机 微信 大家 中国 开心就好'.split()):
    words[w]=6000000-i
chat='我想你了 我想你 我喜欢你 我爱你 今天好累啊 辛苦啦 辛苦了 晚安啦 晚安呀 今天过得怎么样 今天怎么样 今天过得还好吗 今天忙吗 今天辛苦了 你今天辛苦了 最近怎么样 最近还好吗 过得怎么样 今天开心吗 别太累了 好好休息 歇一会儿 先歇歇 休息一下 到家了吗 到家了没 到家了 你到家了吗 吃饭了吗 吃饭了没 早上好 下午好 晚上好 回家了吗 想你了 想见你 想你啦 我在听 我在呢 有我在 我等你 等你消息 没关系 不好意思 别着急 慢慢来 不用急 不用急着回 没事的 我没事 我也想你 别担心 抱抱你 照顾好自己 你在干嘛 在干嘛 你在干吗 在干吗 在做什么 吃了吗 早安 晚安 周末有空吗 这周末 周末有时间吗 一起吃饭 一起去 一起去吃饭 一起看电影 看电影 你想看哪一部 你想吃什么 想吃什么 有点想你 我想见你 很想你 有空吗 下班了吗 今天下班了吗 下班了 刚下班 加班了 开会呢 要下雨了 下雨了 没带伞 带伞了吗 出门记得带伞 路上小心 注意安全 好久不见 生日快乐 情人节快乐 新年快乐 见到你很开心 希望你开心 我愿意 我在这里 你愿意吗 我想和你在一起 我们在一起吧 心语输入法 我先去忙了 早点休息 早点睡觉 睡了吗 明天见 明天再聊 晚点聊 有空再聊 不打扰你了 不打扰你啦 好的 好呀 好啊 哈哈哈 对不起 谢谢你 我知道了'.split()
for i,w in enumerate(chat):words[w]=8000000-i
overrides={'的':'de','还':'hai','得':'de','着':'zhe','了':'le','过':'guo','行':'xing','没':'mei','吗':'ma','那':'na','哦':'o','嗯':'en','哪':'na','给':'gei','觉得':'juede','干嘛呢':'ganmane','你在干嘛':'nizaiganma','长大':'zhangda','长':'chang','重庆':'chongqing','银行':'yinhang','重新':'chongxin'}
for ch in '女绿旅虑吕率驴屡侣略掠':words.setdefault(ch,9)
# Common and less common Han characters, so continuous long phrases can still be entered by segments.
for code in range(0x4e00,0x9fa6):
    words.setdefault(chr(code),0)
conv={}
for row in (pkg('opencc')/'dictionary/STCharacters.txt').read_text().splitlines():
    if '\t' in row:
        a,b=row.split('\t',1);conv[a]=b.split()[0]
(root/'trad.txt').write_text(''.join(k+v+'\n' for k,v in conv.items() if len(k)==len(v)==1 and ord(k)<65536 and ord(v)<65536))
with (root/"initials.txt").open('w',encoding='utf8') as file:
    pairs={}
    for w in chat:
        if len(w)<2:continue
        key=''.join(x[0] for x in lazy_pinyin(w))
        if len(key)>=2 and re.fullmatch('[a-z]+',key):pairs[(key,w)]=None
    for k,w in pairs:file.write(k+' '+w+'\n')
with gzip.open(root/'words.gz','wt',encoding='utf8') as out:
    count=0
    for word,freq in sorted(words.items(),key=lambda x:-x[1]):
        key=overrides.get(word) or ''.join(lazy_pinyin(word))
        if re.fullmatch('[a-z]+',key):
            out.write(key+' '+word+'\n');count+=1
    for key,word in [('hang','行'),('chang','长'),('zhang','长'),('de','得'),('dei','得'),('liao','了'),('shui','谁'),('hai','还'),('huan','还'),('zhao','着'),('shei','谁'),('m','嗯'),('ng','嗯')]:
        out.write(key+' '+word+'\n')
print(count)
