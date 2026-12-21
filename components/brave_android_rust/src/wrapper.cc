#include "brave/components/brave_android_rust/src/wrapper.h"

#include "base/android/jni_string.h"
#include "brave/components/brave_android_rust/src/lib.h"
#include "chrome/browser/crypto_wallet/util/Validations_jni.h"

namespace brave_android_rust {

bool HasHiddenCharacters(const std::string& value) {
  return brave_wallet_has_hidden_characters(value.c_str());
}

std::string UnicodeEscape(const std::string& value) {
  char* escaped = brave_wallet_unicode_escape(value.c_str());
  if (!escaped) {
    return std::string();
  }
  std::string result(escaped);
  brave_android_rust_string_free(escaped);
  return result;
}

}  // namespace brave_android_rust

static jboolean JNI_Validations_HasHiddenCharacters(
    JNIEnv* env,
    const base::android::JavaParamRef<jstring>& value) {
  return brave_android_rust::HasHiddenCharacters(
      base::android::ConvertJavaStringToUTF8(env, value));
}

static base::android::ScopedJavaLocalRef<jstring>
JNI_Validations_UnicodeEscape(
    JNIEnv* env,
    const base::android::JavaParamRef<jstring>& value) {
  return base::android::ConvertUTF8ToJavaString(
      env, brave_android_rust::UnicodeEscape(
               base::android::ConvertJavaStringToUTF8(env, value)));
}
