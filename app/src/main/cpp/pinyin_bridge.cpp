#include <jni.h>
#include <string>
#include <algorithm>
#include <mutex>
#include <cstring>
#include "aosp/include/pinyinime.h"
#include "aosp/include/utf16char.h"

static std::mutex gate;
static bool opened=false;
static std::string last_raw;
extern "C" JNIEXPORT jboolean JNICALL Java_dev_luma_keyboard_engine_PinyinDecoder_nativeOpen(JNIEnv* env,jobject,jstring path) {
    std::lock_guard<std::mutex> lock(gate);
    if(opened)return true;
    const char* file=env->GetStringUTFChars(path,nullptr);
    opened=ime_pinyin::im_open_decoder(file, ""); // System dictionary only. No user data file or learning.
    env->ReleaseStringUTFChars(path,file);
    if(opened){ime_pinyin::im_set_max_lens(39,9);ime_pinyin::im_reset_search();}
    return opened;
}
extern "C" JNIEXPORT jobjectArray JNICALL Java_dev_luma_keyboard_engine_PinyinDecoder_nativeSearch(JNIEnv* env,jobject,jstring text) {
    std::lock_guard<std::mutex> lock(gate);
    jclass cls=env->FindClass("java/lang/String");
    if(!opened)return env->NewObjectArray(0,cls,nullptr);
    const char* raw=env->GetStringUTFChars(text,nullptr);
    std::string pinyin(raw);env->ReleaseStringUTFChars(text,raw);
    last_raw=pinyin;
    ime_pinyin::im_reset_search();
    size_t count=std::min<size_t>(ime_pinyin::im_search(pinyin.c_str(),pinyin.size()),20);
    auto result=env->NewObjectArray(count,cls,nullptr);
    for(size_t i=0;i<count;i++){
        ime_pinyin::char16 buffer[128]={0};
        if(ime_pinyin::im_get_candidate(i,buffer,128)){
            auto value=env->NewString(reinterpret_cast<const jchar*>(buffer),ime_pinyin::utf16_strlen(buffer));
            env->SetObjectArrayElement(result,i,value);env->DeleteLocalRef(value);
        }
    }
    return result;
}
extern "C" JNIEXPORT jobjectArray JNICALL Java_dev_luma_keyboard_engine_PinyinDecoder_nativeChoose(JNIEnv* env,jobject,jint id) {
    std::lock_guard<std::mutex> lock(gate);
    auto result=env->NewObjectArray(2,env->FindClass("java/lang/String"),nullptr);
    if(!opened)return result;
    ime_pinyin::im_choose(id);
    size_t fixed=ime_pinyin::im_get_fixed_len();
    ime_pinyin::char16 buffer[128]={0};
    ime_pinyin::im_get_candidate(0,buffer,128);
    auto selected=env->NewString(reinterpret_cast<const jchar*>(buffer),std::min(fixed,ime_pinyin::utf16_strlen(buffer)));
    const ime_pinyin::uint16* starts=nullptr;
    size_t syllables=ime_pinyin::im_get_spl_start_pos(starts);
    size_t decoded=0;const char* all=ime_pinyin::im_get_sps_str(&decoded);
    size_t consumed=starts ? starts[std::min(fixed,syllables)] : 0;
    std::string remaining=consumed<=last_raw.size() ? last_raw.substr(consumed) : "";
    while(!remaining.empty() && remaining.front()=='\'')remaining.erase(0,1);
    env->SetObjectArrayElement(result,0,selected);
    env->SetObjectArrayElement(result,1,env->NewStringUTF(remaining.c_str()));
    return result;
}
