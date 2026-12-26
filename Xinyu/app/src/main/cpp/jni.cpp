// Xinyu offline Qwen3 bridge. Only verified files from the private data directory
// are handed to llama.cpp. No shared prompt/KV cache is retained across requests.
#include "llama.h"
#include <jni.h>
#include <atomic>
#include <mutex>
#include <string>
#include <stdexcept>
#include <memory>
#include <vector>
#include <algorithm>
namespace {
std::atomic<jlong> cancelled{0};
std::mutex lock;
std::once_flag once;
std::string active;
llama_model *model = nullptr;
bool aborted(void *job) { return cancelled.load() >= *static_cast<jlong *>(job); }
bool loading(float,void *job) { return !aborted(job); }
void quiet(enum ggml_log_level, const char*, void*) {}
void clearModel(){
    if (model) llama_model_free(model);
    active.clear();
    model = nullptr;
}
std::string bytes(JNIEnv *e, jbyteArray data) {
    std::string v(e->GetArrayLength(data), '\0');
    e->GetByteArrayRegion(data,0,v.size(),reinterpret_cast<jbyte*>(v.data()));
    return v;
}
std::string generate(const std::string &path,const std::string &prompt,int limit,int threads,jlong job, unsigned int seed,int choices,int requested){
    std::lock_guard<std::mutex> guard(lock);
    if (aborted(&job)) return {};
    std::call_once(once, []{llama_log_set(quiet, nullptr);llama_backend_init();});
    if (active != path || !model) {
        clearModel();
        auto mp=llama_model_default_params();
        mp.n_gpu_layers=0;
        mp.use_mmap=true;
        mp.progress_callback=loading;
        mp.progress_callback_user_data=&job;
        model=llama_model_load_from_file(path.c_str(),mp);
        if(!model) throw std::runtime_error("load");
        active=path;
    }
    const auto *voc=llama_model_get_vocab(model);
    std::vector<llama_token> tokens(2048);
    int n=llama_tokenize(voc,prompt.data(),prompt.size(),tokens.data(),tokens.size(),false,true);
    if(n<1 || n>1930) throw std::runtime_error("length");
    auto cp=llama_context_default_params();
    // Round the KV cache to a block for this job. Ranking needs no extra response tokens.
    int required=n+(choices?1:std::clamp(limit,1,500))+1;
    cp.n_ctx=std::clamp(((required+255)/256)*256,256,2048);
    cp.n_batch=256; cp.n_ubatch=128;
    cp.n_threads=cp.n_threads_batch=std::clamp(threads,1,5);
    cp.abort_callback=aborted; cp.abort_callback_data=&job;
    std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model,cp),llama_free);
    if (!ctx) throw std::runtime_error("memory");
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(
        llama_sampler_chain_init(llama_sampler_chain_default_params()),llama_sampler_free);
    auto *sm=sampler.get();
    llama_sampler_chain_add(sm,llama_sampler_init_penalties(64,1.09f,0.06f,0.f));
    llama_sampler_chain_add(sm,llama_sampler_init_top_k(20));
    llama_sampler_chain_add(sm,llama_sampler_init_top_p(0.86f,1));
    llama_sampler_chain_add(sm,llama_sampler_init_temp(0.72f));
    llama_sampler_chain_add(sm,llama_sampler_init_dist(seed));
    for (int i=0; i<n; i+=256) {
        if(aborted(&job)) return {};
        if(llama_decode(ctx.get(),llama_batch_get_one(tokens.data()+i,std::min(n-i,256)))!=0)
            throw std::runtime_error("decode");
    }
    if (choices>0) {
        // Score single-token A..L labels in one prompt pass. Never sample an unconstrained index.
        if (choices>12) throw std::runtime_error("choices");
        const float *logits=llama_get_logits_ith(ctx.get(),-1);
        if(!logits) throw std::runtime_error("logits");
        std::vector<std::pair<float,char>> scores;
        for(int i=0;i<choices;++i) {
            const char label=static_cast<char>('A'+i);
            llama_token tok[4];
            if(llama_tokenize(voc,&label,1,tok,4,false,false)!=1) throw std::runtime_error("labels");
            scores.emplace_back(logits[tok[0]],label);
        }
        std::stable_sort(scores.begin(),scores.end(),[](auto a,auto b){return a.first>b.first;});
        std::string labels;
        for(const auto &v:scores) labels.push_back(v.second);
        return labels;
    }
    std::string result;
    int complete=0;bool hasText=false;
    for(int j=0; j<std::min(limit,2047-n); ++j) {
        if(aborted(&job)) return {};
        llama_token t=llama_sampler_sample(sm,ctx.get(),-1);
        if(llama_vocab_is_eog(voc,t)) break;
        char buf[512];
        int count=llama_token_to_piece(voc,t,buf,sizeof(buf),0,false);
        if(count<0) throw std::runtime_error("token");
        result.append(buf,count);
        for(int k=0;k<count;k++){
            if(buf[k]=='\n'){if(hasText)++complete;hasText=false;}
            else if(static_cast<unsigned char>(buf[k])>32)hasText=true;
        }
        if(requested>0 && complete>=requested+1) break;
        if(llama_decode(ctx.get(),llama_batch_get_one(&t,1))!=0)
            throw std::runtime_error("decode");
    }
    return result;
}
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_cn_xinyu_ime_Native_runLocal(
        JNIEnv* e,jobject,jbyteArray file,jbyteArray txt,jint maxLen,jint n,jlong job,jint seed,jint choices,jint rows) {
    try{
        std::string s=generate(bytes(e,file),bytes(e,txt),maxLen,n,job,seed,choices,rows);
        auto out=e->NewByteArray(s.size());
        if(out) e->SetByteArrayRegion(out,0,s.size(),reinterpret_cast<const jbyte*>(s.data()));
        return out;
    }catch(const std::exception &x){
        if(!aborted(&job)) e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),x.what());
    }catch(...){
        e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),"native");
    }
    return nullptr;
}
extern "C" JNIEXPORT void JNICALL Java_cn_xinyu_ime_Native_stop(JNIEnv*,jobject,jlong job){
    auto prev=cancelled.load();
    while(prev<job && !cancelled.compare_exchange_weak(prev,job)){}
}
extern "C" JNIEXPORT void JNICALL Java_cn_xinyu_ime_Native_release(JNIEnv*,jobject){
    std::lock_guard<std::mutex> guard(lock);
    clearModel();
}
